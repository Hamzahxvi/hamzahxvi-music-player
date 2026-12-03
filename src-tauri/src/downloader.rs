use std::collections::HashSet;
use std::io::{BufRead, BufReader};
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::mpsc::{self, Sender};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

#[cfg(windows)]
use std::os::windows::process::CommandExt;

use serde::Serialize;
use serde_json::Value;
use tauri::{AppHandle, Emitter};

use crate::models::{
    DownloadJob, DownloadJobStatus, DownloadRequest, DownloaderStatus, SongSearchCandidate,
    SongSearchResponse,
};

#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x08000000;

static JOB_COUNTER: AtomicU64 = AtomicU64::new(1);

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SetupProgressEvent {
    pub active: bool,
    pub message: String,
    pub error: Option<String>,
}

fn hidden_command(program: &str) -> Command {
    let mut cmd = Command::new(program);
    #[cfg(windows)]
    {
        cmd.creation_flags(CREATE_NO_WINDOW);
    }
    cmd
}

fn find_in_path(exe_name: &str) -> Option<PathBuf> {
    let path_var = std::env::var_os("PATH")?;
    for dir in std::env::split_paths(&path_var) {
        let candidate = dir.join(exe_name);
        if candidate.is_file() {
            return Some(candidate);
        }
    }
    None
}

pub fn resolve_yt_dlp(bin_dir: &Path) -> Option<PathBuf> {
    let local = bin_dir.join("yt-dlp.exe");
    if local.is_file() {
        return Some(local);
    }
    find_in_path("yt-dlp.exe").or_else(|| find_in_path("yt-dlp"))
}

pub fn resolve_ffmpeg(bin_dir: &Path) -> Option<PathBuf> {
    let local = bin_dir.join("ffmpeg.exe");
    if local.is_file() {
        return Some(local);
    }
    find_in_path("ffmpeg.exe").or_else(|| find_in_path("ffmpeg"))
}

pub fn get_yt_dlp_version(yt_dlp_path: &Path) -> Option<String> {
    let output = hidden_command(&yt_dlp_path.to_string_lossy())
        .arg("--version")
        .output()
        .ok()?;
    if output.status.success() {
        let ver = String::from_utf8_lossy(&output.stdout).trim().to_string();
        if !ver.is_empty() {
            return Some(ver);
        }
    }
    None
}

pub fn check_status(bin_dir: &Path, download_folder: &str) -> DownloaderStatus {
    let yt_dlp = resolve_yt_dlp(bin_dir);
    let ffmpeg = resolve_ffmpeg(bin_dir);
    let yt_dlp_version = yt_dlp.as_deref().and_then(get_yt_dlp_version);

    DownloaderStatus {
        yt_dlp_installed: yt_dlp.is_some(),
        yt_dlp_path: yt_dlp.map(|p| p.to_string_lossy().to_string()),
        yt_dlp_version,
        ffmpeg_installed: ffmpeg.is_some(),
        ffmpeg_path: ffmpeg.map(|p| p.to_string_lossy().to_string()),
        download_folder: download_folder.to_string(),
    }
}

pub fn install_tools(app: &AppHandle, bin_dir: &Path) -> Result<(), String> {
    std::fs::create_dir_all(bin_dir)
        .map_err(|e| format!("Failed to create tools directory: {e}"))?;

    let emit_progress = |active: bool, msg: &str, err: Option<String>| {
        let _ = app.emit(
            "downloader-setup",
            SetupProgressEvent {
                active,
                message: msg.to_string(),
                error: err,
            },
        );
    };

    if resolve_yt_dlp(bin_dir).is_none() {
        emit_progress(true, "Downloading official yt-dlp.exe...", None);
        let yt_dest = bin_dir.join("yt-dlp.exe");
        let ps = format!(
            "$ProgressPreference = 'SilentlyContinue'; Invoke-WebRequest -Uri 'https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe' -OutFile '{}'",
            yt_dest.to_string_lossy().replace('\'', "''")
        );
        let out = hidden_command("powershell")
            .args(["-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", &ps])
            .output()
            .map_err(|e| format!("Failed to run PowerShell downloader: {e}"))?;
        if !out.status.success() || !yt_dest.is_file() {
            let err = String::from_utf8_lossy(&out.stderr).trim().to_string();
            let msg = format!("Failed to download yt-dlp.exe: {err}");
            emit_progress(false, &msg, Some(msg.clone()));
            return Err(msg);
        }
    }

    if resolve_ffmpeg(bin_dir).is_none() {
        emit_progress(
            true,
            "Downloading portable ffmpeg for MP3 conversion (one-time setup)...",
            None,
        );
        let temp_zip = bin_dir.join("ffmpeg-setup.zip");
        let temp_extract = bin_dir.join("ffmpeg-extract");
        let _ = std::fs::remove_dir_all(&temp_extract);
        let _ = std::fs::remove_file(&temp_zip);

        let ps = format!(
            "$ProgressPreference = 'SilentlyContinue'; \
             Invoke-WebRequest -Uri 'https://github.com/yt-dlp/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip' -OutFile '{zip}'; \
             Expand-Archive -Path '{zip}' -DestinationPath '{ext}' -Force; \
             Get-ChildItem -Path '{ext}' -Recurse -Include 'ffmpeg.exe','ffprobe.exe' | Copy-Item -Destination '{bin}' -Force; \
             Remove-Item -Path '{zip}' -Force -ErrorAction SilentlyContinue; \
             Remove-Item -Path '{ext}' -Recurse -Force -ErrorAction SilentlyContinue",
            zip = temp_zip.to_string_lossy().replace('\'', "''"),
            ext = temp_extract.to_string_lossy().replace('\'', "''"),
            bin = bin_dir.to_string_lossy().replace('\'', "''"),
        );

        let out = hidden_command("powershell")
            .args(["-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", &ps])
            .output()
            .map_err(|e| format!("Failed to run ffmpeg setup: {e}"))?;

        if !out.status.success() || !bin_dir.join("ffmpeg.exe").is_file() {
            let err = String::from_utf8_lossy(&out.stderr).trim().to_string();
            let msg = format!("Failed to install ffmpeg: {err}");
            emit_progress(false, &msg, Some(msg.clone()));
            return Err(msg);
        }
    }

    emit_progress(false, "yt-dlp and ffmpeg are ready!", None);
    Ok(())
}

