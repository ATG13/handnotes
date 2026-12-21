# ADR 0003 — Single-activity Compose with state-based navigation

## Status

Accepted

## Context

The app has four destinations: Gallery, Viewer, Capture and Settings. The directive bans
deprecated navigation APIs and XML views.

## Decision

- One `MainActivity` hosts Compose Material 3 content via Hilt.
- Destinations are modelled as a sealed `AppScreen` state held by an `AppViewModel`; back is
  handled with `BackHandler`. No navigation library or XML navigation graph is used.
- Each screen is a stateless composable taking an immutable UI state and event callbacks; state
  transitions and business rules live in Hilt `@HiltViewModel` ViewModels; all I/O lives in
  repositories behind injected boundaries.
- Illegal states are modelled as sealed interfaces (`AppScreen`, `FolderState`,
  `OcrState`, UI states / outcomes).

## Consequences

- Simple back stack (Viewer/Settings/Capture return to Gallery); no deep links, no saved-state
  restoration across process death beyond the current route.
- Fewer dependencies and no version-sensitive navigation APIs.
