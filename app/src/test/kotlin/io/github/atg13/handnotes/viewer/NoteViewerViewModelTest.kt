package io.github.atg13.handnotes.viewer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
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
import kotlinx.coroutines.test.StandardTestDispatcher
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
class NoteViewerViewModelTest {
    private lateinit var db: HandnotesDatabase
    private lateinit var folder: InMemoryNoteFolder
    private lateinit var imageCropper: FakeImageCropper
    private lateinit var ocrEngine: FakeOcrEngine
    private lateinit var repository: NoteRepository
    private lateinit var viewModel: NoteViewerViewModel
    private val dispatcher = UnconfinedTestDispatcher()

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
        imageCropper = FakeImageCropper()
        ocrEngine = FakeOcrEngine()
        repository =
            NoteRepository(
                db.noteDao(),
                folder,
                ocrEngine,
                CoroutineScope(Dispatchers.Unconfined),
                FakeUriContentReader(),
                imageCropper,
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
            )
        viewModel = NoteViewerViewModel(repository)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun note(
        id: String,
        caption: String = "",
        tags: String = "",
        ocrText: String = "",
        ocrState: String = "Done",
        contentUri: String = "content://doc/$id",
        capturedAt: Long = 1000L,
    ): Note {
        db.noteDao().upsert(
            NoteEntity(
                id = id,
                contentUri = contentUri,
                capturedAt = capturedAt,
                caption = caption,
                tags = tags,
                ocrText = ocrText,
                ocrState = ocrState,
            ),
        )
        return Note(
            id = id,
            contentUri = contentUri,
            capturedAt = capturedAt,
            caption = caption,
            tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            ocrText = ocrText,
            ocrState = OcrState.fromName(ocrState),
        )
    }

    @Test
    fun openMissingNoteShowsMissing() =
        runTest(dispatcher) {
            viewModel.open("missing.jpg")
            advanceUntilIdle()

            assertEquals(ViewerContent.Missing, viewModel.state.value.content)
        }

    @Test
    fun openExistingNoteShowsLoaded() =
        runTest(dispatcher) {
            val expected = note("a.jpg", caption = "Chemistry", tags = "school, exam", ocrText = "H2O")

            viewModel.open("a.jpg")
            advanceUntilIdle()

            assertEquals(ViewerContent.Loaded(expected), viewModel.state.value.content)
            assertEquals(null, viewModel.state.value.panel)
            assertEquals(false, viewModel.state.value.deleteFailed)
        }

    @Test
    fun editRequestedSeedsDraftFromLoadedNote() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Chemistry", tags = "school, exam", ocrText = "H2O")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onEditRequested()

