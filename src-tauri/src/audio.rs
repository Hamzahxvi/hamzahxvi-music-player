use std::fs::{self, File};
use std::io::{BufReader, Cursor};
use std::path::Path;
use std::sync::mpsc::{self, Receiver, RecvTimeoutError, Sender};
use std::thread;
use std::time::Duration;

use lofty::file::AudioFile;
use rand::seq::SliceRandom;
use rodio::{Decoder, OutputStream, OutputStreamHandle, Sink, Source};
use tauri::{AppHandle, Emitter};

use crate::models::{PlaybackPosition, PlaybackState, RepeatMode};

const IN_MEMORY_LIMIT_BYTES: u64 = 128 * 1024 * 1024; // 128 MB

pub enum AudioCommand {
    PlayTrack {
        path: String,
        queue: Vec<String>,
    },
    PlayNext(String),
    AddToQueue(String),
    RestoreTrack {
        path: String,
        queue: Vec<String>,
        position_ms: u64,
        volume: f32,
        shuffle: bool,
        repeat_mode: RepeatMode,
    },
    PlayPause,
    Pause,
    Stop,
    Seek(u64),
    Next,
    Previous,
    SetVolume(f32),
    SetShuffle(bool),
    SetRepeat(RepeatMode),
    RenamePath {
        old_path: String,
        new_path: String,
    },
    GetState(Sender<PlaybackState>),
    Shutdown,
}

#[derive(Clone)]
pub struct AudioController {
    tx: Sender<AudioCommand>,
}

impl AudioController {
    pub fn spawn(app: AppHandle) -> Self {
        let (tx, rx) = mpsc::channel();
        thread::Builder::new()
            .name("audio-engine".to_string())
            .spawn(move || run_audio_loop(app, rx))
            .expect("Failed to spawn audio engine thread");
        Self { tx }
    }

    pub fn send(&self, cmd: AudioCommand) -> Result<(), String> {
        self.tx
            .send(cmd)
            .map_err(|e| format!("Audio engine channel closed: {e}"))
    }

    pub fn get_state(&self) -> Result<PlaybackState, String> {
        let (resp_tx, resp_rx) = mpsc::channel();
        self.send(AudioCommand::GetState(resp_tx))?;
        resp_rx
            .recv_timeout(Duration::from_secs(2))
            .map_err(|e| format!("Timed out waiting for audio state: {e}"))
    }
}

struct EngineState {
    _stream: Option<OutputStream>,
    stream_handle: Option<OutputStreamHandle>,
    sink: Option<Sink>,
    current_path: Option<String>,
    queue: Vec<String>,
    play_order: Vec<usize>,
    order_pos: usize,
    is_playing: bool,
    duration_ms: u64,
    pending_position_ms: Option<u64>,
    volume: f32,
    shuffle: bool,
    repeat_mode: RepeatMode,
}

impl EngineState {
    fn new() -> Self {
        let (_stream, stream_handle) = match OutputStream::try_default() {
            Ok((s, h)) => (Some(s), Some(h)),
            Err(_) => (None, None),
        };
        Self {
            _stream,
            stream_handle,
            sink: None,
            current_path: None,
            queue: Vec::new(),
            play_order: Vec::new(),
            order_pos: 0,
            is_playing: false,
            duration_ms: 0,
            pending_position_ms: None,
            volume: 0.85,
            shuffle: false,
            repeat_mode: RepeatMode::Off,
        }
    }

    fn ensure_output(&mut self) -> Result<&OutputStreamHandle, String> {
        if self.stream_handle.is_none() {
            let (s, h) = OutputStream::try_default()
                .map_err(|e| format!("No audio output device available: {e}"))?;
            self._stream = Some(s);
            self.stream_handle = Some(h);
        }
        self.stream_handle
            .as_ref()
            .ok_or_else(|| "Audio output handle unavailable".to_string())
    }

