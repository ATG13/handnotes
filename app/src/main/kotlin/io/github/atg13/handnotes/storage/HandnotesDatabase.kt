package io.github.atg13.handnotes.storage

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [NoteEntity::class], version = 1, exportSchema = false)
abstract class HandnotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}
