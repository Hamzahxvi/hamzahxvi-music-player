pub mod audio;
pub mod db;
pub mod downloader;
pub mod lyrics_online;
pub mod metadata;
pub mod models;
pub mod scanner;
pub mod sync;
pub mod taskbar;
pub mod wifi_sync;

use std::path::{Path, PathBuf};
use std::process::Command;
use std::sync::Mutex;

use tauri::http::{header, Response, StatusCode};
use tauri::{AppHandle, Emitter, Manager, State};
use tauri_plugin_global_shortcut::{Code, GlobalShortcutExt, Shortcut, ShortcutState};

use crate::audio::{AudioCommand, AudioController};
use crate::db::Database;
use crate::downloader::DownloaderController;
use crate::wifi_sync::{WifiSyncManager, WifiSyncStatus};
use crate::models::{
    BatchFetchLyricsRequest, BatchFetchLyricsSummary, BatchTagUpdate, DownloadJob,
    DownloadRequest, DownloaderStatus, LibrarySnapshot, LyricEntry, OnlineLyricResult,
    PlaybackState, Playlist, PlaylistUpdate, RepeatMode, SongSearchResponse, SyncExportSummary,
    SyncImportSummary, TagUpdate, Track, TranslateLyricsResult,
};

const SETTING_DOWNLOAD_FOLDER: &str = "download_folder";
const SETTING_SYNC_FOLDER: &str = "sync_folder";

pub(crate) struct AppState {
    pub(crate) db: Mutex<Database>,
    pub(crate) covers_dir: PathBuf,
    bin_dir: PathBuf,
    default_download_folder: PathBuf,
    audio: AudioController,
    downloader: DownloaderController,
    wifi_sync: WifiSyncManager,
}

fn scan_and_persist_folder(state: &AppState, folder_root: &str) -> Result<(), String> {
    let cached_stats = {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.get_cached_file_stats(folder_root)?
    };

    let covers_dir = state.covers_dir.clone();
    let result = scanner::scan_folder(folder_root, &cached_stats, &covers_dir);

    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.upsert_tracks(&result.updated_tracks)?;
    db.remove_missing_tracks(folder_root, &result.present_paths)?;
    Ok(())
}

fn resolve_download_folder(state: &AppState) -> Result<String, String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    if let Some(saved) = db.get_setting(SETTING_DOWNLOAD_FOLDER)? {
        let trimmed = saved.trim();
        let is_legacy_default = trimmed
            .replace('/', "\\")
            .trim_end_matches('\\')
            .to_ascii_lowercase()
            .ends_with("\\hamzah downloads");
        if !trimmed.is_empty() && !is_legacy_default {
            return Ok(saved);
        }
    }
    Ok(state.default_download_folder.to_string_lossy().to_string())
}

fn normalize_path_key(p: &str) -> String {
    p.replace('/', "\\")
        .trim_end_matches('\\')
        .to_ascii_lowercase()
}

fn find_matching_root_folder(folders: &[String], dest_dir: &str) -> Option<String> {
    let norm_dest = normalize_path_key(dest_dir);
    folders
        .iter()
        .find(|root| {
            let norm_root = normalize_path_key(root);
            norm_dest == norm_root || norm_dest.starts_with(&format!("{norm_root}\\"))
        })
        .cloned()
}

#[tauri::command]
async fn get_library(state: State<'_, AppState>) -> Result<LibrarySnapshot, String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.get_library_snapshot()
}

#[tauri::command]
async fn add_music_folder(
    path: String,
    state: State<'_, AppState>,
) -> Result<LibrarySnapshot, String> {
    let trimmed = path.trim().to_string();
    if trimmed.is_empty() {
        return Err("Folder path is empty".to_string());
    }
    {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.add_folder(&trimmed)?;
    }

    scan_and_persist_folder(&state, &trimmed)?;

    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.get_library_snapshot()
}

#[tauri::command]
async fn remove_music_folder(
    path: String,
    state: State<'_, AppState>,
) -> Result<LibrarySnapshot, String> {
    let trimmed = path.trim().to_string();
    if trimmed.is_empty() {
        return Err("Folder path is empty".to_string());
    }

    let remaining_folders = {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.remove_folder(&trimmed)?;
        db.get_folders()?
    };

    // Rescan any remaining root folder that overlaps (parent or child) with the removed folder so its songs stay intact
    let norm_removed = normalize_path_key(&trimmed);
    for remaining in &remaining_folders {
        let norm_rem = normalize_path_key(remaining);
        let overlaps = norm_removed == norm_rem
            || norm_removed.starts_with(&format!("{norm_rem}\\"))
            || norm_rem.starts_with(&format!("{norm_removed}\\"));
        if overlaps && PathBuf::from(remaining).exists() {
            scan_and_persist_folder(&state, remaining)?;
        }
    }

    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.get_library_snapshot()
}

#[tauri::command]
async fn rescan_library(state: State<'_, AppState>) -> Result<LibrarySnapshot, String> {
    let folders = {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.get_folders()?
    };

    for folder in folders {
        if PathBuf::from(&folder).exists() {
            scan_and_persist_folder(&state, &folder)?;
        }
    }

    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.get_library_snapshot()
}

