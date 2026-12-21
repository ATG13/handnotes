package io.github.atg13.handnotes.library

import java.util.Locale

fun searchNotes(
    notes: List<Note>,
    query: String,
): List<Note> {
    if (query.isBlank()) return notes
    val tokens = query.lowercase(Locale.ROOT).trim().split(Regex("\\s+"))
    return notes.filter { note ->
        val haystack =
            listOf(note.ocrText, note.caption, note.tags.joinToString(" "))
                .joinToString("\n")
                .lowercase(Locale.ROOT)
        tokens.all { haystack.contains(it) }
    }
}