pub fn update_yt_dlp(bin_dir: &Path) -> Result<String, String> {
    let yt_dlp = resolve_yt_dlp(bin_dir)
        .ok_or_else(|| "yt-dlp is not installed yet. Click Install Tools first.".to_string())?;
    let out = hidden_command(&yt_dlp.to_string_lossy())
        .arg("-U")
        .output()
        .map_err(|e| format!("Failed to run yt-dlp update: {e}"))?;
    let stdout = String::from_utf8_lossy(&out.stdout).trim().to_string();
    let stderr = String::from_utf8_lossy(&out.stderr).trim().to_string();
    if out.status.success() {
        Ok(if !stdout.is_empty() {
            stdout
        } else {
            "yt-dlp is up to date".to_string()
        })
    } else {
        Err(if !stderr.is_empty() { stderr } else { stdout })
    }
}

/// Resolves a direct audio stream URL for listening to a song preview before confirming download.
pub fn get_preview_audio_url(bin_dir: &Path, url: &str) -> Result<String, String> {
    let yt_dlp = resolve_yt_dlp(bin_dir)
        .ok_or_else(|| "yt-dlp is not installed yet.".to_string())?;
    let trimmed = url.trim();
    if trimmed.is_empty() {
        return Err("Preview URL is empty".to_string());
    }

    let attempts: [&[&str]; 2] = [
        &[
            "-g",
            "-f",
            "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best",
            "--no-playlist",
            "--no-warnings",
            "--extractor-args",
            "youtube:player_client=android_vr,android,ios,tv_embedded",
        ],
        &[
            "-g",
            "-f",
            "bestaudio[ext=m4a]/bestaudio/best",
            "--no-playlist",
            "--no-warnings",
        ],
    ];

    let mut last_err = String::new();
    for args in attempts {
        let mut cmd = hidden_command(&yt_dlp.to_string_lossy());
        cmd.args(args).arg(trimmed);
        match cmd.output() {
            Ok(out) if out.status.success() => {
                let stdout = String::from_utf8_lossy(&out.stdout);
                if let Some(stream_url) = stdout
                    .lines()
                    .map(str::trim)
                    .find(|l| l.starts_with("http://") || l.starts_with("https://"))
                {
                    return Ok(stream_url.to_string());
                }
            }
            Ok(out) => {
                last_err = String::from_utf8_lossy(&out.stderr).trim().to_string();
            }
            Err(e) => {
                last_err = e.to_string();
            }
        }
    }

    Err(if last_err.is_empty() {
        "Could not load song preview stream.".to_string()
    } else {
        last_err
    })
}

const EXCLUDED_KEYWORDS: &[&str] = &[
    // Music Videos / PV / Visual clips
    "music video",
    "official video",
    "official mv",
    "official m/v",
    "official pv",
    "(mv)",
    "[mv]",
    "【mv】",
    "「mv」",
    " mv ",
    " m/v",
    "m/v ",
    "(pv)",
    "[pv]",
    "【pv】",
    " pv ",
    "promo video",
    "teaser",
    "trailer",
    "reaction",
    "behind the scenes",
    "making of",
    // Concerts & Live performances
    "(live)",
    "[live]",
    "【live】",
    " live ",
    "live at",
    "live in",
    "live ver",
    "live version",
    "live 4k",
    "live hd",
    "concert",
    "budokan",
    "encore",
    "fancam",
    "stage mix",
    "live performance",
    "tour ",
    " tour",
    "world tour",
    "live concert",
    "festival",
    "anniversary",
    "deep sanctuary",
    // Covers, karaoke, remixes, nightcore, edits
    "cover",
    "covered",
    "karaoke",
    "off vocal",
    "instrumental",
    "nightcore",
    "slowed",
    "reverb",
    "sped up",
    "8d audio",
    "remix",
    "piano ver",
    "guitar ver",
    "violin ver",
    "acoustic ver",
    "bossa",
    "orchestra ver",
    "parody",
    "utattemita",
    "歌ってみた",
    "弾いてみた",
    "ピアノ",
    "カバー",
    "ライブ",
];

