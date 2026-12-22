package io.github.atg13.handnotes.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val contentUri: String,
    val capturedAt: Long,
    val caption: String,
    val tags: String,
    val ocrText: String,
    val ocrState: String,
    val ocrTextEdited: Boolean = false,
)
