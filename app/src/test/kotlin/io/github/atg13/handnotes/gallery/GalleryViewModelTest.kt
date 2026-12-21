package io.github.atg13.handnotes.gallery

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import io.github.atg13.handnotes.storage.FakeUriContentReader
import io.github.atg13.handnotes.storage.HandnotesDatabase
import io.github.atg13.handnotes.storage.InMemoryNoteFolder
import io.github.atg13.handnotes.storage.NoteEntity
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GalleryViewModelTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var uriReader: FakeUriContentReader
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var repository: NoteRepository
    private lateinit var viewModel: GalleryViewModel
    private val dispatcher = UnconfinedTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    HandnotesDatabase::class.java,
                ).allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        folder = InMemoryNoteFolder()
        uriReader = FakeUriContentReader()
        ocrEngine = FakeOcrEngine()
        repository =
            NoteRepository(
                db.noteDao(),
                folder,
                ocrEngine,
                CoroutineScope(Dispatchers.Unconfined),
                uriReader,
                clock,
            )
    }

    private fun createViewModel() = GalleryViewModel(repository, clock)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun initialNoFolderShowsLoadingThenNoFolder() =
        runTest(dispatcher) {
            folder.holdFolder = true
            viewModel = createViewModel()

            assertEquals(GalleryContent.Loading, viewModel.state.value.content)

            folder.releaseFolder()
            advanceUntilIdle()
            assertEquals(GalleryContent.NoFolder, viewModel.state.value.content)
        }

    @Test
    fun folderWithImagesShowsNotesGroupedByDay() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("today.jpg", "content://doc/today", 1797853200000L))
            folder.addImage(FolderImage("yesterday.jpg", "content://doc/yesterday", 1797766800000L))

            viewModel = createViewModel()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("Handnotes", state.folderName)
            assertEquals(false, state.scanning)
            val content = state.content as GalleryContent.Notes
            assertEquals(listOf("Today", "Yesterday"), content.sections.map { it.label })
            assertEquals(listOf("today.jpg"), content.sections[0].notes.map { it.id })
            assertEquals(listOf("yesterday.jpg"), content.sections[1].notes.map { it.id })
        }

    @Test
    fun onFolderChosenStoresFolderAndShowsNotes() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(GalleryContent.NoFolder, viewModel.state.value.content)
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))

            viewModel.onFolderChosen("content://tree/notes")
            advanceUntilIdle()

            val content = viewModel.state.value.content as GalleryContent.Notes
            assertEquals(
                listOf("a.jpg"),
                content.sections
                    .single()
                    .notes
                    .map { it.id },
            )
            assertEquals("Handnotes", viewModel.state.value.folderName)
        }

    @Test
    fun unavailableFolderShowsFolderUnavailable() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.unavailable = true

            viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(GalleryContent.FolderUnavailable, viewModel.state.value.content)
        }

    @Test
    fun refreshKeepsContentWhileScanningThenPicksUpNewImage() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(
                listOf("a.jpg"),
                (viewModel.state.value.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 1797853300000L))
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate

            viewModel.onRefresh()
            runCurrent()

            val scanningState = viewModel.state.value
            assertEquals(true, scanningState.scanning)
            assertEquals(
                listOf("a.jpg"),
                (scanningState.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            val doneState = viewModel.state.value
            assertEquals(false, doneState.scanning)
            assertEquals(
                listOf("b.jpg", "a.jpg"),
                (doneState.content as GalleryContent.Notes)
                    .sections
                    .single()
                    .notes
                    .map { it.id },
            )
        }

    @Test
    fun queryFiltersByOcrTextCaptionAndTag() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 1797853100000L))
            folder.addImage(FolderImage("c.jpg", "content://doc/c", 1797853000000L))
            db.noteDao().upsertAll(
                listOf(
                    entity("a.jpg", "content://doc/a", 1797853200000L, ocrText = "Photosynthesis notes"),
                    entity("b.jpg", "content://doc/b", 1797853100000L, caption = "Biology revision"),
                    entity("c.jpg", "content://doc/c", 1797853000000L, tags = "school, exam"),
                ),
            )
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onQueryChange("photosynthesis")
            advanceUntilIdle()
            assertEquals("photosynthesis", viewModel.state.value.query)
            assertEquals(listOf("a.jpg"), noteIds(viewModel.state.value))

            viewModel.onQueryChange("revision")
            advanceUntilIdle()
            assertEquals(listOf("b.jpg"), noteIds(viewModel.state.value))

            viewModel.onQueryChange("exam")
            advanceUntilIdle()
            assertEquals(listOf("c.jpg"), noteIds(viewModel.state.value))
        }

    @Test
    fun nonMatchingQueryShowsNoResults() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            db.noteDao().upsert(
                entity("a.jpg", "content://doc/a", 1797853200000L, ocrText = "Photosynthesis"),
            )
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onQueryChange("astronomy")
            advanceUntilIdle()

            assertEquals(GalleryContent.NoResults, viewModel.state.value.content)
            assertEquals("astronomy", viewModel.state.value.query)
        }

    @Test
    fun clearingQueryRestoresNotes() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            db.noteDao().upsert(
                entity("a.jpg", "content://doc/a", 1797853200000L, ocrText = "Photosynthesis"),
            )
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onQueryChange("astronomy")
            advanceUntilIdle()
            assertEquals(GalleryContent.NoResults, viewModel.state.value.content)

            viewModel.onQueryChange("")
            advanceUntilIdle()

            assertEquals("", viewModel.state.value.query)
            assertEquals(listOf("a.jpg"), noteIds(viewModel.state.value))
        }

    @Test
    fun queryRemainsAppliedAcrossRescan() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            db.noteDao().upsert(
                entity("a.jpg", "content://doc/a", 1797853200000L, ocrText = "Photosynthesis"),
            )
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onQueryChange("photosynthesis")
            advanceUntilIdle()
            assertEquals(listOf("a.jpg"), noteIds(viewModel.state.value))
            folder.addImage(FolderImage("b.jpg", "content://doc/b", 1797853300000L))

            viewModel.onRefresh()
            advanceUntilIdle()

            assertEquals("photosynthesis", viewModel.state.value.query)
            assertEquals(listOf("a.jpg"), noteIds(viewModel.state.value))
        }

    @Test
    fun liveOcrCompletionMakesNoteAppearUnderActiveQuery() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a", 1797853200000L))
            val gate = CompletableDeferred<Unit>()
            ocrEngine.gate = gate
            ocrEngine.result = OcrResult.Success("Photosynthesis")
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onQueryChange("photosynthesis")
            advanceUntilIdle()
            assertEquals(GalleryContent.NoResults, viewModel.state.value.content)

            gate.complete(Unit)
            advanceUntilIdle()

            val content = viewModel.state.value.content as GalleryContent.Notes
            assertEquals(
                listOf("a.jpg"),
                content.sections
                    .single()
                    .notes
                    .map { it.id },
            )
            assertEquals(
                OcrState.Done,
                content.sections
                    .single()
                    .notes
                    .single()
                    .ocrState,
            )
            assertEquals("photosynthesis", viewModel.state.value.query)
        }

    @Test
    fun onImportImagePickedAddsNoteWithoutError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagePicked("content://picker/1")
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.importError)
            val content = viewModel.state.value.content as GalleryContent.Notes
            assertEquals(
                listOf("handnote_1797854400000.png"),
                content.sections.flatMap { it.notes }.map { it.id },
            )
        }

    @Test
    fun onImportImagePickedMapsNoFolderToImportError() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagePicked("content://picker/1")
            advanceUntilIdle()

            assertEquals(GalleryImportError.NO_FOLDER, viewModel.state.value.importError)
        }

    @Test
    fun onImportImagePickedMapsUnreadableToImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagePicked("content://picker/missing")
            advanceUntilIdle()

            assertEquals(GalleryImportError.UNREADABLE, viewModel.state.value.importError)
        }

    @Test
    fun onImportImagePickedMapsWriteFailedToImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.failWrite = true
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagePicked("content://picker/1")
            advanceUntilIdle()

            assertEquals(GalleryImportError.WRITE_FAILED, viewModel.state.value.importError)
        }

    @Test
    fun onImportErrorShownClearsImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagePicked("content://picker/missing")
            advanceUntilIdle()
            assertEquals(GalleryImportError.UNREADABLE, viewModel.state.value.importError)

            viewModel.onImportErrorShown()

            assertEquals(null, viewModel.state.value.importError)
        }

    private fun entity(
        id: String,
        contentUri: String,
        capturedAt: Long,
        caption: String = "",
        tags: String = "",
        ocrText: String = "",
    ) = NoteEntity(
        id = id,
        contentUri = contentUri,
        capturedAt = capturedAt,
        caption = caption,
        tags = tags,
        ocrText = ocrText,
        ocrState = "Done",
    )

    private fun noteIds(state: GalleryUiState): List<String> =
        (state.content as GalleryContent.Notes)
            .sections
            .flatMap { it.notes }
            .map { it.id }
}

private val PNG_IMAGE_BYTES =
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x42)
