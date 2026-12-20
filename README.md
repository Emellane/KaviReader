<div align="center">

# KaviReader

**Modern native Android client for self-hosted [Kavita](https://www.kavitareader.com/) servers — Manga, Comics, PDF & EPUB**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Navigation 3](https://img.shields.io/badge/Navigation%203-1.0.1-0F172A?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/guide/navigation)
[![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)
[![GitHub stars](https://img.shields.io/github/stars/Emellane/KaviReader?style=for-the-badge&color=1e293b)](https://github.com/Emellane/KaviReader/stargazers)

</div>

---

## Overview

**KaviReader** is a fast, native Android client built from the ground up with **Jetpack Compose** and **Material 3** for self-hosted **Kavita** media servers. Designed with modern Android architecture (**Navigation 3**, **Coroutines**, **OkHttp**, **Coil**, and **DataStore**), it provides seamless browsing, multi-format reading, and offline library access without web wrappers.

---

## Key Features

- **Home & Library Discovery** — Browse recently added titles, continue reading progress, and explore individual Kavita libraries (`HomeScreen`, `LibraryScreen`).
- **Series, Collections & Reading Lists** — Navigate series metadata, volumes, chapters, curated collections, and reading lists (`SeriesDetailScreen`, `CollectionsScreens`).
- **Multi-Format Built-In Reader** (`ReaderScreen`) — Native reading support tailored to each format:
  - **Manga & Comics:** Smooth `HorizontalPager` and vertical reading with pinch-to-zoom and pan gestures.
  - **PDF:** Native Android `PdfRenderer` integration.
  - **EPUB / Books:** Integrated `WebView` reader with adaptive controls.
- **Offline Downloads** — Download chapters and volumes locally for offline reading anywhere (`DownloadsScreen`).
- **Self-Hosted Authentication & Preferences** — Connect to any HTTP/HTTPS Kavita server and persist preferences with AndroidX DataStore (`LoginScreen`, `SettingsScreen`).

---

## Tech Stack & Libraries

| Category | Technology / Version |
| :--- | :--- |
| **Language** | Kotlin `2.3.20` (JVM 17) |
| **UI & Design** | Jetpack Compose (`BOM 2026.03.01`), Material 3, Material Icons Extended |
| **Navigation** | AndroidX Navigation 3 (`1.0.1`) + `lifecycle-viewmodel-navigation3` (`2.10.0`) |
| **Networking** | OkHttp `4.12.0` |
| **Serialization** | `kotlinx-serialization-json` `1.8.1` |
| **Image Loading** | Coil Compose `2.7.0` |
| **Persistence** | AndroidX DataStore Preferences `1.1.4` |
| **Async / Concurrency** | Kotlinx Coroutines `1.10.2` |
| **Build System** | Android Gradle Plugin `9.0.1` (Kotlin DSL), `minSdk 26`, `compileSdk 36` |

---

## Project Structure

```text
app/src/main/kotlin/com/kavita/android/
├── MainActivity.kt               # Single-activity entry point
├── Navigation.kt                 # Navigation 3 backstack & route host
├── NavigationKeys.kt             # Type-safe @Serializable NavKey routes
└── ui/
    ├── collections/              # Collections & Reading Lists screens
    ├── components/               # Reusable UI components (SeriesCard)
    ├── downloads/                # Offline downloads manager
    ├── home/                     # Home feed & continue reading
    ├── library/                  # Library browser
    ├── login/                    # Server URL & authentication
    ├── reader/                   # Multi-format reader (Manga, PDF, EPUB)
    ├── series/                   # Series, volumes & chapters details
    ├── settings/                 # App & reader preferences
    └── theme/                    # Material 3 Color, Theme & Typography
```

---

## Quick Start

### Prerequisites

- **Android Studio** (Meerkat / Narwhal or newer)
- **JDK 17**
- **Android Device or Emulator** running **Android 8.0 (API 26)** or higher
- A running self-hosted **Kavita** server

### Build & Run

1. **Clone the repository**
   ```bash
   git clone https://github.com/Emellane/KaviReader.git
   cd KaviReader
   ```
2. **Open in Android Studio** and let Gradle sync (`libs.versions.toml` version catalog).
3. **Run via CLI (optional)**
   ```bash
   ./gradlew assembleDebug
   ```
4. Launch the app, enter your **Kavita server URL** and credentials, and start reading.

---

## Contributing

Contributions, bug reports, and feature requests are welcome!
See [CONTRIBUTING.md](CONTRIBUTING.md) and check the [good first issues](https://github.com/Emellane/KaviReader/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) to get started.

---

## License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for details.
