package io.github.atg13.handnotes.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteViewerScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun note(
        id: String,
        caption: String = "",
        tags: List<String> = emptyList(),
        ocrText: String = "",
        ocrState: OcrState = OcrState.Done,
    ) = Note(
        id = id,
        contentUri = "content://doc/$id",
        capturedAt = 1000L,
        caption = caption,
        tags = tags,
        ocrText = ocrText,
        ocrState = ocrState,
    )

    private fun noopActions() =
        NoteViewerActions(
            onBack = {},
            onShare = {},
            onRetryOcr = {},
            onEdit = {},
            onEditImage = {},
            onCaptionChange = {},
            onTagsChange = {},
            onOcrTextChange = {},
            onSaveEdits = {},
            onDismissPanel = {},
            onDelete = {},
            onConfirmDelete = {},
            onPageSelected = {},
        )

    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

    private fun setContent(
        state: NoteViewerUiState,
        actions: NoteViewerActions = noopActions(),
        clock: Clock = fixedClock,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                NoteViewerScreen(state = state, actions = actions, clock = clock)
            }
        }
    }

    @Test
    fun loadingShowsProgressIndicator() {
        setContent(NoteViewerUiState(content = ViewerContent.Loading))

        composeTestRule.onNodeWithTag("viewer-loading").assertIsDisplayed()
    }

    @Test
    fun missingShowsEmptyMissingTag() {
        setContent(NoteViewerUiState(content = ViewerContent.Missing))

        composeTestRule.onNodeWithTag("viewer-missing").assertIsDisplayed()
    }

    @Test
    fun loadedShowsImageAndToolbarActionsInvokeCallbacks() {
        val note =
            Note(
                id = "a.jpg",
                contentUri = "content://doc/a.jpg",
                capturedAt = 1000L,
                caption = "Chemistry",
                tags = listOf("school"),
                ocrText = "H2O",
                ocrState = OcrState.Done,
            )
        var backCount = 0
        var editCount = 0
        var editImageCount = 0
        var deleteCount = 0
        var sharedNote: Note? = null
        val actions =
            noopActions().copy(
                onBack = { backCount++ },
                onShare = { sharedNote = it },
                onEdit = { editCount++ },
                onEditImage = { editImageCount++ },
                onDelete = { deleteCount++ },
            )
        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note)), actions)

        composeTestRule.onNodeWithTag("note-image").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Note photo").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.onNodeWithContentDescription("Share note").performClick()
        composeTestRule.onNodeWithContentDescription("Crop or rotate image").performClick()
        composeTestRule.onNodeWithContentDescription("Edit note details").performClick()
        composeTestRule.onNodeWithContentDescription("Delete note").performClick()

        assertEquals(1, backCount)
        assertEquals(1, editCount)
        assertEquals(1, editImageCount)
        assertEquals(1, deleteCount)
        assertEquals(note, sharedNote)
    }

    @Test
    fun loadedNoteShowsImageDateAndDaysAgoInsteadOfNoteTitle() {
        val note =
            note("a.jpg").copy(
                capturedAt = Instant.parse("2026-12-21T11:40:00Z").toEpochMilli(),
            )

        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note)))

        composeTestRule.onNodeWithText("21 Dec 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("(1 day ago)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Note").assertDoesNotExist()
    }

    @Test
    fun swipingPagerReportsNextImageSelection() {
        val first = note("a.jpg")
        val second = note("b.jpg")
        var selected: Int? = null
        val actions = noopActions().copy(onPageSelected = { selected = it })
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(first),
                pages = listOf(first, second),
                currentPage = 0,
            ),
            actions,
        )

        composeTestRule.onNodeWithTag("note-pager").performTouchInput { swipeLeft() }
        composeTestRule.waitUntil(timeoutMillis = 5_000) { selected == 1 }

        assertEquals(1, selected)
    }

    @Test
    fun failedNoteShowsRetryButtonThatInvokesCallback() {
        val note = note("a.jpg", ocrState = OcrState.Failed)
        var retryCount = 0
        setContent(
            NoteViewerUiState(content = ViewerContent.Loaded(note)),
            noopActions().copy(onRetryOcr = { retryCount++ }),
        )

        composeTestRule.onNodeWithText("Text failed").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry-ocr-button").assertIsDisplayed().performClick()

        assertEquals(1, retryCount)
    }

    @Test
    fun pendingNoteShowsIndexingWithoutRetry() {
        val note = note("a.jpg", ocrState = OcrState.Pending)
        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note)))

        composeTestRule.onNodeWithTag("viewer-indexing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Indexing…").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry-ocr-button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Text failed").assertDoesNotExist()
    }

    @Test
    fun processingNoteShowsIndexingWithoutRetry() {
        val note = note("a.jpg", ocrState = OcrState.Processing)
        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note)))

        composeTestRule.onNodeWithTag("viewer-indexing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Indexing…").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry-ocr-button").assertDoesNotExist()
    }

    @Test
    fun doneNoteShowsNoOcrStatusOrRetry() {
        val note = note("a.jpg", ocrState = OcrState.Done)
        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note)))

        composeTestRule.onNodeWithTag("viewer-indexing").assertDoesNotExist()
        composeTestRule.onNodeWithTag("retry-ocr-button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Text failed").assertDoesNotExist()
        composeTestRule.onNodeWithText("Indexing…").assertDoesNotExist()
    }

    @Test
    fun deleteFailureShowsErrorBanner() {
        val note = note("a.jpg")
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(note),
                deleteFailed = true,
            ),
        )

        composeTestRule.onNodeWithTag("viewer-delete-error").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Couldn't delete this note. Check the folder and try again.")
            .assertIsDisplayed()
    }

    @Test
    fun deleteConfirmDialogShowsTitleBodyAndInvokesCallbacks() {
        var confirmCount = 0
        var dismissCount = 0
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(note("a.jpg")),
                panel = ViewerPanel.DeleteConfirm,
            ),
            noopActions().copy(
                onConfirmDelete = { confirmCount++ },
                onDismissPanel = { dismissCount++ },
            ),
        )

        composeTestRule.onNodeWithText("Delete this note?").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "This removes the image file from the folder and its caption, tags and OCR text. This can't be undone.",
            ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm-delete-button").performClick()
        composeTestRule.onNodeWithTag("cancel-delete-button").performClick()

        assertEquals(1, confirmCount)
        assertEquals(1, dismissCount)
    }

    @Test
    fun editDraftSheetShowsPrefilledFieldsAndInvokesCallbacks() {
        val captionValues = mutableListOf<String>()
        val tagsValues = mutableListOf<String>()
        val ocrValues = mutableListOf<String>()
        var saveCount = 0
        var dismissCount = 0
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(note("a.jpg")),
                panel =
                    ViewerPanel.EditDraft(
                        caption = "Chem",
                        tagsInput = "school, exam",
                        ocrText = "H2O",
                    ),
            ),
            noopActions().copy(
                onCaptionChange = { captionValues += it },
                onTagsChange = { tagsValues += it },
                onOcrTextChange = { ocrValues += it },
                onSaveEdits = { saveCount++ },
                onDismissPanel = { dismissCount++ },
            ),
        )

        composeTestRule.onNodeWithTag("caption-field").assertTextContains("Chem").performTextReplacement("New caption")
        composeTestRule
            .onNodeWithTag(
                "tags-field",
            ).assertTextContains("school, exam")
            .performTextReplacement("new, tags")
        composeTestRule.onNodeWithTag("ocr-text-field").assertTextContains("H2O").performTextReplacement("New ocr")
        composeTestRule.onNodeWithTag("save-details-button").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()

        assertTrue(captionValues.contains("New caption"))
        assertTrue(tagsValues.contains("new, tags"))
        assertTrue(ocrValues.contains("New ocr"))
        assertEquals(1, saveCount)
        assertEquals(1, dismissCount)
    }

    @Test
    fun editDraftSavingDisablesSaveButton() {
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(note("a.jpg")),
                panel =
                    ViewerPanel.EditDraft(
                        caption = "Chem",
                        tagsInput = "",
                        ocrText = "",
                        saving = true,
                    ),
            ),
        )

        composeTestRule.onNodeWithTag("save-details-button").assertIsNotEnabled()
    }

    @Test
    fun imageEditFailureShowsErrorBanner() {
        setContent(
            NoteViewerUiState(
                content = ViewerContent.Loaded(note("a.jpg")),
                imageEditFailed = true,
            ),
        )

        composeTestRule.onNodeWithTag("viewer-image-edit-error").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Couldn't save the cropped or rotated image. Check the folder and try again.")
            .assertIsDisplayed()
    }

    @Test
    fun pinchingImageRunsWithoutCrashing() {
        setContent(NoteViewerUiState(content = ViewerContent.Loaded(note("a.jpg"))))

        composeTestRule.onNodeWithTag("note-image").performTouchInput {
            val centerPoint = center
            pinch(
                start0 = centerPoint + Offset(-20f, 0f),
                end0 = centerPoint + Offset(-80f, 0f),
                start1 = centerPoint + Offset(20f, 0f),
                end1 = centerPoint + Offset(80f, 0f),
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("note-image").assertIsDisplayed()
    }
}