pub fn should_exclude_candidate(title: &str, channel: &str, duration_secs: u64, query: &str) -> bool {
    // Skip very short clips (< 60s) and full concerts/albums (> 15 min)
    if duration_secs > 0 && (duration_secs < 60 || duration_secs > 900) {
        return true;
    }

    let query_lower = query.to_ascii_lowercase();
    let padded_title = format!(" {} ", title.to_lowercase());
    let channel_lower = channel.to_lowercase();

    for &kw in EXCLUDED_KEYWORDS {
        let trimmed_kw = kw.trim();
        // If user explicitly searched for this keyword (e.g. "acoustic"), don't filter it out
        if !trimmed_kw.is_empty() && query_lower.contains(trimmed_kw) {
            continue;
        }
        if padded_title.contains(kw) {
            return true;
        }
        if (kw == "cover" || kw == "karaoke" || kw == "nightcore") && channel_lower.contains(kw) {
            return true;
        }
    }

    false
}

fn score_candidate(title: &str, channel: &str, duration_secs: u64) -> i32 {
    let mut score = 0i32;
    let title_lower = title.to_lowercase();
    let channel_lower = channel.to_lowercase();

    if channel_lower.ends_with(" - topic") || channel_lower.ends_with("- topic") {
        score += 100;
    }
    if title_lower.contains("official audio") || title_lower.contains("(audio)") || title_lower.contains("[audio]") {
        score += 50;
    }
    if title_lower.contains("hq") || title_lower.contains("hd") {
        score += 10;
    }
    if (120..=480).contains(&duration_secs) {
        score += 15;
    }
    if title_lower.contains("lyrics") || title_lower.contains("lyric") {
        score += 5;
    }
    if title_lower.contains("amv") || title_lower.contains("mad") {
        score -= 25;
    }

    score
}

pub fn search_songs(
    bin_dir: &Path,
    query: &str,
    avoid_mv_live_cover: bool,
) -> Result<SongSearchResponse, String> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Err("Please enter a song name to search.".to_string());
    }

    let yt_dlp = resolve_yt_dlp(bin_dir)
        .ok_or_else(|| "yt-dlp is not installed yet. Click Install Tools first.".to_string())?;

    let search_spec = format!("ytsearch15:{trimmed}");
    let out = hidden_command(&yt_dlp.to_string_lossy())
        .args([
            "--flat-playlist",
            "--dump-single-json",
            "--no-warnings",
            &search_spec,
        ])
        .output()
        .map_err(|e| format!("Failed to run song search: {e}"))?;

    if !out.status.success() {
        let stderr = String::from_utf8_lossy(&out.stderr).trim().to_string();
        return Err(if !stderr.is_empty() {
            stderr
        } else {
            "Song search failed.".to_string()
        });
    }

    let json: Value = serde_json::from_slice(&out.stdout)
        .map_err(|e| format!("Failed to parse search results: {e}"))?;

    let entries = json
        .get("entries")
        .and_then(|v| v.as_array())
        .cloned()
        .unwrap_or_default();

    let mut filtered_out_count = 0usize;
    let mut scored: Vec<(i32, SongSearchCandidate)> = Vec::new();

    for entry in entries {
        let id = entry
            .get("id")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .to_string();
        let title = entry
            .get("title")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        if id.is_empty() || title.is_empty() {
            continue;
        }

        let channel = entry
            .get("channel")
            .or_else(|| entry.get("uploader"))
            .and_then(|v| v.as_str())
            .unwrap_or("Unknown Channel")
            .trim()
            .to_string();

        let duration_secs = entry
            .get("duration")
            .and_then(|v| v.as_f64())
            .map(|d| d.max(0.0).round() as u64)
            .unwrap_or(0);

        if avoid_mv_live_cover && should_exclude_candidate(&title, &channel, duration_secs, trimmed) {
            filtered_out_count += 1;
            continue;
        }

        let url = entry
            .get("url")
            .and_then(|v| v.as_str())
            .map(|u| {
                if u.starts_with("http") {
                    u.to_string()
                } else {
                    format!("https://www.youtube.com/watch?v={id}")
                }
            })
            .unwrap_or_else(|| format!("https://www.youtube.com/watch?v={id}"));

        let thumbnail = entry
            .get("thumbnails")
            .and_then(|v| v.as_array())
            .and_then(|arr| arr.last())
            .and_then(|t| t.get("url"))
            .and_then(|v| v.as_str())
            .map(|s| s.to_string())
            .or_else(|| Some(format!("https://i.ytimg.com/vi/{id}/hqdefault.jpg")));

        let is_official_topic = channel.to_lowercase().ends_with("- topic");
        let score = score_candidate(&title, &channel, duration_secs);

        scored.push((
            score,
            SongSearchCandidate {
                id,
                title,
                channel,
                duration_secs,
                url,
                thumbnail,
                is_official_topic,
            },
        ));
    }

    scored.sort_by(|a, b| b.0.cmp(&a.0));
    let candidates = scored.into_iter().take(8).map(|(_, c)| c).collect();

    Ok(SongSearchResponse {
        query: trimmed.to_string(),
        candidates,
        filtered_out_count,
    })
}

