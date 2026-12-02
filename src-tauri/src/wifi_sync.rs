use std::collections::HashMap;
use std::fs::File;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{IpAddr, TcpListener, TcpStream, UdpSocket};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;

use rand::Rng;
use serde::Serialize;
use tauri::{AppHandle, Emitter, Manager};

use crate::sync::{self, SyncBundle};
use crate::AppState;

pub const WIFI_SYNC_PORT: u16 = 48521;
pub const WIFI_DISCOVERY_PORT: u16 = 48522;

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct WifiSyncStatus {
    pub running: bool,
    pub ip: String,
    pub port: u16,
    pub pin: String,
    pub pc_name: String,
    pub track_count: usize,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct WifiTrackEntry {
    relative_key: String,
    folder_name: String,
    file_name: String,
    size: u64,
    modified_ms: u64,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct WifiManifest {
    pc_name: String,
    tracks: Vec<WifiTrackEntry>,
    bundle: SyncBundle,
}

struct ActiveServer {
    stop_flag: Arc<AtomicBool>,
    ip: String,
    port: u16,
    pin: String,
    pc_name: String,
}

pub struct WifiSyncManager {
    active: Mutex<Option<ActiveServer>>,
}

impl WifiSyncManager {
    pub fn new() -> Self {
        Self {
            active: Mutex::new(None),
        }
    }

    pub fn status(&self, track_count: usize) -> WifiSyncStatus {
        let guard = self.active.lock().unwrap();
        if let Some(ref srv) = *guard {
            WifiSyncStatus {
                running: true,
                ip: srv.ip.clone(),
                port: srv.port,
                pin: srv.pin.clone(),
                pc_name: srv.pc_name.clone(),
                track_count,
            }
        } else {
            WifiSyncStatus {
                running: false,
                ip: detect_lan_ip(),
                port: WIFI_SYNC_PORT,
                pin: String::new(),
                pc_name: detect_pc_name(),
                track_count,
            }
        }
    }

    pub fn start(&self, app: AppHandle, track_count: usize) -> Result<WifiSyncStatus, String> {
        let mut guard = self.active.lock().map_err(|_| "Wi-Fi sync lock poisoned")?;
        if let Some(ref srv) = *guard {
            return Ok(WifiSyncStatus {
                running: true,
                ip: srv.ip.clone(),
                port: srv.port,
                pin: srv.pin.clone(),
                pc_name: srv.pc_name.clone(),
                track_count,
            });
        }

        let listener = TcpListener::bind(("0.0.0.0", WIFI_SYNC_PORT))
            .map_err(|e| format!("Could not start Wi-Fi sync on port {WIFI_SYNC_PORT}: {e}"))?;
        listener
            .set_nonblocking(true)
            .map_err(|e| format!("Failed to configure sync socket: {e}"))?;

        let ip = detect_lan_ip();
        let pc_name = detect_pc_name();
        let pin = format!("{:04}", rand::thread_rng().gen_range(1000..=9999));
        let stop_flag = Arc::new(AtomicBool::new(false));

        // 1. Spawn HTTP listener loop
        {
            let stop_http = Arc::clone(&stop_flag);
            let app_http = app.clone();
            let pin_http = pin.clone();
            let pc_http = pc_name.clone();
            thread::Builder::new()
                .name("wifi-sync-http".to_string())
                .spawn(move || {
                    while !stop_http.load(Ordering::Relaxed) {
                        match listener.accept() {
                            Ok((stream, _addr)) => {
                                let app_c = app_http.clone();
                                let pin_c = pin_http.clone();
                                let pc_c = pc_http.clone();
                                thread::spawn(move || {
                                    let _ = handle_connection(stream, &app_c, &pin_c, &pc_c);
                                });
                            }
                            Err(ref e) if e.kind() == std::io::ErrorKind::WouldBlock => {
                                thread::sleep(Duration::from_millis(80));
                            }
                            Err(_) => {
                                thread::sleep(Duration::from_millis(150));
                            }
                        }
                    }
                })
                .map_err(|e| format!("Failed to start Wi-Fi sync thread: {e}"))?;
        }

        // 2. Spawn UDP LAN discovery beacon bound explicitly to the active LAN interface
        //    so Windows with WSL/Hyper-V/VPN virtual adapters still broadcasts on the real Wi-Fi!
        {
            let stop_udp = Arc::clone(&stop_flag);
            let ip_udp = ip.clone();
            let pc_udp = pc_name.clone();
            let app_udp = app.clone();
            thread::Builder::new()
                .name("wifi-sync-beacon".to_string())
                .spawn(move || {
                    let socket = UdpSocket::bind((ip_udp.as_str(), 0))
                        .or_else(|_| UdpSocket::bind("0.0.0.0:0"));
                    let socket = match socket {
                        Ok(s) => s,
                        Err(_) => return,
                    };
                    let _ = socket.set_broadcast(true);
                    let subnet_broadcast = compute_subnet_broadcast(&ip_udp);

                    while !stop_udp.load(Ordering::Relaxed) {
                        let count = app_udp
                            .try_state::<AppState>()
                            .and_then(|s| s.db.lock().ok().and_then(|d| d.get_library_snapshot().ok()))
                            .map(|snap| snap.tracks.len())
                            .unwrap_or(track_count);
                        let msg = format!(
                            "HAMZAHXVI_SYNC|{ip_udp}|{WIFI_SYNC_PORT}|{pc_udp}|{count}"
                        );
                        if let Some(ref bcast) = subnet_broadcast {
                            let _ = socket.send_to(
                                msg.as_bytes(),
                                (bcast.as_str(), WIFI_DISCOVERY_PORT),
                            );
                        }
                        let _ = socket.send_to(
                            msg.as_bytes(),
                            ("255.255.255.255", WIFI_DISCOVERY_PORT),
                        );
                        for _ in 0..12 {
                            if stop_udp.load(Ordering::Relaxed) {
                                break;
                            }
                            thread::sleep(Duration::from_millis(100));
                        }
                    }
                })
                .ok();
        }

        *guard = Some(ActiveServer {
            stop_flag,
            ip: ip.clone(),
            port: WIFI_SYNC_PORT,
            pin: pin.clone(),
            pc_name: pc_name.clone(),
        });

        Ok(WifiSyncStatus {
            running: true,
            ip,
            port: WIFI_SYNC_PORT,
            pin,
            pc_name,
            track_count,
        })
    }

    pub fn stop(&self) {
        if let Ok(mut guard) = self.active.lock() {
            if let Some(srv) = guard.take() {
                srv.stop_flag.store(true, Ordering::Relaxed);
            }
        }
    }
}

fn compute_subnet_broadcast(ip: &str) -> Option<String> {
    let parts: Vec<&str> = ip.trim().split('.').collect();
    if parts.len() == 4 && parts.iter().all(|p| p.parse::<u8>().is_ok()) {
        Some(format!("{}.{}.{}.255", parts[0], parts[1], parts[2]))
    } else {
        None
    }
}

fn detect_lan_ip() -> String {
    if let Ok(sock) = UdpSocket::bind("0.0.0.0:0") {
        if sock.connect("8.8.8.8:80").is_ok() {
            if let Ok(local) = sock.local_addr() {
                if let IpAddr::V4(v4) = local.ip() {
                    if !v4.is_loopback() {
                        return v4.to_string();
                    }
                }
            }
        }
    }
    "127.0.0.1".to_string()
}

fn detect_pc_name() -> String {
    std::env::var("COMPUTERNAME")
        .or_else(|_| std::env::var("HOSTNAME"))
        .unwrap_or_else(|_| "Windows PC".to_string())
}

fn handle_connection(
    mut stream: TcpStream,
    app: &AppHandle,
    expected_pin: &str,
    pc_name: &str,
) -> Result<(), String> {
    let _ = stream.set_nonblocking(false);
    let _ = stream.set_read_timeout(Some(Duration::from_secs(30)));
    let _ = stream.set_write_timeout(Some(Duration::from_secs(120)));

    let mut reader = BufReader::new(stream.try_clone().map_err(|e| e.to_string())?);
    let mut request_line = String::new();
    if reader.read_line(&mut request_line).map_err(|e| e.to_string())? == 0 {
        return Ok(());
    }

    let parts: Vec<&str> = request_line.trim().split_whitespace().collect();
    if parts.len() < 2 {
        return write_json(&mut stream, "400 Bad Request", r#"{"error":"Bad request"}"#);
    }
    let method = parts[0];
    let target = parts[1];

    let mut headers: HashMap<String, String> = HashMap::new();
    loop {
        let mut line = String::new();
        let n = reader.read_line(&mut line).map_err(|e| e.to_string())?;
        if n == 0 || line == "\r\n" || line == "\n" {
            break;
        }
        if let Some((k, v)) = line.split_once(':') {
            headers.insert(k.trim().to_ascii_lowercase(), v.trim().to_string());
        }
    }

    let (path, query) = match target.split_once('?') {
        Some((p, q)) => (p, q),
        None => (target, ""),
    };

    if method == "GET" && path == "/ping" {
        let count = app
            .try_state::<AppState>()
            .and_then(|s| s.db.lock().ok().and_then(|d| d.get_library_snapshot().ok()))
            .map(|snap| snap.tracks.len())
            .unwrap_or(0);
        let body = serde_json::json!({
            "app": "hamzahxvi",
            "version": 1,
            "pcName": pc_name,
            "trackCount": count
        })
        .to_string();
        return write_json(&mut stream, "200 OK", &body);
    }

    // All other endpoints require valid 4-digit PIN
    let provided_pin = headers.get("x-sync-pin").map(String::as_str).unwrap_or("");
    if provided_pin != expected_pin {
        return write_json(
            &mut stream,
            "401 Unauthorized",
            r#"{"error":"Invalid 4-digit PIN. Check the code shown on your Windows PC."}"#,
        );
    }

    let state = app
        .try_state::<AppState>()
        .ok_or_else(|| "App state unavailable".to_string())?;

    if method == "GET" && path == "/manifest" {
        let (tracks, bundle) = {
            let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
            let snapshot = db.get_library_snapshot()?;
            let bundle = sync::build_sync_bundle(&db, &state.covers_dir)?;
            let mut entries = Vec::with_capacity(snapshot.tracks.len());
            for t in &snapshot.tracks {
                let rel_key = sync::to_portable_key(&t.path, &t.folder_root);
                let folder_name = rel_key
                    .split('/')
                    .next()
                    .filter(|s| !s.is_empty())
                    .unwrap_or("Music")
                    .to_string();
                let file_name = Path::new(&t.path)
                    .file_name()
                    .map(|n| n.to_string_lossy().to_string())
                    .unwrap_or_else(|| rel_key.rsplit('/').next().unwrap_or("song.mp3").to_string());
                entries.push(WifiTrackEntry {
                    relative_key: rel_key,
                    folder_name,
                    file_name,
                    size: t.file_size,
                    modified_ms: t.modified_ms,
                });
            }
            (entries, bundle)
        };

        let manifest = WifiManifest {
            pc_name: pc_name.to_string(),
            tracks,
            bundle,
        };
        let body = serde_json::to_string(&manifest).map_err(|e| e.to_string())?;
        return write_json(&mut stream, "200 OK", &body);
    }

    if method == "GET" && path == "/track" {
        let requested_key = parse_query_param(query, "key").unwrap_or_default();
        if requested_key.is_empty() {
            return write_json(&mut stream, "400 Bad Request", r#"{"error":"Missing key"}"#);
        }

        let local_path: Option<PathBuf> = {
            let db = state.db.lock().map_err(|_| "DB lock poisoned")?;
            let snapshot = db.get_library_snapshot()?;
            let wanted = requested_key.replace('\\', "/").to_ascii_lowercase();
            snapshot
                .tracks
                .iter()
                .find(|t| {
                    sync::to_portable_key(&t.path, &t.folder_root)
                        .replace('\\', "/")
                        .to_ascii_lowercase()
                        == wanted
                })
                .map(|t| PathBuf::from(&t.path))
        };

        let Some(file_path) = local_path else {
            return write_json(&mut stream, "404 Not Found", r#"{"error":"Track not found"}"#);
        };
        let mut file = match File::open(&file_path) {
            Ok(f) => f,
            Err(_) => {
                return write_json(&mut stream, "404 Not Found", r#"{"error":"File unreadable"}"#);
            }
        };
        let file_len = file.metadata().map(|m| m.len()).unwrap_or(0);
        let header = format!(
            "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: {file_len}\r\nConnection: close\r\n\r\n"
        );
        stream
            .write_all(header.as_bytes())
            .map_err(|e| e.to_string())?;

        let mut buf = [0u8; 64 * 1024];
        loop {
            let n = file.read(&mut buf).map_err(|e| e.to_string())?;
            if n == 0 {
                break;
            }
            stream.write_all(&buf[..n]).map_err(|e| e.to_string())?;
        }
        let _ = stream.flush();
        return Ok(());
    }

    if method == "POST" && path == "/push-bundle" {
        let content_len: usize = headers
            .get("content-length")
            .and_then(|v| v.parse().ok())
            .unwrap_or(0);
        if content_len == 0 || content_len > 32 * 1024 * 1024 {
            return write_json(
                &mut stream,
                "400 Bad Request",
                r#"{"error":"Invalid sync payload size"}"#,
            );
        }
        let mut body_bytes = vec![0u8; content_len];
        reader
            .read_exact(&mut body_bytes)
            .map_err(|e| e.to_string())?;
        let raw_json = String::from_utf8(body_bytes).map_err(|e| e.to_string())?;

        let summary = {
            let mut db = state.db.lock().map_err(|_| "DB lock poisoned")?;
            sync::import_sync_bundle_str(&mut db, &state.covers_dir, &raw_json)?
        };

        let _ = app.emit("library-updated", summary.snapshot.clone());

        let resp = serde_json::json!({
            "playlistsMerged": summary.playlists_merged,
            "favouritesRestored": summary.favourites_restored,
            "tracksMatched": summary.tracks_matched,
            "tracksUnmatched": summary.tracks_unmatched
        })
        .to_string();
        return write_json(&mut stream, "200 OK", &resp);
    }

    write_json(&mut stream, "404 Not Found", r#"{"error":"Not found"}"#)
}

fn write_json(stream: &mut TcpStream, status: &str, body: &str) -> Result<(), String> {
    let resp = format!(
        "HTTP/1.1 {status}\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
        body.len()
    );
    stream.write_all(resp.as_bytes()).map_err(|e| e.to_string())?;
    let _ = stream.flush();
    Ok(())
}

fn parse_query_param(query: &str, key: &str) -> Option<String> {
    for pair in query.split('&') {
        let (k, v) = pair.split_once('=')?;
        if k == key {
            return Some(percent_decode(v));
        }
    }
    None
}

fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(hi), Some(lo)) = (hex_val(bytes[i + 1]), hex_val(bytes[i + 2])) {
                out.push((hi << 4) | lo);
                i += 3;
                continue;
            }
        } else if bytes[i] == b'+' {
            out.push(b' ');
            i += 1;
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).to_string()
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}
