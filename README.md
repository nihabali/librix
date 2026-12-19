<div align="center">

<img src="docs/images/librix_logo.png" width="108" alt="Librix App Logo" />

# Librix

**A fast, modern, open-source Android client for the [Internet Archive](https://archive.org)**

*Zero ads • Zero tracking • Material 3 • Offline-first*

<p>
  <a href="https://github.com/nihabali/Librix/releases/latest">
    <img src="https://img.shields.io/badge/Release-Latest%20APK-3B82F6?style=for-the-badge&logo=android&logoColor=white" alt="Latest Release" />
  </a>
  <a href="https://github.com/nihabali/Librix/stargazers">
    <img src="https://img.shields.io/github/stars/nihabali/Librix?style=for-the-badge&color=F59E0B&logo=github" alt="Star on GitHub" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-22C55E?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/License-MIT-6366F1?style=for-the-badge" alt="License" />
</p>

<!-- Update the F-Droid & Obtainium URLs below once published -->
<p>
  <a href="https://github.com/nihabali/Librix/releases/latest">
    <img src="https://img.shields.io/badge/Direct%20APK-GitHub%20Releases-18181B?style=for-the-badge&logo=github&logoColor=white" alt="Download from GitHub Releases" />
  </a>
  <a href="https://f-droid.org/packages/com.librix.archive/">
    <img src="https://img.shields.io/badge/Get%20it%20on-F--Droid-1976D2?style=for-the-badge&logo=f-droid&logoColor=white" alt="Get it on F-Droid" />
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.librix.archive%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fnihabali%2FLibrix%22%7D">
    <img src="https://img.shields.io/badge/Get%20it%20on-Obtainium-7C3AED?style=for-the-badge&logo=android&logoColor=white" alt="Get it on Obtainium" />
  </a>
</p>

</div>

---

## Screenshots

<table align="center">
  <tr>
    <td align="center">
      <img src="docs/images/screenshot_home.jpg" width="250" alt="Librix Home & Floating Bar" /><br />
      <sub><b>Home, Top Collections & Floating Bar</b></sub>
    </td>
    <td align="center">
      <img src="docs/images/screenshot_player.jpg" width="250" alt="Librix Audio Player" /><br />
      <sub><b>Audio Player & Mini Bar</b></sub>
    </td>
    <td align="center">
      <img src="docs/images/screenshot_downloads.jpg" width="250" alt="Librix Download Manager" /><br />
      <sub><b>Categorized Downloads & Diagnostics</b></sub>
    </td>
  </tr>
</table>

---

## Highlights & Features

- **Fast, Smooth Discovery** — Staggered parallel loading, 5-minute memory cache, 24 MB HTTP cache, RGB_565 thumbnail decoding, and smooth 120Hz support.
- **Infinite Top Collections** — Scroll endlessly through Internet Archive's Top Collections right on the Home screen, then filter any collection by **Books/Texts, Audio, Video, Software, Images, or Data**.
- **Floating Material 3 Interface** — Floating pill bottom navigation bar, compact rounded search header, spring micro-animations, AMOLED Pure Black mode, and custom color palettes.
- **Persistent Audio & Modern Video Player** — Floating mini player stays accessible across browsing screens (swipe down to close), redesigned Audio Player with Queue sheet, and sleek buffered Video Player with gesture controls, playback speed, loop, aspect ratio, lock, subtitles, and external app handoff.
- **Built-in Readers** — Read **PDF** and **EPUB** books directly inside Librix with automatic progress resume and in-app **Image Preview**.
- **Multi-Threaded Download Manager** — Parallel Range downloads (1–4 threads), pause/resume/cancel notifications, live diagnostics sheet (speed, ETA, connected threads, range support), auto-retry controls, and categorized export directly to `Downloads/Librix/<Category>` (or your custom folder).
- **Explore & Wayback Machine** — Browse curated archive categories with Grid/List toggle, run advanced Lucene searches, and explore historical web snapshots.
- **Proxy & Privacy** — Dynamic **HTTP/HTTPS** and **SOCKS5** proxy support (with optional authentication) applied across API calls, thumbnails, and background downloads. Zero telemetry, zero analytics, zero ads.
- **Backup & Restore** — Export and restore your local library, favorites, collections, bookmarks, and preferences.

---

## Getting Started

### Download & Install
1. Grab the APK matching your device (`arm64-v8a` for most modern phones, `armeabi-v7a` for older 32-bit devices, or `universal`) from **[GitHub Releases](https://github.com/nihabali/Librix/releases/latest)**.
2. Or install via **Obtainium** or **F-Droid** once the repository listing is live.

> **Maintainer note:** After your first official release, verify or replace the F-Droid badge URL, Obtainium deep link, and Buy Me a Coffee URL below if your repository name or listing ID changes.

### Build from Source
```bash
git clone https://github.com/nihabali/Librix.git
cd Librix
./gradlew assembleDebug
```
- **Package ID:** `com.librix.archive`
- **Minimum SDK:** Android 7.0 (API 24)
- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3
- **Media & Storage:** Media3 ExoPlayer, Room, DataStore, WorkManager, Coil, Retrofit, OkHttp

---

## Support the Developer

If you enjoy using **Librix**, consider starring the repository or buying a coffee to support continued open-source development:

<p>
  <a href="https://github.com/nihabali/Librix">
    <img src="https://img.shields.io/badge/Star%20on-GitHub-18181B?style=for-the-badge&logo=github&logoColor=white" alt="Star on GitHub" />
  </a>
  <a href="https://buymeacoffee.com/nihabali">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## Privacy & License

Librix is an independent, unofficial client for the [Internet Archive](https://archive.org). All content is fetched directly from public Internet Archive APIs under their respective terms of use.

Released under the **MIT License**.
