package io.github.atg13.handnotes.storage

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.library.ScanResult
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
    private lateinit var uriReader: FakeUriContentReader
    private lateinit var imageCropper: FakeImageCropper
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var ocrScope: TestScope
    private lateinit var repository: NoteRepository
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC)

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    HandnotesDatabase::class.java,
                ).allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        dao = db.noteDao()
        folder = InMemoryNoteFolder()
        uriReader = FakeUriContentReader()
        imageCropper = FakeImageCropper()
        ocrEngine = FakeOcrEngine()
        ocrScope = TestScope(StandardTestDispatcher())
        repository = NoteRepository(dao, folder, ocrEngine, ocrScope, uriReader, imageCropper, clock)
    }

    @After
    fun tearDown() {
        ocrScope.cancel()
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

    @Test
    fun rescanQueuesOcrAndPersistsSuccessTextAndDoneState() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            ocrEngine.result = OcrResult.Success("  Photosynthesis notes  ")

            val result = repository.rescan()
            ocrScope.advanceUntilIdle()

            assertEquals(ScanResult.Synced(1), result)
            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(
                listOf(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a",
                        capturedAt = 1000L,
                        caption = "",
                        tags = emptyList(),
                        ocrText = "Photosynthesis notes",
                        ocrState = OcrState.Done,
                    ),
                ),
                repository.notes.first(),
            )
        }

    @Test
    fun rescanProcessesPendingRowsFromPreviousRun() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "",
                    tags = "",
                    ocrText = "",
                    ocrState = "Pending",
                ),
            )
            ocrEngine.result = OcrResult.Success("Recovered text")

            repository.rescan()
            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(
                "Recovered text",
                repository.notes
                    .first()
                    .single()
                    .ocrText,
            )
            assertEquals(
                OcrState.Done,
                repository.notes
                    .first()
                    .single()
                    .ocrState,
            )
        }

    @Test
    fun rescanProcessesMultiplePendingNotesOldestFirstThenById() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("new.jpg", "content://doc/new", 3000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 2000L))
            folder.addImage(FolderImage("old.jpg", "content://doc/old", 1000L))

            repository.rescan()
            ocrScope.advanceUntilIdle()

            assertEquals(
                listOf("content://doc/old", "content://doc/a", "content://doc/b", "content://doc/new"),
                ocrEngine.calls,
            )
        }

    @Test
    fun rescanDoesNotBlockAndShowsProcessingWhileOcrIsInFlight() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            val gate = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            ocrEngine.gate = gate
            ocrEngine.started = started

            val result = repository.rescan()
            ocrScope.runCurrent()

            assertEquals(ScanResult.Synced(1), result)
            started.await()
            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(
                OcrState.Processing,
                repository.notes
                    .first()
                    .single()
                    .ocrState,
            )

            ocrEngine.result = OcrResult.Success("done")
            gate.complete(Unit)
            ocrScope.advanceUntilIdle()
            assertEquals(
                OcrState.Done,
                repository.notes
                    .first()
                    .single()
                    .ocrState,
            )
        }

    @Test
    fun rescanDoesNotCallOcrWhenNoPendingNotesExist() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Saved",
                    tags = "",
                    ocrText = "Already extracted",
                    ocrState = "Done",
                ),
            )

            repository.rescan()
            ocrScope.advanceUntilIdle()

            assertTrue(ocrEngine.calls.isEmpty())
            assertEquals(
                Note(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Saved",
                    tags = emptyList(),
                    ocrText = "Already extracted",
                    ocrState = OcrState.Done,
                ),
                repository.notes.first().single(),
            )
        }

    @Test
    fun deletingNoteWhileOcrInFlightIsTolerated() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            val gate = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            ocrEngine.gate = gate
            ocrEngine.started = started

            repository.rescan()
            ocrScope.runCurrent()
            started.await()
            folder.removeImage("a.jpg")
            repository.rescan()

            ocrEngine.result = OcrResult.Success("late text")
            gate.complete(Unit)
            ocrScope.advanceUntilIdle()

            assertTrue(repository.notes.first().isEmpty())
        }

    @Test
    fun ocrCompletionEmitsUpdatedNotesThroughNotesFlow() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            ocrEngine.result = OcrResult.Success("Extracted text")
            val observedStates = mutableListOf<OcrState>()
            val collector =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    repository.notes.collect { notes ->
                        notes.singleOrNull()?.let { observedStates += it.ocrState }
                    }
                }
            runCurrent()

            repository.rescan()
            ocrScope.advanceUntilIdle()
            advanceUntilIdle()

            assertEquals(OcrState.Done, observedStates.last())
            assertEquals(
                "Extracted text",
                repository.notes
                    .first()
                    .single()
                    .ocrText,
            )
            collector.cancel()
        }

    @Test
    fun rescanMarksFailedOcrAndKeepsNoteMetadata() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = "school, exam",
                    ocrText = "",
                    ocrState = "Pending",
                ),
            )
            ocrEngine.result = OcrResult.Failure("blurry")

            repository.rescan()
            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(
                listOf(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a",
                        capturedAt = 1000L,
                        caption = "Chemistry",
                        tags = listOf("school", "exam"),
                        ocrText = "",
                        ocrState = OcrState.Failed,
                    ),
                ),
                repository.notes.first(),
            )
        }

    @Test
    fun observeNoteEmitsMappedNoteAndNullAfterDeletion() =
        runTest {
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = "school, exam",
                    ocrText = "H2O",
                    ocrState = "Failed",
                ),
            )

            assertEquals(
                Note(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = listOf("school", "exam"),
                    ocrText = "H2O",
                    ocrState = OcrState.Failed,
                ),
                repository.observeNote("a.jpg").first(),
            )

            dao.deleteById("a.jpg")

            assertEquals(null, repository.observeNote("a.jpg").first())
        }

    @Test
    fun updateMetadataPersistsCaptionTagsAndOcrTextWhileKeepingOcrState() =
        runTest {
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Old caption",
                    tags = "old",
                    ocrText = "Old ocr",
                    ocrState = "Failed",
                ),
            )

            repository.updateMetadata("a.jpg", "New caption", listOf("school", "exam"), "New ocr")

            assertEquals(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "New caption",
                    tags = "school,exam",
                    ocrText = "New ocr",
                    ocrState = "Failed",
                    ocrTextEdited = true,
                ),
                dao.getById("a.jpg"),
            )
        }

    @Test
    fun updateMetadataKeepsEditedFlagWhenOcrTextIsUnchanged() =
        runTest {
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Old caption",
                    tags = "old",
                    ocrText = "Old ocr",
                    ocrState = "Done",
                    ocrTextEdited = true,
                ),
            )

            repository.updateMetadata("a.jpg", "New caption", listOf("school"), "Old ocr")

            assertEquals(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "New caption",
                    tags = "school",
                    ocrText = "Old ocr",
                    ocrState = "Done",
                    ocrTextEdited = true,
                ),
                dao.getById("a.jpg"),
            )
        }

    @Test
    fun deleteNoteRemovesImageAndRowAndReturnsTrue() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 2000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "",
                    tags = "",
                    ocrText = "",
                    ocrState = "Done",
                ),
            )

            val deleted = repository.deleteNote("a.jpg")

            assertTrue(deleted)
            assertEquals(listOf("b.jpg"), folder.listImages()?.map { it.filename })
            assertEquals(null, dao.getById("a.jpg"))
        }

    @Test
    fun deleteNoteReturnsFalseAndKeepsRowWhenImageDeletionFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            folder.failDelete = true
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Keep me",
                    tags = "",
                    ocrText = "",
                    ocrState = "Done",
                ),
            )

            val deleted = repository.deleteNote("a.jpg")

            assertEquals(false, deleted)
            assertEquals(listOf("a.jpg"), folder.listImages()?.map { it.filename })
            assertEquals("Keep me", dao.getById("a.jpg")?.caption)
        }

    @Test
    fun retryOcrOnFailedNoteRunsEngineAndEndsDone() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = "school, exam",
                    ocrText = "Old ocr",
                    ocrState = "Failed",
                    ocrTextEdited = true,
                ),
            )
            ocrEngine.result = OcrResult.Success("  Fresh text  ")

            repository.retryOcr("a.jpg")
            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(false, dao.getById("a.jpg")?.ocrTextEdited)
            assertEquals(
                Note(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = listOf("school", "exam"),
                    ocrText = "Fresh text",
                    ocrState = OcrState.Done,
                ),
                repository.observeNote("a.jpg").first(),
            )
        }

    @Test
    fun retryOcrEndsFailedWhenEngineFails() =
        runTest {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1000L))
            dao.upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = "",
                    ocrText = "Old ocr",
                    ocrState = "Failed",
                ),
            )
            ocrEngine.result = OcrResult.Failure("unreadable")

            repository.retryOcr("a.jpg")
            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/a"), ocrEngine.calls)
            assertEquals(
                Note(
                    id = "a.jpg",
                    contentUri = "content://doc/a",
                    capturedAt = 1000L,
                    caption = "Chemistry",
                    tags = emptyList(),
                    ocrText = "Old ocr",
                    ocrState = OcrState.Failed,
                ),
                repository.observeNote("a.jpg").first(),
            )
        }

    @Test
    fun retryOcrIgnoresMissingNote() =
        runTest {
            repository.retryOcr("missing.jpg")
            ocrScope.advanceUntilIdle()

            assertTrue(ocrEngine.calls.isEmpty())
            assertEquals(null, repository.observeNote("missing.jpg").first())
        }
}
