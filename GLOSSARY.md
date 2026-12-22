# Handnotes glossary

Canonical domain terms. Code identifiers use these names.

| Term | Meaning |
| --- | --- |
| **Note** | One photographed or imported handwritten note: an image file in the configured folder plus its metadata (caption, tags, OCR text, OCR state, capture date). |
| **Note id** | The note's filename inside the configured folder. Unique and stable while the file exists. |
| **Configured folder** | The storage directory the user picked through the system folder picker (SAF tree URI). Note images live here as plain files. |
| **Capture** | Creating a note by photographing it in the app. |
| **Import** | Creating notes by copying one or more picked images from the device into the configured folder; each image can be cropped first. |
| **Crop** | Choosing a rectangle and/or quarter-turn rotation for an image. New images are cropped before storing; existing notes can be cropped or rotated again in the viewer. The transform is applied after EXIF rotation; skipping keeps the original image. |
| **Rescan** | Reconciling the local database with the image files currently in the configured folder. |
| **OCR** | On-device text extraction from a note image using Google ML Kit Text Recognition v2 (bundled English model) over original, auto-contrast and sharpened preprocessed copies, merged line by line. |
| **OCR state** | One of `Pending`, `Processing`, `Done`, `Failed`. |
| **OCR text** | Text extracted from the note image. Editable by the user; search covers the edited text. Edits are flagged so a future re-index does not overwrite them. |
| **Caption** | Short user-editable description of a note. |
| **Tag** | User-editable free-form label attached to a note. |
| **Search** | Case-insensitive, whitespace-token AND match over OCR text, caption and tags. Matches exact substrings, prefixes, small edit-distance typos, OCR lookalikes and phonetically equal words. Blank query shows every note. |
| **Gallery** | Two-column grid of notes grouped by day, newest first. |
| **Day section** | Gallery header for a local calendar day: `Today`, `Yesterday`, or a date such as `21 Dec 2026`. |
| **Viewer** | Full-screen, zoomable pager for notes with swipe navigation, image date and days-ago title, metadata editing, crop/rotate, OCR retry, share and delete. |
| **Theme mode** | `System`, `Light`, or `Dark`; persisted across launches. |
| **Material You** | Dynamic color derived from the device wallpaper on Android 12+; Material 3 baseline palette otherwise. |