struct QueuedTask {
    job_id: String,
    url: String,
    quality: String,
    allow_playlist: bool,
    download_folder: String,
}

#[derive(Clone)]
pub struct DownloaderController {
    tx: Sender<QueuedTask>,
    jobs: Arc<Mutex<Vec<DownloadJob>>>,
}

impl DownloaderController {
    pub fn spawn<F>(app: AppHandle, bin_dir: PathBuf, on_download_complete: F) -> Self
    where
        F: Fn(&AppHandle, &str) + Send + 'static,
    {
        let (tx, rx) = mpsc::channel::<QueuedTask>();
        let jobs = Arc::new(Mutex::new(Vec::<DownloadJob>::new()));
        let worker_jobs = Arc::clone(&jobs);

        thread::Builder::new()
            .name("mp3-downloader".to_string())
            .spawn(move || {
                while let Ok(task) = rx.recv() {
                    run_single_download(
                        &app,
                        &bin_dir,
                        &worker_jobs,
                        task,
                        &on_download_complete,
                    );
                }
            })
            .expect("Failed to spawn downloader worker thread");

        Self { tx, jobs }
    }

    pub fn get_jobs(&self) -> Vec<DownloadJob> {
        self.jobs
            .lock()
            .map(|j| j.clone())
            .unwrap_or_default()
    }

    pub fn clear_finished(&self, app: &AppHandle) -> Vec<DownloadJob> {
        let snapshot = if let Ok(mut guard) = self.jobs.lock() {
            guard.retain(|j| {
                matches!(
                    j.status,
                    DownloadJobStatus::Queued
                        | DownloadJobStatus::Downloading
                        | DownloadJobStatus::Converting
                )
            });
            guard.clone()
        } else {
            Vec::new()
        };
        let _ = app.emit("download-jobs", &snapshot);
        snapshot
    }

    pub fn enqueue(
        &self,
        app: &AppHandle,
        request: DownloadRequest,
        download_folder: String,
    ) -> Result<Vec<DownloadJob>, String> {
        let mut seen = HashSet::new();
        let cleaned_urls: Vec<String> = request
            .urls
            .into_iter()
            .map(|u| u.trim().to_string())
            .filter(|u| !u.is_empty() && seen.insert(u.clone()))
            .collect();

        if cleaned_urls.is_empty() {
            return Err("Please paste at least one valid URL.".to_string());
        }

        let mut new_tasks = Vec::with_capacity(cleaned_urls.len());
        let snapshot = {
            let mut guard = self.jobs.lock().map_err(|_| "Jobs lock poisoned")?;
            for url in cleaned_urls {
                let id = format!("dl-{}", JOB_COUNTER.fetch_add(1, Ordering::Relaxed));
                guard.insert(
                    0,
                    DownloadJob {
                        id: id.clone(),
                        url: url.clone(),
                        title: None,
                        quality: request.quality.clone(),
                        status: DownloadJobStatus::Queued,
                        progress: 0.0,
                        detail: "Queued".to_string(),
                        output_path: None,
                        error: None,
                    },
                );
                new_tasks.push(QueuedTask {
                    job_id: id,
                    url,
                    quality: request.quality.clone(),
                    allow_playlist: request.allow_playlist,
                    download_folder: download_folder.clone(),
                });
            }
            guard.clone()
        };

        let _ = app.emit("download-jobs", &snapshot);

        for task in new_tasks {
            self.tx
                .send(task)
                .map_err(|_| "Downloader worker channel closed".to_string())?;
        }

        Ok(snapshot)
    }
}

fn update_job<F>(app: &AppHandle, jobs: &Arc<Mutex<Vec<DownloadJob>>>, job_id: &str, f: F)
where
    F: FnOnce(&mut DownloadJob),
{
    let snapshot = if let Ok(mut guard) = jobs.lock() {
        if let Some(job) = guard.iter_mut().find(|j| j.id == job_id) {
            f(job);
        }
        Some(guard.clone())
    } else {
        None
    };

    if let Some(snap) = snapshot {
        let _ = app.emit("download-jobs", &snap);
    }
}

fn parse_percent(line: &str) -> Option<f32> {
    if !line.contains("[download]") || !line.contains('%') {
        return None;
    }
    for token in line.split_whitespace() {
        if let Some(num_str) = token.strip_suffix('%') {
            if let Ok(val) = num_str.parse::<f32>() {
                return Some(val.clamp(0.0, 100.0));
            }
        }
    }
    None
}

