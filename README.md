# Sift

**Swipe. Sort. Simplify.**

Sift is a native Android app for cleaning up photos, videos, and device files through a focused swipe-based interface — completely offline, with inline previews and safe deletion confirmation.

![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-black)
![Release](https://img.shields.io/badge/Release-v1.0.0-FF573E)

## Screenshots

| Home (Dark) | Home (Light) | Photo Swipe | Video Preview |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="210" alt="Sift Home Dark" /> | <img src="docs/screenshots/home-light.png" width="210" alt="Sift Home Light" /> | <img src="docs/screenshots/photo-swipe.png" width="210" alt="Photo Swipe Preview" /> | <img src="docs/screenshots/video-preview.png" width="210" alt="Inline Video Playback" /> |

| PDF Preview | DOCX Preview | Duplicate Photos | Settings (Dark) | Settings (Light) |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/file-preview.png" width="180" alt="Multi-page PDF Preview" /> | <img src="docs/screenshots/file-preview-docx.png" width="180" alt="Inline DOCX Preview" /> | <img src="docs/screenshots/duplicates.png" width="180" alt="Duplicate Photos" /> | <img src="docs/screenshots/settings-dark.png" width="180" alt="Settings Dark" /> | <img src="docs/screenshots/settings-light.png" width="180" alt="Settings Light" /> |

## Features

- **Swipe-based photo and video cleanup**: Browse your full accessible gallery or individual albums, swipe left to queue for deletion, swipe right to keep, swipe up for EXIF/media details, or tap for a full-screen preview.
- **Inline video and audio playback**: Videos and audio play directly inside the swipe card via Media3 ExoPlayer with play/pause, seek bar, mute, and replay — no navigation jump or external player required.
- **Unified file cleanup with inline previews**: Swipe through accessible documents, PDFs, audio, code files, and archives using the same Keep/Delete card interface:
  - **PDF**: Multi-page vertically scrollable rendering (`PdfRenderer`) with bounded memory caching and page navigation.
  - **DOCX / ODT**: Offline rendering for headings, bold/italic paragraphs, bordered tables, and embedded images.
  - **TXT & code files**: Readable UTF-8 preview preserving line breaks, with monospace formatting for code.
  - **ZIP archives**: Read-only entry listing with entry sizes and zero automatic extraction.
  - **Other formats**: Small text sniff when readable, otherwise clear metadata and an external Open option.
- **Image pinch-to-zoom**: Pinch (`1x–4x`), pan, and double-tap zoom directly inside photo swipe cards.
- **Duplicate photo detection**: Scans across accessible collections using full-content SHA-256 and perceptual image hashing, grouping every matching copy together (never capped at two) with individual selection, Select all, Keep Preferred, and safe confirmation.
- **Live file size visibility**: Displays the actual stored file size (`B`, `KB`, `MB`, `GB`) for every item inside the swipe card.
- **Natural Undo**: Swiping left or right can be undone with the item smoothly returning from the exact side it exited. Session state persists across app restarts.
- **Light and dark themes**: Icon-only Light/Dark toggle on the main screen, with `System default` available inside Settings.
- **Smooth navigation**: Theme-consistent transitions across the five-tab floating bottom navigation bar, plus double-tap scroll-to-top on Home.
- **Permission-aware access**: Supports full and partial media access on Android 13/14+ and Storage Access Framework (SAF) folder grants for non-media documents.

## How It Works

1. Grant gallery access (and optionally audio access or SAF folder access for Downloads/Documents).
2. Open **Start Swiping**, an album, **Videos**, or **Browse Files → Swipe**.
3. Inspect each item directly inside the card:
   - **Swipe left** (or tap the trash button): Marks media for deletion in **Review Deletions**, or asks for confirmation before deleting an accessible file.
   - **Swipe right** (or tap the check button): Keeps the item untouched and moves to the next one.
   - **Tap Undo**: Brings the previous reversible item back from the direction it exited.
4. For media items, nothing is removed until you open **Review Deletions** and approve Android's system Trash/Delete prompt.

## Tech Stack

- **Language**: Kotlin `2.2.10`
- **UI**: Jetpack Compose (BOM `2026.02.01`), Material 3, Navigation Compose `2.10.2`
- **Architecture**: MVVM with Coroutines & `Flow` (`1.11.0`)
- **Media & Images**: Android MediaStore, Storage Access Framework (`DocumentFile`), Coil 3 (`3.3.0`), Media3 ExoPlayer (`1.11.2`), ExifInterface (`1.4.2`), Android `PdfRenderer`
- **Persistence**: Room (`2.8.5` with KSP `2.3.16`), DataStore Preferences (`1.3.0`)
- **Build**: Gradle Kotlin DSL, Android Gradle Plugin `9.5.3`, Java 17 bytecode (`minSdk 29`, `targetSdk 37`, `compileSdk 37`)
- **Testing**: JUnit 4, Kotlinx Coroutines Test, AndroidX Test / Espresso

## Installation & Building

```bash
git clone https://github.com/hritikraj07/Sift.git
cd Sift
```

Open the project in Android Studio, allow Gradle sync to complete, and run the `app` configuration on an Android 10+ (API 29) device or emulator.

From the command line:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

To export a signed release APK to `release/sift.apk`, configure signing credentials via `keystore.properties` (excluded from Git) or `SIFT_KEYSTORE_*` environment variables and run:

```bash
./gradlew :app:exportReleaseApk
```

## Download

Releases are published on GitHub with the APK asset named **`sift.apk`**:

- [Latest Releases on GitHub](https://github.com/hritikraj07/Sift/releases)

## Permissions & Privacy

Sift is strictly offline and requests **no `INTERNET` permission** and **no broad filesystem access (`MANAGE_EXTERNAL_STORAGE`)**.

Requested permissions:
- `READ_EXTERNAL_STORAGE` (Android 10–12 only, `maxSdkVersion="32"`): Read device photos and videos.
- `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (Android 13+): Read gallery media.
- `READ_MEDIA_AUDIO` (Android 13+): List and preview audio files in the Files tab.
- `READ_MEDIA_VISUAL_USER_SELECTED` (Android 14+): Detect and respect partial gallery access.
- Folder access via Android Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) is user-selected and can be removed at any time in Settings.

All indexing, duplicate hashing, preview rendering, and sorting history stay locally on the device. Media deletions always require explicit user confirmation through Android's system prompts (MediaStore) or Sift's confirmation dialog (SAF).

## Roadmap

- Native preview improvements for richer DOCX layouts (lists, footnotes, embedded tables styling).
- Additional archive listing support beyond ZIP where safe read-only decoders are practical.
- Expanded automated UI/instrumented test coverage across Android 10–17.
- Automated signed releases once repository signing secrets are configured in GitHub Actions.

## License

Sift is licensed under the [MIT License](LICENSE).

Third-party libraries used by Sift (AndroidX, Jetpack Compose, Kotlin, Coil, Media3, Room, DataStore) are distributed under their respective open-source licenses (primarily Apache License 2.0).
