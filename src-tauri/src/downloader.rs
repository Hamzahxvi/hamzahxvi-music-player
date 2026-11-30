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

            on_download_complete(app, &task.download_folder);
            update_job(app, jobs, &task.job_id, |j| {
                j.status = DownloadJobStatus::Completed;
                j.progress = 100.0;
                j.detail = "Saved MP3 to Downloads folder".to_string();
                if j.output_path.is_none() {
                    j.output_path = final_output_path.clone();
                }
                if j.title.is_none() {
                    if let Some(ref p) = j.output_path {
                        j.title = Path::new(p)
                            .file_stem()
                            .and_then(|s| s.to_str())
                            .map(|s| s.to_string());
                    }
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
