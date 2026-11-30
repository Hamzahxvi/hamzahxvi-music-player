# 🎵 hamzahxvi music player

A clean, lightweight, offline-first music player for **Windows** and **Android** — built for people who want to keep their own music library, read multi-language lyrics side by side, and listen anywhere without subscriptions or cloud accounts.

---

## ✨ What You Can Do

### 🖥️ On Windows
- **Play all your music offline** — supports `MP3`, `FLAC`, `WAV`, `OGG`, and `M4A`, plus your keyboard's play/pause/next/previous media keys.
- **Read & compare lyrics in multiple languages** — save Japanese, Romaji, English, Malay, or any language you want right inside the song file. View them cleanly on the right sidebar, or open **Side-by-Side Lyrics** with **Sync Scroll** so both languages scroll together.
- **Find & translate lyrics automatically** — search lyrics online in one click (via LRCLIB), auto-generate translations or Romaji, or batch-fetch lyrics for multiple songs at once.
- **Edit song info & album covers effortlessly** — update title, artist, album, or paste album art straight from your clipboard with `Ctrl+V` (even for multiple songs at once).
- **Organize your way** — create playlists with custom cover photos and descriptions, drag and drop to reorder folders, playlists, and songs, or sort by **Name**, **Recently Added**, or **Custom Order**.
- **Built-in MP3 Downloader** — type a song name (it automatically filters out Music Videos, Concerts/Live, and Covers and asks you to confirm first) or paste links to download MP3s straight into your library and move them into your folders.

### 📱 On Android (Companion App)
- **True background & lock-screen playback** — lock your screen, switch apps, or use Bluetooth headphones without interruption.
- **Works 100% offline** — even when your Windows PC is turned off, all your songs, album covers, and lyrics stay right on your phone.
- **Multi-language lyrics on the go** — reads the exact same embedded lyrics from your songs, complete with **Single** and **Side-by-Side (Sync Scroll)** views.
- **Matches your Windows library** — sync your favourites, playlists (including playlist cover photos), and custom song order between PC and phone.

---

## 🚀 Getting Started

### Windows
1. Download or clone this project.
2. Double-click **`Start hamzahxvi music player.bat`** (on first run it will build the app automatically and open it).
3. Click **Add Folder** in the sidebar and pick your music folder — you're ready to listen!

### Android (No coding tools needed)
1. Go to the **Actions** tab at the top of this GitHub page.
2. Click the latest green **Build Android APK** run.
3. Scroll down to **Artifacts**, download **`hamzahxvi-music-player-android-apk`**, unzip it, and install `hamzahxvi-music-player-android.apk` on your phone.

---

## 🔄 Syncing Windows ↔ Android (Works Even When One Device Is Off)

Because everything is stored locally on each device, **you never need your PC to be on while listening on your phone** (and vice versa).

1. **Sync your music folders** between your PC and your phone's `Music/` folder using a free local sync app like **[Syncthing](https://syncthing.net/)** (or just copy them via USB / Google Drive / OneDrive).
   - *Tip: Because album art, titles, and multi-language lyrics are saved inside the audio files themselves, they automatically show up on both devices!*
2. **Sync playlists, favourites & custom song order:**
   - **On Windows:** Click **Sync / Backup** → **Export Sync Bundle** and save `hamzahxvi-sync.json` inside your synced music folder.
   - **On Android:** Open the **Sync** tab → tap **Import `hamzahxvi-sync.json`**.
   - Made changes on your phone? Tap **Export** on Android and import that file back into Windows anytime.

---

## 🔒 Privacy & Sharing

- **100% private & offline** — there is no central server, no login, and no shared database.
- If a friend downloads this project from GitHub, **your songs and playlists will never mix with theirs**. Everything stays strictly on each person's own device (stored in `%APPDATA%\com.hamzah.musicplayer` on Windows and private app storage on Android).

---

<details>
<summary>🛠️ For Developers (Build from Source & Tests)</summary>

### Tech Stack
- **Windows:** Tauri v2 (Rust), React 19, TypeScript, Tailwind CSS v4, `rodio` + Symphonia, `lofty`, SQLite (WAL mode)
- **Android (`android/`):** Kotlin, Jetpack Compose, AndroidX Media3 (`ExoPlayer` + `MediaSessionService`)

### Windows Prerequisites
- [Node.js](https://nodejs.org/) (v20+)
- [Rust](https://rustup.rs/) (`cargo`, `rustc`)
- Microsoft Edge WebView2 Runtime (pre-installed on Windows 10/11)

### Commands
```powershell
# Install frontend dependencies
npm install

# Run Windows app in dev mode
npm run tauri dev

# Build standalone optimized Windows executable
npm run tauri -- build --no-bundle

# Run Rust backend unit tests
cargo test --manifest-path src-tauri/Cargo.toml --bin hamzah-music-player
```

### Android CI Build
Every push to `main` touching `android/` runs `.github/workflows/build-android.yml`, which executes `gradle testDebugUnitTest` and `gradle assembleDebug` on GitHub Actions and publishes the installable APK artifact.

</details>
