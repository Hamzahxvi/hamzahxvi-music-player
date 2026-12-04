use std::collections::HashSet;
use std::time::Duration;

use serde::Deserialize;
use serde_json::Value;

use crate::models::{OnlineLyricResult, TranslateLyricsResult};

const USER_AGENT: &str = "HamzahMusicPlayer/0.1.0 (https://github.com/hamzah-music-player)";

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct LrcLibItem {
    id: i64,
    #[serde(default)]
    track_name: String,
    #[serde(default)]
    artist_name: String,
    #[serde(default)]
    album_name: String,
    #[serde(default)]
    duration: f64,
    #[serde(default)]
    plain_lyrics: Option<String>,
    #[serde(default)]
    synced_lyrics: Option<String>,
}

fn http_agent() -> ureq::Agent {
    ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_secs(8))
        .timeout_read(Duration::from_secs(15))
        .user_agent(USER_AGENT)
        .build()
}

fn strip_lrc_timestamps(synced: &str) -> String {
    synced
        .lines()
        .map(|line| {
            let mut s = line.trim();
            while s.starts_with('[') {
                if let Some(end) = s.find(']') {
                    s = s[end + 1..].trim_start();
                } else {
                    break;
                }
            }
            s
        })
        .collect::<Vec<_>>()
        .join("\n")
        .trim()
        .to_string()
}

pub fn detect_lyrics_language(text: &str) -> String {
    let mut kana = 0usize;
    let mut hangul = 0usize;
    let mut han = 0usize;
    let mut arabic = 0usize;
    let mut cyrillic = 0usize;
    let mut latin = 0usize;

    for ch in text.chars() {
        match ch as u32 {
            0x3040..=0x309F | 0x30A0..=0x30FF => kana += 1,
            0xAC00..=0xD7AF | 0x1100..=0x11FF => hangul += 1,
            0x4E00..=0x9FFF | 0x3400..=0x4DBF => han += 1,
            0x0600..=0x06FF | 0x0750..=0x077F => arabic += 1,
            0x0400..=0x04FF => cyrillic += 1,
            0x0041..=0x005A | 0x0061..=0x007A => latin += 1,
            _ => {}
        }
    }

    if kana >= 5 {
        "Japanese".to_string()
    } else if hangul >= 5 {
        "Korean".to_string()
    } else if han >= 10 {
        "Chinese".to_string()
    } else if arabic >= 10 {
        "Arabic".to_string()
    } else if cyrillic >= 10 {
        "Russian".to_string()
    } else if latin > 0 {
        "English".to_string()
    } else {
        "Original".to_string()
    }
}

fn item_to_result(item: LrcLibItem) -> Option<OnlineLyricResult> {
    let lyrics = item
        .synced_lyrics
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .or_else(|| {
            item.plain_lyrics
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty())
        })?;

    let plain_for_lang = strip_lrc_timestamps(&lyrics);
    let detected_language = detect_lyrics_language(if plain_for_lang.is_empty() {
        &lyrics
    } else {
        &plain_for_lang
    });
    Some(OnlineLyricResult {
        id: item.id,
        track_name: item.track_name,
        artist_name: item.artist_name,
        album_name: item.album_name,
        duration_secs: item.duration,
        detected_language,
        lyrics,
    })
}

fn clean_artist(artist: &str) -> &str {
    let trimmed = artist.trim();
    if trimmed.eq_ignore_ascii_case("Unknown Artist") {
        ""
    } else {
        trimmed
    }
}

fn clean_album(album: &str) -> &str {
    let trimmed = album.trim();
    if trimmed.eq_ignore_ascii_case("Unknown Album") {
        ""
    } else {
        trimmed
    }
}

