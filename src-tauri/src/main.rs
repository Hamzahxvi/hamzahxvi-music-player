// Prevents additional console window on Windows in release, DO NOT REMOVE!!
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    hamzah_music_player_lib::run()
}

#[cfg(test)]
mod tests {
    use std::collections::HashMap;
    use std::fs;
    use std::time::{SystemTime, UNIX_EPOCH};

    use hamzah_music_player_lib::db::Database;
    use hamzah_music_player_lib::metadata::{
        parse_lyrics, read_track_metadata, serialize_lyrics, write_track_tags,
    };
    use hamzah_music_player_lib::models::{LyricEntry, TagUpdate, Track};
    use hamzah_music_player_lib::scanner::scan_folder;

    fn unique_temp_dir(name: &str) -> std::path::PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        std::env::temp_dir().join(format!("hamzah_{name}_{nanos}"))
    }

    fn make_minimal_wav(duration_secs: u32) -> Vec<u8> {
        let sample_rate: u32 = 8000;
        let channels: u16 = 1;
        let bits_per_sample: u16 = 16;
        let num_samples = sample_rate * duration_secs;
        let data_size = num_samples * u32::from(channels) * u32::from(bits_per_sample / 8);
        let riff_size = 36 + data_size;

        let mut buf = Vec::with_capacity((44 + data_size) as usize);
        buf.extend_from_slice(b"RIFF");
        buf.extend_from_slice(&riff_size.to_le_bytes());
        buf.extend_from_slice(b"WAVE");
        buf.extend_from_slice(b"fmt ");
        buf.extend_from_slice(&16u32.to_le_bytes());
        buf.extend_from_slice(&1u16.to_le_bytes());
        buf.extend_from_slice(&channels.to_le_bytes());
        buf.extend_from_slice(&sample_rate.to_le_bytes());
        let byte_rate = sample_rate * u32::from(channels) * u32::from(bits_per_sample / 8);
        buf.extend_from_slice(&byte_rate.to_le_bytes());
        let block_align = channels * (bits_per_sample / 8);
        buf.extend_from_slice(&block_align.to_le_bytes());
        buf.extend_from_slice(&bits_per_sample.to_le_bytes());
        buf.extend_from_slice(b"data");
        buf.extend_from_slice(&data_size.to_le_bytes());
        buf.resize(44 + data_size as usize, 0);
        buf
    }

    #[test]
    fn test_multilang_lyrics_roundtrip() {
        let entries = vec![
            LyricEntry {
                language: "Japanese".to_string(),
                content: "光の旋律\n空に響く".to_string(),
            },
            LyricEntry {
                language: "English".to_string(),
                content: "Melody of light\nResonating in the sky".to_string(),
            },
            LyricEntry {
                language: "Romaji".to_string(),
                content: "Hikari no senritsu\nSora ni hibiku".to_string(),
            },
        ];

        let serialized = serialize_lyrics(&entries);
        let parsed = parse_lyrics(&serialized);
        assert_eq!(parsed, entries);

        // Plain legacy lyrics parse as Original
        let legacy = parse_lyrics("Just a plain lyric line");
        assert_eq!(legacy.len(), 1);
        assert_eq!(legacy[0].language, "Original");
        assert_eq!(legacy[0].content, "Just a plain lyric line");

        assert_eq!(
            hamzah_music_player_lib::lyrics_online::detect_lyrics_language("振り向いた風の欄干に\n残された誰かの面影"),
            "Japanese"
        );
        assert_eq!(
            hamzah_music_player_lib::lyrics_online::detect_lyrics_language("Hello world from the melody"),
            "English"
        );
    }

    #[test]
    fn test_song_search_avoids_mv_live_cover() {
        use hamzah_music_player_lib::downloader::should_exclude_candidate;
        let q = "au revoir malice mizer";
        assert!(should_exclude_candidate(
            "MALICE MIZER - Au Revoir (OFFICIAL MUSIC VIDEO)",
            "MALICE MIZER",
            292,
            q
        ));
        assert!(should_exclude_candidate(
            "MALICE MIZER - Au Revoir (LIVE) 4K",
            "MALICE MIZER",
            344,
            q
        ));
        assert!(should_exclude_candidate(
            "Au Revoir - Malice Mizer Acoustic Guitar Cover",
            "CoverGuy",
            280,
            q
        ));
        assert!(should_exclude_candidate(
            "au revoir - malice mizer (nightcore)",
            "ryosakira",
            270,
            q
        ));
        assert!(!should_exclude_candidate(
            "MALICE MIZER「au revoir」",
            "MALICE MIZER",
            292,
            q
        ));
        assert!(!should_exclude_candidate(
            "Never Ending",
            "Kalafina - Topic",
            263,
            "never ending kalafina"
        ));
    }

    #[test]
    fn test_db_persistence_and_move_delete() {
        let dir = unique_temp_dir("db_test");
        let db_path = dir.join("library.db");
        let mut db = Database::open(&db_path).expect("open db");

        db.add_folder("C:\\Music").unwrap();
        db.set_setting("download_folder", "C:\\Music\\Downloads")
            .unwrap();
        assert_eq!(
            db.get_setting("download_folder").unwrap().as_deref(),
            Some("C:\\Music\\Downloads")
        );

        let track = Track {
            path: "C:\\Music\\Downloads\\song.mp3".to_string(),
            folder_root: "C:\\Music\\Downloads".to_string(),
            title: "Test Song".to_string(),
            artist: "Test Artist".to_string(),
            album: "Test Album".to_string(),
            genre: "Pop".to_string(),
            duration_ms: 185_000,
            lyrics: "=== [Japanese] ===\nテスト\n\n=== [English] ===\nTest".to_string(),
            lyric_entries: vec![],
            cover_hash: Some("abc123.jpg".to_string()),
            format: "MP3".to_string(),
            file_size: 4_200_000,
            modified_ms: 1_700_000_000,
            added_at: 1_700_000_000,
            custom_order: 0,
            is_favourite: false,
        };
        db.upsert_tracks(&[track.clone()]).unwrap();

        assert!(db.toggle_favourite(&track.path).unwrap());
        let pl = db.create_playlist("Chill").unwrap();
        db.rename_playlist(pl.id, "Chill Vibes").unwrap();
        let updated_pl = db
            .update_playlist_details(
                pl.id,
                "Chill Vibes",
                "Late night acoustic & Japanese tracks",
                Some(Some("pl_cover.png")),
            )
            .unwrap();
        assert_eq!(updated_pl.description, "Late night acoustic & Japanese tracks");
        assert_eq!(updated_pl.cover_hash.as_deref(), Some("pl_cover.png"));
        db.add_tracks_to_playlist(pl.id, &[track.path.clone()])
            .unwrap();

        // Moving track preserves favourites and playlists
        db.move_track_record(
            &track.path,
            "C:\\Music\\Japanese\\song.mp3",
            "C:\\Music",
        )
        .unwrap();

        let snap = db.get_library_snapshot().unwrap();
        assert_eq!(snap.tracks.len(), 1);
        assert_eq!(snap.tracks[0].path, "C:\\Music\\Japanese\\song.mp3");
        assert!(snap.tracks[0].is_favourite);
        assert_eq!(snap.tracks[0].lyric_entries.len(), 2);
        assert_eq!(snap.playlists[0].track_paths, vec!["C:\\Music\\Japanese\\song.mp3"]);

        db.delete_track_record("C:\\Music\\Japanese\\song.mp3")
            .unwrap();
        let snap2 = db.get_library_snapshot().unwrap();
        assert!(snap2.tracks.is_empty());
        assert!(snap2.playlists[0].track_paths.is_empty());

        // Test folder and playlist reordering
        db.add_folder("C:\\English").unwrap();
        db.add_folder("C:\\Japanese").unwrap();
        db.reorder_folders(&[
            "C:\\Japanese".to_string(),
            "C:\\Music".to_string(),
            "C:\\English".to_string(),
        ])
        .unwrap();
        let pl2 = db.create_playlist("Anime").unwrap();
        db.reorder_playlists(&[pl2.id, pl.id]).unwrap();
        let snap3 = db.get_library_snapshot().unwrap();
        assert_eq!(snap3.folders[0], "C:\\Japanese");
        assert_eq!(snap3.playlists[0].id, pl2.id);

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn test_lofty_read_write_multilang_lyrics() {
        let dir = unique_temp_dir("meta_test");
        let covers = dir.join("covers");
        fs::create_dir_all(&covers).unwrap();
        let wav_path = dir.join("sample.wav");
        fs::write(&wav_path, make_minimal_wav(2)).unwrap();

        let root = dir.to_string_lossy().to_string();
        let update = TagUpdate {
            path: wav_path.to_string_lossy().to_string(),
            title: Some("Hikari no Senritsu".to_string()),
            artist: Some("Kalafina".to_string()),
            album: Some("Red Moon".to_string()),
            genre: Some("J-Pop".to_string()),
            lyrics: None,
            lyric_entries: Some(vec![
                LyricEntry {
                    language: "Japanese".to_string(),
                    content: "光の旋律".to_string(),
                },
                LyricEntry {
                    language: "English".to_string(),
                    content: "Melody of Light".to_string(),
                },
            ]),
            cover_image_path: None,
            cover_image_bytes: Some(vec![
                0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, // PNG signature bytes for tag test
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            ]),
            cover_image_mime: Some("image/png".to_string()),
        };
        let saved = write_track_tags(&update, &root, &covers, true).unwrap();
        assert_eq!(saved.title, "Hikari no Senritsu");
        assert_eq!(saved.lyric_entries.len(), 2);
        assert_eq!(saved.lyric_entries[0].language, "Japanese");
        assert_eq!(saved.lyric_entries[1].language, "English");
        assert!(saved.cover_hash.as_deref().unwrap_or("").ends_with(".png"));

        let reread = read_track_metadata(&wav_path, &root, &covers, true).unwrap();
        assert_eq!(reread.lyric_entries, saved.lyric_entries);

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn test_walkdir_recursive_scan_and_incremental_cache() {
        let dir = unique_temp_dir("scan_test");
        let sub = dir.join("Artist").join("Album");
        let covers = dir.join("covers");
        fs::create_dir_all(&sub).unwrap();
        fs::create_dir_all(&covers).unwrap();

        let wav_path = sub.join("track01.wav");
        fs::write(&wav_path, make_minimal_wav(1)).unwrap();
        fs::write(sub.join("notes.txt"), b"not audio").unwrap();

        let root = dir.to_string_lossy().to_string();
        let first = scan_folder(&root, &HashMap::new(), &covers);
        assert_eq!(first.present_paths.len(), 1);
        assert_eq!(first.updated_tracks.len(), 1);
        assert_eq!(first.updated_tracks[0].title, "track01");

        let mut cache = HashMap::new();
        for t in &first.updated_tracks {
            cache.insert(t.path.clone(), (t.modified_ms, t.file_size));
        }
        let second = scan_folder(&root, &cache, &covers);
        assert_eq!(second.present_paths.len(), 1);
        assert_eq!(second.updated_tracks.len(), 0);

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn test_portable_sync_cross_device_paths() {
        use hamzah_music_player_lib::sync::{
            export_sync_file, import_sync_file, to_portable_key, SYNC_FILENAME,
        };

        assert_eq!(
            to_portable_key(
                "C:\\Users\\beats\\Music\\Japanese\\Never Ending.mp3",
                "C:\\Users\\beats\\Music\\Japanese"
            ),
            "Japanese/Never Ending.mp3"
        );

        let dir = unique_temp_dir("sync_test");
        let covers_a = dir.join("covers_a");
        let covers_b = dir.join("covers_b");
        let sync_dir = dir.join("synced");
        fs::create_dir_all(&covers_a).unwrap();
        fs::create_dir_all(&covers_b).unwrap();

        // Device A (Windows paths)
        let mut db_a = Database::open(&dir.join("a.db")).unwrap();
        db_a.add_folder("C:\\Users\\beats\\Music\\Japanese").unwrap();
        let track_a = Track {
            path: "C:\\Users\\beats\\Music\\Japanese\\Never Ending.mp3".to_string(),
            folder_root: "C:\\Users\\beats\\Music\\Japanese".to_string(),
            title: "Never Ending".to_string(),
            artist: "Kalafina".to_string(),
            album: "After Eden".to_string(),
            genre: "J-Pop".to_string(),
            duration_ms: 263_000,
            lyrics: String::new(),
            lyric_entries: vec![],
            cover_hash: None,
            format: "MP3".to_string(),
            file_size: 8_800_000,
            modified_ms: 1_700_000_000,
            added_at: 1_700_000_000,
            custom_order: 0,
            is_favourite: false,
        };
        db_a.upsert_tracks(&[track_a.clone()]).unwrap();
        db_a.toggle_favourite(&track_a.path).unwrap();
        let pl = db_a.create_playlist("J-Pop").unwrap();
        db_a.update_playlist_details(pl.id, "J-Pop", "Kalafina & Aimer", None)
            .unwrap();
        db_a.add_tracks_to_playlist(pl.id, &[track_a.path.clone()])
            .unwrap();

        let exp = export_sync_file(&db_a, &covers_a, &sync_dir).unwrap();
        assert_eq!(exp.favourites_count, 1);
        assert_eq!(exp.playlists_count, 1);

        // Device B (Android-style paths!)
        let mut db_b = Database::open(&dir.join("b.db")).unwrap();
        db_b.add_folder("/storage/emulated/0/Music/Japanese").unwrap();
        let track_b = Track {
            path: "/storage/emulated/0/Music/Japanese/Never Ending.mp3".to_string(),
            folder_root: "/storage/emulated/0/Music/Japanese".to_string(),
            ..track_a
        };
        db_b.upsert_tracks(&[track_b.clone()]).unwrap();

        let imp = import_sync_file(&mut db_b, &covers_b, &sync_dir.join(SYNC_FILENAME)).unwrap();
        assert_eq!(imp.favourites_restored, 1);
        assert_eq!(imp.playlists_merged, 1);
        assert_eq!(imp.tracks_matched, 1);
        assert_eq!(imp.tracks_unmatched, 0);
        assert!(imp.snapshot.tracks[0].is_favourite);
        assert_eq!(imp.snapshot.playlists[0].name, "J-Pop");
        assert_eq!(imp.snapshot.playlists[0].description, "Kalafina & Aimer");
        assert_eq!(
            imp.snapshot.playlists[0].track_paths,
            vec!["/storage/emulated/0/Music/Japanese/Never Ending.mp3"]
        );

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn test_romaji_lrc_formatting_and_delimiters() {
        use hamzah_music_player_lib::lyrics_online::{
            format_line_with_prefix, polish_romaji_line, split_lrc_prefix, split_pipe_delimited,
        };

        assert_eq!(
            split_lrc_prefix("[00:13.92] この空の輝き"),
            ("[00:13.92]".to_string(), "この空の輝き".to_string())
        );
        assert_eq!(
            split_lrc_prefix("[00:18.37]君の胸に届いてる?"),
            ("[00:18.37]".to_string(), "君の胸に届いてる?".to_string())
        );
        assert_eq!(
            split_lrc_prefix("[ar:Eir Aoi]"),
            ("[ar:Eir Aoi]".to_string(), String::new())
        );

        let rm = "Kono sora no kagayaki | | | kimi no mune ni todoi teru? | | | Yumemi teta shirabe";
        let split = split_pipe_delimited(rm);
        assert_eq!(split.len(), 3);
        assert_eq!(
            format_line_with_prefix("[00:18.37]", &polish_romaji_line(&split[1])),
            "[00:18.37] Kimi no mune ni todoi teru?"
        );
    }
}
