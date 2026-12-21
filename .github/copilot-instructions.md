# GitHub Copilot instructions — Handnotes

Canonical agent guide: [AGENTS.md](../AGENTS.md). Read it before proposing changes. Key points:

- Local-only Android app (Kotlin, Compose Material 3, Hilt, Coroutines/Flow, Room, DataStore,
  CameraX, bundled ML Kit English OCR, Coil). Package root `io.github.atg13.handnotes`, package by
  feature; glossary in `GLOSSARY.md`, ADRs in `docs/adr/`.
- **Never introduce network access.** The manifest strips `INTERNET` and `ACCESS_NETWORK_STATE`
  merged from ML Kit/Media3 with `tools:node="remove"`; CI verifies the built APK with aapt2.
  No analytics/crash SDKs, no backend.
- Dependencies pinned only in `gradle/libs.versions.toml`; AGP 9 built-in Kotlin (no
  `kotlin.android` plugin), KSP 2.3.16, `ksp(libs.kotlin.metadata.jvm)` Hilt workaround.
  `compileSdk` 37.2, `targetSdk` 37, `minSdk` 26, JVM 17. Don't weaken `gradle.properties` memory
  caps.
- TDD: failing test first, minimal code, green. Hand-computed assertions only. No Mockito/MockK;
  fake only external boundaries (`NoteFolder`, `UriContentReader`, `OcrEngine`, `ThemeStore`,
  `Clock`, in-memory Room/DataStore). No `!!`, no catching bare `Exception`/`Throwable`, no
  `@Suppress`/`@SuppressLint`, no TODOs/stubs, strings in `res/values/strings.xml`, sealed states,
  thin stateless composables with state + action callbacks.
- Screenshot goldens (`app/src/test/screenshots/*.png`) are authoritative test fixtures. Never
  regenerate them to silence a failure; only re-record for an intentional UI change with approval.
- Gates after edits (JDK 21, `ANDROID_HOME` with platform 37.2/build-tools 37.0.0):
  `./gradlew ktlintCheck detekt lint`, `./gradlew :app:testDebugUnitTest`,
  `./gradlew :app:verifyRoborazziDebug`, `./gradlew :app:assembleDebug`,
  `./gradlew :app:compileDebugAndroidTestKotlin`. Emulator E2E: `./scripts/e2e.sh`.
- After local builds, run `./gradlew --stop` and stop the emulator to free RAM.