            assertEquals(
                ViewerPanel.EditDraft(
                    caption = "Chemistry",
                    tagsInput = "school, exam",
                    ocrText = "H2O",
                ),
                viewModel.state.value.panel,
            )
        }

    @Test
    fun fieldCallbacksUpdateEditDraft() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Old", tags = "", ocrText = "Old ocr")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()

            viewModel.onCaptionChange("New caption")
            viewModel.onTagsChange("biology, exam")
            viewModel.onOcrTextChange("CO2")

            assertEquals(
                ViewerPanel.EditDraft(
                    caption = "New caption",
                    tagsInput = "biology, exam",
                    ocrText = "CO2",
                ),
                viewModel.state.value.panel,
            )
        }

    @Test
    fun fieldCallbacksAreIgnoredOutsideEditDraft() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Chemistry")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onCaptionChange("Ignored")
            viewModel.onTagsChange("ignored")
            viewModel.onOcrTextChange("ignored")

            assertEquals(null, viewModel.state.value.panel)
        }

    @Test
    fun editDismissClearsPanelWithoutSaving() =
        runTest(dispatcher) {
            val expected = note("a.jpg", caption = "Old caption", ocrText = "Old ocr")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()
            viewModel.onCaptionChange("Draft caption")
            viewModel.onOcrTextChange("Draft ocr")

            viewModel.onEditDismiss()
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.panel)
            assertEquals(ViewerContent.Loaded(expected), viewModel.state.value.content)
            assertEquals("Old caption", db.noteDao().getById("a.jpg")?.caption)
            assertEquals("Old ocr", db.noteDao().getById("a.jpg")?.ocrText)
        }

    @Test
    fun saveEditsPersistsTrimmedValuesAndClosesPanel() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Old", tags = "old", ocrText = "Old ocr", ocrState = "Failed")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()
            viewModel.onCaptionChange("  New caption  ")
            viewModel.onTagsChange(" school, exam, school, , ")
            viewModel.onOcrTextChange("  New ocr  ")

            viewModel.onSaveEdits()
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.panel)
            assertEquals(
                ViewerContent.Loaded(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a.jpg",
                        capturedAt = 1000L,
                        caption = "New caption",
                        tags = listOf("school", "exam"),
                        ocrText = "New ocr",
                        ocrState = OcrState.Failed,
                    ),
                ),
                viewModel.state.value.content,
            )
            assertEquals("school,exam", db.noteDao().getById("a.jpg")?.tags)
        }

    @Test
    fun saveEditsSetsSavingAndIgnoresSecondSaveWhileInFlight() {
        val standard = StandardTestDispatcher()
        Dispatchers.setMain(standard)
        val guardedViewModel = NoteViewerViewModel(repository)
        runTest(standard) {
            db.noteDao().upsert(
                NoteEntity(
                    id = "a.jpg",
                    contentUri = "content://doc/a.jpg",
                    capturedAt = 1000L,
                    caption = "Old",
                    tags = "",
                    ocrText = "Old ocr",
                    ocrState = "Done",
                ),
            )
            guardedViewModel.open("a.jpg")
            advanceUntilIdle()
            guardedViewModel.onEditRequested()
            guardedViewModel.onCaptionChange("First")
            guardedViewModel.onOcrTextChange("First ocr")

            guardedViewModel.onSaveEdits()
            assertEquals(
                ViewerPanel.EditDraft(
                    caption = "First",
                    tagsInput = "",
                    ocrText = "First ocr",
                    saving = true,
                ),
                guardedViewModel.state.value.panel,
            )

            guardedViewModel.onCaptionChange("Second")
            guardedViewModel.onSaveEdits()
            assertEquals(true, (guardedViewModel.state.value.panel as ViewerPanel.EditDraft).saving)

            advanceUntilIdle()

            assertEquals(null, guardedViewModel.state.value.panel)
            assertEquals("First", db.noteDao().getById("a.jpg")?.caption)
            assertEquals("First ocr", db.noteDao().getById("a.jpg")?.ocrText)
        }
    }

    @Test
    fun deleteRequestedShowsDeleteConfirm() =
        runTest(dispatcher) {
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onDeleteRequested()

            assertEquals(ViewerPanel.DeleteConfirm, viewModel.state.value.panel)
            assertEquals(false, viewModel.state.value.deleteFailed)
        }

    @Test
    fun deleteDismissClearsPanel() =
        runTest(dispatcher) {
            val expected = note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onDeleteRequested()

            viewModel.onDeleteDismiss()

            assertEquals(null, viewModel.state.value.panel)
            assertEquals(ViewerContent.Loaded(expected), viewModel.state.value.content)
        }

    @Test
    fun confirmDeleteSuccessRemovesNoteAndShowsMissing() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onDeleteRequested()

            viewModel.confirmDelete()
            advanceUntilIdle()

            assertEquals(ViewerContent.Missing, viewModel.state.value.content)
            assertEquals(null, viewModel.state.value.panel)
            assertEquals(false, viewModel.state.value.deleteFailed)
            assertEquals(null, db.noteDao().getById("a.jpg"))
            assertTrue(folder.listImages().orEmpty().none { it.filename == "a.jpg" })
        }

    @Test
    fun confirmDeleteFailureShowsErrorAndKeepsNoteLoaded() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            folder.failDelete = true
            val expected = note("a.jpg", caption = "Keep")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onDeleteRequested()

            viewModel.confirmDelete()
            advanceUntilIdle()

            assertEquals(true, viewModel.state.value.deleteFailed)
            assertEquals(null, viewModel.state.value.panel)
            assertEquals(ViewerContent.Loaded(expected), viewModel.state.value.content)
            assertEquals("Keep", db.noteDao().getById("a.jpg")?.caption)
            assertEquals(listOf("a.jpg"), folder.listImages()?.map { it.filename })
        }

    @Test
    fun deleteRequestedClearsPreviousDeleteError() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            folder.failDelete = true
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onDeleteRequested()
            viewModel.confirmDelete()
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.deleteFailed)

            viewModel.onDeleteRequested()

            assertEquals(false, viewModel.state.value.deleteFailed)
            assertEquals(ViewerPanel.DeleteConfirm, viewModel.state.value.panel)
        }

    @Test
    fun retryOcrOnFailedNoteEventuallyShowsDoneText() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            note("a.jpg", ocrText = "", ocrState = "Failed")
            ocrEngine.result = OcrResult.Success("  Fresh text  ")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            assertEquals(OcrState.Failed, (viewModel.state.value.content as ViewerContent.Loaded).note.ocrState)

            viewModel.onRetryOcr()
            advanceUntilIdle()

            assertEquals(listOf("content://doc/a.jpg"), ocrEngine.calls)
            assertEquals(
                ViewerContent.Loaded(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a.jpg",
                        capturedAt = 1000L,
                        caption = "",
                        tags = emptyList(),
                        ocrText = "Fresh text",
                        ocrState = OcrState.Done,
                    ),
                ),
                viewModel.state.value.content,
            )
        }

    @Test
    fun openNewIdSwitchesObservationAndIgnoresPreviousNoteUpdates() =
        runTest(dispatcher) {
            val first = note("a.jpg", caption = "A")
            val second = note("b.jpg", caption = "B")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            assertEquals(ViewerContent.Loaded(first), viewModel.state.value.content)

            viewModel.open("b.jpg")
            advanceUntilIdle()

            assertEquals(ViewerContent.Loaded(second), viewModel.state.value.content)
            db.noteDao().updateMetadata("a.jpg", "A changed", "", "")
            advanceUntilIdle()
            assertEquals(ViewerContent.Loaded(second), viewModel.state.value.content)
        }

    @Test
    fun openDraftSurvivesNoteUpdatesFromOcr() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Old", tags = "school", ocrText = "", ocrState = "Pending")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()
            viewModel.onCaptionChange("Draft caption")

            db.noteDao().updateOcr("a.jpg", "Indexed text", "Done")
            advanceUntilIdle()

            assertEquals(
                ViewerContent.Loaded(
                    Note(
                        id = "a.jpg",
                        contentUri = "content://doc/a.jpg",
                        capturedAt = 1000L,
                        caption = "Old",
                        tags = listOf("school"),
                        ocrText = "Indexed text",
                        ocrState = OcrState.Done,
                    ),
                ),
                viewModel.state.value.content,
            )
            assertEquals(
                ViewerPanel.EditDraft(
                    caption = "Draft caption",
                    tagsInput = "school",
                    ocrText = "",
                ),
                viewModel.state.value.panel,
            )
        }

    @Test
    fun openSameIdIsIdempotentAndPreservesOpenPanel() =
        runTest(dispatcher) {
            note("a.jpg", caption = "Chemistry")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()
            viewModel.onCaptionChange("Draft")

            viewModel.open("a.jpg")
            advanceUntilIdle()

            assertEquals(
                ViewerPanel.EditDraft(caption = "Draft", tagsInput = "", ocrText = ""),
                viewModel.state.value.panel,
            )
        }

    @Test
    fun closeResetsStateAndAllowsReopeningSameNote() =
        runTest(dispatcher) {
            note("a.jpg", caption = "A")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            viewModel.onEditRequested()
            assertEquals(
                ViewerPanel.EditDraft(caption = "A", tagsInput = "", ocrText = ""),
                viewModel.state.value.panel,
            )

            viewModel.close()
            assertEquals(NoteViewerUiState(), viewModel.state.value)

            viewModel.open("a.jpg")
            advanceUntilIdle()
            assertEquals("a.jpg", (viewModel.state.value.content as ViewerContent.Loaded).note.id)
            assertEquals(null, viewModel.state.value.panel)
        }

    @Test
    fun actionsAreIgnoredWhileNoteIsMissing() =
        runTest(dispatcher) {
            viewModel.open("missing.jpg")
            advanceUntilIdle()

            viewModel.onEditRequested()
            viewModel.onEditImageRequested()
            viewModel.onDeleteRequested()
            viewModel.onRetryOcr()
            advanceUntilIdle()

            assertEquals(ViewerContent.Missing, viewModel.state.value.content)
            assertEquals(null, viewModel.state.value.panel)
            assertTrue(ocrEngine.calls.isEmpty())
        }

    @Test
    fun openLoadsAllNotesAsPagesAndStartsAtRequestedNote() =
        runTest(dispatcher) {
            note("a.jpg", capturedAt = 1000L)
            note("b.jpg", capturedAt = 3000L)
            note("c.jpg", capturedAt = 2000L)

            viewModel.open("c.jpg")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf("b.jpg", "c.jpg", "a.jpg"), state.pages.map { it.id })
            assertEquals(1, state.currentPage)
            assertEquals("c.jpg", (state.content as ViewerContent.Loaded).note.id)
        }

    @Test
    fun pageSelectionSwitchesCurrentNoteAndKeepsFollowingUpdates() =
        runTest(dispatcher) {
            note("a.jpg", capturedAt = 1000L, caption = "A")
            note("b.jpg", capturedAt = 3000L, caption = "B")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.currentPage)

            viewModel.onPageSelected(0)
            advanceUntilIdle()
            assertEquals("b.jpg", (viewModel.state.value.content as ViewerContent.Loaded).note.id)
            assertEquals(0, viewModel.state.value.currentPage)

            db.noteDao().updateMetadata("b.jpg", "B changed", "", "")
            advanceUntilIdle()
            assertEquals(
                "B changed",
                (viewModel.state.value.content as ViewerContent.Loaded).note.caption,
            )
        }

    @Test
    fun pageSelectionIgnoresOutOfRangeIndex() =
        runTest(dispatcher) {
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onPageSelected(3)

            assertEquals("a.jpg", (viewModel.state.value.content as ViewerContent.Loaded).note.id)
            assertEquals(0, viewModel.state.value.currentPage)
        }

    @Test
    fun editImageRequestedOpensPanelAndDismissClosesIt() =
        runTest(dispatcher) {
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onEditImageRequested()
            assertEquals(ViewerPanel.EditImage(), viewModel.state.value.panel)

            viewModel.onImageEditDismiss()
            assertEquals(null, viewModel.state.value.panel)
        }

    @Test
    fun confirmingImageEditOverwritesFileAndClosesPanel() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            note("a.jpg", caption = "Keep")
            val gate = CompletableDeferred<Unit>()
            ocrEngine.gate = gate
            viewModel.open("a.jpg")
            advanceUntilIdle()
            val editedBytes = byteArrayOf(9, 8, 7)
            imageCropper.result = editedBytes
            val transform =
                ImageTransform(
                    crop = CropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f),
                    rotationDegrees = 270,
                )

            viewModel.onEditImageRequested()
            viewModel.onImageEditConfirmed(transform)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(null, state.panel)
            assertEquals(false, state.imageEditFailed)
            assertEquals(editedBytes.toList(), folder.readImage("a.jpg")?.toList())
            assertEquals(transform, imageCropper.calls.single().second)
            assertEquals("Keep", (state.content as ViewerContent.Loaded).note.caption)
            assertEquals(listOf("content://doc/a.jpg"), ocrEngine.calls)
            gate.complete(Unit)
        }

    @Test
    fun noOpImageEditClosesPanelWithoutOverwritingFile() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()

            viewModel.onEditImageRequested()
            viewModel.onImageEditConfirmed(ImageTransform())
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.panel)
            assertTrue(imageCropper.calls.isEmpty())
            assertEquals(listOf<Byte>(1), folder.readImage("a.jpg")?.toList())
        }

    @Test
    fun failedImageEditShowsErrorAndKeepsFile() =
        runTest(dispatcher) {
            folder.setFolder("content://tree/notes")
            folder.addImage(FolderImage("a.jpg", "content://doc/a.jpg", 1000L))
            folder.failWrite = true
            note("a.jpg")
            viewModel.open("a.jpg")
            advanceUntilIdle()
            imageCropper.result = byteArrayOf(9, 8, 7)

            viewModel.onEditImageRequested()
            viewModel.onImageEditConfirmed(ImageTransform(rotationDegrees = 90))
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.panel)
            assertEquals(true, viewModel.state.value.imageEditFailed)
            assertEquals(listOf<Byte>(1), folder.readImage("a.jpg")?.toList())
        }
}