pub fn search_online_lyrics(
    title: &str,
    artist: &str,
    album: &str,
    duration_ms: u64,
) -> Result<Vec<OnlineLyricResult>, String> {
    let clean_title = title.trim();
    if clean_title.is_empty() {
        return Err("Track title is empty".to_string());
    }

    let artist_str = clean_artist(artist);
    let album_str = clean_album(album);
    let agent = http_agent();

    let mut results = Vec::new();
    let mut seen_ids = HashSet::new();

    // 1. Try exact match via /api/get when artist & duration are known
    if !artist_str.is_empty() && duration_ms > 0 {
        let mut url = format!(
            "https://lrclib.net/api/get?track_name={}&artist_name={}&duration={}",
            urlencoding::encode(clean_title),
            urlencoding::encode(artist_str),
            (duration_ms / 1000)
        );
        if !album_str.is_empty() {
            url.push_str(&format!("&album_name={}", urlencoding::encode(album_str)));
        }
        if let Ok(resp) = agent.get(&url).call() {
            if let Ok(item) = resp.into_json::<LrcLibItem>() {
                if let Some(res) = item_to_result(item) {
                    seen_ids.insert(res.id);
                    results.push(res);
                }
            }
        }
    }

    // 2. Search via /api/search?track_name=...&artist_name=...
    let search_url = if !artist_str.is_empty() {
        format!(
            "https://lrclib.net/api/search?track_name={}&artist_name={}",
            urlencoding::encode(clean_title),
            urlencoding::encode(artist_str)
        )
    } else {
        format!(
            "https://lrclib.net/api/search?q={}",
            urlencoding::encode(clean_title)
        )
    };

    if let Ok(resp) = agent.get(&search_url).call() {
        if let Ok(items) = resp.into_json::<Vec<LrcLibItem>>() {
            for item in items {
                if seen_ids.contains(&item.id) {
                    continue;
                }
                if let Some(res) = item_to_result(item) {
                    seen_ids.insert(res.id);
                    results.push(res);
                }
            }
        }
    }

    // 3. Broader fallback query if nothing found yet
    if results.is_empty() {
        let q = if !artist_str.is_empty() {
            format!("{clean_title} {artist_str}")
        } else {
            clean_title.to_string()
        };
        let fallback_url = format!("https://lrclib.net/api/search?q={}", urlencoding::encode(&q));
        match agent.get(&fallback_url).call() {
            Ok(resp) => {
                if let Ok(items) = resp.into_json::<Vec<LrcLibItem>>() {
                    for item in items {
                        if seen_ids.contains(&item.id) {
                            continue;
                        }
                        if let Some(res) = item_to_result(item) {
                            seen_ids.insert(res.id);
                            results.push(res);
                        }
                    }
                }
            }
            Err(ureq::Error::Transport(e)) => {
                return Err(format!("Network error contacting LRCLIB: {e}"));
            }
            Err(_) => {}
        }
    }

    // Sort results by closest duration when duration is known
    if duration_ms > 0 && results.len() > 1 {
        let target_secs = (duration_ms as f64) / 1000.0;
        results.sort_by(|a, b| {
            let da = (a.duration_secs - target_secs).abs();
            let db = (b.duration_secs - target_secs).abs();
            da.partial_cmp(&db).unwrap_or(std::cmp::Ordering::Equal)
        });
    }

    results.truncate(8);
    Ok(results)
}

fn split_text_chunks(text: &str, max_chars: usize) -> Vec<String> {
    let mut chunks = Vec::new();
    let mut current = String::new();

    for line in text.replace("\r\n", "\n").split('\n') {
        let needed = line.len() + if current.is_empty() { 0 } else { 1 };
        if !current.is_empty() && current.len() + needed > max_chars {
            chunks.push(current);
            current = String::new();
        }
        if !current.is_empty() {
            current.push('\n');
        }
        current.push_str(line);
    }

    if !current.is_empty() {
        chunks.push(current);
    }
    chunks
}

pub fn translate_lyrics(
    text: &str,
    target_lang_code: &str,
) -> Result<TranslateLyricsResult, String> {
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return Err("No lyrics text to translate".to_string());
    }

    let agent = http_agent();
    let chunks = split_text_chunks(trimmed, 1000);
    let mut translated_parts = Vec::with_capacity(chunks.len());
    let mut romanized_parts = Vec::new();
    let mut detected_source = String::new();

    for chunk in chunks {
        let url = format!(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl={}&dt=t&dt=rm&q={}",
            urlencoding::encode(target_lang_code),
            urlencoding::encode(&chunk)
        );

        let resp = agent
            .get(&url)
            .call()
            .map_err(|e| format!("Translation request failed: {e}"))?;

        let json: Value = resp
            .into_json()
            .map_err(|e| format!("Failed to parse translation response: {e}"))?;

        if detected_source.is_empty() {
            if let Some(lang) = json.get(2).and_then(|v| v.as_str()) {
                detected_source = lang.to_string();
            }
        }

        let mut chunk_translated = String::new();
        let mut chunk_romaji = String::new();

        if let Some(segments) = json.get(0).and_then(|v| v.as_array()) {
            for seg in segments {
                if let Some(arr) = seg.as_array() {
                    if let Some(t) = arr.first().and_then(|v| v.as_str()) {
                        chunk_translated.push_str(t);
                    }
                    if let Some(rm) = arr.get(3).and_then(|v| v.as_str()) {
                        if !rm.trim().is_empty() {
                            if !chunk_romaji.is_empty() {
                                chunk_romaji.push('\n');
                            }
                            chunk_romaji.push_str(rm.trim());
                        }
                    }
                }
            }
        }

        translated_parts.push(chunk_translated);
        if !chunk_romaji.is_empty() {
            romanized_parts.push(chunk_romaji);
        }
    }

    let translated_text = translated_parts.join("\n").trim().to_string();
    let romanized_text = if romanized_parts.is_empty() {
        None
    } else {
        Some(romanized_parts.join("\n"))
    };

    Ok(TranslateLyricsResult {
        translated_text,
        romanized_text,
        detected_source_lang: detected_source,
    })
}
