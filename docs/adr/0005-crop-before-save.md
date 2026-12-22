# ADR 0005 — Crop before saving a captured or imported image

> Amended by ADR 0008: existing saved notes can now be cropped and rotated in place.

## Status

Accepted

## Context

Users want to crop a photo right after taking it or picking it from the photo picker. The
storage model treats each note as one plain image file in the SAF folder and keeps metadata in
Room keyed by filename. Rewriting an already-saved note would change its file, timestamp and
possibly its note id, and would complicate metadata and OCR invalidation.

## Decision

- Capture and import stage the raw image URI in their ViewModel; nothing is written to the
  folder until the user confirms the crop or chooses to keep the original.
- A normalized `CropRect` is passed to `NoteRepository.addImageFromUri`. `BitmapImageCropper`
  applies EXIF rotation first, crops the bitmap, and re-encodes it (PNG stays PNG, other formats
  are written as JPEG) so the existing image-format and filename logic is unchanged.
- The crop screen uses stock Compose with drag handles and accessible custom actions; it adds
  no dependency. Cancelling discards the staged image and returns to camera or gallery.

## Consequences

- New captures and imports never rewrite other saved notes; editing an existing note later
  rewrites only its own file (see ADR 0008).
- A cropped image is re-encoded, so source EXIF metadata (including `DateTimeOriginal`) is not
  carried into the saved file; capture date uses the saved file's timestamp instead.
- The bitmap crop decodes at full resolution; very large images use more memory during saving.
