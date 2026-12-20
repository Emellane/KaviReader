<div align="center">

# KaviReader

**Native Android client for self-hosted [Kavita](https://www.kavitareader.com/) servers — Manga, Comics, PDF & EPUB**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Navigation 3](https://img.shields.io/badge/Navigation%203-1.0.1-0F172A?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/guide/navigation)
[![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)
[![GitHub stars](https://img.shields.io/github/stars/Emellane/KaviReader?style=for-the-badge&color=1e293b)](https://github.com/Emellane/KaviReader/stargazers)

</div>

---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Architecture & Navigation](#architecture--navigation)
- [Tech Stack & Dependencies](#tech-stack--dependencies)
- [Project Structure](#project-structure)
- [Android Permissions](#android-permissions)
- [Installation & Build](#installation--build)
- [Status & Missing Information](#status--missing-information)
- [Contributing & License](#contributing--license)

---

## Overview

**KaviReader** is a native Android client built with **Jetpack Compose** and **Material 3** for self-hosted **Kavita** digital libraries. Using **AndroidX Navigation 3**, **OkHttp**, **Coil**, **Coroutines**, and **DataStore**, it delivers fast library browsing, multi-format reading (Manga/Comics, PDF, EPUB), and offline chapter downloads.

---

## Features

### Core Capabilities
- **Home & Library Browsing** — Continue reading, recently added items, and per-library browsing (`HomeScreen`, `LibraryScreen`).
- **Series, Collections & Reading Lists** — View series metadata, volumes, chapters, collections, and reading lists (`SeriesDetailScreen`, `CollectionsScreens`).
- **Multi-Format Reader (`ReaderScreen`)**:
  - **Manga & Comics:** `HorizontalPager` and vertical scrolling with pinch-to-zoom and pan gestures.
  - **PDF:** Native `android.graphics.pdf.PdfRenderer`.
  - **EPUB / Books:** Integrated `WebView` reader.
- **Offline Downloads** — Save chapters locally for offline reading (`DownloadsScreen`).
- **Server Auth & Settings** — Self-hosted Kavita server login and preference persistence via DataStore (`LoginScreen`, `SettingsScreen`).

---

## Architecture & Navigation

```mermaid
flowchart TD
    Main["MainActivity.kt"] --> Nav["Navigation.kt (Navigation 3 Backstack)"]
    Nav --> Login["LoginRoute -> LoginScreen"]
    Nav --> Home["HomeRoute -> HomeScreen"]
    Nav --> Library["LibraryRoute -> LibraryScreen"]
    Nav --> Collections["CollectionDetailRoute / ReadingListDetailRoute"]
    Nav --> Series["SeriesDetailRoute -> SeriesDetailScreen"]
    Nav --> Reader["ReaderRoute -> ReaderScreen (Image / PDF / EPUB)"]
    Nav --> Settings["SettingsRoute -> SettingsScreen"]
```

---

## Tech Stack & Dependencies

Verified in `gradle/libs.versions.toml` and `app/build.gradle.kts`:

| Category | Technology / Version |
| :--- | :--- |
| **Language** | Kotlin `2.3.20` (JVM `17`) |
| **UI** | Jetpack Compose (`BOM 2026.03.01`), Material 3, Material Icons Extended |
| **Navigation** | AndroidX Navigation 3 (`1.0.1`), `lifecycle-viewmodel-navigation3` (`2.10.0`) |
| **Networking** | OkHttp `4.12.0` |
| **Serialization** | `kotlinx-serialization-json` `1.8.1` |
| **Image Loading** | Coil Compose `2.7.0` |
| **Persistence** | AndroidX DataStore Preferences `1.1.4` |
| **Concurrency** | Kotlinx Coroutines `1.10.2` |
| **Build & SDK** | AGP `9.0.1`, `minSdk 26`, `targetSdk 36`, `compileSdk 36`, R8 minification enabled for release |

---

## Project Structure

```text
├── .github/workflows/android-build.yml  # CI debug APK workflow
├── gradle/libs.versions.toml            # Version catalog
├── settings.gradle.kts                  # rootProject.name = "KaviReader"
└── app/src/main/
    ├── AndroidManifest.xml              # App permissions & launcher activity
    ├── res/values/strings.xml           # App name ("KaviReader")
    └── kotlin/com/kavita/android/
        ├── MainActivity.kt              # Entry point
        ├── Navigation.kt                # Navigation 3 host
        ├── NavigationKeys.kt            # @Serializable NavKey routes
        └── ui/
            ├── collections/             # CollectionsScreens.kt
            ├── components/              # SeriesCard.kt
            ├── downloads/               # DownloadsScreen.kt
            ├── home/                    # HomeScreen.kt
            ├── library/                 # LibraryScreen.kt
            ├── login/                   # LoginScreen.kt
            ├── reader/                  # ReaderScreen.kt
            ├── series/                  # SeriesDetailScreen.kt
            ├── settings/                # SettingsScreen.kt
            └── theme/                   # Color.kt, Theme.kt, Type.kt
```

---

## Android Permissions

Declared in `app/src/main/AndroidManifest.xml`:

| Permission | Purpose |
| :--- | :--- |
| `android.permission.INTERNET` | Connect to self-hosted Kavita servers and fetch covers/pages |
| `android.permission.ACCESS_NETWORK_STATE` | Detect network connectivity for online/offline behavior |

---

## Installation & Build

### Prerequisites
- **Android Studio** (JDK 17)
- **Android 8.0 (API 26)+** device or emulator
- A running **Kavita** server

### Build Commands

```bash
git clone https://github.com/Emellane/KaviReader.git
cd KaviReader
./gradlew assembleDebug
```

> Release builds (`assembleRelease`) use R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) and currently point to the debug signing config in `app/build.gradle.kts`.

---

## Status & Missing Information

- **Screenshots:** No Android device/emulator screenshots are included yet.
- **Automated Tests:** No unit or instrumentation test files are currently present in `app/src/test` or `app/src/androidTest`.

---

## Contributing & License

Contributions are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) and [good first issues](https://github.com/Emellane/KaviReader/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22).
Licensed under the **MIT License** — see [LICENSE](LICENSE).
