<div align="center">

<img src="public/logo-full.png" alt="hamzahxvi music player" width="160" />

# hamzahxvi music player

**A refined, 100% offline Clear Liquid Glass music player for Windows & Android**  
Real-time backdrop blur & cover-art ambient washes, unified 3-tab `Queue | Lyrics | Details` playback, multi-language `.lrc` lyrics with built-in translation & Romaji, frosted metadata editor, studio-accurate Song Downloader, 3-card Listening Recaps, and 1-tap Wi-Fi sync — with zero accounts or subscriptions.

<p>
  <img src="https://img.shields.io/badge/Windows-v0.6.20-121316?style=flat-square&logo=windows&logoColor=FFFFFF" alt="Windows v0.6.20" />
  <img src="https://img.shields.io/badge/Android-v0.6.20-121316?style=flat-square&logo=android&logoColor=FFFFFF" alt="Android v0.6.20" />
  <img src="https://img.shields.io/badge/100%25-Offline%20%26%20Private-121316?style=flat-square&logo=shield&logoColor=FFFFFF" alt="100% Offline & Private" />
</p>

<br />

<p>
  <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-windows-setup.exe">
    <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20Download%20Windows-One--Click%20Installer-FFFFFF?style=for-the-badge&logo=windows&logoColor=0A0B0E&labelColor=14161C" alt="Download Windows Installer" height="44" />
  </a>
  &nbsp;
  <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-android.apk">
    <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20Download%20Android%20APK-One--Click%20Install-2F5947?style=for-the-badge&logo=android&logoColor=F5F5F2&labelColor=14161C" alt="Download Android APK" height="44" />
  </a>
</p>

<sub>One-click direct downloads · Windows 10/11 (Setup .exe) · Android 8.0+ (APK with in-app updates) · No login or coding needed</sub>

<br /><br />

<img src="docs/previews/windows-home.jpg" alt="hamzahxvi music player v0.6.20 — Windows Clear Liquid Glass Home, Listening Recap & 3-Tab Lyrics Panel" width="100%" />

</div>

---

## ✨ Feature Showcase

### 🫧 Clear Liquid Glass UI Across Windows & Android
A calm, monochrome floating-glass design system engineered for 60 FPS fluidity on both desktop and mobile:
- **Real-Time Backdrop Blur & Specular Rims** — WebView2 `backdrop-filter` floating islands and full-width playback dock on Windows; real-time **Haze** backdrop blur, 2-tier borderless cards, and spring-animated sliding pills on Android.
- **Cover-Art Ambient Washes** — soft dual-bloom ambient gradients derived dynamically from the currently playing album artwork so every floating glass capsule refracts living color.
- **5 Curated Dark Glass Themes** — switch seamlessly between **Clear Liquid Glass**, **Obsidian Glass**, **Midnight Slate**, **Velvet Dusk**, and **Warm Carbon** (plus live transparency, blur, refraction, edge highlight, and corner-radius sliders on Windows).
- **Native Transport Polish** — Windows `ITaskbarList3` hover toolbar controls (Prev / Play-Pause / Next), collapsible covers-only sidebar, frosted cascading context menus, and Media3 lock-screen skip auto-play on Android.

<div align="center">

| Home & Live Haze Dock | Now Playing · Details | Now Playing · Lyrics |
| :---: | :---: | :---: |
| <img src="docs/previews/android-home.jpg" alt="Android Home — Clear Liquid Glass Listening Recap & Haze Dock" width="240" /> | <img src="docs/previews/android-now-playing-details.jpg" alt="Android Now Playing — Details Tab" width="240" /> | <img src="docs/previews/android-now-playing-lyrics.jpg" alt="Android Now Playing — Synced Lyrics Tab" width="240" /> |

</div>

---

### 🎵 Unified 3-Tab `Queue | Lyrics | Details` & Multi-Language `.lrc` Lyrics
- **3-Tab Playback Panel & Now Playing** — switch smoothly between **Queue**, **Lyrics**, and **Details** in both the Windows right sidebar and Android full-screen Now Playing.
- **Live Time-Synced `.lrc` Lyrics** — unboxed bold white active lines with smooth edge fade masks, auto-scrolling, and click/tap-to-seek to any timestamp.
- **Side-by-Side Lyrics, Translation & Romaji** — view two languages side by side with synced scrolling, fetch synced lyrics online via **LRCLIB**, or generate translations and cleaned Romaji directly inside the frosted **Edit Music Details** modal.
- **Seamless Offline Resume** — remembers your last played track, exact timestamp, queue, shuffle, and repeat state across restarts.

<p align="center">
  <img src="docs/previews/windows-now-playing.jpg" alt="Windows Now Playing Modal — Clear Liquid Glass & Time-Synced Lyrics" width="88%" />
</p>

---

### 📊 3-Card Listening Recap & Visual Share Picker
Track your listening habits privately on-device with **Hours & Minutes Listened** (Week / Month), trend sparklines, **Top Genre**, and **#1 Hero + Top Tracks** ranked by listen count. Tap **Share Recap** to preview and export 3 shareable high-resolution cards:
- **My Top Songs** — vertical Top 5 songs poster with cover art and listen counts.
- **My Top Artists** — 2-over-3 collectible artist cards plus a ranked 1–5 list.
- **Summary** — all-in-one poster combining hero artwork, Top Artists, Top Songs, Time Listened, and Top Genre.
- **One-Tap Sharing** — copy or share directly to WhatsApp or save as PNG with a ready-to-post caption.

<div align="center">

