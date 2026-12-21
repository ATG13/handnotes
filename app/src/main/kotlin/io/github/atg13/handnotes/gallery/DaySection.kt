package io.github.atg13.handnotes.gallery

import io.github.atg13.handnotes.library.Note

data class DaySection(
    val label: String,
    val notes: List<Note>,
)
