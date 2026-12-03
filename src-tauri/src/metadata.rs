use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use lofty::config::WriteOptions;
use lofty::file::{AudioFile, TaggedFileExt};
use lofty::picture::{MimeType, Picture, PictureType};
use lofty::prelude::{Accessor, ItemKey, TagExt};
use lofty::tag::Tag;
use sha2::{Digest, Sha256};

use crate::models::{LyricEntry, TagUpdate, Track};

pub const SUPPORTED_EXTENSIONS: &[&str] = &["mp3", "flac", "wav", "ogg", "m4a"];

const LYRIC_HEADER_PREFIX: &str = "=== [";
const LYRIC_HEADER_SUFFIX: &str = "] ===";

pub fn parse_lyrics(raw: &str) -> Vec<LyricEntry> {
    if raw.trim().is_empty() {
        return Vec::new();
    }

    let mut entries: Vec<LyricEntry> = Vec::new();
    let mut current_lang: Option<String> = None;
    let mut current_lines: Vec<&str> = Vec::new();
    let mut found_header = false;

    let normalized = raw.replace("\r\n", "\n");
    for line in normalized.lines() {
        let trimmed = line.trim();
        if trimmed.starts_with(LYRIC_HEADER_PREFIX)
            && trimmed.ends_with(LYRIC_HEADER_SUFFIX)
            && trimmed.len() > LYRIC_HEADER_PREFIX.len() + LYRIC_HEADER_SUFFIX.len()
        {
            found_header = true;
            if let Some(lang) = current_lang.take() {
                entries.push(LyricEntry {
                    language: lang,
                    content: current_lines.join("\n").trim().to_string(),
                });
                current_lines.clear();
            }
            let lang_name =
                &trimmed[LYRIC_HEADER_PREFIX.len()..trimmed.len() - LYRIC_HEADER_SUFFIX.len()];
            current_lang = Some(lang_name.trim().to_string());
        } else if found_header {
            current_lines.push(line);
        }
    }

    if let Some(lang) = current_lang {
        entries.push(LyricEntry {
            language: lang,
            content: current_lines.join("\n").trim().to_string(),
        });
    }

    if !found_header {
        return vec![LyricEntry {
            language: "Original".to_string(),
            content: raw.replace("\r\n", "\n").trim().to_string(),
        }];
    }

    entries
}

pub fn serialize_lyrics(entries: &[LyricEntry]) -> String {
    let cleaned: Vec<(&str, &str)> = entries
        .iter()
        .filter_map(|e| {
            let lang = e.language.trim();
            let content = e.content.trim();
            if lang.is_empty() || content.is_empty() {
                None
            } else {
                Some((lang, content))
            }
        })
        .collect();

    if cleaned.is_empty() {
        return String::new();
    }

    if cleaned.len() == 1 && cleaned[0].0.eq_ignore_ascii_case("Original") {
        return cleaned[0].1.to_string();
    }

    cleaned
        .iter()
        .map(|(lang, content)| format!("{LYRIC_HEADER_PREFIX}{lang}{LYRIC_HEADER_SUFFIX}\n{content}"))
        .collect::<Vec<_>>()
        .join("\n\n")
}

pub fn is_supported_audio(path: &Path) -> bool {
    path.extension()
        .and_then(|e| e.to_str())
        .map(|ext| SUPPORTED_EXTENSIONS.contains(&ext.to_ascii_lowercase().as_str()))
        .unwrap_or(false)
}

pub fn file_stats(path: &Path) -> (u64, u64) {
    match fs::metadata(path) {
        Ok(meta) => {
            let size = meta.len();
            let modified_ms = meta
                .modified()
                .ok()
                .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                .map(|d| d.as_millis() as u64)
                .unwrap_or(0);
            (modified_ms, size)
        }
        Err(_) => (0, 0),
    }
}

fn extension_for_mime(mime: Option<&MimeType>) -> &'static str {
    match mime {
        Some(MimeType::Png) => "png",
        Some(MimeType::Jpeg) => "jpg",
        Some(MimeType::Gif) => "gif",
        Some(MimeType::Bmp) => "bmp",
        Some(MimeType::Tiff) => "tiff",
        _ => "jpg",
    }
}

