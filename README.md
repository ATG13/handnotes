# Handnotes

A local-only Android gallery for photographed handwritten notes. Take a photo of a note (or
import an existing image), let on-device OCR make it searchable, and browse everything newest
first in a Google Photos-style date-grouped grid. No account, no server, no analytics, no
network permission.

## Features

- **Gallery** — two-column grid grouped by `Today`, `Yesterday` and dates, newest first.
- **Capture & import** — take a photo in the app or import an image; both are stored as plain
  images in a folder you choose.
- **Configurable folder** — pick any folder through the system folder picker (for example
  `Pictures/Handnotes` or a Syncthing folder). Existing images in that folder are indexed too.
- **On-device OCR** — English text recognition with Google ML Kit Text Recognition v2
  (bundled model, works offline). OCR text is editable per note.
- **Search** — case-insensitive, whitespace-token AND search across OCR text, caption and tags.
- **Viewer** — full-screen pinch-to-zoom image, caption/tags/OCR editing, retry OCR, share and
  delete.
- **Look & feel** — Material 3 with Material You dynamic color on Android 12+ and a persisted
  System / Light / Dark selector.

## Privacy

- The manifest declares **no `INTERNET` permission**. No analytics or crash reporting SDKs.
- Images live as plain files in the folder you picked; captions, tags and OCR text live in a
  local Room database.
- Cloud backup and device transfer are disabled for app data.

## Install

Download `handnotes-debug.apk` from the [Releases](../../releases) page and install it on your
Android device (Android 8.0+). Builds are debug-signed.

## Build

Requirements: JDK 21 (Temurin) and Android SDK platform `android-37.2` / build-tools
`37.0.0` (with `ANDROID_HOME` set, or `local.properties` with `sdk.dir`).

```bash
./gradlew :app:assembleDebug
```

Verification gates (what CI runs):

```bash
./gradlew ktlintCheck detekt lint
./gradlew :app:testDebugUnitTest
./gradlew :app:verifyRoborazziDebug
```

## Tech

- Kotlin, Jetpack Compose (Material 3), Gradle KTS, Hilt, Coroutines/Flow, KSP.
- Room (local index), DataStore (preferences), Storage Access Framework (folder access),
  CameraX (capture), Coil (thumbnails), ML Kit Text Recognition v2 (bundled, English).
- Tests: JUnit 4, Robolectric, Compose UI tests, Roborazzi screenshots, instrumented
  Compose/UI Automator smoke flow on an emulator.

See [GLOSSARY.md](GLOSSARY.md) for domain terms and [docs/adr](docs/adr) for architecture
decisions.

## License and OCR note

Source code is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)).

The app depends on Google ML Kit Text Recognition v2 for OCR, which is proprietary. The built
APK therefore is not 100% free software and cannot be distributed through F-Droid. If you need
a fully FOSS build, replace `MlKitOcrEngine` with the `OcrEngine` boundary implementation of
your choice.
