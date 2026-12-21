package io.github.atg13.handnotes.storage

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.library.ScanResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class NoteRepositoryTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var dao: NoteDao
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var repository: NoteRepository
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    HandnotesDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = db.noteDao()
        folder = InMemoryNoteFolder()
        repository =
            NoteRepository(
                dao,
                folder,
                clock,
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun rescanReturnsNotConfiguredWhenNoFolderIsSet() =
        runTest {
            assertTrue(folder.folder.first() == null)
            assertEquals(ScanResult.NotConfigured, repository.rescan())
        }

    @Test
    fun rescanAddsNewImagesAsPendingNotesWithEmptyMetadata() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.addImage(FolderImage("b.png", "content://doc/b", 2000L))

            val result = repository.rescan()

            assertEquals(ScanResult.Synced(2), result)
            val notes = repository.notes.first()
            assertEquals(listOf("b.png", "a.jpg"), notes.map { it.id })
            assertEquals(
                Note(
                    id = "b.png",
                    contentUri = "content://doc/b",
                    capturedAt = 2000L,
                    caption = "",
                    tags = emptyList(),
                    ocrText = "",
                    ocrState = OcrState.Pending,
                ),
                notes[0],
            )
        }

    @Test
    fun rescanPreservesMetadataAndUpdatesChangedUriAndTimestamp() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            repository.rescan()
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = "school, exam",
                    ocrText = "H2O",
                    ocrState = "Done",
                ),
            )
            folder.removeImage("a.jpg")
            folder.addImage(FolderImage("a.jpg", "content://doc/a2", 5000L))

            repository.rescan()

            assertEquals(
                listOf(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a2",
                        capturedAt = 5000L,
                        caption = "Chemistry",
                        tags = listOf("school", "exam"),
                        ocrText = "H2O",
                        ocrState = OcrState.Done,
                    ),
                ),
                repository.notes.first(),
            )
        }

    @Test
    fun rescanRemovesNotesWhoseFilesVanished() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))
            repository.rescan()
            folder.removeImage("a.jpg")

            val result = repository.rescan()

            assertEquals(ScanResult.Synced(1), result)
            assertEquals(listOf("b.jpg"), repository.notes.first().map { it.id })
        }

    @Test
    fun rescanReturnsFolderUnavailableWhenListingFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.unavailable = true

            assertEquals(ScanResult.FolderUnavailable, repository.rescan())
        }

    @Test
    fun setFolderStoresFolderThenSyncs() =
        runTest {
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))

            val result = repository.setFolder("content://tree/notes")

            assertEquals(ScanResult.Synced(1), result)
            assertEquals(ConfiguredFolder("content://tree/notes", "Handnotes"), repository.folder.first())
            assertEquals(listOf("a.jpg"), repository.notes.first().map { it.id })
        }

    @Test
    fun notesFlowOrdersNewestFirst() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("old.jpg", "content://doc/old", 1000L))
            folder.addImage(FolderImage("new.jpg", "content://doc/new", 3000L))
            folder.addImage(FolderImage("mid.jpg", "content://doc/mid", 2000L))

            repository.rescan()

            assertEquals(listOf("new.jpg", "mid.jpg", "old.jpg"), repository.notes.first().map { it.id })
        }
}