fn map_audio_quality(quality: &str) -> &'static str {
    match quality {
        "320k" => "320K",
        "256k" => "256K",
        "192k" => "192K",
        "128k" => "128K",
        _ => "0", // Best VBR MP3 quality
    }
}

fn run_single_download<F>(
    app: &AppHandle,
    bin_dir: &Path,
    jobs: &Arc<Mutex<Vec<DownloadJob>>>,
    task: QueuedTask,
    on_download_complete: &F,
) where
    F: Fn(&AppHandle, &str),
{
    let yt_dlp = match resolve_yt_dlp(bin_dir) {
        Some(p) => p,
        None => {
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Failed;
                j.error = Some("yt-dlp is not installed. Click Install Tools first.".to_string());
                j.detail = "Missing yt-dlp".to_string();
            });
            return;
        }
    };

    let ffmpeg = match resolve_ffmpeg(bin_dir) {
        Some(p) => p,
        None => {
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Failed;
                j.error = Some(
                    "ffmpeg is required to convert to MP3. Click Install Tools first.".to_string(),
                );
                j.detail = "Missing ffmpeg".to_string();
            });
            return;
        }
    };

    if let Err(e) = std::fs::create_dir_all(&task.download_folder) {
        update_job(app, jobs, &task.job_id, |j| {
            j.status = DownloadJobStatus::Failed;
            j.error = Some(format!("Failed to create download folder: {e}"));
            j.detail = "Folder error".to_string();
        });
        return;
    }

    update_job(app, jobs, &task.job_id, |j| {
        j.status = DownloadJobStatus::Downloading;
        j.progress = 2.0;
        j.detail = "Fetching track info...".to_string();
    });

    let output_template = Path::new(&task.download_folder)
        .join("%(title)s.%(ext)s")
        .to_string_lossy()
        .to_string();

    let mut cmd = hidden_command(&yt_dlp.to_string_lossy());
    cmd.args([
        "-x",
        "--audio-format",
        "mp3",
        "--audio-quality",
        map_audio_quality(&task.quality),
        "--embed-thumbnail",
        "--add-metadata",
        "--newline",
        "--no-warnings",
        "--windows-filenames",
        "-o",
        &output_template,
    ]);

    if let Some(ffmpeg_dir) = ffmpeg.parent() {
        cmd.arg("--ffmpeg-location")
            .arg(ffmpeg_dir.to_string_lossy().to_string());
    }

    if !task.allow_playlist {
        cmd.arg("--no-playlist");
    }

    cmd.arg(&task.url)
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());

    let mut child = match cmd.spawn() {
        Ok(c) => c,
        Err(e) => {
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Failed;
                j.error = Some(format!("Failed to launch yt-dlp: {e}"));
                j.detail = "Launch failed".to_string();
            });
            return;
        }
    };

    let stderr_handle = child.stderr.take().map(|stderr| {
        thread::spawn(move || {
            let reader = BufReader::new(stderr);
            reader
                .lines()
                .filter_map(Result::ok)
                .collect::<Vec<_>>()
                .join("\n")
        })
    });

    let mut last_emit = Instant::now() - Duration::from_secs(1);
    let mut final_output_path: Option<String> = None;
    let started_at = std::time::SystemTime::now();

    if let Some(stdout) = child.stdout.take() {
        let reader = BufReader::new(stdout);
        for line in reader.lines().filter_map(Result::ok) {
            let trimmed = line.trim();
            if trimmed.is_empty() {
                continue;
            }

            if let Some(dest) = trimmed.strip_prefix("[ExtractAudio] Destination:") {
                let path_str = dest.trim().to_string();
                let title = Path::new(&path_str)
                    .file_stem()
                    .and_then(|s| s.to_str())
                    .map(|s| s.to_string());
                final_output_path = Some(path_str.clone());
                update_job(app, jobs, &task.job_id, |j| {
                    j.status = DownloadJobStatus::Converting;
                    j.progress = 92.0;
                    j.detail = "Converting to MP3 & embedding metadata...".to_string();
                    j.output_path = Some(path_str);
                    if title.is_some() {
                        j.title = title;
                    }
                });
                continue;
            }

            if let Some(dest) = trimmed.strip_prefix("[download] Destination:") {
                let path_str = dest.trim();
                let title = Path::new(path_str)
                    .file_stem()
                    .and_then(|s| s.to_str())
                    .map(|s| s.to_string());
                update_job(app, jobs, &task.job_id, |j| {
                    if j.title.is_none() {
                        j.title = title;
                    }
                    j.detail = "Downloading audio stream...".to_string();
                });
                continue;
            }

            if trimmed.starts_with("[EmbedThumbnail]") || trimmed.starts_with("[Metadata]") {
                update_job(app, jobs, &task.job_id, |j| {
                    j.status = DownloadJobStatus::Converting;
                    j.progress = 97.0;
                    j.detail = "Embedding cover art & tags...".to_string();
                });
                continue;
            }

            if let Some(pct) = parse_percent(trimmed) {
                if last_emit.elapsed() >= Duration::from_millis(200) || pct >= 99.5 {
                    last_emit = Instant::now();
                    update_job(app, jobs, &task.job_id, |j| {
                        j.status = DownloadJobStatus::Downloading;
                        // Reserve 90..100 for MP3 conversion & tagging
                        j.progress = (pct * 0.9).clamp(2.0, 90.0);
                        j.detail = format!("Downloading {pct:.1}%");
                    });
                }
            }
        }
    }

    let exit_status = child.wait();
    let stderr_text = stderr_handle
        .and_then(|h| h.join().ok())
        .unwrap_or_default();

    match exit_status {
        Ok(status) if status.success() => {
            // If yt-dlp didn't print ExtractAudio Destination (e.g. already existed or postprocessor msg),
            // find the newest .mp3 in the download folder modified since this job started.
            if final_output_path.is_none() {
                if let Ok(entries) = std::fs::read_dir(&task.download_folder) {
                    let mut newest: Option<(std::time::SystemTime, PathBuf)> = None;
                    for entry in entries.filter_map(Result::ok) {
                        let p = entry.path();
                        let is_mp3 = p
                            .extension()
                            .and_then(|e| e.to_str())
                            .map(|e| e.eq_ignore_ascii_case("mp3"))
                            .unwrap_or(false);
                        if !is_mp3 {
                            continue;
                        }
                        if let Ok(meta) = entry.metadata() {
                            if let Ok(mtime) = meta.modified() {
                                if mtime >= started_at
                                    && newest.as_ref().map(|(t, _)| mtime > *t).unwrap_or(true)
                                {
                                    newest = Some((mtime, p));
                                }
                            }
                        }
                    }
                    if let Some((_, p)) = newest {
                        final_output_path = Some(p.to_string_lossy().to_string());
                    }
                }
            }

            // Auto-enrich downloaded MP3 with accurate Spotify/Apple Music-grade metadata
            // (clean Title, official Artist, Album, Genre, 600x600 square cover art, and "<Title>.mp3" filename)
            if let Some(ref mp3_str) = final_output_path {
                update_job(app, jobs, &task.job_id, |j| {
                    j.status = DownloadJobStatus::Converting;
                    j.progress = 98.0;
                    j.detail = "Matching accurate song metadata & cover art...".to_string();
                });
                let enriched_path = enrich_downloaded_mp3(Path::new(mp3_str));
                final_output_path = Some(enriched_path.to_string_lossy().to_string());
            }

            on_download_complete(app, &task.download_folder);
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Completed;
                j.progress = 100.0;
                j.detail = "Saved MP3 with clean metadata".to_string();
                j.output_path = final_output_path.clone();
                if let Some(ref p) = j.output_path {
                    j.title = Path::new(p)
                        .file_stem()
                        .and_then(|s| s.to_str())
                        .map(|s| s.to_string());
                }
            });
        }
        Ok(status) => {
            let err_msg = stderr_text
                .lines()
                .rev()
                .find(|l| !l.trim().is_empty())
                .map(|s| s.trim().to_string())
                .unwrap_or_else(|| format!("yt-dlp exited with status {status}"));
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Failed;
                j.error = Some(err_msg);
                j.detail = "Download failed".to_string();
            });
        }
        Err(e) => {
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Failed;
                j.error = Some(format!("Process error: {e}"));
                j.detail = "Download failed".to_string();
            });
        }
    }
}