| My Top Songs | My Top Artists | Summary |
| :---: | :---: | :---: |
| <img src="docs/previews/recap-top-songs.jpg" alt="Share Listening Recap — My Top Songs" width="240" /> | <img src="docs/previews/recap-top-artists.jpg" alt="Share Listening Recap — My Top Artists" width="240" /> | <img src="docs/previews/recap-summary.jpg" alt="Share Listening Recap — Summary" width="240" /> |

</div>

---

### ⬇️ Built-In Song Downloader & Studio-Accurate Auto-Tagging
- **Clean Song Search (Windows & Android)** — search by song name (automatically filters out MV, Live, Concert, and Cover uploads) or paste a link; saves directly into your public **`Downloads` / `Download`** folder at best audio quality with silent automatic `yt-dlp` updates.
- **Smart Library Search Fallback** — searching for a song that isn't in your library yet suggests searching for it directly in **Song Downloader** with one click.
- **Studio-Accurate Metadata** — automatically matches official **Title, Artist, Album, Genre, and 600×600 square studio cover art** via the iTunes catalog and saves cleanly as `<Title>.mp3`.
- **Automatic File Rename on Title Edit** — rename any song's title and the file on disk automatically renames to match while preserving playlists, favourites, lyrics, and listening history.

---

### 📂 Custom Folders, Interactive Cover Cropper & Frosted Tag Editor
- **Formats Supported** — plays `MP3`, `FLAC`, `WAV`, `OGG`, and `M4A` 100% offline, with automatic library refresh and media-key support.
- **Custom Folders & Playlists** — choose exactly which folders appear in your library, organize playlists with drag-to-reorder **Custom Order**, **Title**, **Artist**, **Album**, **Recently Added**, **Duration**, and **Listen Count** sorting.
- **Interactive Square Cover Cropper** — pick or paste (`Ctrl+V` on Windows) any image for a song or playlist cover and crop cleanly to `640×640`.
- **Full Embedded Tag Editor** — right-click (or hold) any track on Windows, or long-press / tap `...` on Android to edit Title, Artist, Album, Genre, cover art, and multi-language lyrics.

---

### 📱 1-Tap Direct Wi-Fi Sync & Native Android App
Keep your entire offline library in sync across devices over home Wi-Fi — **your PC never needs to stay on while listening on your phone**:
- **Auto-Discovery + Direct IP Fallback** — discovers your PC automatically via LAN UDP beacon & active subnet scan (or enter the PC IP directly), secured with a **4-digit pairing code**.
- **Complete Offline Transfer** — copies audio files, album covers, embedded multi-language lyrics, playlists, favourites, and custom song order directly to Android.
- **True Background & Lock-Screen Playback** — built natively with AndroidX Media3 (`ExoPlayer`) on Android, with in-app update notifications and 1-tap self-updating.

---

## 🚀 Easy 1-Click Downloads

<div align="center">

| Platform | Direct Download | Requirements |
| :---: | :---: | :---: |
| **Windows (Setup .exe)** | <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-windows-setup.exe"><img src="https://img.shields.io/badge/Download%20Setup-Windows%2010%2F11-FFFFFF?style=for-the-badge&logo=windows&logoColor=0A0B0E&labelColor=14161C" alt="Download Windows Setup" /></a> | Windows 10 / 11 (64-bit) |
| **Android (APK)** | <a href="https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-android.apk"><img src="https://img.shields.io/badge/Download%20APK-Android%208.0%2B-2F5947?style=for-the-badge&logo=android&logoColor=F5F5F2&labelColor=14161C" alt="Download Android APK" /></a> | Android 8.0+ (arm64) |

</div>

> [!TIP]
> **Install on Windows:** Click **Download Setup**, double-click `hamzahxvi-music-player-windows-setup.exe`, and click **Install** *(if Windows SmartScreen warns because the app is open-source/unsigned, click **More info → Run anyway**)*. Future updates install in 1 click from **Settings → Check for Updates**.  
> **Install on Android:** Tap **Download APK**, open `hamzahxvi-music-player-android.apk`, and tap **Install**. Future updates notify you and install directly inside the app!

---

## 🔄 How to Sync Over Wi-Fi (Windows ↔ Android)

1. Connect your PC and phone to the **same home Wi-Fi**.
2. **On Windows:** Open **Settings → Sync with another device → Start Wi-Fi Sync** (a 4-digit pairing code and your PC address appear).
3. **On Android:** Open **Settings → Sync with another device** → tap your PC (found automatically, or enter the PC address directly) → enter the 4-digit code → tap **Sync Now**.

---

## 🔒 100% Private & Offline

- No central server, no account login, and no shared cloud database.
- Every song, cover image, lyric, playlist, and listening stat stays strictly on your own device.

---

<details>
<summary>🛠️ For Developers (Build from Source & Automated CI)</summary>

### Tech Stack
- **Windows:** Tauri v2 (Rust), React 19, TypeScript, Tailwind CSS v4, Motion, `rodio` + Symphonia, `lofty`, SQLite (WAL mode)
- **Android (`android/`):** Kotlin, Jetpack Compose, Haze (`dev.chrisbanes.haze`), AndroidX Media3 (`ExoPlayer` + `MediaSessionService`)

### Commands
```powershell
# Install frontend dependencies
npm install

# Run Windows app in dev mode
npm run tauri dev

# Build 1-click Windows NSIS Setup installer
npm run tauri -- build --bundles nsis

# Run Rust backend unit tests
cargo test --manifest-path src-tauri/Cargo.toml --bin hamzah-music-player
```

### Automated CI Releases
- **Windows:** `.github/workflows/build-windows.yml` runs Rust unit tests, builds `hamzahxvi-music-player-windows-setup.exe`, and updates the latest GitHub Release.
- **Android:** `.github/workflows/build-android.yml` runs unit tests, builds the permanently signed `hamzahxvi-music-player-android.apk`, and updates the latest GitHub Release.

</details>