    fn current_pos_ms(&self) -> u64 {
        let pos = if let Some(pending) = self.pending_position_ms {
            pending
        } else {
            self.sink
                .as_ref()
                .map(|s| s.get_pos().as_millis() as u64)
                .unwrap_or(0)
        };
        if self.duration_ms > 0 {
            pos.min(self.duration_ms)
        } else {
            pos
        }
    }

    fn snapshot(&self) -> PlaybackState {
        PlaybackState {
            current_path: self.current_path.clone(),
            is_playing: self.is_playing,
            position_ms: self.current_pos_ms(),
            duration_ms: self.duration_ms,
            volume: self.volume,
            shuffle: self.shuffle,
            repeat_mode: self.repeat_mode,
            queue_len: self.queue.len(),
        }
    }

    fn emit_state(&self, app: &AppHandle) {
        let _ = app.emit("playback-state", self.snapshot());
        crate::taskbar::update_play_state(app, self.is_playing);
    }

    fn emit_position(&self, app: &AppHandle) {
        let _ = app.emit(
            "playback-position",
            PlaybackPosition {
                position_ms: self.current_pos_ms(),
                duration_ms: self.duration_ms,
                is_playing: self.is_playing,
            },
        );
    }

    fn rebuild_order(&mut self, current_queue_idx: Option<usize>) {
        let len = self.queue.len();
        if len == 0 {
            self.play_order.clear();
            self.order_pos = 0;
            return;
        }
        if self.shuffle {
            let mut indices: Vec<usize> = (0..len).collect();
            let mut rng = rand::thread_rng();
            if let Some(cur) = current_queue_idx {
                indices.retain(|&i| i != cur);
                indices.shuffle(&mut rng);
                indices.insert(0, cur);
                self.play_order = indices;
                self.order_pos = 0;
            } else {
                indices.shuffle(&mut rng);
                self.play_order = indices;
                self.order_pos = 0;
            }
        } else {
            self.play_order = (0..len).collect();
            self.order_pos = current_queue_idx.unwrap_or(0).min(len - 1);
        }
    }

    fn load_and_play(&mut self, path: &str, app: &AppHandle) {
        self.load_track(path, true, 0, app);
    }

    fn load_track(&mut self, path: &str, auto_play: bool, seek_ms: u64, app: &AppHandle) {
        if let Some(old_sink) = self.sink.take() {
            old_sink.stop();
        }
        self.pending_position_ms = None;

        let handle = match self.ensure_output() {
            Ok(h) => h.clone(),
            Err(e) => {
                eprintln!("[audio] {e}");
                self.is_playing = false;
                self.emit_state(app);
                return;
            }
        };

        let sink = match Sink::try_new(&handle) {
            Ok(s) => s,
            Err(e) => {
                eprintln!("[audio] Failed to create sink: {e}");
                self.is_playing = false;
                self.emit_state(app);
                return;
            }
        };
        if !auto_play {
            sink.pause();
        }
        sink.set_volume(self.volume);

        let file_path = Path::new(path);
        let file_len = fs::metadata(file_path).map(|m| m.len()).unwrap_or(0);

        let mut detected_duration_ms: Option<u64> = None;
        let load_result: Result<(), String> = if file_len <= IN_MEMORY_LIMIT_BYTES {
            match fs::read(file_path) {
                Ok(bytes) => match Decoder::new(Cursor::new(bytes)) {
                    Ok(source) => {
                        detected_duration_ms =
                            source.total_duration().map(|d| d.as_millis() as u64);
                        sink.append(source);
                        Ok(())
                    }
                    Err(e) => Err(format!("Failed to decode audio file: {e}")),
                },
                Err(e) => Err(format!("Failed to read audio file: {e}")),
            }
        } else {
            match File::open(file_path) {
                Ok(file) => match Decoder::new(BufReader::new(file)) {
                    Ok(source) => {
                        detected_duration_ms =
                            source.total_duration().map(|d| d.as_millis() as u64);
                        sink.append(source);
                        Ok(())
                    }
                    Err(e) => Err(format!("Failed to decode large audio file: {e}")),
                },
                Err(e) => Err(format!("Failed to open large audio file: {e}")),
            }
        };

        if let Err(e) = load_result {
            eprintln!("[audio] Error loading {path}: {e}");
            self.current_path = Some(path.to_string());
            self.is_playing = false;
            self.duration_ms = 0;
            self.emit_state(app);
            return;
        }

        // Fall back to lofty duration if decoder doesn't report total_duration (common for some VBR MP3s)
        let duration_ms = detected_duration_ms.filter(|&d| d > 0).unwrap_or_else(|| {
            lofty::read_from_path(file_path)
                .ok()
                .map(|f| f.properties().duration().as_millis() as u64)
                .unwrap_or(0)
        });

        let clamped_seek = if duration_ms > 0 {
            seek_ms.min(duration_ms.saturating_sub(500))
        } else {
            seek_ms
        };
        if clamped_seek > 0 {
            let _ = sink.try_seek(Duration::from_millis(clamped_seek));
        }

        if auto_play {
            sink.play();
            self.pending_position_ms = None;
        } else {
            sink.pause();
            self.pending_position_ms = if clamped_seek > 0 { Some(clamped_seek) } else { None };
        }
        self.sink = Some(sink);
        self.current_path = Some(path.to_string());
        self.duration_ms = duration_ms;
        self.is_playing = auto_play;
        self.emit_state(app);
    }

