package io.github.atg13.handnotes.gallery

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import io.github.atg13.handnotes.storage.FakeImageCropper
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
import org.junit.Assert.assertTrue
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
    private lateinit var imageCropper: FakeImageCropper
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
        imageCropper = FakeImageCropper()
        ocrEngine = FakeOcrEngine()
        repository =
            NoteRepository(
                db.noteDao(),
                folder,
                ocrEngine,
                CoroutineScope(Dispatchers.Unconfined),
                uriReader,
                imageCropper,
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
    fun onImportImagesPickedStagesPendingImportWithoutAddingNote() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagesPicked(listOf("content://picker/1"))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf("content://picker/1"), state.pendingImportUris)
            assertEquals("content://picker/1", state.pendingImportUri)
            assertEquals(false, state.importing)
            assertEquals(null, state.importError)
            assertEquals(GalleryContent.Empty, state.content)
            assertTrue(uriReader.calls.isEmpty())
        }

    @Test
    fun onImportImagesPickedIgnoresEmptySelection() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onImportImagesPicked(emptyList())
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.importError)
            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertTrue(uriReader.calls.isEmpty())
        }

    @Test
    fun onCropConfirmedAddsNoteWithoutError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/1"))

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(null, state.importError)
            assertEquals(null, state.pendingImportUri)
            assertEquals(false, state.importing)
            assertTrue(imageCropper.calls.isEmpty())
            val content = state.content as GalleryContent.Notes
            assertEquals(
                listOf("handnote_1797854400000.png"),
                content.sections.flatMap { it.notes }.map { it.id },
            )
        }

    @Test
    fun onCropConfirmedAdvancesToNextSelectedImage() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            uriReader.responses["content://picker/2"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(
                listOf("content://picker/1", "content://picker/2"),
            )

            assertEquals(
                listOf("content://picker/1", "content://picker/2"),
                viewModel.state.value.pendingImportUris,
            )
            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals("content://picker/2", viewModel.state.value.pendingImportUri)
            assertEquals(listOf("content://picker/1"), uriReader.calls)
            assertEquals(
                listOf("handnote_1797854400000.png"),
                noteIds(viewModel.state.value),
            )

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(
                listOf("content://picker/1", "content://picker/2"),
                uriReader.calls,
            )
            assertEquals(
                listOf(
                    "handnote_1797854400000_1.png",
                    "handnote_1797854400000.png",
                ),
                noteIds(viewModel.state.value),
            )
        }

    @Test
    fun onImportImagesPickedKeepsSuccessfulImagesAndReportsPartialFailure() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(
                listOf("content://picker/1", "content://picker/missing"),
            )

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()
            assertEquals("content://picker/missing", viewModel.state.value.pendingImportUri)
            assertEquals(null, viewModel.state.value.importError)

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(GalleryImportError.SOME_FAILED, viewModel.state.value.importError)
            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(
                listOf("handnote_1797854400000.png"),
                noteIds(viewModel.state.value),
            )
        }

    @Test
    fun onCropConfirmedWithCropStoresCroppedBytes() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            val original = JPEG_IMAGE_BYTES
            val cropped = PNG_IMAGE_BYTES
            uriReader.responses["content://picker/1"] = original
            imageCropper.result = cropped
            val transform =
                ImageTransform(
                    crop = CropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f),
                    rotationDegrees = 270,
                )
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/1"))

            viewModel.onCropConfirmed(transform)
            advanceUntilIdle()

            assertEquals(1, imageCropper.calls.size)
            assertEquals(
                original.toList(),
                imageCropper.calls
                    .single()
                    .first
                    .toList(),
            )
            assertEquals(transform, imageCropper.calls.single().second)
            assertEquals(
                cropped.toList(),
                folder.readImage("handnote_1797854400000.png")?.toList(),
            )
            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(null, viewModel.state.value.importError)
        }

    @Test
    fun onCropConfirmedMapsNoFolderToImportError() =
        runTest(dispatcher) {
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/1"))

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(GalleryImportError.NO_FOLDER, viewModel.state.value.importError)
            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(false, viewModel.state.value.importing)
        }

    @Test
    fun onCropConfirmedMapsUnreadableToImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/missing"))

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(GalleryImportError.UNREADABLE, viewModel.state.value.importError)
            assertEquals(null, viewModel.state.value.pendingImportUri)
        }

    @Test
    fun onCropConfirmedMapsWriteFailedToImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.failWrite = true
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/1"))

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(GalleryImportError.WRITE_FAILED, viewModel.state.value.importError)
            assertEquals(null, viewModel.state.value.pendingImportUri)
        }

    @Test
    fun onImportCancelledClearsPendingImportWithoutSaving() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            uriReader.responses["content://picker/2"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(
                listOf("content://picker/1", "content://picker/2"),
            )

            viewModel.onImportCancelled()

            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(emptyList<String>(), viewModel.state.value.pendingImportUris)
            assertEquals(null, viewModel.state.value.importError)
            assertTrue(uriReader.calls.isEmpty())
            assertEquals(GalleryContent.Empty, viewModel.state.value.content)
        }

    @Test
    fun onCropConfirmedStaysImportingAndIgnoresSecondCallWhileInFlight() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://picker/1"] = PNG_IMAGE_BYTES
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/1"))
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate

            viewModel.onCropConfirmed(null)

            assertEquals(true, viewModel.state.value.importing)
            assertEquals("content://picker/1", viewModel.state.value.pendingImportUri)
            viewModel.onCropConfirmed(null)
            assertEquals(listOf("content://picker/1"), uriReader.calls)

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.importing)
            assertEquals(null, viewModel.state.value.pendingImportUri)
            assertEquals(null, viewModel.state.value.importError)
            assertEquals(
                listOf("handnote_1797854400000.png"),
                noteIds(viewModel.state.value),
            )
        }

    @Test
    fun onImportErrorShownClearsImportError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel = createViewModel()
            advanceUntilIdle()
            viewModel.onImportImagesPicked(listOf("content://picker/missing"))
            viewModel.onCropConfirmed(null)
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
private val JPEG_IMAGE_BYTES =
    byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
