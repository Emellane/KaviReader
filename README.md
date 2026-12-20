# KavitaAndroid

A native Android client for [Kavita](https://www.kavitareader.com/) built with **Kotlin** and **Jetpack Compose**.

## Features

- **Home & Library** — Browse your self-hosted manga, comics, and ebook libraries (`HomeScreen`, `LibraryScreen`).
- **Series & Collections** — Explore series details, chapters/volumes, and curated collections (`SeriesDetailScreen`, `CollectionsScreens`).
- **Built-in Reader** — Native reading experience (`ReaderScreen`).
- **Offline Downloads** — Download content for offline reading (`DownloadsScreen`).
- **Server Configuration** — Connect to any self-hosted Kavita instance (`LoginScreen`, `SettingsScreen`).

## Tech Stack

- **Language:** Kotlin (JVM 17)
- **UI:** Jetpack Compose & Material 3
- **Build System:** Gradle (Kotlin DSL, `minSdk 26`, `targetSdk 36`)
- **Serialization:** `kotlinx.serialization`

## Getting Started

1. Clone the repository:
   ```bash
   git clone https://github.com/Emellane/KavitaAndroid.git
   ```
2. Open the project in **Android Studio**.
3. Sync Gradle and run on an emulator or Android 8.0+ (API 26+) device.
4. Enter your self-hosted Kavita server URL in Settings.
