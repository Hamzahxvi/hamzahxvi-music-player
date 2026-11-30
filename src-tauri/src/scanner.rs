use std::collections::{HashMap, HashSet};
use std::path::Path;

use walkdir::WalkDir;

use crate::metadata::{file_stats, is_supported_audio, read_track_metadata};
use crate::models::Track;

pub struct ScanResult {
    pub updated_tracks: Vec<Track>,
    pub present_paths: HashSet<String>,
}

pub fn scan_folder(
    folder_root: &str,
    cached_stats: &HashMap<String, (u64, u64)>,
    covers_dir: &Path,
) -> ScanResult {
    let mut updated_tracks = Vec::new();
    let mut present_paths = HashSet::new();

    for entry in WalkDir::new(folder_root)
        .follow_links(false)
        .into_iter()
        .filter_map(Result::ok)
    {
        if !entry.file_type().is_file() {
            continue;
        }
        let path = entry.path();
        if !is_supported_audio(path) {
            continue;
        }

        let path_str = path.to_string_lossy().to_string();
        present_paths.insert(path_str.clone());

        let (mtime, size) = file_stats(path);
        if let Some(&(cached_mtime, cached_size)) = cached_stats.get(&path_str) {
            if cached_mtime == mtime && cached_size == size {
                continue;
            }
        }

        if let Ok(track) = read_track_metadata(path, folder_root, covers_dir, false) {
            updated_tracks.push(track);
        }
    }

    ScanResult {
        updated_tracks,
        present_paths,
    }
}
