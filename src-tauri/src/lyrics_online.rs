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

const LINE_SEP_QUERY: &str = "\n|||\n";

fn is_lrc_timestamp_tag(inner: &str) -> bool {
    let mut parts = inner.splitn(2, ':');
    let mins = match parts.next() {
        Some(m) if !m.is_empty() && m.len() <= 3 && m.chars().all(|c| c.is_ascii_digit()) => m,
        _ => return false,
    };
    let _ = mins;
    let rest = match parts.next() {
        Some(r) if !r.is_empty() => r,
        _ => return false,
    };
    let mut sec_parts = rest.splitn(2, |c| c == '.' || c == ':');
    let secs = match sec_parts.next() {
        Some(s) if s.len() == 2 && s.chars().all(|c| c.is_ascii_digit()) => s,
        _ => return false,
    };
    let _ = secs;
    match sec_parts.next() {
        None => true,
        Some(frac) => !frac.is_empty() && frac.len() <= 3 && frac.chars().all(|c| c.is_ascii_digit()),
    }
}

fn is_lrc_metadata_line(trimmed: &str) -> bool {
    if !(trimmed.starts_with('[') && trimmed.ends_with(']')) {
        return false;
    }
    let inner = &trimmed[1..trimmed.len() - 1];
    if is_lrc_timestamp_tag(inner) {
        return false;
    }
    if let Some((key, _)) = inner.split_once(':') {
        let k = key.trim().to_ascii_lowercase();
        matches!(
            k.as_str(),
            "ti" | "ar" | "al" | "au" | "by" | "length" | "offset" | "re" | "ve" | "la"
        )
    } else {
        false
    }
}

/// Splits leading LRC timestamps (e.g. `[00:13.92]` or `[00:13.92][01:20.00]`)
/// from the lyric text body, preserving exact timestamps untouched.
pub fn split_lrc_prefix(line: &str) -> (String, String) {
    let trimmed = line.trim();
    if is_lrc_metadata_line(trimmed) {
        return (trimmed.to_string(), String::new());
    }

    let mut rest = trimmed;
    let mut prefix = String::new();
    while rest.starts_with('[') {
        if let Some(end) = rest.find(']') {
            let inner = &rest[1..end];
            if is_lrc_timestamp_tag(inner) {
                prefix.push_str(&rest[..=end]);
                rest = rest[end + 1..].trim_start();
                continue;
            }
        }
        break;
    }

    (prefix, rest.to_string())
}

/// Splits a response string on any delimiter matching 3+ pipe characters with
/// optional whitespace/newlines between them (e.g. `|||`, `| | |`, `\n|||\n`).
pub fn split_pipe_delimited(text: &str) -> Vec<String> {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut parts = Vec::new();
    let mut segment_start = 0usize;
    let mut i = 0usize;

    while i < len {
        if bytes[i] == b'|' {
            let mut j = i;
            let mut pipe_count = 0usize;
            let mut last_pipe_end = i;
            while j < len {
                if bytes[j] == b'|' {
                    pipe_count += 1;
                    j += 1;
                    last_pipe_end = j;
                } else if bytes[j].is_ascii_whitespace() {
                    j += 1;
                } else {
                    break;
                }
            }
            if pipe_count >= 3 {
                parts.push(text[segment_start..i].trim().to_string());
                segment_start = last_pipe_end;
                i = last_pipe_end;
                continue;
            }
        }
        i += 1;
    }

    parts.push(text[segment_start..].trim().to_string());
    parts
}

/// Cleans whitespace/punctuation artifacts from romanized lines and capitalizes
/// the first ASCII letter so every line reads cleanly.
pub fn polish_romaji_line(raw: &str) -> String {
    let collapsed = raw
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .replace(" ?", "?")
        .replace(" !", "!")
        .replace(" ,", ",")
        .replace(" .", ".")
        .replace("( ", "(")
        .replace(" )", ")");

    let mut chars = collapsed.chars();
    match chars.next() {
        Some(first) if first.is_ascii_lowercase() => {
            let mut out = String::with_capacity(collapsed.len());
            out.push(first.to_ascii_uppercase());
            out.push_str(chars.as_str());
            out
        }
        _ => collapsed,
    }
}