#[tauri::command]
fn toggle_favourite(path: String, state: State<'_, AppState>) -> Result<bool, String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.toggle_favourite(&path)
}

#[tauri::command]
fn create_playlist(name: String, state: State<'_, AppState>) -> Result<Playlist, String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.create_playlist(&name)
}

#[tauri::command]
fn rename_playlist(id: i64, name: String, state: State<'_, AppState>) -> Result<(), String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.rename_playlist(id, &name)
}

#[tauri::command]
fn update_playlist_details(
    update: PlaylistUpdate,
    state: State<'_, AppState>,
) -> Result<Playlist, String> {
    let cover_hash_update: Option<Option<String>> = if update.remove_cover {
        Some(None)
    } else if let Some(ref bytes) = update.cover_image_bytes {
        if bytes.is_empty() {
            None
        } else {
            let mime = metadata::mime_from_hint(update.cover_image_mime.as_deref(), None);
            let hash = metadata::cache_raw_image(bytes, Some(&mime), &state.covers_dir)
                .ok_or_else(|| "Failed to save pasted playlist cover image".to_string())?;
            Some(Some(hash))
        }
    } else if let Some(ref path_str) = update.cover_image_path {
        let img_path = Path::new(path_str);
        let bytes = std::fs::read(img_path)
            .map_err(|e| format!("Failed to read playlist cover image: {e}"))?;
        let mime = metadata::mime_from_hint(None, Some(img_path));
        let hash = metadata::cache_raw_image(&bytes, Some(&mime), &state.covers_dir)
            .ok_or_else(|| "Failed to save playlist cover image".to_string())?;
        Some(Some(hash))
    } else {
        None
    };

    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.update_playlist_details(
        update.id,
        &update.name,
        &update.description,
        cover_hash_update.as_ref().map(|o| o.as_deref()),
    )
}

#[tauri::command]
fn delete_playlist(id: i64, state: State<'_, AppState>) -> Result<(), String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.delete_playlist(id)
}

#[tauri::command]
fn add_tracks_to_playlist(
    playlist_id: i64,
    paths: Vec<String>,
    state: State<'_, AppState>,
) -> Result<(), String> {
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.add_tracks_to_playlist(playlist_id, &paths)
}

#[tauri::command]
fn remove_track_from_playlist(
    playlist_id: i64,
    path: String,
    state: State<'_, AppState>,
) -> Result<(), String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.remove_track_from_playlist(playlist_id, &path)
}

#[tauri::command]
fn reorder_folders(paths: Vec<String>, state: State<'_, AppState>) -> Result<(), String> {
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.reorder_folders(&paths)
}

#[tauri::command]
fn reorder_playlists(ids: Vec<i64>, state: State<'_, AppState>) -> Result<(), String> {
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.reorder_playlists(&ids)
}

#[tauri::command]
fn reorder_tracks(paths: Vec<String>, state: State<'_, AppState>) -> Result<(), String> {
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.reorder_tracks(&paths)
}

#[tauri::command]
fn reorder_playlist_tracks(
    playlist_id: i64,
    paths: Vec<String>,
    state: State<'_, AppState>,
) -> Result<(), String> {
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.reorder_playlist_tracks(playlist_id, &paths)
}

#[tauri::command]
async fn save_track_tags(update: TagUpdate, state: State<'_, AppState>) -> Result<Track, String> {
    let old_path = update.path.clone();
    let (folder_root, is_fav) = {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        let root = db.get_track_folder_root(&old_path)?.unwrap_or_default();
        let fav = db.is_favourite(&old_path)?;
        (root, fav)
    };

    let mut updated = metadata::write_track_tags(&update, &folder_root, &state.covers_dir, is_fav)?;

    // When the song title is edited, rename the file on disk to "<Title>.<ext>" too
    if let Some(ref new_title) = update.title {
        let trimmed = new_title.trim();
        if !trimmed.is_empty() {
            if let Ok(renamed_path) = metadata::rename_file_for_title(Path::new(&old_path), trimmed) {
                let new_path_str = renamed_path.to_string_lossy().to_string();
                if new_path_str != old_path {
                    {
                        let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
                        db.move_track_record(&old_path, &new_path_str, &folder_root)?;
                    }
                    let _ = state.audio.send(AudioCommand::RenamePath {
                        old_path: old_path.clone(),
                        new_path: new_path_str.clone(),
                    });
                    updated = metadata::read_track_metadata(
                        &renamed_path,
                        &folder_root,
                        &state.covers_dir,
                        is_fav,
                    )?;
                }
            }
        }
    }

    {
        let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.upsert_tracks(std::slice::from_ref(&updated))?;
    }

    Ok(updated)
}

