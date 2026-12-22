# ADR 0002 — ML Kit Text Recognition v2 for English OCR

## Status

Accepted (trade-off explicitly approved by the project owner)

## Context

OCR must run on the device. Candidates were Tesseract4Android (Apache-2.0) and Google ML Kit
Text Recognition v2 (proprietary, bundled model). The owner chose ML Kit for quality and English
support.

## Decision

- Use `com.google.mlkit:text-recognition:16.0.1` (bundled model, English), called from a thin
  `OcrEngine` boundary.
- OCR runs sequentially in the background after a note is scanned or captured. Results are
  stored in Room; failures set OCR state `Failed` and can be retried from the Viewer.
- OCR text stays editable; search uses the edited text.

## Consequences

- The app source is GPL-3.0-or-later, but the built APK includes a proprietary library and is
  therefore not fully free software; F-Droid cannot distribute it.
- The bundled model adds a few MB to the APK and needs no Play Services or network.
- Accuracy on messy cursive is limited; captions and tags remain searchable regardless.

## Revision — multi-pass preprocessing and fuzzy search

- Before recognition the image is decoded off the main thread, EXIF-oriented, downscaled or
  upscaled (at most 2048 px long edge, at most 2x), and turned into auto-contrast grayscale and
  sharpened variants. Bitmaps are recycled between passes.
- ML Kit recognizes the original, contrast and sharpened images; line boxes are normalized and
  merged so overlapping readings keep the best score while lines found in only one pass survive.
- Because handwriting recognition still misreads words, search compares words using OCR
  lookalike normalization, bounded edit distance and Soundex for longer words, in addition to
  exact substring/prefix matching. Matching stays local and needs no model beyond ML Kit.
- Database version 2 adds `ocrTextEdited`; saving an OCR edit sets it, and automated OCR results
  clear it. The v1 to v2 migration schedules one re-OCR of existing notes so the improved pipeline
  applies to them.
