# AGENTS.md — Handnotes

Instructions for coding agents (and humans) working on this repository. Read this file,
[GLOSSARY.md](GLOSSARY.md), and [docs/adr](docs/adr) before changing behavior.

## Project in one paragraph

Handnotes is a **local-only Android app** (package `io.github.atg13.handnotes`) that stores photos
of handwritten notes as plain image files in a user-picked SAF folder, keeps a searchable index
(caption, tags, OCR text) in Room, runs **on-device English OCR** with ML Kit, and shows a
date-grouped two-column gallery plus viewer and settings. Source is GPL-3.0-or-later. ML Kit is
proprietary, so the built APK is not 100% FOSS and cannot ship on F-Droid (see ADR 0002).

## Hard invariants — do not break

- **No network permissions in the APK.** ML Kit `datatransport` and `Media3` manifests add
  `INTERNET` and `ACCESS_NETWORK_STATE`; `app/src/main/AndroidManifest.xml` removes both with
  `tools:node="remove"`. Never delete those lines or add a network-dependent feature/SDK. CI runs
  `Verify APK requests no network permission` (aapt2 dump) and must stay green. The full E2E
  journey passes with only `CAMERA` granted.
- **No analytics, crash reporters, accounts, backends or cloud sync.** Data is local: images in
  the chosen folder, metadata in `handnotes.db` (Room), preferences in DataStore.
- **Backup is disabled**: `allowBackup="false"`, `res/xml/backup_rules.xml`,
  `res/xml/data_extraction_rules.xml`.
- **Storage model**: plain images in the SAF folder (no sidecar files); filenames are note ids
  (`handnote_<epochMillis>.<ext>` for capture/import with `_1`, `_2` collision suffixes); scan
  reconciles DB rows against folder contents.
- **OCR persistence names** are capitalized (`Pending`, `Processing`, `Done`, `Failed`) through
  `OcrState.toString()` / `OcrState.fromName()` and match the SQL literals in `NoteDao`; keep them
  consistent. OCR text is always user-editable and search covers the edited text.
- **Navigation** is state-based in `ui/AppRoot.kt` (`selectedNoteId`, `captureOpen`,
  `settingsOpen` + `BackHandler`), not a navigation library. `GalleryViewModel` is hoisted in
  `AppRoot`; leaving Settings calls `galleryVm.onRefresh()` so a folder chosen in Settings rescans
  the Gallery. Do not untangle this without testing the flow.
- **Capture readiness**: `CameraCapturePreview` calls `onReady` only after CameraX binds;
  `CaptureScreen` disables the shutter and shows `capture-preparing` until then.
  `CaptureViewModel.onEnter()` clears stale errors on re-entry.
- **Screenshots are committed test fixtures** in `app/src/test/screenshots/*.png`, verified in CI
  with Roborazzi. Re-record (`./gradlew :app:recordRoborazziDebug`) **only** for an intentional UI
  change with explicit approval; never regenerate goldens just to make a gate pass. Keep screenshot
  tests deterministic (fixed `Clock`, `HandnotesTheme(darkTheme = ..., dynamicColor = false)`,
  stable Robolectric qualifiers).
- **Toolchain pins** live in `gradle/libs.versions.toml` (Gradle wrapper 9.9.4). AGP 9.5.3 uses **built-in Kotlin**
  (Kotlin 2.5.0 aligned via `org.jetbrains.kotlin.plugin.compose`; never apply
  `org.jetbrains.kotlin.android`). KSP 2.3.16. `ksp(libs.kotlin.metadata.jvm)` works around Hilt
  issue #5415. `compileSdk` is Android 37.2 (`compileSdk { version = release(37) { minorApiLevel = 2 } }`),
  `targetSdk = 37`, `minSdk = 26`, JVM target 17.
- **Memory caps**: `gradle.properties` limits Gradle to 2 GB, Kotlin daemon to 1.5 GB, workers to 4
  and Gradle daemon idle timeout to 5 min. Do not remove these caps implicitly.

## Versioning (mandatory)