#[tauri::command]
async fn batch_save_tags(
    update: BatchTagUpdate,
    state: State<'_, AppState>,
) -> Result<Vec<Track>, String> {
    if update.paths.is_empty() {
        return Ok(Vec::new());
    }
    let mut updated_tracks = Vec::with_capacity(update.paths.len());
    let mut errors = Vec::new();

    for path in &update.paths {
        let (folder_root, is_fav) = {
            let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
            let root = db.get_track_folder_root(path)?.unwrap_or_default();
            let fav = db.is_favourite(path)?;
            (root, fav)
        };

        let single = TagUpdate {
            path: path.clone(),
            title: None,
            artist: update.artist.clone(),
            album: update.album.clone(),
            genre: update.genre.clone(),
            lyrics: None,
            lyric_entries: None,
            cover_image_path: None,
            cover_image_bytes: None,
            cover_image_mime: None,
        };

        match metadata::write_track_tags(&single, &folder_root, &state.covers_dir, is_fav) {
            Ok(track) => updated_tracks.push(track),
            Err(e) => errors.push(format!("{path}: {e}")),
        }
    }

    if !updated_tracks.is_empty() {
        let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.upsert_tracks(&updated_tracks)?;
    }

    if updated_tracks.is_empty() && !errors.is_empty() {
        return Err(errors.join("; "));
    }

    Ok(updated_tracks)
}

#[tauri::command]
async fn search_online_lyrics(
    title: String,
    artist: String,
    album: String,
    duration_ms: u64,
) -> Result<Vec<OnlineLyricResult>, String> {
    tauri::async_runtime::spawn_blocking(move || {
        lyrics_online::search_online_lyrics(&title, &artist, &album, duration_ms)
    })
    .await
    .map_err(|e| format!("Online lyrics search failed: {e}"))?
}

#[tauri::command]
async fn translate_lyrics(
    text: String,
    target_lang_code: String,
) -> Result<TranslateLyricsResult, String> {
    tauri::async_runtime::spawn_blocking(move || {
        lyrics_online::translate_lyrics(&text, &target_lang_code)
    })
    .await
    .map_err(|e| format!("Translation task failed: {e}"))?
}

#[tauri::command]
async fn batch_fetch_lyrics(
    request: BatchFetchLyricsRequest,
    state: State<'_, AppState>,
) -> Result<BatchFetchLyricsSummary, String> {
    if request.paths.is_empty() {
        return Ok(BatchFetchLyricsSummary {
            updated_tracks: Vec::new(),
            fetched_count: 0,
            skipped_count: 0,
            not_found_count: 0,
        });
    }

    // Gather track metadata from DB
    let tracks_to_process: Vec<Track> = {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        let snap = db.get_library_snapshot()?;
        let path_set: std::collections::HashSet<&str> =
            request.paths.iter().map(|s| s.as_str()).collect();
        snap.tracks
            .into_iter()
            .filter(|t| path_set.contains(t.path.as_str()))
            .collect()
    };

    let covers_dir = state.covers_dir.clone();
    let overwrite = request.overwrite_existing;
    let translate_code = request.translate_to_code.clone();
    let translate_label = request.translate_to_label.clone();
    let include_romaji = request.include_romaji;

    let (updated_tracks, fetched_count, skipped_count, not_found_count) =
        tauri::async_runtime::spawn_blocking(move || {
            let mut updated_tracks = Vec::new();
            let mut fetched_count = 0usize;
            let mut skipped_count = 0usize;
            let mut not_found_count = 0usize;

            for track in tracks_to_process {
                if !overwrite && !track.lyric_entries.is_empty() {
                    skipped_count += 1;
                    continue;
                }

                let found = lyrics_online::search_online_lyrics(
                    &track.title,
                    &track.artist,
                    &track.album,
                    track.duration_ms,
                )
                .ok()
                .and_then(|mut list| if list.is_empty() { None } else { Some(list.remove(0)) });

                let Some(best) = found else {
                    not_found_count += 1;
                    continue;
                };

                let mut entries = vec![LyricEntry {
                    language: best.detected_language.clone(),
                    content: best.lyrics.clone(),
                }];

                let needs_translation = translate_code
                    .as_deref()
                    .map(|c| !c.trim().is_empty())
                    .unwrap_or(false);
                let is_non_latin = matches!(
                    best.detected_language.as_str(),
                    "Japanese" | "Korean" | "Chinese"
                );

                if needs_translation || (include_romaji && is_non_latin) {
                    let target_code = translate_code.as_deref().unwrap_or("en");
                    if let Ok(tr) = lyrics_online::translate_lyrics(&best.lyrics, target_code) {
                        if include_romaji && is_non_latin {
                            if let Some(rm) = tr.romanized_text {
                                if !rm.trim().is_empty() {
                                    entries.push(LyricEntry {
                                        language: "Romaji".to_string(),
                                        content: rm,
                                    });
                                }
                            }
                        }
                        if needs_translation && !tr.translated_text.trim().is_empty() {
                            let label = translate_label
                                .clone()
                                .filter(|s| !s.trim().is_empty())
                                .unwrap_or_else(|| "English".to_string());
                            if !entries
                                .iter()
                                .any(|e| e.language.eq_ignore_ascii_case(&label))
                            {
                                entries.push(LyricEntry {
                                    language: label,
                                    content: tr.translated_text,
                                });
                            }
                        }
                    }
                }

                let tag_update = TagUpdate {
                    path: track.path.clone(),
                    title: None,
                    artist: None,
                    album: None,
                    genre: None,
                    lyrics: None,
                    lyric_entries: Some(entries),
                    cover_image_path: None,
                    cover_image_bytes: None,
                    cover_image_mime: None,
                };

                if let Ok(saved) = metadata::write_track_tags(
                    &tag_update,
                    &track.folder_root,
                    &covers_dir,
                    track.is_favourite,
                ) {
                    updated_tracks.push(saved);
                    fetched_count += 1;
                }
            }

            (updated_tracks, fetched_count, skipped_count, not_found_count)
        })
        .await
        .map_err(|e| format!("Batch lyrics task failed: {e}"))?;

    if !updated_tracks.is_empty() {
        let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.upsert_tracks(&updated_tracks)?;
    }

    Ok(BatchFetchLyricsSummary {
        updated_tracks,
        fetched_count,
        skipped_count,
        not_found_count,
    })
}

