# ADR 0001 — Local-only storage and index

## Status

Accepted

## Context

Notes are personal handwritten pages. The app must work fully offline, with no server, account,
analytics or backups. Users choose where photos are stored so external tools (file managers,
Syncthing) can see them.

## Decision

- Note images are plain files in a folder selected through the Storage Access Framework
  (persistent tree-URI permission). The permission is stored in DataStore.
- Captions, tags and OCR text live in a local Room database keyed by filename. No sidecar files
  are written into the folder.
- Rescan reconciles the database with the folder: new images are inserted, missing files drop
  their rows, existing filenames keep their metadata.
- The manifest declares no `INTERNET` permission and no analytics or crash-reporting SDKs.
  Transitive manifests (ML Kit datatransport, Media3) contribute `INTERNET` and
  `ACCESS_NETWORK_STATE`; the app manifest strips both with `tools:node="remove"`, and CI dumps
  the built APK permissions, failing if either reappears. The full emulator E2E journey (OCR,
  capture, import, search, share) passes with only `CAMERA` granted in the APK.

## Consequences

- Uninstalling the app removes the index; images stay in the folder and are re-indexed (and
  re-OCR'd) on next scan.
- A user revoking folder permission or deleting the folder surfaces as a recoverable
  "folder unavailable" state with a "Choose folder" action.
- Capture date is taken from EXIF `DateTimeOriginal` when present, otherwise the file's last
  modified time.
