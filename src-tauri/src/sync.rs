use std::collections::{HashMap, HashSet};
use std::fs;
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use serde::{Deserialize, Serialize};

use crate::db::Database;
use crate::metadata::{cache_raw_image, mime_from_hint};
use crate::models::{SyncExportSummary, SyncImportSummary, Track};

pub const SYNC_FILENAME: &str = "hamzahxvi-sync.json";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncPlaylist {
    pub name: String,
    #[serde(default)]
    pub description: String,
    #[serde(default)]
    pub cover_base64: Option<String>,
    #[serde(default)]
    pub cover_mime: Option<String>,
    #[serde(default)]
    pub track_keys: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncBundle {
    pub version: u32,
    pub exported_at: u64,
    pub favourites: Vec<String>,
    pub playlists: Vec<SyncPlaylist>,
    pub custom_track_order: Vec<String>,
}

/// Converts an OS-specific track path into a portable cross-platform relative key:
/// `<root_folder_name>/<relative/subpath/file.mp3>` using forward slashes.
/// Example: `C:\Users\beats\Music\Japanese\Never Ending.mp3` (root `C:\Users\beats\Music\Japanese`)
///       -> `Japanese/Never Ending.mp3`
pub fn to_portable_key(track_path: &str, folder_root: &str) -> String {
    let norm_track = track_path.replace('\\', "/");
    let norm_root = folder_root.replace('\\', "/").trim_end_matches('/').to_string();

    if !norm_root.is_empty() {
        let lower_track = norm_track.to_ascii_lowercase();
        let lower_root = norm_root.to_ascii_lowercase();
        if lower_track.starts_with(&format!("{lower_root}/")) {
            let rel = &norm_track[norm_root.len() + 1..];
            let root_name = norm_root.rsplit('/').next().unwrap_or("");
            if !root_name.is_empty() {
                return format!("{root_name}/{rel}");
            }
            return rel.to_string();
        }
    }

    // Fallback to parent/filename
    let parts: Vec<&str> = norm_track.split('/').filter(|s| !s.is_empty()).collect();
    if parts.len() >= 2 {
        format!("{}/{}", parts[parts.len() - 2], parts[parts.len() - 1])
    } else {
        norm_track
    }
}

fn filename_key(path: &str) -> String {
    path.replace('\\', "/")
        .rsplit('/')
        .next()
        .unwrap_or(path)
        .to_ascii_lowercase()
}

pub fn build_sync_bundle(db: &Database, covers_dir: &Path) -> Result<SyncBundle, String> {
    let snapshot = db.get_library_snapshot()?;
    let mut track_key_by_path: HashMap<&str, String> = HashMap::new();
    for t in &snapshot.tracks {
        track_key_by_path.insert(t.path.as_str(), to_portable_key(&t.path, &t.folder_root));
    }

    let favourites: Vec<String> = snapshot
        .tracks
        .iter()
        .filter(|t| t.is_favourite)
        .filter_map(|t| track_key_by_path.get(t.path.as_str()).cloned())
        .collect();

    let mut ordered_tracks: Vec<&Track> = snapshot.tracks.iter().collect();
    ordered_tracks.sort_by_key(|t| t.custom_order);
    let custom_track_order: Vec<String> = ordered_tracks
        .iter()
        .filter_map(|t| track_key_by_path.get(t.path.as_str()).cloned())
        .collect();

    let mut playlists = Vec::with_capacity(snapshot.playlists.len());
    for pl in &snapshot.playlists {
        let track_keys: Vec<String> = pl
            .track_paths
            .iter()
            .map(|p| {
                track_key_by_path
                    .get(p.as_str())
                    .cloned()
                    .unwrap_or_else(|| to_portable_key(p, ""))
            })
            .collect();

        let (cover_base64, cover_mime) = match pl.cover_hash.as_deref() {
            Some(hash) => {
                let cover_path = covers_dir.join(hash);
                match fs::read(&cover_path) {
                    Ok(bytes) if !bytes.is_empty() => {
                        let mime = mime_guess::from_path(&cover_path)
                            .first_or_octet_stream()
                            .to_string();
                        (Some(BASE64.encode(bytes)), Some(mime))
                    }
                    _ => (None, None),
                }
            }
            None => (None, None),
        };

        playlists.push(SyncPlaylist {
            name: pl.name.clone(),
            description: pl.description.clone(),
            cover_base64,
            cover_mime,
            track_keys,
        });
    }

    let exported_at = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);

    Ok(SyncBundle {
        version: 1,
        exported_at,
        favourites,
        playlists,
        custom_track_order,
    })
}

pub fn export_sync_file(
    db: &Database,
    covers_dir: &Path,
    dest_dir: &Path,
) -> Result<SyncExportSummary, String> {
    fs::create_dir_all(dest_dir)
        .map_err(|e| format!("Failed to access sync directory: {e}"))?;

    let bundle = build_sync_bundle(db, covers_dir)?;

    let out_path = dest_dir.join(SYNC_FILENAME);
    let json = serde_json::to_string_pretty(&bundle)
        .map_err(|e| format!("Failed to serialize sync bundle: {e}"))?;
    fs::write(&out_path, json).map_err(|e| format!("Failed to write sync file: {e}"))?;

    Ok(SyncExportSummary {
        file_path: out_path.to_string_lossy().to_string(),
        favourites_count: bundle.favourites.len(),
        playlists_count: bundle.playlists.len(),
        tracks_ordered_count: bundle.custom_track_order.len(),
    })
}

