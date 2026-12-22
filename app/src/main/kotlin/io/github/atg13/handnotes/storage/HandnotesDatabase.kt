package io.github.atg13.handnotes.storage

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [NoteEntity::class], version = 2, exportSchema = false)
abstract class HandnotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE notes ADD COLUMN ocrTextEdited INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL("UPDATE notes SET ocrState = 'Pending' WHERE ocrTextEdited = 0")
                }
            }
    }
}
