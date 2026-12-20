<div align="center">

# KavitaAndroid

**Native Android client for Kavita manga, comics, and ebook servers**

[![Kotlin](https://img.shields.io/badge/Kotlin-JVM%2017-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)
[![GitHub stars](https://img.shields.io/github/stars/Emellane/KavitaAndroid?style=for-the-badge&color=1e293b)](https://github.com/Emellane/KavitaAndroid/stargazers)

</div>

---

## Key Features

- **Home & Library Browsing** — Explore your self-hosted Kavita libraries, recently added titles, and reading progress (`HomeScreen`, `LibraryScreen`).
- **Series & Collections** — Browse series details, volumes/chapters, and curated collections (`SeriesDetailScreen`, `CollectionsScreens`).
- **Built-in Reader** — Native Jetpack Compose reading experience (`ReaderScreen`).
- **Offline Downloads** — Save chapters and volumes locally for offline reading (`DownloadsScreen`).
- **Self-Hosted First** — Connect directly to your own Kavita server (`LoginScreen`, `SettingsScreen`).

---

## Tech Stack

| Component | Details |
| :--- | :--- |
| **Language** | Kotlin (JVM 17) |
| **UI Framework** | Jetpack Compose, Material 3 |
| **Build & SDK** | Gradle (Kotlin DSL), `minSdk 26`, `compileSdk 36` |
| **Serialization** | `kotlinx.serialization` |

---

## Quick Start

1. **Clone the repository**
   ```bash
   git clone https://github.com/Emellane/KavitaAndroid.git
   ```
2. Open the project in **Android Studio**.
3. Let Gradle sync, then run on an emulator or Android 8.0+ (API 26+) device.
4. Enter your self-hosted Kavita server URL in **Settings**.
