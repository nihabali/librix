# Third-Party Notices

Librix is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — Copyright (C) 2026 Nihab Ali. See the [LICENSE](LICENSE) file for the full license text.

This project includes and depends on the following open-source fonts and libraries. All third-party trademarks, copyrights, and licenses belong to their respective owners.

---

## Bundled Fonts

All font files are bundled locally in `app/src/main/res/font/`:

| Font | File | License |
| --- | --- | --- |
| **Instrument Serif** | `instrument_serif.ttf` | SIL Open Font License 1.1 (OFL-1.1) |
| **JetBrains Mono** | `jetbrains_mono.ttf` | SIL Open Font License 1.1 (OFL-1.1) |
| **Plus Jakarta Sans** | `plus_jakarta_sans.ttf` | SIL Open Font License 1.1 (OFL-1.1) |

- **Instrument Serif** — Copyright The Instrument Serif Project Authors. Licensed under the [SIL Open Font License, Version 1.1](https://openfontlicense.org/).
- **JetBrains Mono** — Copyright JetBrains s.r.o. Licensed under the [SIL Open Font License, Version 1.1](https://openfontlicense.org/).
- **Plus Jakarta Sans** — Copyright Tokotype & The Plus Jakarta Sans Project Authors. Licensed under the [SIL Open Font License, Version 1.1](https://openfontlicense.org/).

---

## Open-Source Libraries

Versions correspond to `gradle/libs.versions.toml` and `app/build.gradle.kts`:

| Library | Version | Author / Maintainer | License |
| --- | --- | --- | --- |
| **Jetpack Compose** (`compose-bom`, `ui`, `ui-graphics`, `material3`, `material-icons-core`, `material-icons-extended`) | BOM `2026.06.01` | Google / AndroidX | Apache-2.0 |
| **AndroidX Activity Compose** | `1.10.1` | Google / AndroidX | Apache-2.0 |
| **AndroidX Core KTX** | `1.18.0` | Google / AndroidX | Apache-2.0 |
| **AndroidX DataStore Preferences** | `1.1.7` | Google / AndroidX | Apache-2.0 |
| **AndroidX Lifecycle** (`runtime-ktx`, `runtime-compose`, `viewmodel-compose`) | `2.8.7` | Google / AndroidX | Apache-2.0 |
| **AndroidX Media3** (`exoplayer`, `ui`, `session`, `common`, `datasource-okhttp`) | `1.5.1` | Google / AndroidX | Apache-2.0 |
| **libVLC for Android** (`org.videolan.android:libvlc-all`) | `3.7.8` | VideoLAN | LGPL-2.1-or-later |
| **AndroidX Navigation Compose** | `2.8.9` | Google / AndroidX | Apache-2.0 |
| **AndroidX Room** (`runtime`, `ktx`, `compiler`) | `2.7.0` | Google / AndroidX | Apache-2.0 |
| **AndroidX WorkManager** (`work-runtime-ktx`) | `2.10.0` | Google / AndroidX | Apache-2.0 |
| **Coil Compose** | `2.7.0` | Coil Contributors | Apache-2.0 |
| **Kotlinx Coroutines** (`core`, `android`) | `1.10.2` | JetBrains | Apache-2.0 |
| **Moshi** (`moshi-kotlin`, `moshi-kotlin-codegen`) | `1.15.2` | Square, Inc. | Apache-2.0 |
| **OkHttp** | `4.10.0` | Square, Inc. | Apache-2.0 |
| **Retrofit** (`retrofit`, `converter-moshi`) | `2.12.0` | Square, Inc. | Apache-2.0 |

### Test Dependencies (not bundled in release builds)

| Library | Version | License |
| --- | --- | --- |
| **JUnit** | `4.13.2` | EPL-1.0 |
| **AndroidX Test** (`core`, `junit`, `runner`, `espresso-core`) | `1.6.1` / `1.3.0` / `1.6.2` / `3.7.0` | Apache-2.0 |
| **Kotlinx Coroutines Test** | `1.10.2` | Apache-2.0 |
| **Robolectric** | `4.16.1` | MIT |

---

## License Summaries

- **Apache License, Version 2.0**: <https://www.apache.org/licenses/LICENSE-2.0>
- **GNU Lesser General Public License, Version 2.1 or later (libVLC)**: <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> — linked as an unmodified Maven dependency; no VLC source code is copied into Librix.
- **SIL Open Font License, Version 1.1**: <https://openfontlicense.org/>
- **Eclipse Public License, Version 1.0**: <https://www.eclipse.org/legal/epl-v10.html>
- **MIT License**: <https://opensource.org/licenses/MIT>
