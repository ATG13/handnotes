# ADR 0004 — Testing seams and verification stack

## Status

Accepted

## Context

Strict TDD, no mocking of internal classes, and mandatory gates: ktlint, detekt, lint, unit
tests, Roborazzi screenshot verification and emulator E2E.

## Decision

- External boundaries are interfaces injected by Hilt, replaced by in-memory fakes in tests:
  `NoteFolder` (SAF filesystem), `UriContentReader` (content URIs), `OcrEngine` (ML Kit),
  `ThemeStore` (DataStore), `java.time.Clock` (time).
- `NoteRepository` is a concrete class; tests construct it with fakes and an in-memory Room
  database under Robolectric.
- ViewModels are tested with `kotlinx-coroutines-test` and fakes. Screens are stateless and
  tested with Compose UI tests plus Roborazzi screenshots stored under
  `app/src/test/screenshots/`.
- Emulator E2E uses instrumented Compose/UI Automator tests against a real emulator and real
  dependencies.

## Consequences

- No Mockito/MockK; assertions are hand-computed from inputs.
- Screenshot goldens are committed; verification fails on any pixel difference. Regenerating
  goldens requires explicit human approval (except the initial recording of a new golden).
