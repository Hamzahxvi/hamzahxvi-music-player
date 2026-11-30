# hamzahxvi music player

A lightweight, minimalist, local-first Windows desktop music player built with **Tauri v2 (Rust)** and **React + TypeScript + Tailwind CSS**.

## Features

- **Audio Playback (`rodio` + Symphonia):** Supports `MP3`, `FLAC`, `WAV`, `OGG`, and `M4A` (AAC/ALAC) with play/pause, seek, next/previous, shuffle, repeat (`Off` / `All` / `One`), volume/mute, and Windows global media keys.
- **Embedded Metadata & Album Art (`lofty`):** Edit Title, Artist, Album, Album Art (choose file or paste from clipboard with `Ctrl+V`), and batch-edit multiple tracks directly inside audio files.
- **Multi-Language Lyrics:** Store multiple languages per song (e.g., Japanese, Romaji, English, Malay, or any custom language) directly in embedded audio tags, with a read-only right-hand lyrics panel and a full-screen **Side-by-Side Lyrics Studio** with **Sync Scroll**.
- **Online Lyrics & Translation:** One-click online lyrics search via **LRCLIB**, automatic translation + Romaji generation, and batch auto-fetching for multiple tracks.
- **Playlists & Library Organization:** Custom playlists with cover pictures, descriptions, and in-page **Add Music** picker; drag-and-drop reordering for folders, playlists, and songs; sorting by **Name**, **Recently Added**, and **Custom Order**.
- **Built-in MP3 Downloader (`yt-dlp` + `ffmpeg`):** MP3-only downloader supporting song-name search (with automatic filtering to avoid Music Videos, Concerts/Live, and Covers + confirmation popup) or bulk URLs, auto-refreshing library counts, and quick **Move to...** folder organization.
- **Portable Local-First Sync:** Export/import `hamzahxvi-sync.json` using OS-independent relative paths to sync playlists, favourites, cover pictures, and custom song order across devices (e.g. Windows ↔ Android via Syncthing, Google Drive, or OneDrive) while keeping 100% offline playback.

## Privacy & Local Storage

This app is **100% local-only** with no central server or shared database:
- Your audio files stay in your own music folders on disk.
- Your SQLite database (`library.db`), cached covers, and optional downloader binaries are stored locally in your user AppData directory (`%APPDATA%\com.hamzah.musicplayer`), never inside this repository.

## Development & Building (Windows)

### Prerequisites
- [Node.js](https://nodejs.org/) (v20+)
- [Rust](https://rustup.rs/) toolchain (`cargo`, `rustc`)
- Microsoft Edge WebView2 Runtime (pre-installed on Windows 10/11)

### Commands

```powershell
# Install frontend dependencies
npm install

# Run in development mode
npm run tauri dev

# Build standalone optimized release executable
npm run tauri -- build --no-bundle

# Run Rust backend unit tests
cargo test --manifest-path src-tauri/Cargo.toml --bin hamzah-music-player
```

Or double-click `Start hamzahxvi music player.bat` to build on first launch and start the standalone app.

## Android Companion App (`android/`)

A native **Kotlin + Jetpack Compose + AndroidX Media3 (ExoPlayer + MediaSessionService)** Android companion app lives in `android/`:
- Full **background playback** and **lock-screen / Bluetooth media controls**
- Plays **100% offline** even when your Windows PC is turned off
- Reads your embedded **multi-language lyrics** (`=== [Language] ===`) directly from synced MP3/FLAC/M4A/WAV files with **Single** and **Side-by-Side (Sync Scroll)** views
- Imports/exports the same **`hamzahxvi-sync.json`** file to sync playlists (with cover pictures & descriptions), favourites, and custom track order via Syncthing, Google Drive, or OneDrive

### Downloading the Android APK (No Android Studio Required)
Every push to `main` touching `android/` triggers the **Build Android APK** GitHub Actions workflow (`.github/workflows/build-android.yml`):
1. Open the **Actions** tab on GitHub → select the latest **Build Android APK** run.
2. Download the **`hamzahxvi-music-player-android-apk`** artifact, unzip it, and install `hamzahxvi-music-player-android.apk` on your Android phone.