#[tauri::command]
async fn get_downloader_status(state: State<'_, AppState>) -> Result<DownloaderStatus, String> {
    let bin_dir = state.bin_dir.clone();
    let folder = resolve_download_folder(&state)?;
    tauri::async_runtime::spawn_blocking(move || downloader::check_status(&bin_dir, &folder))
        .await
        .map_err(|e| format!("Status task error: {e}"))
}

#[tauri::command]
async fn set_download_folder(
    path: String,
    state: State<'_, AppState>,
) -> Result<DownloaderStatus, String> {
    let trimmed = path.trim().to_string();
    if trimmed.is_empty() {
        return Err("Download folder path cannot be empty".to_string());
    }
    std::fs::create_dir_all(&trimmed)
        .map_err(|e| format!("Could not access or create folder: {e}"))?;

    {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.set_setting(SETTING_DOWNLOAD_FOLDER, &trimmed)?;
        db.add_folder(&trimmed)?;
    }

    scan_and_persist_folder(&state, &trimmed)?;

    let bin_dir = state.bin_dir.clone();
    tauri::async_runtime::spawn_blocking(move || downloader::check_status(&bin_dir, &trimmed))
        .await
        .map_err(|e| format!("Status task error: {e}"))
}

#[tauri::command]
async fn install_downloader_tools(
    app: AppHandle,
    state: State<'_, AppState>,
) -> Result<DownloaderStatus, String> {
    let bin_dir = state.bin_dir.clone();
    let folder = resolve_download_folder(&state)?;
    tauri::async_runtime::spawn_blocking(move || {
        downloader::install_tools(&app, &bin_dir)?;
        Ok(downloader::check_status(&bin_dir, &folder))
    })
    .await
    .map_err(|e| format!("Install task failed: {e}"))?
}

#[tauri::command]
async fn update_yt_dlp(state: State<'_, AppState>) -> Result<String, String> {
    let bin_dir = state.bin_dir.clone();
    tauri::async_runtime::spawn_blocking(move || downloader::update_yt_dlp(&bin_dir))
        .await
        .map_err(|e| format!("Update task failed: {e}"))?
}

#[tauri::command]
async fn search_songs_for_download(
    query: String,
    avoid_mv_live_cover: bool,
    state: State<'_, AppState>,
) -> Result<SongSearchResponse, String> {
    let bin_dir = state.bin_dir.clone();
    tauri::async_runtime::spawn_blocking(move || {
        downloader::search_songs(&bin_dir, &query, avoid_mv_live_cover)
    })
    .await
    .map_err(|e| format!("Song search task failed: {e}"))?
}

#[tauri::command]
async fn get_song_preview_url(
    url: String,
    state: State<'_, AppState>,
) -> Result<String, String> {
    let bin_dir = state.bin_dir.clone();
    tauri::async_runtime::spawn_blocking(move || downloader::get_preview_audio_url(&bin_dir, &url))
        .await
        .map_err(|e| format!("Preview lookup failed: {e}"))?
}

#[tauri::command]
fn enqueue_mp3_downloads(
    app: AppHandle,
    request: DownloadRequest,
    state: State<'_, AppState>,
) -> Result<Vec<DownloadJob>, String> {
    let folder = resolve_download_folder(&state)?;
    std::fs::create_dir_all(&folder)
        .map_err(|e| format!("Could not create download folder: {e}"))?;
    {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        db.add_folder(&folder)?;
    }
    state.downloader.enqueue(&app, request, folder)
}

#[tauri::command]
fn get_download_jobs(state: State<'_, AppState>) -> Vec<DownloadJob> {
    state.downloader.get_jobs()
}

#[tauri::command]
fn clear_finished_downloads(app: AppHandle, state: State<'_, AppState>) -> Vec<DownloadJob> {
    state.downloader.clear_finished(&app)
}