#[derive(Debug, Clone)]
pub struct EnrichedSongMeta {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub genre: String,
    pub artwork_url: Option<String>,
}

/// Cleans typical YouTube video titles & uploader channel names into a clean (title, artist) pair.
pub fn clean_youtube_title_and_artist(raw_title: &str, raw_uploader: &str) -> (String, String) {
    let mut t = raw_title.trim().to_string();

    // Strip pipe-separated trailing channel/junk segments (e.g. "Song Name | Official MV | Channel")
    if let Some((left, _)) = t.split_once('|') {
        if left.trim().len() >= 3 {
            t = left.trim().to_string();
        }
    }

    // Remove bracketed/parenthesized YouTube tags like (Official Music Video), [HD], (Lyrics), etc.
    let junk_markers = [
        "official music video",
        "official video",
        "official audio",
        "official lyric video",
        "official lyrics",
        "official mv",
        "music video",
        "lyric video",
        "lyrics video",
        "audio only",
        "full audio",
        "full song",
        "high quality",
        "hq audio",
        "hd",
        "hq",
        "4k",
        "mv",
        "m/v",
        "lyrics",
        "lirik",
        "audio",
        "visualizer",
        "remastered",
        "topic",
    ];

    for (open, close) in [('(', ')'), ('[', ']'), ('【', '】')] {
        let mut out = String::new();
        let mut rest = t.as_str();
        while let Some(start) = rest.find(open) {
            out.push_str(&rest[..start]);
            let after = &rest[start + open.len_utf8()..];
            if let Some(end) = after.find(close) {
                let inside = after[..end].trim();
                let lower = inside.to_ascii_lowercase();
                let is_junk = junk_markers.iter().any(|m| lower.contains(m));
                if !is_junk && !inside.is_empty() {
                    out.push(open);
                    out.push_str(inside);
                    out.push(close);
                }
                rest = &after[end + close.len_utf8()..];
            } else {
                out.push_str(&rest[start..]);
                rest = "";
                break;
            }
        }
        out.push_str(rest);
        t = out.split_whitespace().collect::<Vec<_>>().join(" ");
    }

    // Clean uploader name
    let mut artist = raw_uploader.trim().to_string();
    for suffix in [" - Topic", " - topic", "VEVO", "Vevo", " Official", " OFFICIAL", " Music", " Channel"] {
        if let Some(stripped) = artist.strip_suffix(suffix) {
            artist = stripped.trim().to_string();
        }
    }

    // Split "Artist - Song Title" if present
    for sep in [" - ", " – ", " — "] {
        if let Some((left, right)) = t.split_once(sep) {
            let l = left.trim();
            let r = right.trim();
            if l.len() >= 2 && r.len() >= 2 {
                // Usually YouTube format is "Artist - Title"
                artist = l.to_string();
                t = r.to_string();
                break;
            }
        }
    }

    // Strip surrounding quotes or Japanese brackets 「...」
    t = t
        .trim_matches(|c: char| c == '"' || c == '\'' || c == '「' || c == '」' || c == '『' || c == '』' || c == '-' || c.is_whitespace())
        .to_string();
    artist = artist.trim().to_string();
    if artist.is_empty() {
        artist = "Unknown Artist".to_string();
    }
    if t.is_empty() {
        t = raw_title.trim().to_string();
    }

    (t, artist)
}