pub fn mime_from_hint(mime_str: Option<&str>, path: Option<&Path>) -> MimeType {
    if let Some(m) = mime_str {
        let lower = m.to_ascii_lowercase();
        if lower.contains("png") {
            return MimeType::Png;
        }
        if lower.contains("gif") {
            return MimeType::Gif;
        }
        if lower.contains("bmp") {
            return MimeType::Bmp;
        }
        if lower.contains("tif") {
            return MimeType::Tiff;
        }
        if lower.contains("jpeg") || lower.contains("jpg") {
            return MimeType::Jpeg;
        }
    }
    if let Some(p) = path {
        match p
            .extension()
            .and_then(|e| e.to_str())
            .map(|e| e.to_ascii_lowercase())
            .as_deref()
        {
            Some("png") => return MimeType::Png,
            Some("gif") => return MimeType::Gif,
            Some("bmp") => return MimeType::Bmp,
            Some("tif") | Some("tiff") => return MimeType::Tiff,
            _ => {}
        }
    }
    MimeType::Jpeg
}

pub fn cache_raw_image(data: &[u8], mime: Option<&MimeType>, covers_dir: &Path) -> Option<String> {
    if data.is_empty() {
        return None;
    }
    let mut hasher = Sha256::new();
    hasher.update(data);
    let digest = hasher.finalize();
    let short_hash = hex::encode(&digest[..16]);
    let ext = extension_for_mime(mime);
    let filename = format!("{short_hash}.{ext}");
    let dest = covers_dir.join(&filename);

    if !dest.exists() {
        let _ = fs::create_dir_all(covers_dir);
        if fs::write(&dest, data).is_err() {
            return None;
        }
    }

    Some(filename)
}

fn cache_picture(pic: &Picture, covers_dir: &Path) -> Option<String> {
    cache_raw_image(pic.data(), pic.mime_type(), covers_dir)
}

pub fn read_track_metadata(
    path: &Path,
    folder_root: &str,
    covers_dir: &Path,
    is_favourite: bool,
) -> Result<Track, String> {
    let (modified_ms, file_size) = file_stats(path);
    let fallback_title = path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Unknown Track")
        .to_string();
    let format = path
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("")
        .to_ascii_uppercase();

    let tagged_file = lofty::read_from_path(path);

    let (title, artist, album, genre, duration_ms, lyrics, cover_hash) = match tagged_file {
        Ok(file) => {
            let duration_ms = file.properties().duration().as_millis() as u64;
            let tag = file.primary_tag().or_else(|| file.first_tag());

            if let Some(tag) = tag {
                let title = tag
                    .title()
                    .map(|s| s.trim().to_string())
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| fallback_title.clone());
                let artist = tag
                    .artist()
                    .map(|s| s.trim().to_string())
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| "Unknown Artist".to_string());
                let album = tag
                    .album()
                    .map(|s| s.trim().to_string())
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| "Unknown Album".to_string());
                let genre = tag
                    .genre()
                    .map(|s| s.trim().to_string())
                    .unwrap_or_default();
                let lyrics = tag
                    .get_string(&ItemKey::Lyrics)
                    .map(|s| s.to_string())
                    .unwrap_or_default();

                let cover_hash = tag
                    .pictures()
                    .iter()
                    .find(|p| p.pic_type() == PictureType::CoverFront)
                    .or_else(|| tag.pictures().first())
                    .and_then(|pic| cache_picture(pic, covers_dir));

                (title, artist, album, genre, duration_ms, lyrics, cover_hash)
            } else {
                (
                    fallback_title,
                    "Unknown Artist".to_string(),
                    "Unknown Album".to_string(),
                    String::new(),
                    duration_ms,
                    String::new(),
                    None,
                )
            }
        }
        Err(_) => (
            fallback_title,
            "Unknown Artist".to_string(),
            "Unknown Album".to_string(),
            String::new(),
            0,
            String::new(),
            None,
        ),
    };

    let lyric_entries = parse_lyrics(&lyrics);

    Ok(Track {
        path: path.to_string_lossy().to_string(),
        folder_root: folder_root.to_string(),
        title,
        artist,
        album,
        genre,
        duration_ms,
        lyrics,
        lyric_entries,
        cover_hash,
        format,
        file_size,
        modified_ms,
        added_at: 0,
        custom_order: 0,
        is_favourite,
    })
}