    fn advance_next(&mut self, automatic: bool, app: &AppHandle) {
        if self.play_order.is_empty() {
            self.is_playing = false;
            self.emit_state(app);
            return;
        }

        if automatic && self.repeat_mode == RepeatMode::One {
            if let Some(cur) = self.current_path.clone() {
                self.load_and_play(&cur, app);
                return;
            }
        }

        if self.order_pos + 1 < self.play_order.len() {
            self.order_pos += 1;
            let idx = self.play_order[self.order_pos];
            let next_path = self.queue[idx].clone();
            self.load_and_play(&next_path, app);
        } else if self.repeat_mode == RepeatMode::All || (!automatic && self.repeat_mode == RepeatMode::One) {
            if self.shuffle {
                let mut rng = rand::thread_rng();
                self.play_order.shuffle(&mut rng);
            }
            self.order_pos = 0;
            let idx = self.play_order[0];
            let next_path = self.queue[idx].clone();
            self.load_and_play(&next_path, app);
        } else {
            // Reached end of queue with RepeatMode::Off
            if let Some(sink) = self.sink.take() {
                sink.stop();
            }
            self.is_playing = false;
            self.emit_state(app);
        }
    }

    fn go_previous(&mut self, app: &AppHandle) {
        if self.current_pos_ms() > 3000 {
            self.seek_and_play(0, app);
            return;
        }
        if self.play_order.is_empty() {
            return;
        }

        if self.order_pos > 0 {
            self.order_pos -= 1;
            let idx = self.play_order[self.order_pos];
            let prev_path = self.queue[idx].clone();
            self.load_and_play(&prev_path, app);
        } else if self.repeat_mode == RepeatMode::All {
            self.order_pos = self.play_order.len() - 1;
            let idx = self.play_order[self.order_pos];
            let prev_path = self.queue[idx].clone();
            self.load_and_play(&prev_path, app);
        } else {
            self.seek_and_play(0, app);
        }
    }