fn word_overlap_score(a: &str, b: &str) -> f32 {
    let norm = |s: &str| -> HashSet<String> {
        s.to_ascii_lowercase()
            .chars()
            .map(|c| if c.is_alphanumeric() { c } else { ' ' })
            .collect::<String>()
            .split_whitespace()
            .filter(|w| w.len() >= 2)
            .map(|w| w.to_string())
            .collect()
    };
    let wa = norm(a);
    let wb = norm(b);
    if wa.is_empty() || wb.is_empty() {
        return 0.0;
    }
    let inter = wa.intersection(&wb).count() as f32;
    inter / (wa.len().max(wb.len()) as f32)
}

fn lookup_itunes_metadata(
    clean_title: &str,
    clean_artist: &str,
    duration_ms: u64,
) -> Option<EnrichedSongMeta> {
    let queries: Vec<String> = if clean_artist != "Unknown Artist" && !clean_artist.is_empty() {
        vec![
            format!("{clean_title} {clean_artist}"),
            clean_title.to_string(),
        ]
    } else {
        vec![clean_title.to_string()]
    };

    let mut best: Option<(f32, EnrichedSongMeta)> = None;

    for q in queries {
        let encoded = urlencoding::encode(&q);
        let url = format!(
            "https://itunes.apple.com/search?term={encoded}&media=music&entity=song&limit=8"
        );
        let resp = match ureq::get(&url)
            .timeout(Duration::from_secs(6))
            .set("User-Agent", "hamzahxvi-music-player/0.4")
            .call()
        {
            Ok(r) => r,
            Err(_) => continue,
        };
        let json: serde_json::Value = match resp.into_json() {
            Ok(v) => v,
            Err(_) => continue,
        };
        let results = match json.get("results").and_then(|v| v.as_array()) {
            Some(arr) => arr,
            None => continue,
        };

        for item in results {
            let track_name = item
                .get("trackName")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .trim();
            let artist_name = item
                .get("artistName")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .trim();
            if track_name.is_empty() || artist_name.is_empty() {
                continue;
            }

            let title_score = word_overlap_score(clean_title, track_name);
            let artist_score = if clean_artist != "Unknown Artist" {
                word_overlap_score(clean_artist, artist_name)
            } else {
                0.25
            };

            let item_dur = item
                .get("trackTimeMillis")
                .and_then(|v| v.as_u64())
                .unwrap_or(0);
            let dur_bonus = if duration_ms > 0 && item_dur > 0 {
                let diff = duration_ms.abs_diff(item_dur);
                if diff <= 8_000 {
                    0.25
                } else if diff <= 20_000 {
                    0.12
                } else if diff >= 60_000 {
                    -0.25
                } else {
                    0.0
                }
            } else {
                0.0
            };

            // Avoid remix/karaoke/instrumental matches unless requested
            let tl = track_name.to_ascii_lowercase();
            let ql = clean_title.to_ascii_lowercase();
            let junk_penalty = if (tl.contains("karaoke") && !ql.contains("karaoke"))
                || (tl.contains("instrumental") && !ql.contains("instrumental"))
                || (tl.contains("sped up") && !ql.contains("sped up"))
            {
                -0.5
            } else {
                0.0
            };

            let score = title_score * 0.65 + artist_score * 0.35 + dur_bonus + junk_penalty;
            if score >= 0.42 && best.as_ref().map(|(s, _)| score > *s).unwrap_or(true) {
                let album_name = item
                    .get("collectionName")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .trim()
                    .to_string();
                let genre_name = item
                    .get("primaryGenreName")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .trim()
                    .to_string();
                let art_url = item
                    .get("artworkUrl100")
                    .and_then(|v| v.as_str())
                    .map(|u| u.replace("100x100bb", "600x600bb"));

                best = Some((
                    score,
                    EnrichedSongMeta {
                        title: track_name.to_string(),
                        artist: artist_name.to_string(),
                        album: album_name,
                        genre: genre_name,
                        artwork_url: art_url,
                    },
                ));
            }
        }

        if best.as_ref().map(|(s, _)| *s >= 0.72).unwrap_or(false) {
            break;
        }
    }

    best.map(|(_, m)| m)
}

