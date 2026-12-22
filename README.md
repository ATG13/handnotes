# Handnotes

A local-only Android gallery for photographed handwritten notes. Take a photo of a note (or
import an existing image), let on-device OCR make it searchable, and browse everything newest
first in a Google Photos-style date-grouped grid. No account, no server, no analytics, no
network permission.

## Features

- **Gallery** — two-column grid grouped by `Today`, `Yesterday` and dates, newest first.
- **Capture & import** — take a photo in the in-app camera (CameraX) or multi-select images through
  the system photo picker. Each image opens a crop screen first (drag the corner handles, rotate in
  90° steps, or keep the original), then is stored as a plain image in the folder you choose. Batch
  imports report partial failures while keeping the images that were saved.
- **Configurable folder** — pick any folder through the system folder picker (for example
  `Pictures/Handnotes` or a Syncthing folder). Existing images in that folder are indexed too.
- **On-device OCR** — English text recognition with Google ML Kit Text Recognition v2
  (bundled model, works offline). Each note is read from the original, an auto-contrast grayscale
  copy and a sharpened copy, using the image scaled to at most 2048 px on the long edge; line
  results are merged so text found by only one pass is kept. OCR runs in the background and its
  text is editable per note. Handwriting is harder than print; common misreads remain searchable
  through fuzzy search, and retrying OCR re-runs the full pipeline. Notes indexed by the previous
  database version are re-indexed once on upgrade.
- **Search** — case-insensitive, whitespace-token AND search over OCR text, caption and tags.
  Matching is tolerant of typos and common OCR mistakes: exact substrings and prefixes still win,
  while per-word edit distance, lookalike characters (`0/o`, `1/i`, `rn/m`, ...) and phonetic
  matching find misread handwritten words. Results stay image cards in the gallery.
- **Viewer** — full-screen swipeable pager with pinch-to-zoom, image date and days-ago title,
  caption/tags/OCR editing, crop/rotate existing notes, retry OCR, share and delete (with
  confirmation).
- **Look & feel** — Material 3 with Material You dynamic color on Android 12+ and a persisted
  System default / Light / Dark selector in Settings.
- **Settings** — current folder and indexed note count, change folder, rescan, theme mode and
  app/privacy information.

## Privacy

- The manifest declares no `INTERNET` permission, but transitive ML Kit datatransport and Media3
  manifests add `INTERNET` and `ACCESS_NETWORK_STATE`. `AndroidManifest.xml` strips both with
  `tools:node="remove"`; CI dumps the built APK permissions and fails if either reappears.
- No analytics or crash reporting SDKs are used.
- Images live as plain files in the folder you picked; captions, tags and OCR text live in a
  local Room database.
- Cloud backup and device transfer are disabled for app data.

## Screenshots

| Gallery (light) | Viewer (light) | Settings (dark) |
| --- | --- | --- |
| ![Gallery](docs/screenshots/gallery_light.png) | ![Viewer](docs/screenshots/viewer_light.png) | ![Settings](docs/screenshots/settings_dark.png) |

## Install

Download `handnotes-debug.apk` from the [Releases](../../releases) page and install it on your
Android device (Android 8.0+). Builds are debug-signed. Releases from 1.2.1 onward use the same
signing certificate, so later versions install over earlier ones. If you have a pre-1.2.1 build,
uninstall it once before installing 1.2.1; image files stay in your chosen folder, but captions,
tags and edited OCR text are reset and the folder must be selected again.

## Build

Requirements: JDK 21 (Temurin) and Android SDK platform `android-37.2` / build-tools
`37.0.0` (with `ANDROID_HOME` set, or `local.properties` with `sdk.dir`).

```bash
./gradlew :app:assembleDebug
```

## Verification

Static analysis and lint (fails on any warning):

```bash
./gradlew ktlintCheck detekt lint
```

JVM unit, Robolectric and Compose tests plus local Roborazzi screenshot verification:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:verifyRoborazziDebug
```

Instrumented end-to-end journey on an emulator (API 36). Boot an emulator first, for example:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd \
  -n handnotes_api36 -k "system-images;android-36;google_apis;x86_64" -d pixel_7
"$ANDROID_HOME/emulator/emulator" -avd handnotes_api36 -no-window -no-audio -no-boot-anim -gpu guest &
```

Then run the E2E script. It clears app data, seeds three fixture notes in
`/sdcard/Pictures/Handnotes` and drives the full journey: SAF folder picker, OCR, search,
viewer edits, CameraX capture, crop screen, photo-picker import, delete, settings/theme
persistence and share.

```bash
./scripts/e2e.sh
```

## Versioning

Handnotes uses SemVer (`MAJOR.MINOR.PATCH`) and a monotonically increasing integer `versionCode`.
Every merged change bumps `versionCode` by 1 and advances `appVersionName` in
`app/build.gradle.kts`; Settings → About renders the generated `settings_version` resource from
that value. CI enforces the bump with `scripts/check-version-bump.sh`.

## Tech

- Kotlin, Jetpack Compose (Material 3), Gradle KTS, Hilt, Coroutines/Flow, KSP.
- Room (local index), DataStore (preferences), Storage Access Framework (folder access),
  CameraX (capture), Coil (thumbnails), ML Kit Text Recognition v2 (bundled, English).
- Tests: JUnit 4, Robolectric, Compose UI tests, Roborazzi screenshots, instrumented
  Compose/UI Automator E2E on an emulator.

See [GLOSSARY.md](GLOSSARY.md) for domain terms and [docs/adr](docs/adr) for architecture
decisions.

## Contributing and AI agents

Read [AGENTS.md](AGENTS.md) for the repo map, commands, invariants and engineering rules.
Compatibility entry points exist for Claude Code (`CLAUDE.md`) and GitHub Copilot
(`.github/copilot-instructions.md`); both defer to `AGENTS.md`.

Develop every change in its own git worktree and branch; T3 Code defaults new handnotes threads
to worktrees. Run the full verification stack in that worktree, then fast-forward merge into
`main` and remove the branch and worktree. Keep the primary checkout clean on `main`.

## License and OCR note

Source code is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)).

The app depends on Google ML Kit Text Recognition v2 for OCR, which is proprietary. The built
APK therefore is not 100% free software and cannot be distributed through F-Droid. If you need
a fully FOSS build, replace `MlKitOcrEngine` with the `OcrEngine` boundary implementation of
your choice.
