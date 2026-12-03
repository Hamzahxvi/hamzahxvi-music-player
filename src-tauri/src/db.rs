use std::collections::{HashMap, HashSet};
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::{params, Connection};

use crate::models::{LibrarySnapshot, Playlist, Track};

pub struct Database {
    conn: Connection,
}

fn now_unix_secs() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

fn now_unix_millis() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn table_has_column(conn: &Connection, table: &str, column: &str) -> Result<bool, String> {
    let sql = format!("PRAGMA table_info({table})");
    let mut stmt = conn.prepare(&sql).map_err(|e| e.to_string())?;
    let cols = stmt
        .query_map([], |row| row.get::<_, String>(1))
        .map_err(|e| e.to_string())?;
    for c in cols.filter_map(Result::ok) {
        if c == column {
            return Ok(true);
        }
    }
    Ok(false)
}

impl Database {
    pub fn open(path: &Path) -> Result<Self, String> {
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent).map_err(|e| format!("Failed to create db dir: {e}"))?;
        }
        let conn = Connection::open(path).map_err(|e| format!("Failed to open SQLite db: {e}"))?;
        conn.execute_batch(
            "
            PRAGMA journal_mode = WAL;
            PRAGMA synchronous = NORMAL;
            PRAGMA foreign_keys = ON;

            CREATE TABLE IF NOT EXISTS folders (
                path TEXT PRIMARY KEY,
                added_at INTEGER NOT NULL,
                position INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS tracks (
                path TEXT PRIMARY KEY,
                folder_root TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                genre TEXT NOT NULL DEFAULT '',
                duration_ms INTEGER NOT NULL,
                lyrics TEXT NOT NULL DEFAULT '',
                cover_hash TEXT,
                format TEXT NOT NULL,
                file_size INTEGER NOT NULL,
                modified_ms INTEGER NOT NULL,
                added_at INTEGER NOT NULL DEFAULT 0,
                custom_order INTEGER NOT NULL DEFAULT 0
            );

            CREATE INDEX IF NOT EXISTS idx_tracks_folder ON tracks(folder_root);

            CREATE TABLE IF NOT EXISTS favourites (
                track_path TEXT PRIMARY KEY,
                added_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                cover_hash TEXT,
                created_at INTEGER NOT NULL,
                position INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS playlist_tracks (
                playlist_id INTEGER NOT NULL,
                track_path TEXT NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, track_path),
                FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS app_settings (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );
            ",
        )
        .map_err(|e| format!("Failed to initialize database schema: {e}"))?;

        // Safe migrations for existing databases
        if !table_has_column(&conn, "playlists", "description")? {
            conn.execute(
                "ALTER TABLE playlists ADD COLUMN description TEXT NOT NULL DEFAULT ''",
                [],
            )
            .map_err(|e| format!("Failed to migrate playlists.description: {e}"))?;
        }
        if !table_has_column(&conn, "playlists", "cover_hash")? {
            conn.execute("ALTER TABLE playlists ADD COLUMN cover_hash TEXT", [])
                .map_err(|e| format!("Failed to migrate playlists.cover_hash: {e}"))?;
        }
        if !table_has_column(&conn, "playlists", "position")? {
            conn.execute(
                "ALTER TABLE playlists ADD COLUMN position INTEGER NOT NULL DEFAULT 0",
                [],
            )
            .map_err(|e| format!("Failed to migrate playlists.position: {e}"))?;
            // Initialize existing playlist positions in creation order
            conn.execute_batch(
                "UPDATE playlists SET position = (
                    SELECT COUNT(*) FROM playlists p2
                    WHERE p2.created_at < playlists.created_at
                       OR (p2.created_at = playlists.created_at AND p2.id < playlists.id)
                );",
            )
            .map_err(|e| e.to_string())?;
        }
        if !table_has_column(&conn, "folders", "position")? {
            conn.execute(
                "ALTER TABLE folders ADD COLUMN position INTEGER NOT NULL DEFAULT 0",
                [],
            )
            .map_err(|e| format!("Failed to migrate folders.position: {e}"))?;
            conn.execute_batch(
                "UPDATE folders SET position = (
                    SELECT COUNT(*) FROM folders f2
                    WHERE f2.added_at < folders.added_at
                       OR (f2.added_at = folders.added_at AND f2.path < folders.path)
                );",
            )
            .map_err(|e| e.to_string())?;
        }
        if !table_has_column(&conn, "tracks", "added_at")? {
            conn.execute(
                "ALTER TABLE tracks ADD COLUMN added_at INTEGER NOT NULL DEFAULT 0",
                [],
            )
            .map_err(|e| format!("Failed to migrate tracks.added_at: {e}"))?;
            conn.execute("UPDATE tracks SET added_at = modified_ms WHERE added_at = 0", [])
                .map_err(|e| e.to_string())?;
        }
        if !table_has_column(&conn, "tracks", "custom_order")? {
            conn.execute(
                "ALTER TABLE tracks ADD COLUMN custom_order INTEGER NOT NULL DEFAULT 0",
                [],
            )
            .map_err(|e| format!("Failed to migrate tracks.custom_order: {e}"))?;
            conn.execute_batch(
                "UPDATE tracks SET custom_order = (
                    SELECT COUNT(*) FROM tracks t2
                    WHERE LOWER(t2.artist) < LOWER(tracks.artist)
                       OR (LOWER(t2.artist) = LOWER(tracks.artist) AND LOWER(t2.title) < LOWER(tracks.title))
                       OR (LOWER(t2.artist) = LOWER(tracks.artist) AND LOWER(t2.title) = LOWER(tracks.title) AND t2.path < tracks.path)
                );",
            )
            .map_err(|e| e.to_string())?;
        }

        if !table_has_column(&conn, "tracks", "genre")? {
            conn.execute(
                "ALTER TABLE tracks ADD COLUMN genre TEXT NOT NULL DEFAULT ''",
                [],
            )
            .map_err(|e| format!("Failed to migrate tracks.genre: {e}"))?;
        }

        Ok(Self { conn })
    }

    pub fn get_setting(&self, key: &str) -> Result<Option<String>, String> {
        let mut stmt = self
            .conn
            .prepare("SELECT value FROM app_settings WHERE key = ?1")
            .map_err(|e| e.to_string())?;
        let mut rows = stmt.query(params![key]).map_err(|e| e.to_string())?;
        if let Some(row) = rows.next().map_err(|e| e.to_string())? {
            Ok(Some(row.get(0).map_err(|e| e.to_string())?))
        } else {
            Ok(None)
        }
    }

    pub fn set_setting(&self, key: &str, value: &str) -> Result<(), String> {
        self.conn
            .execute(
                "INSERT INTO app_settings (key, value) VALUES (?1, ?2)
                 ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                params![key, value],
            )
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn delete_track_record(&mut self, path: &str) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        tx.execute("DELETE FROM tracks WHERE path = ?1", params![path])
            .map_err(|e| e.to_string())?;
        tx.execute("DELETE FROM favourites WHERE track_path = ?1", params![path])
            .map_err(|e| e.to_string())?;
        tx.execute(
            "DELETE FROM playlist_tracks WHERE track_path = ?1",
            params![path],
        )
        .map_err(|e| e.to_string())?;
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn move_track_record(
        &mut self,
        old_path: &str,
        new_path: &str,
        new_folder_root: &str,
    ) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        tx.execute(
            "UPDATE tracks SET path = ?1, folder_root = ?2 WHERE path = ?3",
            params![new_path, new_folder_root, old_path],
        )
        .map_err(|e| e.to_string())?;
        tx.execute(
            "UPDATE OR IGNORE favourites SET track_path = ?1 WHERE track_path = ?2",
            params![new_path, old_path],
        )
        .map_err(|e| e.to_string())?;
        tx.execute(
            "DELETE FROM favourites WHERE track_path = ?1 AND ?1 != ?2",
            params![old_path, new_path],
        )
        .map_err(|e| e.to_string())?;
        tx.execute(
            "UPDATE OR IGNORE playlist_tracks SET track_path = ?1 WHERE track_path = ?2",
            params![new_path, old_path],
        )
        .map_err(|e| e.to_string())?;
        tx.execute(
            "DELETE FROM playlist_tracks WHERE track_path = ?1 AND ?1 != ?2",
            params![old_path, new_path],
        )
        .map_err(|e| e.to_string())?;
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn get_folders(&self) -> Result<Vec<String>, String> {
        let mut stmt = self
            .conn
            .prepare("SELECT path FROM folders ORDER BY position ASC, added_at ASC")
            .map_err(|e| e.to_string())?;
        let rows = stmt
            .query_map([], |row| row.get::<_, String>(0))
            .map_err(|e| e.to_string())?;
        let mut folders = Vec::new();
        for row in rows {
            folders.push(row.map_err(|e| e.to_string())?);
        }
        Ok(folders)
    }

    pub fn add_folder(&self, path: &str) -> Result<(), String> {
        let next_pos: i64 = self
            .conn
            .query_row(
                "SELECT COALESCE(MAX(position), -1) + 1 FROM folders",
                [],
                |row| row.get(0),
            )
            .unwrap_or(0);
        self.conn
            .execute(
                "INSERT OR IGNORE INTO folders (path, added_at, position) VALUES (?1, ?2, ?3)",
                params![path, now_unix_secs(), next_pos],
            )
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn reorder_folders(&mut self, paths: &[String]) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare("UPDATE folders SET position = ?1 WHERE path = ?2")
                .map_err(|e| e.to_string())?;
            for (idx, path) in paths.iter().enumerate() {
                stmt.execute(params![idx as i64, path])
                    .map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn reorder_playlists(&mut self, ids: &[i64]) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare("UPDATE playlists SET position = ?1 WHERE id = ?2")
                .map_err(|e| e.to_string())?;
            for (idx, id) in ids.iter().enumerate() {
                stmt.execute(params![idx as i64, id])
                    .map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn reorder_tracks(&mut self, paths: &[String]) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare("UPDATE tracks SET custom_order = ?1 WHERE path = ?2")
                .map_err(|e| e.to_string())?;
            for (idx, path) in paths.iter().enumerate() {
                stmt.execute(params![idx as i64, path])
                    .map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn reorder_playlist_tracks(
        &mut self,
        playlist_id: i64,
        paths: &[String],
    ) -> Result<(), String> {
        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare(
                    "UPDATE playlist_tracks SET position = ?1 WHERE playlist_id = ?2 AND track_path = ?3",
                )
                .map_err(|e| e.to_string())?;
            for (idx, path) in paths.iter().enumerate() {
                stmt.execute(params![idx as i64, playlist_id, path])
                    .map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn remove_folder(&self, path: &str) -> Result<(), String> {
        self.conn
            .execute("DELETE FROM tracks WHERE folder_root = ?1", params![path])
            .map_err(|e| e.to_string())?;
        self.conn
            .execute("DELETE FROM folders WHERE path = ?1", params![path])
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn get_cached_file_stats(&self, folder_root: &str) -> Result<HashMap<String, (u64, u64)>, String> {
        let mut stmt = self
            .conn
            .prepare("SELECT path, modified_ms, file_size FROM tracks WHERE folder_root = ?1")
            .map_err(|e| e.to_string())?;
        let rows = stmt
            .query_map(params![folder_root], |row| {
                Ok((
                    row.get::<_, String>(0)?,
                    row.get::<_, i64>(1)? as u64,
                    row.get::<_, i64>(2)? as u64,
                ))
            })
            .map_err(|e| e.to_string())?;
        let mut map = HashMap::new();
        for r in rows {
            let (path, mtime, size) = r.map_err(|e| e.to_string())?;
            map.insert(path, (mtime, size));
        }
        Ok(map)
    }

    pub fn upsert_tracks(&mut self, tracks: &[Track]) -> Result<(), String> {
        if tracks.is_empty() {
            return Ok(());
        }
        let mut next_order: i64 = self
            .conn
            .query_row(
                "SELECT COALESCE(MAX(custom_order), -1) + 1 FROM tracks",
                [],
                |row| row.get(0),
            )
            .unwrap_or(0);
        let now_ms = now_unix_millis();

        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare(
                    "INSERT INTO tracks (
                        path, folder_root, title, artist, album, genre, duration_ms,
                        lyrics, cover_hash, format, file_size, modified_ms,
                        added_at, custom_order
                    ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14)
                    ON CONFLICT(path) DO UPDATE SET
                        folder_root = excluded.folder_root,
                        title = excluded.title,
                        artist = excluded.artist,
                        album = excluded.album,
                        genre = excluded.genre,
                        duration_ms = excluded.duration_ms,
                        lyrics = excluded.lyrics,
                        cover_hash = excluded.cover_hash,
                        format = excluded.format,
                        file_size = excluded.file_size,
                        modified_ms = excluded.modified_ms",
                )
                .map_err(|e| e.to_string())?;

            for t in tracks {
                let added_at = if t.added_at > 0 {
                    t.added_at as i64
                } else {
                    now_ms
                };
                let order_val = next_order;
                next_order += 1;
                stmt.execute(params![
                    t.path,
                    t.folder_root,
                    t.title,
                    t.artist,
                    t.album,
                    t.genre,
                    t.duration_ms as i64,
                    t.lyrics,
                    t.cover_hash,
                    t.format,
                    t.file_size as i64,
                    t.modified_ms as i64,
                    added_at,
                    order_val,
                ])
                .map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn remove_missing_tracks(
        &mut self,
        folder_root: &str,
        present_paths: &HashSet<String>,
    ) -> Result<(), String> {
        let existing: Vec<String> = {
            let mut stmt = self
                .conn
                .prepare("SELECT path FROM tracks WHERE folder_root = ?1")
                .map_err(|e| e.to_string())?;
            let rows = stmt
                .query_map(params![folder_root], |row| row.get::<_, String>(0))
                .map_err(|e| e.to_string())?;
            rows.filter_map(Result::ok).collect()
        };

        let to_delete: Vec<String> = existing
            .into_iter()
            .filter(|p| !present_paths.contains(p))
            .collect();

        if to_delete.is_empty() {
            return Ok(());
        }

        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare("DELETE FROM tracks WHERE path = ?1")
                .map_err(|e| e.to_string())?;
            for path in &to_delete {
                stmt.execute(params![path]).map_err(|e| e.to_string())?;
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn get_track_folder_root(&self, path: &str) -> Result<Option<String>, String> {
        let mut stmt = self
            .conn
            .prepare("SELECT folder_root FROM tracks WHERE path = ?1")
            .map_err(|e| e.to_string())?;
        let mut rows = stmt.query(params![path]).map_err(|e| e.to_string())?;
        if let Some(row) = rows.next().map_err(|e| e.to_string())? {
            Ok(Some(row.get(0).map_err(|e| e.to_string())?))
        } else {
            Ok(None)
        }
    }

    pub fn is_favourite(&self, path: &str) -> Result<bool, String> {
        let count: i64 = self
            .conn
            .query_row(
                "SELECT COUNT(*) FROM favourites WHERE track_path = ?1",
                params![path],
                |row| row.get(0),
            )
            .map_err(|e| e.to_string())?;
        Ok(count > 0)
    }

    pub fn toggle_favourite(&self, path: &str) -> Result<bool, String> {
        if self.is_favourite(path)? {
            self.conn
                .execute("DELETE FROM favourites WHERE track_path = ?1", params![path])
                .map_err(|e| e.to_string())?;
            Ok(false)
        } else {
            self.conn
                .execute(
                    "INSERT OR IGNORE INTO favourites (track_path, added_at) VALUES (?1, ?2)",
                    params![path, now_unix_secs()],
                )
                .map_err(|e| e.to_string())?;
            Ok(true)
        }
    }

    pub fn create_playlist(&self, name: &str) -> Result<Playlist, String> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err("Playlist name cannot be empty".to_string());
        }
        let created_at = now_unix_secs();
        let next_pos: i64 = self
            .conn
            .query_row(
                "SELECT COALESCE(MAX(position), -1) + 1 FROM playlists",
                [],
                |row| row.get(0),
            )
            .unwrap_or(0);
        self.conn
            .execute(
                "INSERT INTO playlists (name, created_at, position) VALUES (?1, ?2, ?3)",
                params![trimmed, created_at, next_pos],
            )
            .map_err(|e| e.to_string())?;
        let id = self.conn.last_insert_rowid();
        Ok(Playlist {
            id,
            name: trimmed.to_string(),
            description: String::new(),
            cover_hash: None,
            track_paths: Vec::new(),
            created_at,
        })
    }

    pub fn rename_playlist(&self, id: i64, name: &str) -> Result<(), String> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err("Playlist name cannot be empty".to_string());
        }
        self.conn
            .execute(
                "UPDATE playlists SET name = ?1 WHERE id = ?2",
                params![trimmed, id],
            )
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn update_playlist_details(
        &self,
        id: i64,
        name: &str,
        description: &str,
        cover_update: Option<Option<&str>>,
    ) -> Result<Playlist, String> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err("Playlist name cannot be empty".to_string());
        }
        let desc_trimmed = description.trim();

        match cover_update {
            Some(new_cover) => {
                self.conn
                    .execute(
                        "UPDATE playlists SET name = ?1, description = ?2, cover_hash = ?3 WHERE id = ?4",
                        params![trimmed, desc_trimmed, new_cover, id],
                    )
                    .map_err(|e| e.to_string())?;
            }
            None => {
                self.conn
                    .execute(
                        "UPDATE playlists SET name = ?1, description = ?2 WHERE id = ?3",
                        params![trimmed, desc_trimmed, id],
                    )
                    .map_err(|e| e.to_string())?;
            }
        }

        let (pl_name, pl_desc, pl_cover, created_at): (String, String, Option<String>, i64) = self
            .conn
            .query_row(
                "SELECT name, description, cover_hash, created_at FROM playlists WHERE id = ?1",
                params![id],
                |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?, row.get(3)?)),
            )
            .map_err(|e| e.to_string())?;

        let mut pt_stmt = self
            .conn
            .prepare(
                "SELECT track_path FROM playlist_tracks WHERE playlist_id = ?1 ORDER BY position ASC",
            )
            .map_err(|e| e.to_string())?;
        let track_paths = pt_stmt
            .query_map(params![id], |row| row.get::<_, String>(0))
            .map_err(|e| e.to_string())?
            .collect::<Result<Vec<_>, _>>()
            .map_err(|e| e.to_string())?;

        Ok(Playlist {
            id,
            name: pl_name,
            description: pl_desc,
            cover_hash: pl_cover,
            track_paths,
            created_at,
        })
    }

    pub fn delete_playlist(&self, id: i64) -> Result<(), String> {
        self.conn
            .execute("DELETE FROM playlists WHERE id = ?1", params![id])
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn add_tracks_to_playlist(&mut self, playlist_id: i64, paths: &[String]) -> Result<(), String> {
        if paths.is_empty() {
            return Ok(());
        }
        let mut next_pos: i64 = self
            .conn
            .query_row(
                "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?1",
                params![playlist_id],
                |row| row.get(0),
            )
            .map_err(|e| e.to_string())?;

        let tx = self.conn.transaction().map_err(|e| e.to_string())?;
        {
            let mut stmt = tx
                .prepare(
                    "INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_path, position)
                     VALUES (?1, ?2, ?3)",
                )
                .map_err(|e| e.to_string())?;
            for p in paths {
                let changed = stmt
                    .execute(params![playlist_id, p, next_pos])
                    .map_err(|e| e.to_string())?;
                if changed > 0 {
                    next_pos += 1;
                }
            }
        }
        tx.commit().map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn remove_track_from_playlist(&self, playlist_id: i64, path: &str) -> Result<(), String> {
        self.conn
            .execute(
                "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND track_path = ?2",
                params![playlist_id, path],
            )
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn get_library_snapshot(&self) -> Result<LibrarySnapshot, String> {
        let folders = self.get_folders()?;

        let mut stmt = self
            .conn
            .prepare(
                "SELECT t.path, t.folder_root, t.title, t.artist, t.album, t.genre, t.duration_ms,
                        t.lyrics, t.cover_hash, t.format, t.file_size, t.modified_ms,
                        t.added_at, t.custom_order,
                        CASE WHEN f.track_path IS NOT NULL THEN 1 ELSE 0 END as is_fav
                 FROM tracks t
                 LEFT JOIN favourites f ON t.path = f.track_path
                 ORDER BY t.custom_order ASC, LOWER(t.artist) ASC, LOWER(t.title) ASC",
            )
            .map_err(|e| e.to_string())?;

        let tracks = stmt
            .query_map([], |row| {
                let lyrics: String = row.get(7)?;
                let lyric_entries = crate::metadata::parse_lyrics(&lyrics);
                Ok(Track {
                    path: row.get(0)?,
                    folder_root: row.get(1)?,
                    title: row.get(2)?,
                    artist: row.get(3)?,
                    album: row.get(4)?,
                    genre: row.get(5)?,
                    duration_ms: row.get::<_, i64>(6)? as u64,
                    lyrics,
                    lyric_entries,
                    cover_hash: row.get(8)?,
                    format: row.get(9)?,
                    file_size: row.get::<_, i64>(10)? as u64,
                    modified_ms: row.get::<_, i64>(11)? as u64,
                    added_at: row.get::<_, i64>(12)? as u64,
                    custom_order: row.get::<_, i64>(13)?,
                    is_favourite: row.get::<_, i64>(14)? != 0,
                })
            })
            .map_err(|e| e.to_string())?
            .collect::<Result<Vec<_>, _>>()
            .map_err(|e| e.to_string())?;

        let mut pl_stmt = self
            .conn
            .prepare(
                "SELECT id, name, description, cover_hash, created_at FROM playlists ORDER BY position ASC, created_at ASC, id ASC",
            )
            .map_err(|e| e.to_string())?;
        let mut playlists: Vec<Playlist> = pl_stmt
            .query_map([], |row| {
                Ok(Playlist {
                    id: row.get(0)?,
                    name: row.get(1)?,
                    description: row.get(2)?,
                    cover_hash: row.get(3)?,
                    track_paths: Vec::new(),
                    created_at: row.get(4)?,
                })
            })
            .map_err(|e| e.to_string())?
            .collect::<Result<Vec<_>, _>>()
            .map_err(|e| e.to_string())?;

        let mut pt_stmt = self
            .conn
            .prepare(
                "SELECT playlist_id, track_path FROM playlist_tracks ORDER BY playlist_id ASC, position ASC",
            )
            .map_err(|e| e.to_string())?;
        let mut pl_map: HashMap<i64, Vec<String>> = HashMap::new();
        let pt_rows = pt_stmt
            .query_map([], |row| {
                Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?))
            })
            .map_err(|e| e.to_string())?;
        for r in pt_rows {
            let (pid, p) = r.map_err(|e| e.to_string())?;
            pl_map.entry(pid).or_default().push(p);
        }
        for pl in &mut playlists {
            if let Some(paths) = pl_map.remove(&pl.id) {
                pl.track_paths = paths;
            }
        }

        Ok(LibrarySnapshot {
            folders,
            tracks,
            playlists,
        })
    }
}