#[tauri::command]
fn reveal_in_explorer(path: String) -> Result<(), String> {
    #[cfg(windows)]
    {
        Command::new("explorer.exe")
            .args(["/select,", &path])
            .spawn()
            .map_err(|e| format!("Failed to open Explorer: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
fn open_folder_in_explorer(path: String) -> Result<(), String> {
    std::fs::create_dir_all(&path).map_err(|e| format!("Could not create folder: {e}"))?;
    #[cfg(windows)]
    {
        Command::new("explorer.exe")
            .arg(&path)
            .spawn()
            .map_err(|e| format!("Failed to open folder: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
async fn move_track_to_folder(
    track_path: String,
    dest_folder: String,
    state: State<'_, AppState>,
) -> Result<LibrarySnapshot, String> {
    let src = Path::new(&track_path);
    if !src.is_file() {
        return Err("Source audio file no longer exists on disk".to_string());
    }
    let file_name = src
        .file_name()
        .ok_or_else(|| "Invalid source file path".to_string())?;
    let dest_dir = Path::new(dest_folder.trim());
    std::fs::create_dir_all(dest_dir)
        .map_err(|e| format!("Failed to access destination folder: {e}"))?;

    let dest_path = dest_dir.join(file_name);
    if normalize_path_key(&track_path) == normalize_path_key(&dest_path.to_string_lossy()) {
        let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
        return db.get_library_snapshot();
    }
    if dest_path.exists() {
        return Err("A file with that name already exists in the destination folder".to_string());
    }

    // Pause if this exact track is playing (safe for >128MB streamed files)
    if let Ok(pb) = state.audio.get_state() {
        if pb.current_path.as_deref() == Some(track_path.as_str()) && pb.is_playing {
            let _ = state.audio.send(AudioCommand::Pause);
        }
    }

    // Move on same volume, or copy + delete across drives
    if std::fs::rename(src, &dest_path).is_err() {
        std::fs::copy(src, &dest_path)
            .map_err(|e| format!("Failed to copy track to destination: {e}"))?;
        std::fs::remove_file(src)
            .map_err(|e| format!("Copied track, but could not remove original: {e}"))?;
    }

    let dest_path_str = dest_path.to_string_lossy().to_string();
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    let folders = db.get_folders()?;
    let root_folder = match find_matching_root_folder(&folders, &dest_folder) {
        Some(root) => root,
        None => {
            let clean_dest = dest_folder.trim().to_string();
            db.add_folder(&clean_dest)?;
            clean_dest
        }
    };
    db.move_track_record(&track_path, &dest_path_str, &root_folder)?;
    db.get_library_snapshot()
}

#[tauri::command]
fn get_sync_folder(state: State<'_, AppState>) -> Result<Option<String>, String> {
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.get_setting(SETTING_SYNC_FOLDER)
}

#[tauri::command]
fn set_sync_folder(path: String, state: State<'_, AppState>) -> Result<String, String> {
    let trimmed = path.trim().to_string();
    if trimmed.is_empty() {
        return Err("Sync folder path cannot be empty".to_string());
    }
    std::fs::create_dir_all(&trimmed)
        .map_err(|e| format!("Failed to access sync folder: {e}"))?;
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.set_setting(SETTING_SYNC_FOLDER, &trimmed)?;
    Ok(trimmed)
}

#[tauri::command]
async fn export_sync_bundle(
    folder: String,
    state: State<'_, AppState>,
) -> Result<SyncExportSummary, String> {
    let dest_dir = PathBuf::from(folder.trim());
    let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.set_setting(SETTING_SYNC_FOLDER, folder.trim())?;
    sync::export_sync_file(&db, &state.covers_dir, &dest_dir)
}

#[tauri::command]
async fn import_sync_bundle(
    folder: String,
    state: State<'_, AppState>,
) -> Result<SyncImportSummary, String> {
    let trimmed = folder.trim();
    let sync_file = PathBuf::from(trimmed).join(sync::SYNC_FILENAME);
    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.set_setting(SETTING_SYNC_FOLDER, trimmed)?;
    sync::import_sync_file(&mut db, &state.covers_dir, &sync_file)
}

#[tauri::command]
fn get_wifi_sync_status(state: State<'_, AppState>) -> Result<WifiSyncStatus, String> {
    let count = state
        .db
        .lock()
        .map_err(|_| "DB lock poisoned")?
        .get_library_snapshot()?
        .tracks
        .len();
    Ok(state.wifi_sync.status(count))
}

#[tauri::command]
fn start_wifi_sync(app: AppHandle, state: State<'_, AppState>) -> Result<WifiSyncStatus, String> {
    let count = state
        .db
        .lock()
        .map_err(|_| "DB lock poisoned")?
        .get_library_snapshot()?
        .tracks
        .len();
    state.wifi_sync.start(app, count)
}

#[tauri::command]
fn stop_wifi_sync(state: State<'_, AppState>) -> Result<WifiSyncStatus, String> {
    state.wifi_sync.stop();
    let count = state
        .db
        .lock()
        .map_err(|_| "DB lock poisoned")?
        .get_library_snapshot()?
        .tracks
        .len();
    Ok(state.wifi_sync.status(count))
}

#[tauri::command]
async fn delete_track_file(
    track_path: String,
    state: State<'_, AppState>,
) -> Result<LibrarySnapshot, String> {
    if let Ok(pb) = state.audio.get_state() {
        if pb.current_path.as_deref() == Some(track_path.as_str()) {
            let _ = state.audio.send(AudioCommand::Stop);
        }
    }

    let path = Path::new(&track_path);
    if path.exists() {
        std::fs::remove_file(path).map_err(|e| format!("Failed to delete audio file: {e}"))?;
    }

    let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
    db.delete_track_record(&track_path)?;
    db.get_library_snapshot()
}

#[tauri::command]
fn play_track(path: String, queue: Vec<String>, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::PlayTrack { path, queue })
}

#[tauri::command]
fn play_next(path: String, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::PlayNext(path))
}

#[tauri::command]
fn add_to_queue(path: String, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::AddToQueue(path))
}

#[tauri::command]
fn restore_playback(
    path: String,
    queue: Vec<String>,
    position_ms: u64,
    volume: f32,
    shuffle: bool,
    repeat_mode: RepeatMode,
    state: State<'_, AppState>,
) -> Result<(), String> {
    if !Path::new(&path).exists() {
        return Ok(());
    }
    state.audio.send(AudioCommand::RestoreTrack {
        path,
        queue,
        position_ms,
        volume,
        shuffle,
        repeat_mode,
    })
}

#[derive(serde::Serialize)]
#[serde(rename_all = "camelCase")]
struct WindowsUpdateCheckResult {
    current_version: String,
    remote_version: String,
    update_available: bool,
    download_url: String,
    asset_updated_at: Option<String>,
}

fn is_remote_version_newer(remote: &str, current: &str) -> bool {
    let parse = |s: &str| -> Vec<u32> {
        s.trim()
            .trim_start_matches(['v', 'V'])
            .split('.')
            .map(|part| {
                part.chars()
                    .take_while(|c| c.is_ascii_digit())
                    .collect::<String>()
                    .parse::<u32>()
                    .unwrap_or(0)
            })
            .collect()
    };
    let r = parse(remote);
    let c = parse(current);
    let len = r.len().max(c.len());
    for i in 0..len {
        let rv = *r.get(i).unwrap_or(&0);
        let cv = *c.get(i).unwrap_or(&0);
        if rv > cv {
            return true;
        }
        if rv < cv {
            return false;
        }
    }
    false
}

#[tauri::command]
async fn check_windows_update() -> Result<WindowsUpdateCheckResult, String> {
    tauri::async_runtime::spawn_blocking(move || -> Result<WindowsUpdateCheckResult, String> {
        let current_version = env!("CARGO_PKG_VERSION").to_string();
        let stamp = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis())
            .unwrap_or(0);
        let url = format!(
            "https://api.github.com/repos/Hamzahxvi/hamzahxvi-music-player/releases/tags/v0.1.0?t={stamp}"
        );

        let resp = ureq::get(&url)
            .set("Accept", "application/vnd.github+json")
            .set("User-Agent", "hamzahxvi-music-player-windows")
            .set("Cache-Control", "no-cache")
            .call()
            .map_err(|e| match e {
                ureq::Error::Status(code, _) => {
                    format!("GitHub Releases API returned HTTP {code}.")
                }
                ureq::Error::Transport(t) => {
                    format!("Network error while checking updates: {t}")
                }
            })?;

        let json: serde_json::Value = resp
            .into_json()
            .map_err(|e| format!("Invalid JSON from GitHub Releases API: {e}"))?;

        let body = json.get("body").and_then(|v| v.as_str()).unwrap_or("");
        let remote_version = body
            .lines()
            .find_map(|line| {
                let lower = line.to_ascii_lowercase();
                let idx = lower.find("windows_version_name:")?;
                let val = line[idx + "windows_version_name:".len()..]
                    .split_whitespace()
                    .next()
                    .unwrap_or("")
                    .trim();
                if val.is_empty() {
                    None
                } else {
                    Some(val.to_string())
                }
            })
            .ok_or_else(|| {
                "Release v0.1.0 is missing windows_version_name metadata.".to_string()
            })?;

        let mut download_url = "https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/download/v0.1.0/hamzahxvi-music-player-windows-setup.exe".to_string();
        let mut asset_updated_at: Option<String> = None;

        if let Some(assets) = json.get("assets").and_then(|v| v.as_array()) {
            for asset in assets {
                let name = asset.get("name").and_then(|v| v.as_str()).unwrap_or("");
                if name.to_ascii_lowercase().ends_with("-setup.exe") {
                    if let Some(dl) = asset.get("browser_download_url").and_then(|v| v.as_str()) {
                        if !dl.is_empty() {
                            download_url = dl.to_string();
                        }
                    }
                    asset_updated_at = asset
                        .get("updated_at")
                        .and_then(|v| v.as_str())
                        .map(|s| s.to_string());
                    break;
                }
            }
        }

        let update_available = is_remote_version_newer(&remote_version, &current_version);
        Ok(WindowsUpdateCheckResult {
            current_version,
            remote_version,
            update_available,
            download_url,
            asset_updated_at,
        })
    })
    .await
    .map_err(|e| format!("Update check task failed: {e}"))?
}

#[tauri::command]
async fn download_and_run_installer(app: AppHandle, url: String) -> Result<String, String> {
    let trimmed = url.trim().to_string();
    if !(trimmed.starts_with("https://") || trimmed.starts_with("http://")) {
        return Err("Invalid download URL".to_string());
    }

    let launched_path = tauri::async_runtime::spawn_blocking(move || -> Result<String, String> {
        let stamp = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis())
            .unwrap_or(0);
        let sep = if trimmed.contains('?') { '&' } else { '?' };
        let bust_url = format!("{trimmed}{sep}t={stamp}");

        let resp = ureq::get(&bust_url)
            .set("User-Agent", "hamzahxvi-music-player")
            .set("Cache-Control", "no-cache")
            .call()
            .map_err(|e| format!("Failed to download installer: {e}"))?;

        let dest = std::env::temp_dir().join(format!("hamzahxvi-music-player-setup-{stamp}.exe"));
        let mut reader = resp.into_reader();
        let mut file = std::fs::File::create(&dest)
            .map_err(|e| format!("Failed to create temporary installer file: {e}"))?;
        std::io::copy(&mut reader, &mut file)
            .map_err(|e| format!("Failed while saving installer: {e}"))?;
        drop(file);

        Command::new(&dest)
            .spawn()
            .map_err(|e| format!("Downloaded installer but could not launch it: {e}"))?;

        Ok(dest.to_string_lossy().to_string())
    })
    .await
    .map_err(|e| format!("Installer task failed: {e}"))??;

    // Close the currently running app after a brief beat so NSIS can cleanly replace the binary
    let app_clone = app.clone();
    std::thread::spawn(move || {
        std::thread::sleep(std::time::Duration::from_millis(900));
        app_clone.exit(0);
    });

    Ok(launched_path)
}

#[tauri::command]
fn read_image_file(path: String) -> Result<(Vec<u8>, String), String> {
    let p = Path::new(path.trim());
    let bytes = std::fs::read(p).map_err(|e| format!("Failed to read image file: {e}"))?;
    let ext = p
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    let mime = match ext.as_str() {
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "gif" => "image/gif",
        "bmp" => "image/bmp",
        "webp" => "image/webp",
        _ => "image/png",
    }
    .to_string();
    Ok((bytes, mime))
}

#[tauri::command]
fn open_external_url(url: String) -> Result<(), String> {
    let trimmed = url.trim();
    if !(trimmed.starts_with("https://") || trimmed.starts_with("http://")) {
        return Err("Invalid URL".to_string());
    }
    #[cfg(target_os = "windows")]
    {
        Command::new("cmd")
            .args(["/C", "start", "", trimmed])
            .spawn()
            .map_err(|e| format!("Failed to open browser: {e}"))?;
    }
    #[cfg(not(target_os = "windows"))]
    {
        Command::new("open")
            .arg(trimmed)
            .spawn()
            .map_err(|e| format!("Failed to open browser: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
fn toggle_play_pause(state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::PlayPause)
}

#[tauri::command]
fn seek_track(position_ms: u64, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::Seek(position_ms))
}

#[tauri::command]
fn next_track(state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::Next)
}

#[tauri::command]
fn previous_track(state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::Previous)
}

#[tauri::command]
fn set_volume(volume: f32, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::SetVolume(volume))
}

#[tauri::command]
fn set_shuffle(shuffle: bool, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::SetShuffle(shuffle))
}

#[tauri::command]
fn set_repeat_mode(mode: RepeatMode, state: State<'_, AppState>) -> Result<(), String> {
    state.audio.send(AudioCommand::SetRepeat(mode))
}

#[tauri::command]
fn get_playback_state(state: State<'_, AppState>) -> Result<PlaybackState, String> {
    state.audio.get_state()
}

fn register_media_keys(app: &tauri::App) {
    let shortcuts = [
        Shortcut::new(None, Code::MediaPlayPause),
        Shortcut::new(None, Code::MediaTrackNext),
        Shortcut::new(None, Code::MediaTrackPrevious),
        Shortcut::new(None, Code::MediaStop),
    ];

    for shortcut in shortcuts {
        if let Err(e) = app.global_shortcut().register(shortcut) {
            eprintln!("[media-keys] Could not register {shortcut:?}: {e}");
        }
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(
            tauri_plugin_global_shortcut::Builder::new()
                .with_handler(|app, shortcut, event| {
                    if event.state() != ShortcutState::Pressed {
                        return;
                    }
                    if let Some(state) = app.try_state::<AppState>() {
                        match shortcut.key {
                            Code::MediaPlayPause => {
                                let _ = state.audio.send(AudioCommand::PlayPause);
                            }
                            Code::MediaTrackNext => {
                                let _ = state.audio.send(AudioCommand::Next);
                            }
                            Code::MediaTrackPrevious => {
                                let _ = state.audio.send(AudioCommand::Previous);
                            }
                            Code::MediaStop => {
                                let _ = state.audio.send(AudioCommand::Pause);
                            }
                            _ => {}
                        }
                    }
                })
                .build(),
        )
        .register_uri_scheme_protocol("cover", |ctx, request| {
            let app = ctx.app_handle();
            let raw_path = request.uri().path().trim_start_matches('/');
            if raw_path.is_empty()
                || raw_path.contains('/')
                || raw_path.contains('\\')
                || raw_path.contains("..")
            {
                return Response::builder()
                    .status(StatusCode::BAD_REQUEST)
                    .body(Vec::new())
                    .unwrap();
            }

            if let Some(state) = app.try_state::<AppState>() {
                let file_path = state.covers_dir.join(raw_path);
                if let Ok(bytes) = std::fs::read(&file_path) {
                    let mime = mime_guess::from_path(&file_path)
                        .first_or_octet_stream()
                        .to_string();
                    return Response::builder()
                        .status(StatusCode::OK)
                        .header(header::CONTENT_TYPE, mime)
                        .header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*")
                        .header(header::CACHE_CONTROL, "public, max-age=31536000, immutable")
                        .body(bytes)
                        .unwrap();
                }
            }

            Response::builder()
                .status(StatusCode::NOT_FOUND)
                .body(Vec::new())
                .unwrap()
        })
        .setup(|app| {
            let app_data_dir = app
                .path()
                .app_data_dir()
                .expect("Failed to resolve app data directory");
            let db_path = app_data_dir.join("library.db");
            let covers_dir = app_data_dir.join("covers");
            let bin_dir = app_data_dir.join("bin");
            let _ = std::fs::create_dir_all(&covers_dir);
            let _ = std::fs::create_dir_all(&bin_dir);

            let default_download_folder = app
                .path()
                .download_dir()
                .unwrap_or_else(|_| app_data_dir.join("downloads"));

            let db = Database::open(&db_path).expect("Failed to open library database");
            let audio = AudioController::spawn(app.handle().clone());
            let downloader = DownloaderController::spawn(
                app.handle().clone(),
                bin_dir.clone(),
                |app_handle, folder| {
                    if let Some(state) = app_handle.try_state::<AppState>() {
                        if let Ok(db) = state.db.lock() {
                            let _ = db.add_folder(folder);
                        }
                        if scan_and_persist_folder(&state, folder).is_ok() {
                            if let Ok(db) = state.db.lock() {
                                if let Ok(snapshot) = db.get_library_snapshot() {
                                    let _ = app_handle.emit("library-updated", snapshot);
                                }
                            }
                        }
                    }
                },
            );

            app.manage(AppState {
                db: Mutex::new(db),
                covers_dir,
                bin_dir,
                default_download_folder,
                audio,
                downloader,
                wifi_sync: WifiSyncManager::new(),
            });

            register_media_keys(app);
            taskbar::init(app.handle());
            Ok(())
        })
        .on_window_event(|window, event| {
            if matches!(
                event,
                tauri::WindowEvent::CloseRequested { .. } | tauri::WindowEvent::Destroyed
            ) {
                let app = window.app_handle();
                if let Some(state) = app.try_state::<AppState>() {
                    state.wifi_sync.stop();
                    let _ = state.audio.send(AudioCommand::Shutdown);
                }
                let _ = app.global_shortcut().unregister_all();
            }
        })
        .invoke_handler(tauri::generate_handler![
            get_library,
            add_music_folder,
            remove_music_folder,
            rescan_library,
            toggle_favourite,
            create_playlist,
            rename_playlist,
            update_playlist_details,
            delete_playlist,
            add_tracks_to_playlist,
            remove_track_from_playlist,
            reorder_folders,
            reorder_playlists,
            reorder_tracks,
            reorder_playlist_tracks,
            save_track_tags,
            batch_save_tags,
            search_online_lyrics,
            translate_lyrics,
            batch_fetch_lyrics,
            get_downloader_status,
            set_download_folder,
            install_downloader_tools,
            update_yt_dlp,
            search_songs_for_download,
            get_song_preview_url,
            enqueue_mp3_downloads,
            get_download_jobs,
            clear_finished_downloads,
            reveal_in_explorer,
            open_folder_in_explorer,
            move_track_to_folder,
            delete_track_file,
            get_sync_folder,
            set_sync_folder,
            export_sync_bundle,
            import_sync_bundle,
            get_wifi_sync_status,
            start_wifi_sync,
            stop_wifi_sync,
            play_track,
            play_next,
            add_to_queue,
            restore_playback,
            check_windows_update,
            download_and_run_installer,
            read_image_file,
            open_external_url,
            toggle_play_pause,
            seek_track,
            next_track,
            previous_track,
            set_volume,
            set_shuffle,
            set_repeat_mode,
            get_playback_state,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