pub fn format_line_with_prefix(prefix: &str, body: &str) -> String {
    let clean_body = body.trim();
    if prefix.is_empty() {
        clean_body.to_string()
    } else if clean_body.is_empty() {
        prefix.to_string()
    } else {
        format!("{prefix} {clean_body}")
    }
}

fn query_google_translate(
    agent: &ureq::Agent,
    query: &str,
    target_lang_code: &str,
) -> Result<(String, Option<String>, String), String> {
    let url = format!(
        "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl={}&dt=t&dt=rm&q={}",
        urlencoding::encode(target_lang_code),
        urlencoding::encode(query)
    );

    let resp = agent
        .get(&url)
        .call()
        .map_err(|e| format!("Translation request failed: {e}"))?;

    let json: Value = resp
        .into_json()
        .map_err(|e| format!("Failed to parse translation response: {e}"))?;

    let detected = json
        .get(2)
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_string();

    let mut translated = String::new();
    let mut romaji = String::new();

    if let Some(segments) = json.get(0).and_then(|v| v.as_array()) {
        for seg in segments {
            if let Some(arr) = seg.as_array() {
                if let Some(t) = arr.first().and_then(|v| v.as_str()) {
                    translated.push_str(t);
                }
                if let Some(rm) = arr.get(3).and_then(|v| v.as_str()) {
                    if !rm.trim().is_empty() {
                        if !romaji.is_empty() {
                            romaji.push(' ');
                        }
                        romaji.push_str(rm.trim());
                    }
                }
            }
        }
    }

    let romaji_opt = if romaji.trim().is_empty() {
        None
    } else {
        Some(romaji)
    };

    Ok((translated, romaji_opt, detected))
}

