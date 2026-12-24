<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/librix_logo_light.png" />
  <source media="(prefers-color-scheme: light)" srcset="docs/images/librix_logo.png" />
  <img src="docs/images/librix_logo.png" width="108" alt="Librix App Logo" />
</picture>

# Librix

**A fast, modern, open-source Android client for the [Internet Archive](https://archive.org)**

*Zero ads • Zero tracking • Material 3 • Offline-first*

<p>
  <a href="https://github.com/nihabali/Librix/stargazers">
    <img src="https://img.shields.io/github/stars/nihabali/Librix?style=for-the-badge&color=F59E0B&logo=github" alt="Star on GitHub" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-22C55E?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0-6366F1?style=for-the-badge" alt="License: GPL-3.0" />
  </a>
</p>

</div>

---

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/01_home.png" width="200" alt="Home" /><br />
      <sub><b>Home</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/02_explore.png" width="200" alt="Explore Archive" /><br />
      <sub><b>Explore Archive</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/03_item_details.png" width="200" alt="Item Details" /><br />
      <sub><b>Item Details</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/04_wayback.png" width="200" alt="Wayback Machine" /><br />
      <sub><b>Wayback Machine</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/05_audio_player.png" width="200" alt="Audio Player" /><br />
      <sub><b>Audio Player</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/06_video_player.png" width="200" alt="Video Player" /><br />
      <sub><b>Video Player</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/07_library.png" width="200" alt="Personal Library" /><br />
      <sub><b>Personal Library</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/screenshots/08_settings.png" width="200" alt="Settings" /><br />
      <sub><b>Settings</b></sub>
    </td>
  </tr>
</table>

---

## Features

- **Discovery & Collections** — Home feed with Top Collections, Explore categories with Grid/List toggle, and Wayback Machine snapshot lookup.
- **Advanced Search** — Filter by field scope (`All`, `Title`, `Creator`, `Subject`, `Identifier`), media type, year range, creator, and public-only items, with independent List/Grid view mode and search history.
- **Fast Item Details** — Compact horizontal peeking Reviews & Comments row with a filterable/sortable bottom sheet (star breakdown, keyword search for 15+ reviews), plus an inline file search bar and full Browse Files bottom sheet with category counts and sorting built to stay smooth even on 1,000–2,000+ file items.
- **Audio Player & Mini Bar** — Persistent floating mini player, dynamic artwork colors, custom buffered seekbar with A–B loop and bookmark markers, horizontal swipe on artwork to skip tracks, locked/reorderable Queue sheet, Sleep Timer, Speed & Pitch controls, Skip Silence, and Audio Boost.
- **Video Player** — ExoPlayer playback routed through OkHttp (honoring auth cookies, Proxy, and Smart DNS), gesture controls (brightness, volume, horizontal seek, pinch-to-zoom, swipe-down to close), double-tap accumulating seek, long-press speed boost, subtitles, audio tracks, PiP, aspect ratio, loop, sleep timer, timestamp bookmarks, audio-only mode, and FileProvider external open.
- **Built-in PDF & EPUB Readers** — Automatic progress resume, bookmarks, notes and text highlights, freehand drawing annotations, reading themes/typefaces/margins, screen dimming, and keep-screen-awake option.
- **Internet Archive Account & Upload** — Sign in with Android Keystore-encrypted session cookies to access authenticated content and upload files to Archive.org directly from Library.
- **Download Manager** — Parallel multi-threaded Range downloads, pause/resume/cancel notifications, live diagnostics sheet, searchable download format picker, and categorized local file management.
- **Local Library & Backup** — Favorites, custom collections, reading/viewing/search history, and Backup & Restore for library data and preferences.
- **Network, Privacy & Settings** — Custom Smart DNS and HTTP/HTTPS/SOCKS5 proxy support, privacy toggles for search/viewing history, separate Stable and Beta release update checking, expressive Material 3 theming (AMOLED dark mode, dynamic colors, custom bundled fonts, 11 selectable launcher icon styles), and safe Reset Settings to Defaults.

---

## Download

1. **Source Code** — Clone the repository or download the ZIP from GitHub, then build locally:
   ```bash
   git clone https://github.com/nihabali/Librix.git
   cd Librix
   ./gradlew assembleDebug
   ```
2. 2. 2. **Obtainium** — [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/nihabali/Librix)

### Build Info
- **Package ID:** `com.librix.archive`
- **Minimum SDK:** Android 7.0 (API 24)
- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3
- **Core Stack:** Media3 ExoPlayer, libVLC (fallback decoder), Room, DataStore, WorkManager, Coil, Retrofit, OkHttp, Moshi

---

## Acknowledgements

Librix relies on the following unmodified open-source media libraries via Gradle/Maven (no source code is copied from them, and `libmpv` is not used):

- **[AndroidX Media3 (ExoPlayer)](https://github.com/androidx/media)** — Apache License 2.0
- **[libVLC for Android (VideoLAN)](https://www.videolan.org/vlc/libvlc.html)** — GNU LGPL v2.1 or later (used as an optional fallback playback engine for legacy video formats)

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the complete list of library and bundled font licenses.

---

## Support

If you find **Librix** useful, you can support ongoing development here:

<p>
  <a href="https://buymeacoffee.com/nihabali">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## Privacy & License

Librix is an independent, unofficial client for the [Internet Archive](https://archive.org). It contains no ads, analytics, or tracking. All content is fetched directly from Internet Archive endpoints under their respective terms of use.

Copyright (C) 2026 **Nihab Ali**.
Released under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for the full license text and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for bundled font and library licenses.