    /// Seeks to `target_ms` and automatically resumes playback if currently paused.
    fn seek_and_play(&mut self, target_ms: u64, app: &AppHandle) {
        let clamped = if self.duration_ms > 0 {
            target_ms.min(self.duration_ms)
        } else {
            target_ms
        };
        if let Some(ref sink) = self.sink {
            if let Err(e) = sink.try_seek(Duration::from_millis(clamped)) {
                eprintln!("[audio] Seek failed: {e:?}");
            }
            sink.play();
            self.is_playing = true;
            self.pending_position_ms = None;
            self.emit_state(app);
        } else if let Some(cur) = self.current_path.clone() {
            self.load_and_play(&cur, app);
            if clamped > 0 {
                if let Some(ref sink) = self.sink {
                    let _ = sink.try_seek(Duration::from_millis(clamped));
                }
            }
        }
    }

    fn seek(&mut self, target_ms: u64, app: &AppHandle) {
        let clamped = if self.duration_ms > 0 {
            target_ms.min(self.duration_ms)
        } else {
            target_ms
        };
        if let Some(ref sink) = self.sink {
            if let Err(e) = sink.try_seek(Duration::from_millis(clamped)) {
                eprintln!("[audio] Seek failed: {e:?}");
            }
            if !self.is_playing {
                self.pending_position_ms = Some(clamped);
            } else {
                self.pending_position_ms = None;
            }
        } else if let Some(cur) = self.current_path.clone() {
            // If track had finished and user seeks, reload and seek
            self.load_and_play(&cur, app);
            if let Some(ref sink) = self.sink {
                let _ = sink.try_seek(Duration::from_millis(clamped));
            }
        }
        self.emit_state(app);
    }

