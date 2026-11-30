<div align="center">

<img src="src-tauri/icons/128x128.png" alt="hamzahxvi music player" width="84" />

# hamzahxvi music player

**A clean, lightweight, 100% offline music player for Windows & Android**  
Built for keeping your own music library, reading multi-language lyrics side by side, and listening anywhere with no accounts or subscriptions.

<p>
  <img src="https://img.shields.io/badge/Windows-10%20%2F%2011-0F172A?style=flat-square&logo=windows&logoColor=2DD4BF" alt="Windows" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-0F172A?style=flat-square&logo=android&logoColor=2DD4BF" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/100%25-Offline%20%26%20Private-0F172A?style=flat-square&logo=shield&logoColor=2DD4BF" alt="100% Offline & Private" />
  <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/actions/workflows/build-android.yml">
    <img src="https://github.com/Hamzahxvi/hamzahxvi-music-player/actions/workflows/build-android.yml/badge.svg" alt="Build Android APK" />
  </a>
</p>

<br />

<a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-android.apk">
  <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20Download%20Android%20APK-One--Click%20Install-14B8A6?style=for-the-badge&logo=android&logoColor=020617&labelColor=0F172A" alt="Download Android APK" height="44" />
</a>

<sub>Direct download (`hamzahxvi-music-player-android.apk`) · Android 8.0+ · No login or unzipping needed</sub>

</div>

---

## ✨ What You Can Do

### 🖥️ On Windows
- **Play all your music offline** — supports `MP3`, `FLAC`, `WAV`, `OGG`, and `M4A`, plus your keyboard's play/pause/next/previous media keys.
- **Read & compare lyrics in multiple languages** — save Japanese, Romaji, English, Malay, or any language you want right inside the song file. View them cleanly on the right sidebar, or open **Side-by-Side Lyrics** with **Sync Scroll** so both languages scroll together.
- **Find & translate lyrics automatically** — search lyrics online in one click (via LRCLIB), auto-generate translations or Romaji, or batch-fetch lyrics for multiple songs at once.
- **Edit song info & album covers effortlessly** — update title, artist, album, or paste album art straight from your clipboard with `Ctrl+V` (even for multiple songs at once).
- **Organize your way** — create playlists with custom cover photos and descriptions, drag and drop to reorder folders, playlists, and songs, or sort by **Name**, **Recently Added**, or **Custom Order**.
- **Built-in MP3 Downloader** — type a song name (it automatically filters out Music Videos, Concerts/Live, and Covers and asks you to confirm first) or paste links to download MP3s straight into your library and move them into your folders.

### 📱 On Android (Full Companion App)
- **True background & lock-screen playback** — lock your screen, switch apps, or use Bluetooth headphones without interruption.
- **Built-in MP3 Downloader** — type a song name (filters out Music Videos, Concerts/Live, and Covers + asks confirmation) or paste links to download MP3s directly on your phone and move them into folders.
- **Multi-language & online lyrics** — reads embedded lyrics with **Single** and **Side-by-Side (Sync Scroll)** views, plus one-tap **Find Online Lyrics** (LRCLIB).
- **Same organization as Windows** — custom order reordering for songs, folders, and playlists, playlist cover photos & descriptions, `+ Add Music` picker, and hide unwanted system folders in one tap.
- **Built-in 1-Tap Wi-Fi Sync** — sync all your songs, covers, lyrics, playlists, favourites, and custom song order directly from your Windows PC over home Wi-Fi (no extra apps or cables needed — everything saves locally on your phone so it still plays 100% offline when your PC is off).

---

## 🚀 Getting Started

### 📱 Android — One-Click Download

<div align="center">

| Platform | Direct Download | Requirements |
| :---: | :---: | :---: |
| **Android Companion** | <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-android.apk"><img src="https://img.shields.io/badge/Download%20APK-hamzahxvi--music--player-14B8A6?style=for-the-badge&logo=android&logoColor=020617&labelColor=0F172A" alt="Download Android APK" /></a> | Android 8.0+ |

</div>

> [!TIP]
> **How to install on your phone:**
> 1. Tap the **Download APK** button above on your Android phone.
> 2. Open the downloaded **`hamzahxvi-music-player-android.apk`** file and tap **Install** (if Android asks, allow *Install unknown apps* for your browser).
> 3. Grant audio permission so the app can find songs in your phone's `Music/` folder.

### 🖥️ Windows
1. Download or clone this project.
2. Double-click **`Start hamzahxvi music player.bat`** (on first run it will build the app automatically and open it).
3. Click **Add Folder** in the sidebar and pick your music folder — you're ready to listen!

---

## 🔄 Easy Wi-Fi Sync: Windows ↔ Android (No Extra Apps Needed!)

Because everything saves locally on each device, **you never need your PC to be on while listening on your phone** (and vice versa).

1. Connect your PC and phone to the **same home Wi-Fi**.
2. **On Windows:** Click **Sync / Backup** → **Start Wi-Fi Sync** (a 4-digit code will appear).
3. **On Android:** Open the **Sync** tab → tap your PC (found automatically!) → enter the 4-digit code → tap **Sync Now**.

That's it! Your songs, album covers, multi-language lyrics, playlists, favourites, and custom song order copy straight to your phone. Made changes on your phone? Tap **Send Phone Playlists & Favourites to PC** anytime.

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
Every push to `main` touching `android/` runs `.github/workflows/build-android.yml`, which executes `gradle testDebugUnitTest`, compiles `assembleDebug`, and automatically updates the latest GitHub Release APK so the 1-click download button always points to the newest build.

</details>