- The app version is single-sourced in `app/build.gradle.kts`: top-level `appVersionName` drives
  `versionName` and the generated `settings_version` resource shown in Settings → About;
  `versionCode` sits beside it. Never hardcode the version in `strings.xml`.
- Use SemVer `MAJOR.MINOR.PATCH` plus a monotonically increasing integer `versionCode`:
  - `MAJOR`: breaking storage/note-id/compatibility changes or a release milestone; reset
    `MINOR` and `PATCH` to 0.
  - `MINOR`: user-visible feature or behavior; reset `PATCH` to 0.
  - `PATCH`: fixes, refactors, tooling, CI, docs, dependency updates and other internal changes.
- Every change bumps `versionCode` by exactly 1 and advances `appVersionName` per these rules in
  the same branch. Never reuse or reset `versionCode`.
- Run `bash scripts/check-version-bump.sh main` locally (compares the working tree against `main`);
  CI runs the same check against the base commit on pull requests and pushes to `main` and fails
  if `versionCode` did not increase or `versionName` did not advance.

## Git worktree workflow (mandatory)

- Never edit or commit on `main` in the primary checkout. Every change gets its own branch and git
  worktree created from `main`; T3 Code's handnotes project defaults new threads to worktrees
  (`defaultThreadEnvMode = worktree`).
- Create the worktree outside the primary checkout, for example:
  ```bash
  git worktree add "$HOME/.t3/worktrees/handnotes/<slug>" -b <type>/<slug> main
  cd "$HOME/.t3/worktrees/handnotes/<slug>"
  ```
  Use branch names like `feat/<slug>`, `fix/<slug>`, `chore/<slug>` or `docs/<slug>`.
- Work, bump the app version, and run the full verification stack inside that worktree. Only after
  every required gate passes: commit on the branch, fast-forward merge into `main`, remove the
  worktree, delete the branch, and leave the primary checkout clean on `main`:
  ```bash
  git -C /path/to/handnotes merge --ff-only <branch>
  git worktree remove "$HOME/.t3/worktrees/handnotes/<slug>"
  git -C /path/to/handnotes branch -d <branch>
  ```
- Never merge or remove a branch/worktree before verification passes, and never leave uncommitted
  changes, extra branches or extra worktrees behind.

## Environment and commands

Requirements: JDK 21 (Temurin), Android SDK platform `android-37.2` + build-tools `37.0.0`,
`ANDROID_HOME` set (or untracked `local.properties` with `sdk.dir`). Set `JAVA_HOME` if the shell
default JDK is not 21.

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/Android/Sdk

bash scripts/check-version-bump.sh main                      # version policy gate
./gradlew ktlintCheck detekt lint                          # static gate (lint warningsAsErrors + abortOnError, detekt maxIssues 0)
./gradlew :app:testDebugUnitTest                           # JUnit + Robolectric + Compose UI tests
./gradlew :app:verifyRoborazziDebug                        # screenshot golden verification
./gradlew :app:assembleDebug                               # debug APK
./gradlew :app:compileDebugAndroidTestKotlin               # compile E2E test without a device
```

Use `./gradlew :app:recordRoborazziDebug` only when adding new goldens or re-recording
intentionally changed UI (requires approval). `./gradlew ktlintFormat` may be used for formatting.

**Emulator E2E** (done for vertical slices/UI changes, not for every edit):

```bash
# Boot API 36 AVD once (create: avdmanager create avd -n handnotes_api36 \
#   -k "system-images;android-36;google_apis;x86_64" -d pixel_7)
$ANDROID_HOME/emulator/emulator -avd handnotes_api36 -no-window -no-audio \
  -no-boot-anim -gpu guest -no-snapshot &