pub fn write_track_tags(
    update: &TagUpdate,
    folder_root: &str,
    covers_dir: &Path,
    is_favourite: bool,
) -> Result<Track, String> {
    let path = Path::new(&update.path);
    let mut tagged_file = lofty::read_from_path(path)
        .map_err(|e| format!("Failed to read audio file for tagging: {e}"))?;

    let tag_type = tagged_file.primary_tag_type();
    if tagged_file.primary_tag_mut().is_none() && tagged_file.first_tag_mut().is_none() {
        tagged_file.insert_tag(Tag::new(tag_type));
    }

    let tag = if tagged_file.primary_tag().is_some() {
        tagged_file.primary_tag_mut()
    } else {
        tagged_file.first_tag_mut()
    }
    .ok_or_else(|| "Could not access or create tag container".to_string())?;

    if let Some(ref title) = update.title {
        let trimmed = title.trim();
        if trimmed.is_empty() {
            tag.remove_title();
        } else {
            tag.set_title(trimmed.to_string());
        }
    }

    if let Some(ref artist) = update.artist {
        let trimmed = artist.trim();
        if trimmed.is_empty() {
            tag.remove_artist();
        } else {
            tag.set_artist(trimmed.to_string());
        }
    }

    if let Some(ref album) = update.album {
        let trimmed = album.trim();
        if trimmed.is_empty() {
            tag.remove_album();
        } else {
            tag.set_album(trimmed.to_string());
        }
    }

    if let Some(ref genre) = update.genre {
        let trimmed = genre.trim();
        if trimmed.is_empty() {
            tag.remove_genre();
        } else {
            tag.set_genre(trimmed.to_string());
        }
    }

    if let Some(ref entries) = update.lyric_entries {
        let serialized = serialize_lyrics(entries);
        if serialized.trim().is_empty() {
            tag.remove_key(&ItemKey::Lyrics);
        } else {
            tag.insert_text(ItemKey::Lyrics, serialized);
        }
    } else if let Some(ref lyrics) = update.lyrics {
        if lyrics.trim().is_empty() {
            tag.remove_key(&ItemKey::Lyrics);
        } else {
            tag.insert_text(ItemKey::Lyrics, lyrics.clone());
        }
    }

    if let Some(ref bytes) = update.cover_image_bytes {
        if !bytes.is_empty() {
            let mime = mime_from_hint(update.cover_image_mime.as_deref(), None);
            let pic = Picture::new_unchecked(PictureType::CoverFront, Some(mime), None, bytes.clone());
            tag.set_picture(0, pic);
        }
    } else if let Some(ref img_path_str) = update.cover_image_path {
        let img_path = Path::new(img_path_str);
        let bytes = fs::read(img_path)
            .map_err(|e| format!("Failed to read cover art image: {e}"))?;
        let mime = mime_from_hint(None, Some(img_path));
        let pic = Picture::new_unchecked(PictureType::CoverFront, Some(mime), None, bytes);
        tag.set_picture(0, pic);
    }

    tag.save_to_path(path, WriteOptions::default())
        .map_err(|e| format!("Failed to write tags to file: {e}"))?;

    read_track_metadata(path, folder_root, covers_dir, is_favourite)
}

pub fn sanitize_filename_for_title(title: &str) -> String {
    let mut out = String::with_capacity(title.len());
    for ch in title.chars() {
        if matches!(ch, '<' | '>' | ':' | '"' | '/' | '\\' | '|' | '?' | '*') || ch.is_control() {
            out.push(' ');
        } else {
            out.push(ch);
        }
    }
    let collapsed: String = out.split_whitespace().collect::<Vec<_>>().join(" ");
    let trimmed = collapsed.trim_matches(|c: char| c == '.' || c.is_whitespace());
    // Cap length safely for Windows MAX_PATH
    trimmed.chars().take(120).collect()
}

/// Renames an audio file in the same directory so its filename matches `<Title>.<ext>`.
/// Returns the new path (or the original path if unchanged / invalid title).
pub fn rename_file_for_title(old_path: &Path, new_title: &str) -> Result<PathBuf, String> {
    let safe_stem = sanitize_filename_for_title(new_title);
    if safe_stem.is_empty() {
        return Ok(old_path.to_path_buf());
    }

    let parent = match old_path.parent() {
        Some(p) => p,
        None => return Ok(old_path.to_path_buf()),
    };
    let ext = old_path
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("mp3");

    let current_stem = old_path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("");
    if current_stem == safe_stem {
        return Ok(old_path.to_path_buf());
    }

    let mut candidate = parent.join(format!("{safe_stem}.{ext}"));

    // Handle case-only rename on Windows (e.g. "song.mp3" -> "Song.mp3")
    let same_ci = candidate
        .to_string_lossy()
        .eq_ignore_ascii_case(&old_path.to_string_lossy());
    if same_ci {
        fs::rename(old_path, &candidate)
            .map_err(|e| format!("Failed to rename file to match title: {e}"))?;
        return Ok(candidate);
    }

    if candidate.exists() {
        let mut idx = 2u32;
        loop {
            let alt = parent.join(format!("{safe_stem} ({idx}).{ext}"));
            if !alt.exists() {
                candidate = alt;
                break;
            }
            idx += 1;
            if idx > 999 {
                return Ok(old_path.to_path_buf());
            }
        }
    }

    fs::rename(old_path, &candidate)
        .map_err(|e| format!("Failed to rename file to match title: {e}"))?;
    Ok(candidate)
}
