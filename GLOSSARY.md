# Handnotes glossary

Canonical domain terms. Code identifiers use these names.

| Term | Meaning |
| --- | --- |
| **Note** | One photographed or imported handwritten note: an image file in the configured folder plus its metadata (caption, tags, OCR text, OCR state, capture date). |
| **Note id** | The note's filename inside the configured folder. Unique and stable while the file exists. |
| **Configured folder** | The storage directory the user picked through the system folder picker (SAF tree URI). Note images live here as plain files. |
| **Capture** | Creating a note by photographing it in the app. |
| **Import** | Creating a note by copying a picked image from the device into the configured folder. |
| **Crop** | Choosing a rectangle of a captured or imported image before it is stored as a note. The crop is applied after EXIF rotation; skipping keeps the original image. |
| **Rescan** | Reconciling the local database with the image files currently in the configured folder. |
| **OCR** | On-device text extraction from a note image using Google ML Kit Text Recognition v2 (bundled English model). |
| **OCR state** | One of `Pending`, `Processing`, `Done`, `Failed`. |
| **OCR text** | Text extracted from the note image. Editable by the user; search covers the edited text. |
| **Caption** | Short user-editable description of a note. |
| **Tag** | User-editable free-form label attached to a note. |
| **Search** | Case-insensitive, whitespace-token AND match over OCR text, caption and tags. Blank query shows every note. |
| **Gallery** | Two-column grid of notes grouped by day, newest first. |
| **Day section** | Gallery header for a local calendar day: `Today`, `Yesterday`, or a date such as `21 Dec 2026`. |
| **Viewer** | Full-screen, zoomable view of one note with metadata editing, OCR retry, share and delete. |
| **Theme mode** | `System`, `Light`, or `Dark`; persisted across launches. |
| **Material You** | Dynamic color derived from the device wallpaper on Android 12+; Material 3 baseline palette otherwise. |