fn enrich_downloaded_mp3(mp3_path: &Path) -> PathBuf {
    use lofty::config::WriteOptions;
    use lofty::file::{AudioFile, TaggedFileExt};
    use lofty::picture::{MimeType, Picture, PictureType};
    use lofty::prelude::{Accessor, TagExt};
    use lofty::tag::Tag;

    if !mp3_path.is_file() {
        return mp3_path.to_path_buf();
    }

    let (raw_title, raw_artist, duration_ms) = match lofty::read_from_path(mp3_path) {
        Ok(file) => {
            let dur = file.properties().duration().as_millis() as u64;
            let tag = file.primary_tag().or_else(|| file.first_tag());
            let t = tag
                .and_then(|tg| tg.title().map(|s| s.to_string()))
                .filter(|s| !s.trim().is_empty())
                .unwrap_or_else(|| {
                    mp3_path
                        .file_stem()
                        .and_then(|s| s.to_str())
                        .unwrap_or("")
                        .to_string()
                });
            let a = tag
                .and_then(|tg| tg.artist().map(|s| s.to_string()))
                .unwrap_or_default();
            (t, a, dur)
        }
        Err(_) => (
            mp3_path
                .file_stem()
                .and_then(|s| s.to_str())
                .unwrap_or("")
                .to_string(),
            String::new(),
            0,
        ),
    };

    let (clean_title, clean_artist) = clean_youtube_title_and_artist(&raw_title, &raw_artist);
    let matched = lookup_itunes_metadata(&clean_title, &clean_artist, duration_ms);

    let final_title = matched
        .as_ref()
        .map(|m| m.title.clone())
        .unwrap_or_else(|| clean_title.clone());
    let final_artist = matched
        .as_ref()
        .map(|m| m.artist.clone())
        .unwrap_or_else(|| clean_artist.clone());
    let final_album = matched.as_ref().map(|m| m.album.clone()).unwrap_or_default();
    let final_genre = matched.as_ref().map(|m| m.genre.clone()).unwrap_or_default();

    // Optionally download 600x600 studio album cover
    let cover_bytes: Option<Vec<u8>> = matched
        .as_ref()
        .and_then(|m| m.artwork_url.as_deref())
        .and_then(|url| {
            let resp = ureq::get(url)
                .timeout(Duration::from_secs(6))
                .set("User-Agent", "hamzahxvi-music-player/0.4")
                .call()
                .ok()?;
            let mut bytes = Vec::new();
            resp.into_reader().read_to_end(&mut bytes).ok()?;
            if bytes.len() > 200 {
                Some(bytes)
            } else {
                None
            }
        });

    if let Ok(mut tagged_file) = lofty::read_from_path(mp3_path) {
        let tag_type = tagged_file.primary_tag_type();
        if tagged_file.primary_tag_mut().is_none() && tagged_file.first_tag_mut().is_none() {
            tagged_file.insert_tag(Tag::new(tag_type));
        }
        if let Some(tag) = if tagged_file.primary_tag().is_some() {
            tagged_file.primary_tag_mut()
        } else {
            tagged_file.first_tag_mut()
        } {
            if !final_title.trim().is_empty() {
                tag.set_title(final_title.clone());
            }
            if !final_artist.trim().is_empty() {
                tag.set_artist(final_artist.clone());
            }
            if !final_album.trim().is_empty() {
                tag.set_album(final_album.clone());
            }
            if !final_genre.trim().is_empty() {
                tag.set_genre(final_genre.clone());
            }
            if let Some(bytes) = cover_bytes {
                let mime = if bytes.starts_with(&[0x89, 0x50, 0x4E, 0x47]) {
                    MimeType::Png
                } else {
                    MimeType::Jpeg
                };
                let pic = Picture::new_unchecked(PictureType::CoverFront, Some(mime), None, bytes);
                tag.set_picture(0, pic);
            }
            let _ = tag.save_to_path(mp3_path, WriteOptions::default());
        }
    }

    // Rename file cleanly to "<Title>.mp3"
    crate::metadata::rename_file_for_title(mp3_path, &final_title)
        .unwrap_or_else(|_| mp3_path.to_path_buf())
}
