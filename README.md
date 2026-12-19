# Librix

A fast, privacy-first, open-source native Android client for the [Internet Archive](https://archive.org), built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**.

Browse, search, read, stream, organize, and download millions of free books, audiobooks, music, movies, software, images, and Wayback Machine web snapshots—with **zero ads** and **zero tracking**.

---

## Features

- **Fast Browsing & Discovery**
  - Parallelized Home feed loading with in-memory + HTTP disk caching for snappy navigation.
  - Instant single-tap toggle between **Grid View** (uniform cards) and **List View**.
  - View-mode-aware shimmer loading skeletons across Home, Explore, Search, and Item Details.
  - Quick 3-dot item menu: Add/Remove Favorites, Add to Collection, Open in Another App, Share Link, Open on Internet Archive.

- **Built-in Readers & Players**
  - **PDF & EPUB Reader** with adjustable font size, line spacing, font family, Light/Sepia/Dark themes, and bookmarks.
  - **Audio Player** with ambient cover art theme, shuffle, repeat, sleep timer, playback speed (`0.5x–2.0x`), Open in Another App, Queue bottom sheet, and swipe-down-to-close mini player.
  - **Video Player** with gesture controls for brightness, volume, and seeking, double-tap ±10s, playback speed, aspect ratio (Fit/Fill/Zoom), subtitle support, rotation lock, and fullscreen.
  - **In-App Image Preview** with pinch-to-zoom, pan, double-tap zoom, share, and download.

- **Advanced Download Manager**
  - Categorized offline library: **Images**, **Videos**, **Audio**, **Books & Docs**, **Archives / ZIP**, **APKs**, and **Other**.
  - Saves files outside the app to **`Downloads/Librix/<Category>`** (or any custom SAF folder you pick).
  - Multi-threaded Range chunk downloads (`1x–4x`), concurrent download queue (`1–5`), configurable auto-retry count and delay, Wi-Fi-only mode, and rich notifications with **Pause / Resume / Cancel**.
  - 3-dot file menu on completed downloads: Open/Play, Open in Another App, Share File, File Details, and Delete.

- **Network & Proxy Support**
  - Built-in **HTTP / HTTPS** and **SOCKS5** proxy configuration (with optional username & password) applied across API requests, thumbnails, and downloads.

- **Deep Customization**
  - Light, Dark, System Default, **Pure Black AMOLED Dark Mode**, Material You Dynamic Color, and **Color Palettes** (including Monochrome and a live **Custom Primary/Secondary Color Palette** builder).
  - **9 Switchable App Launcher Icons** with matching in-app Home logo.
  - Optional **Force High Refresh Rate** mode for 90/120/144Hz displays.

- **Privacy-First Account & Backup**
  - Works fully in **Guest Mode** with local Room collections, favorites, bookmarks, and history.
  - Optional Internet Archive sign-in (Keystore-encrypted session tokens) with profile picture, **Sync Profile**, **Edit Profile**, and tabbed **Favorites / Uploads / Collections / History**.
  - Export and restore your personal library and settings via ZIP backup.

---

## Download & Install

Grab the latest release APK from the **[Releases](https://github.com/nihabali/Librix/releases)** page:

| APK Variant | Recommended For |
|---|---|
| `arm64-v8a` | Most modern Android phones (64-bit ARM) |
| `armeabi-v7a` | Older 32-bit ARM devices |
| `universal` | Works on all supported Android devices |

All releases include a `SHA256SUMS.txt` checksum file to verify integrity.

---

## Building from Source

### Requirements
- Android Studio (latest stable) or JDK 17+
- Android SDK (`minSdk 24`, `targetSdk 37`)

### Build Commands
```bash
# Debug APK
./gradlew :app:assembleDebug

# Run unit tests
./gradlew :app:testDebugUnitTest

# Release APKs with ABI splits (requires keystore environment variables)
./gradlew :app:assembleRelease -PenableAbiSplits=true
```

---

## Project Structure

```text
app/src/main/java/com/example/
├── authentication/   # Keystore-encrypted Internet Archive session auth
├── core/             # Format utils, app icon manager, background permissions, links
├── database/         # Room entities, DAOs & database
├── download/         # WorkManager downloader, multi-thread Range, MediaStore export
├── media/            # Media3 playback controller & background service
├── network/          # OkHttp cache, HTTP/SOCKS5 proxy, Retrofit APIs & parsers
├── repository/       # Parallelized ArchiveRepository, LibraryRepository, BackupRepository
├── settings/         # DataStore preferences
└── ui/               # Jetpack Compose Material 3 screens, ViewModels & themes
```

---

## Permissions Explained

- **Internet / Network State**: Required to browse, stream, and download from `archive.org`.
- **Foreground Service & Wake Lock**: Keeps downloads and audio playback running smoothly in the background.
- **Notifications (`POST_NOTIFICATIONS`)**: Displays download progress with Pause, Resume, and Cancel controls.
- **Battery Optimization Exemption (Optional)**: Helps prevent Android from stopping long background downloads on aggressive OEM battery savers.

---

## Contributing & Support

- **Developer:** [Nihab Ali](https://github.com/nihabali)
- **Source Code:** [github.com/nihabali/Librix](https://github.com/nihabali/Librix)
- **Sponsor:** [GitHub Sponsors](https://github.com/sponsors/nihabali)
- **Buy Me a Coffee:** [buymeacoffee.com/nihabali](https://buymeacoffee.com/nihabali)

Issues, bug reports, and pull requests are welcome!

---

## Disclaimer

Librix is an independent, unofficial client for the [Internet Archive](https://archive.org) and is not affiliated with or endorsed by Internet Archive. All content belongs to its respective uploaders and license holders on `archive.org`.