./scripts/e2e.sh
```

- `-gpu guest` was required on the development host (swiftshader segfaulted headless); try default
  GPU on other hosts.
- `scripts/e2e.sh` clears app data, seeds `scripts/e2e/notes/*.png` into
  `/sdcard/Pictures/Handnotes`, grants CAMERA inside the test, and runs
  `:app:connectedDebugAndroidTest`.
- `connectedDebugAndroidTest` uninstalls the app/test APK after the run (observed), so reinstall
  `app/build/outputs/apk/debug/app-debug.apk` before manual poking.
- Test names live in `app/src/androidTest/kotlin/io/github/atg13/handnotes/HandnotesE2eTest.kt`.
  Keep E2E one full journey: SAF folder picker, OCR, search, viewer edits, CameraX capture,
  photo-picker import, delete, settings/theme persistence, share.

**Memory hygiene**: after local builds run `./gradlew --stop`; kill lingering
`org.jetbrains.kotlin.daemon.KotlinCompileDaemon` processes and stop the emulator when done. Do not
leave Gradle/Kotlin daemons or the emulator running between agent sessions.

**CI** (`.github/workflows/android.yml`): on pushes to `main` and tags `v*` (and PRs) it verifies
the app version bump against the base commit, installs platform 37.2/build-tools 37.0.0 with the
runner's preinstalled `sdkmanager` (do **not** use `android-actions/setup-android@v3`; it tries to
install the retired `tools` package), runs the static gate, unit tests, screenshot verification,
builds the debug APK, verifies the APK uses the stable release signing certificate and requests
no network permission, uploads an artifact, and on pushes publishes `handnotes-debug.apk` to a
GitHub Release (`latest` pre-release on `main`; tag release for `v*`). The signing keystore is
stored only in the `HANDNOTES_DEBUG_KEYSTORE_BASE64` GitHub secret; the expected APK certificate
SHA-256 is the `HANDNOTES_DEBUG_CERT_SHA256` repository variable. Never commit the keystore or
rotate the signing certificate without a new ADR and user-facing uninstall note (see ADR 0007).

## Code map

Package root: `io.github.atg13.handnotes` under `app/src/main/kotlin`.

| Package | Contents |
| --- | --- |
|`library/`|Domain models and pure helpers: `Note`, `OcrState`, `ConfiguredFolder`, `FolderImage`, `ScanResult`, `AddOutcome`, `NoteFolder` (SAF boundary), `UriContentReader` (content-URI boundary), `ImageCropper` (bitmap crop boundary), `CropRect`, `NoteSearch`, `NoteTags`, `ImageFormat`|
| `ocr/` | `OcrEngine` boundary, `OcrResult`, `MlKitOcrEngine` (bundled ML Kit English, offline) |
|`storage/`|Room `NoteEntity`/`NoteDao`/`HandnotesDatabase`, `NoteRepository` (reconcile, background OCR loop with mutex, metadata, delete, `addImageFromUri`), `SafNoteFolder` (SAF + DataStore + EXIF date), `ContentUriReader`, `BitmapImageCropper`|
|`gallery/`|`GalleryViewModel`/`GalleryScreen` (search, day sections, OCR badges, import/capture entries), `DayGrouper`/`DaySection`, `GalleryActions`, `GalleryImportError`|
|`crop/`|`CropScreen`/`CropOverlay` (image preview, crop handles, accessible edge actions), `CropActions`|
| `viewer/` | `NoteViewerViewModel`/`NoteViewerScreen` (edit caption/tags/OCR text, delete confirm, retry OCR, share), `ZoomableNoteImage` |
| `capture/` | `CaptureViewModel`/`CaptureScreen`, `CaptureRoute` (permission + readiness), `CameraCapturePreview` (CameraX), `CameraPermission`, `CaptureActions` |
| `settings/` | `SettingsViewModel`/`SettingsScreen` (folder/rescan, theme selector, about), `ThemeStore` + `DataStoreThemeStore`, `ThemeMode` |
| `ui/` | `MainActivity`, `AppRoot` (state-based routing), `AppViewModel` (theme), `theme/Theme.kt` (Material 3 + Material You) |
| `di/` | Hilt modules: `AppModule`, `DatabaseModule`, `OcrModule`, `SettingsModule`, `StorageModule` |

Tests: `app/src/test/kotlin/...` mirrors main packages. External-boundary fakes live there:
`InMemoryNoteFolder`, `FakeUriContentReader`, `FakeImageCropper`, `FakeOcrEngine`,
`InMemoryThemeStore`; databases are
in-memory Room under Robolectric (`app/src/test/resources/robolectric.properties` uses `sdk=36`).
`app/src/androidTest/...` holds the emulator E2E test.

Docs: [README.md](README.md), [GLOSSARY.md](GLOSSARY.md) (use its terms in identifiers),
[docs/adr/0001](docs/adr/0001-local-only-storage.md) (storage/privacy),
[0002](docs/adr/0002-mlkit-ocr.md) (ML Kit trade-off), [0003](docs/adr/0003-compose-state-navigation.md)
(state navigation), [0004](docs/adr/0004-test-seams.md) (seams/testing),
[0005](docs/adr/0005-crop-before-save.md) (crop before saving),
[0006](docs/adr/0006-versioning-and-worktree-workflow.md) (versioning and worktree workflow).

## Engineering rules

- **Language/stack**: Kotlin, Jetpack Compose Material 3, Gradle KTS, Hilt, Coroutines/Flow,
  KSP. No legacy XML Views and no deprecated navigation APIs.
- **Architecture**: package by feature. Thin composables receive immutable state + action callbacks;
  business rules live in ViewModels/domain; all IO lives in repositories/boundaries behind Hilt.
  Model states/outcomes as `sealed interface`/`sealed class`. User-visible strings go in
  `res/values/strings.xml` (plurals where needed). Keep files to one top-level declaration where
  ktlint's filename rule requires it.
- **Kotlin hygiene**: prefer `val`; **no `!!`**; **never catch bare `Exception`/`Throwable`** (catch
  specific types such as `IOException`, `SecurityException`, `IllegalArgumentException`,
  `IllegalStateException`, `DateTimeParseException`); Hilt injection only (no ad-hoc singletons or
  service locators); no TODO/FIXME/stub/placeholder code; no dead code, single-use abstractions,
  pass-through wrappers, or comments that restate code.
- **Testing**: strict red-green TDD for behavior (one failing test, observe red, minimal code,
  green). Hand-compute expected assertion values; never compute expectations with production logic;
  never delete, skip or weaken assertions. No Mockito/MockK and no mocking of internal classes —
  fake only external boundaries (`NoteFolder`, `UriContentReader`, `OcrEngine`, `ThemeStore`,
  `Clock`, in-memory Room/DataStore). Bug fixes start with a failing reproduction; refactors need
  characterization tests first. Cover edge cases named in the request.
- **Forbidden gate bypasses**: no `@Suppress`/`@SuppressLint`; do not edit lint baselines, weaken
  `detekt.yml`, change Gradle warning flags (`lint` must stay `warningsAsErrors = true`,
  `abortOnError = true`), or regenerate screenshot goldens without explicit approval. Do not modify
  `app/build.gradle.kts`, `detekt.yml`, `.editorconfig`, `gradle.properties`, or the CI workflow
  without a clear reason and explicit user approval when required. If a gate fails three times on
  the same issue, stop and report the root cause and attempts.
- **Verification before handoff**: run gates in order in the change's worktree — version bump
  check (`scripts/check-version-bump.sh`), static (`ktlintCheck detekt lint`), unit tests,
  Roborazzi verify, `assembleDebug`, `compileDebugAndroidTestKotlin`; run E2E on the emulator for
  completed slices/UI changes; then merge into `main` and remove the branch/worktree (see the
  worktree workflow above). Ensure `git status --short` is clean on `main`.
- **Docs**: update `GLOSSARY.md` when domain terms change; add short ADRs in `docs/adr/` for
  non-trivial architecture decisions; update README for user-visible behavior/commands.

## Known limitations (non-blocking)

- `NoteViewerViewModel` instances are keyed per note on the Activity store; they accumulate until
  the Activity dies (small, bounded by notes opened).
- Deleting a note whose image was already removed outside the app fails in-app; Settings → Rescan
  reconciles orphaned rows.
- Camera permission granted from system Settings is picked up after re-entering Capture.
- Captured temp files stay in `cacheDir` (OS-managed).
- Handwriting OCR is imperfect; OCR text is editable and search uses corrected text.
