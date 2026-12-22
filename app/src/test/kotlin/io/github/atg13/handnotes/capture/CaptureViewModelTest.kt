package io.github.atg13.handnotes.capture

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ocr.FakeOcrEngine
import io.github.atg13.handnotes.ocr.OcrResult
import io.github.atg13.handnotes.storage.FakeImageCropper
import io.github.atg13.handnotes.storage.FakeUriContentReader
import io.github.atg13.handnotes.storage.HandnotesDatabase
import io.github.atg13.handnotes.storage.InMemoryNoteFolder
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
class CaptureViewModelTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var uriReader: FakeUriContentReader
    private lateinit var imageCropper: FakeImageCropper
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var ocrScope: TestScope
    private lateinit var repository: NoteRepository
    private lateinit var viewModel: CaptureViewModel
    private val dispatcher = UnconfinedTestDispatcher()
    private val ocrDispatcher = StandardTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC)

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
        ocrScope = TestScope(ocrDispatcher)
        repository = NoteRepository(db.noteDao(), folder, ocrEngine, ocrScope, uriReader, imageCropper, clock)
        viewModel = CaptureViewModel(repository)
    }

    @After
    fun tearDown() {
        ocrScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun onPhotoCapturedStagesPendingPhotoWithoutSaving() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES

            viewModel.onPhotoCaptured("content://capture/photo")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("content://capture/photo", state.pendingPhotoUri)
            assertEquals(false, state.saving)
            assertEquals(null, state.savedNoteId)
            assertEquals(null, state.error)
            assertTrue(uriReader.calls.isEmpty())
            assertTrue(folder.listImages()?.isEmpty() == true)
        }

    @Test
    fun onPhotoCapturedIgnoresSecondCaptureWhilePending() =
        runTest(dispatcher) {
            viewModel.onPhotoCaptured("content://capture/first")
            viewModel.onPhotoCaptured("content://capture/second")

            assertEquals("content://capture/first", viewModel.state.value.pendingPhotoUri)
        }

    @Test
    fun onCropConfirmedSavesNoteAndSetsSavedNoteId() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            ocrEngine.result = OcrResult.Success(" Captured text ")
            viewModel.onPhotoCaptured("content://capture/photo")

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(false, state.saving)
            assertEquals(null, state.pendingPhotoUri)
            assertEquals("handnote_1000000.png", state.savedNoteId)
            assertEquals(null, state.error)
            assertTrue(imageCropper.calls.isEmpty())
            assertEquals(
                Note(
                    id = "handnote_1000000.png",
                    contentUri = "content://doc/handnote_1000000.png",
                    capturedAt = 3000L,
                    caption = "",
                    tags = emptyList(),
                    ocrText = "",
                    ocrState = OcrState.Pending,
                ),
                repository.notes.first().single(),
            )

            ocrScope.advanceUntilIdle()

            assertEquals(listOf("content://doc/handnote_1000000.png"), ocrEngine.calls)
            assertEquals(
                "Captured text",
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
    fun onCropConfirmedWithCropSavesCroppedBytes() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            imageCropper.result = PNG_CROPPED_BYTES
            val transform =
                ImageTransform(
                    crop = CropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f),
                    rotationDegrees = 90,
                )
            viewModel.onPhotoCaptured("content://capture/photo")

            viewModel.onCropConfirmed(transform)
            advanceUntilIdle()

            assertEquals(1, imageCropper.calls.size)
            assertEquals(
                PNG_CAPTURE_BYTES.toList(),
                imageCropper.calls
                    .single()
                    .first
                    .toList(),
            )
            assertEquals(transform, imageCropper.calls.single().second)
            assertEquals(
                PNG_CROPPED_BYTES.toList(),
                folder.readImage("handnote_1000000.png")?.toList(),
            )
            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
        }

    @Test
    fun onCropConfirmedStaysSavingAndIgnoresSecondCallWhileInFlight() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/first"] = PNG_CAPTURE_BYTES
            uriReader.responses["content://capture/second"] = PNG_CAPTURE_BYTES
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate
            viewModel.onPhotoCaptured("content://capture/first")

            viewModel.onCropConfirmed(null)

            assertEquals(true, viewModel.state.value.saving)
            assertEquals("content://capture/first", viewModel.state.value.pendingPhotoUri)
            viewModel.onCropConfirmed(null)
            viewModel.onPhotoCaptured("content://capture/second")
            assertEquals(true, viewModel.state.value.saving)
            assertEquals("content://capture/first", viewModel.state.value.pendingPhotoUri)
            assertEquals(listOf("content://capture/first"), uriReader.calls)

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.saving)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
            assertEquals(listOf("content://capture/first"), uriReader.calls)
        }

    @Test
    fun onCropConfirmedMapsNoFolderError() =
        runTest(dispatcher) {
            viewModel.onPhotoCaptured("content://capture/photo")
            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.saving)
            assertEquals(null, viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals(CaptureError.NoFolder, viewModel.state.value.error)
        }

    @Test
    fun onCropConfirmedMapsUnreadableError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel.onPhotoCaptured("content://capture/missing")

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.saving)
            assertEquals(null, viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals(CaptureError.Unreadable, viewModel.state.value.error)
        }

    @Test
    fun onCropConfirmedMapsWriteFailedError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.failWrite = true
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            viewModel.onPhotoCaptured("content://capture/photo")

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.saving)
            assertEquals(null, viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals(CaptureError.WriteFailed, viewModel.state.value.error)
        }

    @Test
    fun onCropCancelledClearsPendingPhotoWithoutSaving() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            viewModel.onPhotoCaptured("content://capture/photo")

            viewModel.onCropCancelled()

            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals(false, viewModel.state.value.saving)
            assertEquals(null, viewModel.state.value.savedNoteId)
            assertTrue(uriReader.calls.isEmpty())
        }

    @Test
    fun onCropCancelledIsIgnoredWhileSaving() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate
            viewModel.onPhotoCaptured("content://capture/photo")
            viewModel.onCropConfirmed(null)

            viewModel.onCropCancelled()

            assertEquals("content://capture/photo", viewModel.state.value.pendingPhotoUri)
            assertEquals(true, viewModel.state.value.saving)

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
        }

    @Test
    fun onCaptureFailedSetsUnreadableError() =
        runTest(dispatcher) {
            viewModel.onCaptureFailed()

            assertEquals(CaptureError.Unreadable, viewModel.state.value.error)
        }

    @Test
    fun onEnterClearsError() =
        runTest(dispatcher) {
            viewModel.onCaptureFailed()
            assertEquals(CaptureError.Unreadable, viewModel.state.value.error)

            viewModel.onEnter()

            assertEquals(null, viewModel.state.value.error)
        }

    @Test
    fun onEnterKeepsSavingAndSavedNoteId() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            val gate = CompletableDeferred<Unit>()
            folder.listGate = gate
            viewModel.onPhotoCaptured("content://capture/photo")
            viewModel.onCropConfirmed(null)

            viewModel.onEnter()

            assertEquals(true, viewModel.state.value.saving)
            assertEquals("content://capture/photo", viewModel.state.value.pendingPhotoUri)
            assertEquals(null, viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.error)

            folder.listGate = null
            gate.complete(Unit)
            advanceUntilIdle()
            viewModel.onEnter()

            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.error)

            viewModel.onSavedHandled()

            assertEquals(null, viewModel.state.value.savedNoteId)
        }

    @Test
    fun onSavedHandledClearsSavedNoteId() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            viewModel.onPhotoCaptured("content://capture/photo")
            viewModel.onCropConfirmed(null)
            advanceUntilIdle()
            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)

            viewModel.onSavedHandled()

            assertEquals(null, viewModel.state.value.savedNoteId)
            assertEquals(null, viewModel.state.value.pendingPhotoUri)
            assertEquals(null, viewModel.state.value.error)
        }

    @Test
    fun onPhotoCapturedClearsPreviousErrorOnNewAttempt() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            viewModel.onPhotoCaptured("content://capture/missing")
            viewModel.onCropConfirmed(null)
            advanceUntilIdle()
            assertEquals(CaptureError.Unreadable, viewModel.state.value.error)
            uriReader.responses["content://capture/valid"] = PNG_CAPTURE_BYTES

            viewModel.onPhotoCaptured("content://capture/valid")

            assertEquals(null, viewModel.state.value.error)
            assertEquals("content://capture/valid", viewModel.state.value.pendingPhotoUri)

            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.error)
            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
        }

    @Test
    fun onCaptureFailedIsIgnoredAfterNoteSaved() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            uriReader.responses["content://capture/photo"] = PNG_CAPTURE_BYTES
            viewModel.onPhotoCaptured("content://capture/photo")
            viewModel.onCropConfirmed(null)
            advanceUntilIdle()

            viewModel.onCaptureFailed()

            assertEquals(null, viewModel.state.value.error)
            assertEquals("handnote_1000000.png", viewModel.state.value.savedNoteId)
        }
}

private val PNG_CAPTURE_BYTES =
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x42)
private val PNG_CROPPED_BYTES =
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x43)
