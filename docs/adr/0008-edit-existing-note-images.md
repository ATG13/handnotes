# ADR 0008 — Edit cropped and rotated existing notes in place

## Status

Accepted. Amends ADR 0005, which kept saved notes immutable.

## Context

Users can rotate an image while cropping new captures and imports, and want to crop or rotate an
existing note later. Storage keeps each note as a plain image file named by its note id in the SAF
folder, so changing the image must keep that id and its metadata.

## Decision

- `CropScreen` rotates in 90° steps and passes crop rectangle plus rotation in `ImageTransform`.
  `BitmapImageCropper` applies EXIF orientation, then the user rotation, then the crop.
- `NoteFolder.overwriteImage` rewrites the existing file in place via the SAF content URI. The
  repository updates the note's content URI and queues OCR again while keeping caption, tags and
  `capturedAt`.
- The overwritten file gets `DateTimeOriginal` written back from the kept `capturedAt`, so a later
  rescan does not move the note to today.
- Folder content URIs carry the file's last-modified time as a query parameter so Coil does not
  show a cached pre-edit image after overwrite.
- Editing is destructive on the current image: there is no hidden original. Users can crop or
  rotate the saved result again.

## Consequences

- Note ids, metadata, dates and folder layout stay stable across image edits.
- Re-encoding loses any crop outside the previous file; an earlier crop cannot be undone.
- Each image edit re-encodes and re-runs OCR, which temporarily shows the indexing state.