pub fn import_sync_file(
    db: &mut Database,
    covers_dir: &Path,
    sync_file_path: &Path,
) -> Result<SyncImportSummary, String> {
    if !sync_file_path.is_file() {
        return Err(format!(
            "Sync file not found: {}",
            sync_file_path.to_string_lossy()
        ));
    }

    let raw = fs::read_to_string(sync_file_path)
        .map_err(|e| format!("Failed to read sync file: {e}"))?;
    import_sync_bundle_str(db, covers_dir, &raw)
}

pub fn import_sync_bundle_str(
    db: &mut Database,
    covers_dir: &Path,
    raw: &str,
) -> Result<SyncImportSummary, String> {
    let bundle: SyncBundle = serde_json::from_str(raw)
        .map_err(|e| format!("Invalid sync file format: {e}"))?;

    let current = db.get_library_snapshot()?;

    // Build portable key -> local absolute path lookup, with filename fallback for unique filenames
    let mut exact_lookup: HashMap<String, String> = HashMap::new();
    let mut filename_counts: HashMap<String, usize> = HashMap::new();
    let mut filename_lookup: HashMap<String, String> = HashMap::new();

    for t in &current.tracks {
        let key = to_portable_key(&t.path, &t.folder_root).to_ascii_lowercase();
        exact_lookup.insert(key, t.path.clone());
        let fname = filename_key(&t.path);
        *filename_counts.entry(fname.clone()).or_insert(0) += 1;
        filename_lookup.insert(fname, t.path.clone());
    }

    let resolve_key = |key: &str| -> Option<String> {
        let norm = key.replace('\\', "/").to_ascii_lowercase();
        if let Some(p) = exact_lookup.get(&norm) {
            return Some(p.clone());
        }
        // Fallback when folder root name differs across devices (e.g. Android "Music" vs Windows "Japanese")
        let fname = filename_key(&norm);
        if filename_counts.get(&fname).copied().unwrap_or(0) == 1 {
            return filename_lookup.get(&fname).cloned();
        }
        None
    };

    let mut matched_paths = HashSet::new();
    let mut unmatched_keys = HashSet::new();

    // 1. Restore favourites
    let mut favourites_restored = 0usize;
    for key in &bundle.favourites {
        if let Some(local_path) = resolve_key(key) {
            matched_paths.insert(local_path.clone());
            if !db.is_favourite(&local_path)? {
                db.toggle_favourite(&local_path)?;
                favourites_restored += 1;
            }
        } else {
            unmatched_keys.insert(key.clone());
        }
    }

    // 2. Merge playlists by name (create if missing, update description/cover/tracks)
    let mut existing_pl_by_name: HashMap<String, i64> = current
        .playlists
        .iter()
        .map(|p| (p.name.to_ascii_lowercase(), p.id))
        .collect();

    let mut ordered_pl_ids: Vec<i64> = Vec::new();
    let mut playlists_merged = 0usize;

    for sp in &bundle.playlists {
        let pl_id = match existing_pl_by_name.get(&sp.name.to_ascii_lowercase()).copied() {
            Some(id) => id,
            None => {
                let created = db.create_playlist(&sp.name)?;
                existing_pl_by_name.insert(sp.name.to_ascii_lowercase(), created.id);
                created.id
            }
        };

        let cached_cover = match sp.cover_base64.as_deref() {
            Some(b64) => match BASE64.decode(b64) {
                Ok(bytes) if !bytes.is_empty() => {
                    let mime = mime_from_hint(sp.cover_mime.as_deref(), None);
                    cache_raw_image(&bytes, Some(&mime), covers_dir)
                }
                _ => None,
            },
            None => None,
        };

        let cover_update = cached_cover.as_deref().map(Some);
        db.update_playlist_details(pl_id, &sp.name, &sp.description, cover_update)?;

        let mut resolved_tracks = Vec::new();
        for key in &sp.track_keys {
            if let Some(local_path) = resolve_key(key) {
                matched_paths.insert(local_path.clone());
                resolved_tracks.push(local_path);
            } else {
                unmatched_keys.insert(key.clone());
            }
        }

        if !resolved_tracks.is_empty() {
            db.add_tracks_to_playlist(pl_id, &resolved_tracks)?;
            db.reorder_playlist_tracks(pl_id, &resolved_tracks)?;
        }

        ordered_pl_ids.push(pl_id);
        playlists_merged += 1;
    }

    if !ordered_pl_ids.is_empty() {
        // Append any local-only playlists at the end
        for pl in &current.playlists {
            if !ordered_pl_ids.contains(&pl.id) {
                ordered_pl_ids.push(pl.id);
            }
        }
        db.reorder_playlists(&ordered_pl_ids)?;
    }

    // 3. Apply custom track order
    if !bundle.custom_track_order.is_empty() {
        let mut ordered_local: Vec<String> = Vec::new();
        let mut seen = HashSet::new();
        for key in &bundle.custom_track_order {
            if let Some(local_path) = resolve_key(key) {
                if seen.insert(local_path.clone()) {
                    matched_paths.insert(local_path.clone());
                    ordered_local.push(local_path);
                }
            } else {
                unmatched_keys.insert(key.clone());
            }
        }
        for t in &current.tracks {
            if seen.insert(t.path.clone()) {
                ordered_local.push(t.path.clone());
            }
        }
        db.reorder_tracks(&ordered_local)?;
    }

    let snapshot = db.get_library_snapshot()?;
    Ok(SyncImportSummary {
        snapshot,
        favourites_restored,
        playlists_merged,
        tracks_matched: matched_paths.len(),
        tracks_unmatched: unmatched_keys.len(),
    })
}