    fn handle_command(&mut self, cmd: AudioCommand, app: &AppHandle) {
        match cmd {
            AudioCommand::PlayTrack { path, queue } => {
                self.queue = if queue.is_empty() {
                    vec![path.clone()]
                } else {
                    queue
                };
                let idx = self.queue.iter().position(|p| p == &path);
                if idx.is_none() {
                    self.queue.insert(0, path.clone());
                }
                let final_idx = self.queue.iter().position(|p| p == &path);
                self.rebuild_order(final_idx);
                self.load_and_play(&path, app);
            }
            AudioCommand::RestoreTrack {
                path,
                queue,
                position_ms,
                volume,
                shuffle,
                repeat_mode,
            } => {
                if self.current_path.is_some() {
                    return;
                }
                self.volume = volume.clamp(0.0, 1.0);
                self.shuffle = shuffle;
                self.repeat_mode = repeat_mode;
                self.queue = if queue.is_empty() {
                    vec![path.clone()]
                } else {
                    queue
                };
                let idx = self.queue.iter().position(|p| p == &path);
                if idx.is_none() {
                    self.queue.insert(0, path.clone());
                }
                let final_idx = self.queue.iter().position(|p| p == &path);
                self.rebuild_order(final_idx);
                self.load_track(&path, false, position_ms, app);
            }
            AudioCommand::PlayPause => {
                if let Some(ref sink) = self.sink {
                    if sink.empty() {
                        if let Some(cur) = self.current_path.clone() {
                            self.load_and_play(&cur, app);
                        }
                    } else if self.is_playing {
                        sink.pause();
                        self.is_playing = false;
                        self.emit_state(app);
                    } else {
                        if let Some(pending) = self.pending_position_ms.take() {
                            let _ = sink.try_seek(Duration::from_millis(pending));
                        }
                        sink.play();
                        self.is_playing = true;
                        self.emit_state(app);
                    }
                } else if let Some(cur) = self.current_path.clone() {
                    self.load_and_play(&cur, app);
                } else if !self.queue.is_empty() {
                    let first = self.queue[0].clone();
                    self.rebuild_order(Some(0));
                    self.load_and_play(&first, app);
                }
            }
            AudioCommand::Pause => {
                if let Some(ref sink) = self.sink {
                    sink.pause();
                }
                if self.is_playing {
                    self.is_playing = false;
                    self.emit_state(app);
                }
            }
            AudioCommand::Stop => {
                if let Some(sink) = self.sink.take() {
                    sink.stop();
                }
                self.current_path = None;
                self.duration_ms = 0;
                self.pending_position_ms = None;
                self.is_playing = false;
                self.emit_state(app);
            }
            AudioCommand::Seek(ms) => {
                self.seek(ms, app);
            }
            AudioCommand::PlayNext(path) => {
                if self.queue.is_empty() || self.current_path.is_none() {
                    self.queue = vec![path.clone()];
                    self.rebuild_order(Some(0));
                    self.load_and_play(&path, app);
                } else {
                    self.queue.push(path);
                    let new_idx = self.queue.len() - 1;
                    let insert_pos = (self.order_pos + 1).min(self.play_order.len());
                    self.play_order.insert(insert_pos, new_idx);
                    self.emit_state(app);
                }
            }
            AudioCommand::AddToQueue(path) => {
                if self.queue.is_empty() || self.current_path.is_none() {
                    self.queue = vec![path.clone()];
                    self.rebuild_order(Some(0));
                    self.load_and_play(&path, app);
                } else {
                    self.queue.push(path);
                    let new_idx = self.queue.len() - 1;
                    self.play_order.push(new_idx);
                    self.emit_state(app);
                }
            }
            AudioCommand::Next => {
                self.advance_next(false, app);
            }
            AudioCommand::Previous => {
                self.go_previous(app);
            }
            AudioCommand::SetVolume(vol) => {
                self.volume = vol.clamp(0.0, 1.0);
                if let Some(ref sink) = self.sink {
                    sink.set_volume(self.volume);
                }
                self.emit_state(app);
            }
            AudioCommand::SetShuffle(enabled) => {
                if self.shuffle != enabled {
                    self.shuffle = enabled;
                    let cur_idx = self
                        .current_path
                        .as_ref()
                        .and_then(|p| self.queue.iter().position(|q| q == p));
                    self.rebuild_order(cur_idx);
                    self.emit_state(app);
                }
            }
            AudioCommand::SetRepeat(mode) => {
                if self.repeat_mode != mode {
                    self.repeat_mode = mode;
                    self.emit_state(app);
                }
            }
            AudioCommand::RenamePath { old_path, new_path } => {
                let mut changed = false;
                if self.current_path.as_deref() == Some(old_path.as_str()) {
                    self.current_path = Some(new_path.clone());
                    changed = true;
                }
                for item in &mut self.queue {
                    if item == &old_path {
                        *item = new_path.clone();
                        changed = true;
                    }
                }
                if changed {
                    self.emit_state(app);
                }
            }
            AudioCommand::GetState(reply) => {
                let _ = reply.send(self.snapshot());
            }
            AudioCommand::Shutdown => {
                if let Some(sink) = self.sink.take() {
                    sink.stop();
                }
                self.is_playing = false;
            }
        }
    }
}

fn run_audio_loop(app: AppHandle, rx: Receiver<AudioCommand>) {
    let mut engine = EngineState::new();

    loop {
        if engine.is_playing {
            match rx.recv_timeout(Duration::from_millis(250)) {
                Ok(AudioCommand::Shutdown) => {
                    engine.handle_command(AudioCommand::Shutdown, &app);
                    break;
                }
                Ok(cmd) => engine.handle_command(cmd, &app),
                Err(RecvTimeoutError::Timeout) => {
                    let finished = engine.sink.as_ref().map(|s| s.empty()).unwrap_or(true);
                    if finished {
                        engine.advance_next(true, &app);
                    } else {
                        engine.emit_position(&app);
                    }
                }
                Err(RecvTimeoutError::Disconnected) => break,
            }
        } else {
            // Zero CPU usage while paused or idle
            match rx.recv() {
                Ok(AudioCommand::Shutdown) => {
                    engine.handle_command(AudioCommand::Shutdown, &app);
                    break;
                }
                Ok(cmd) => engine.handle_command(cmd, &app),
                Err(_) => break,
            }
        }
    }
}
