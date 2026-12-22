package io.github.atg13.handnotes.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HandnotesDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "handnotes-migration-test.db"

    @Test
    fun migrationAddsEditedFlagAndSchedulesReindexing() =
        runBlocking {
            context.deleteDatabase(databaseName)
            val file = context.getDatabasePath(databaseName)
            file.parentFile?.mkdirs()
            val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
            try {
                sqlite.execSQL(
                    "CREATE TABLE notes (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "contentUri TEXT NOT NULL, " +
                        "capturedAt INTEGER NOT NULL, " +
                        "caption TEXT NOT NULL, " +
                        "tags TEXT NOT NULL, " +
                        "ocrText TEXT NOT NULL, " +
                        "ocrState TEXT NOT NULL)",
                )
                sqlite.execSQL(
                    "INSERT INTO notes VALUES " +
                        "('a.jpg', 'content://doc/a', 1000, 'Caption', 'tag', 'Old text', 'Done'), " +
                        "('b.jpg', 'content://doc/b', 2000, '', '', '', 'Failed')",
                )
                sqlite.version = 1
            } finally {
                sqlite.close()
            }

            val db =
                Room
                    .databaseBuilder(context, HandnotesDatabase::class.java, databaseName)
                    .addMigrations(HandnotesDatabase.MIGRATION_1_2)
                    .allowMainThreadQueries()
                    .setQueryExecutor { it.run() }
                    .setTransactionExecutor { it.run() }
                    .build()
            try {
                val first = db.noteDao().getById("a.jpg")
                val second = db.noteDao().getById("b.jpg")
                assertEquals("Old text", first?.ocrText)
                assertEquals("Pending", first?.ocrState)
                assertEquals(false, first?.ocrTextEdited)
                assertEquals("Pending", second?.ocrState)
                assertEquals(false, second?.ocrTextEdited)
            } finally {
                db.close()
                context.deleteDatabase(databaseName)
            }
        }
}