pub fn translate_lyrics(
    text: &str,
    target_lang_code: &str,
) -> Result<TranslateLyricsResult, String> {
    let normalized = text.replace("\r\n", "\n");
    if normalized.trim().is_empty() {
        return Err("No lyrics text to translate".to_string());
    }

    let raw_lines: Vec<&str> = normalized.split('\n').collect();
    let parsed: Vec<(String, String)> = raw_lines.iter().map(|l| split_lrc_prefix(l)).collect();

    // Indices of lines that actually carry translatable lyric text
    let translatable_indices: Vec<usize> = parsed
        .iter()
        .enumerate()
        .filter_map(|(idx, (_, body))| if body.trim().is_empty() { None } else { Some(idx) })
        .collect();

    if translatable_indices.is_empty() {
        return Err("No lyrics text to translate".to_string());
    }

    // Group translatable lines into compact chunks so URL lengths stay safe and
    // Google Translate returns complete `dt=rm` romanization for every chunk.
    let mut chunks: Vec<Vec<usize>> = Vec::new();
    let mut current_chunk: Vec<usize> = Vec::new();
    let mut current_len = 0usize;
    for idx in translatable_indices {
        let line_len = parsed[idx].1.len() + LINE_SEP_QUERY.len();
        if !current_chunk.is_empty() && (current_len + line_len > 700 || current_chunk.len() >= 14) {
            chunks.push(current_chunk);
            current_chunk = Vec::new();
            current_len = 0;
        }
        current_chunk.push(idx);
        current_len += line_len;
    }
    if !current_chunk.is_empty() {
        chunks.push(current_chunk);
    }

    let agent = http_agent();
    let mut translated_bodies: Vec<String> = parsed.iter().map(|(_, b)| b.clone()).collect();
    let mut romanized_bodies: Vec<Option<String>> = vec![None; parsed.len()];
    let mut has_any_romaji = false;
    let mut detected_source = String::new();

    for chunk_indices in chunks {
        let joined = chunk_indices
            .iter()
            .map(|&idx| parsed[idx].1.as_str())
            .collect::<Vec<_>>()
            .join(LINE_SEP_QUERY);

        let (chunk_t, chunk_rm, detected) =
            query_google_translate(&agent, &joined, target_lang_code)?;
        if detected_source.is_empty() && !detected.is_empty() {
            detected_source = detected;
        }

        let t_parts = split_pipe_delimited(&chunk_t);
        let rm_parts = chunk_rm.as_deref().map(split_pipe_delimited);

        let t_matched = t_parts.len() == chunk_indices.len();
        let rm_matched = rm_parts
            .as_ref()
            .map(|p| p.len() == chunk_indices.len())
            .unwrap_or(true);

        if t_matched && rm_matched {
            for (pos, &idx) in chunk_indices.iter().enumerate() {
                translated_bodies[idx] = t_parts[pos].replace('\n', " ").trim().to_string();
                if let Some(ref rm_vec) = rm_parts {
                    let polished = polish_romaji_line(&rm_vec[pos]);
                    if !polished.is_empty() {
                        has_any_romaji = true;
                        romanized_bodies[idx] = Some(polished);
                    }
                }
            }
        } else {
            // Safe fallback: translate line-by-line if a delimiter was unexpectedly altered
            for &idx in &chunk_indices {
                let (line_t, line_rm, _) =
                    query_google_translate(&agent, &parsed[idx].1, target_lang_code)?;
                translated_bodies[idx] = line_t.replace('\n', " ").trim().to_string();
                if let Some(rm) = line_rm {
                    let polished = polish_romaji_line(&rm);
                    if !polished.is_empty() {
                        has_any_romaji = true;
                        romanized_bodies[idx] = Some(polished);
                    }
                }
            }
        }
    }

    let translated_text = parsed
        .iter()
        .enumerate()
        .map(|(idx, (prefix, _))| format_line_with_prefix(prefix, &translated_bodies[idx]))
        .collect::<Vec<_>>()
        .join("\n")
        .trim()
        .to_string();

    let romanized_text = if has_any_romaji {
        Some(
            parsed
                .iter()
                .enumerate()
                .map(|(idx, (prefix, orig_body))| {
                    let body = romanized_bodies[idx]
                        .as_deref()
                        .unwrap_or(orig_body.as_str());
                    format_line_with_prefix(prefix, body)
                })
                .collect::<Vec<_>>()
                .join("\n")
                .trim()
                .to_string(),
        )
    } else {
        None
    };

    Ok(TranslateLyricsResult {
        translated_text,
        romanized_text,
        detected_source_lang: detected_source,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_split_lrc_prefix_preserves_timestamps_and_metadata() {
        assert_eq!(
            split_lrc_prefix("[00:13.92] この空の輝き"),
            ("[00:13.92]".to_string(), "この空の輝き".to_string())
        );
        assert_eq!(
            split_lrc_prefix("[00:18.37]君の胸に届いてる?"),
            ("[00:18.37]".to_string(), "君の胸に届いてる?".to_string())
        );
        assert_eq!(
            split_lrc_prefix("[00:13.92][01:20.00] Chorus line"),
            ("[00:13.92][01:20.00]".to_string(), "Chorus line".to_string())
        );
        assert_eq!(
            split_lrc_prefix("[ar:Eir Aoi]"),
            ("[ar:Eir Aoi]".to_string(), String::new())
        );
        assert_eq!(
            split_lrc_prefix("Plain unsynced line"),
            (String::new(), "Plain unsynced line".to_string())
        );
    }

    #[test]
    fn test_split_pipe_delimited_handles_spaced_pipes_and_newlines() {
        let rm = "Kono sora no kagayaki | | | kimi no mune ni todoi teru? | | | Yumemi teta shirabe";
        assert_eq!(
            split_pipe_delimited(rm),
            vec![
                "Kono sora no kagayaki",
                "kimi no mune ni todoi teru?",
                "Yumemi teta shirabe",
            ]
        );

        let tr = "Line one\n|||\nLine two\n|||\nLine three";
        assert_eq!(
            split_pipe_delimited(tr),
            vec!["Line one", "Line two", "Line three"]
        );
    }

    #[test]
    fn test_polish_romaji_line_capitalizes_and_cleans_spacing() {
        assert_eq!(
            polish_romaji_line("  kimi no   mune ni todoi teru ? "),
            "Kimi no mune ni todoi teru?"
        );
        assert_eq!(
            format_line_with_prefix("[00:18.37]", &polish_romaji_line("kimi no mune ni todoi teru?")),
            "[00:18.37] Kimi no mune ni todoi teru?"
        );
    }
}
