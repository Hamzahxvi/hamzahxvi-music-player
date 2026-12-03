use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LyricEntry {
    pub language: String,
    pub content: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Track {
    pub path: String,
    pub folder_root: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub genre: String,
    pub duration_ms: u64,
    pub lyrics: String,
    pub lyric_entries: Vec<LyricEntry>,
    pub cover_hash: Option<String>,
    pub format: String,
    pub file_size: u64,
    pub modified_ms: u64,
    pub added_at: u64,
    pub custom_order: i64,
    pub is_favourite: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Playlist {
    pub id: i64,
    pub name: String,
    pub description: String,
    pub cover_hash: Option<String>,
    pub track_paths: Vec<String>,
    pub created_at: i64,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistUpdate {
    pub id: i64,
    pub name: String,
    pub description: String,
    pub cover_image_path: Option<String>,
    pub cover_image_bytes: Option<Vec<u8>>,
    pub cover_image_mime: Option<String>,
    pub remove_cover: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LibrarySnapshot {
    pub folders: Vec<String>,
    pub tracks: Vec<Track>,
    pub playlists: Vec<Playlist>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum RepeatMode {
    Off,
    All,
    One,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaybackState {
    pub current_path: Option<String>,
    pub is_playing: bool,
    pub position_ms: u64,
    pub duration_ms: u64,
    pub volume: f32,
    pub shuffle: bool,
    pub repeat_mode: RepeatMode,
    pub queue_len: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaybackPosition {
    pub position_ms: u64,
    pub duration_ms: u64,
    pub is_playing: bool,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TagUpdate {
    pub path: String,
    pub title: Option<String>,
    pub artist: Option<String>,
    pub album: Option<String>,
    pub genre: Option<String>,
    pub lyrics: Option<String>,
    pub lyric_entries: Option<Vec<LyricEntry>>,
    pub cover_image_path: Option<String>,
    pub cover_image_bytes: Option<Vec<u8>>,
    pub cover_image_mime: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BatchTagUpdate {
    pub paths: Vec<String>,
    pub artist: Option<String>,
    pub album: Option<String>,
    pub genre: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloaderStatus {
    pub yt_dlp_installed: bool,
    pub yt_dlp_path: Option<String>,
    pub yt_dlp_version: Option<String>,
    pub ffmpeg_installed: bool,
    pub ffmpeg_path: Option<String>,
    pub download_folder: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum DownloadJobStatus {
    Queued,
    Downloading,
    Converting,
    Completed,
    Failed,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadJob {
    pub id: String,
    pub url: String,
    pub title: Option<String>,
    pub quality: String,
    pub status: DownloadJobStatus,
    pub progress: f32,
    pub detail: String,
    pub output_path: Option<String>,
    pub error: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadRequest {
    pub urls: Vec<String>,
    pub quality: String,
    pub allow_playlist: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SongSearchCandidate {
    pub id: String,
    pub title: String,
    pub channel: String,
    pub duration_secs: u64,
    pub url: String,
    pub thumbnail: Option<String>,
    pub is_official_topic: bool,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SongSearchResponse {
    pub query: String,
    pub candidates: Vec<SongSearchCandidate>,
    pub filtered_out_count: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OnlineLyricResult {
    pub id: i64,
    pub track_name: String,
    pub artist_name: String,
    pub album_name: String,
    pub duration_secs: f64,
    pub detected_language: String,
    pub lyrics: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TranslateLyricsResult {
    pub translated_text: String,
    pub romanized_text: Option<String>,
    pub detected_source_lang: String,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BatchFetchLyricsRequest {
    pub paths: Vec<String>,
    pub overwrite_existing: bool,
    pub translate_to_code: Option<String>,
    pub translate_to_label: Option<String>,
    pub include_romaji: bool,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BatchFetchLyricsSummary {
    pub updated_tracks: Vec<Track>,
    pub fetched_count: usize,
    pub skipped_count: usize,
    pub not_found_count: usize,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncExportSummary {
    pub file_path: String,
    pub favourites_count: usize,
    pub playlists_count: usize,
    pub tracks_ordered_count: usize,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncImportSummary {
    pub snapshot: LibrarySnapshot,
    pub favourites_restored: usize,
    pub playlists_merged: usize,
    pub tracks_matched: usize,
    pub tracks_unmatched: usize,
}
