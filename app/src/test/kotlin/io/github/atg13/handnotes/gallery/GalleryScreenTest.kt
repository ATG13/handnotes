package io.github.atg13.handnotes.gallery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setContent(
        state: GalleryUiState,
        actions: GalleryActions = GalleryActions(onChooseFolder = {}, onRefresh = {}),
    ) {
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                GalleryScreen(state = state, actions = actions)
            }
        }
    }

    @Test
    fun noFolderShowsPromptAndChooseFolderInvokesCallback() {
        var chooseCount = 0
        setContent(
            GalleryUiState(content = GalleryContent.NoFolder),
            GalleryActions(onChooseFolder = { chooseCount++ }, onRefresh = {}),
        )

        composeTestRule.onNodeWithText("Choose a folder for your notes").assertIsDisplayed()
        composeTestRule.onNodeWithTag("choose-folder-button").performClick()

        assertEquals(1, chooseCount)
    }

    @Test
    fun loadingShowsProgressIndicator() {
        setContent(GalleryUiState(content = GalleryContent.Loading))

        composeTestRule.onNodeWithTag("gallery-loading").assertIsDisplayed()
    }

    @Test
    fun emptyShowsNoNotesMessage() {
        setContent(GalleryUiState(content = GalleryContent.Empty))

        composeTestRule.onNodeWithText("No notes yet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery-empty").assertIsDisplayed()
    }

    @Test
    fun notesShowDayHeadersAndNoteCards() {
        val sections =
            listOf(
                DaySection(
                    label = "Today",
                    notes =
                        listOf(
                            note("a.jpg"),
                            note("b.jpg"),
                        ),
                ),
                DaySection(
                    label = "20 Dec 2026",
                    notes = listOf(note("c.jpg")),
                ),
            )
        setContent(
            GalleryUiState(
                content = GalleryContent.Notes(sections),
                folderName = "Handnotes",
            ),
        )

        composeTestRule.onNodeWithTag("gallery-grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("day-header-Today").assertIsDisplayed()
        composeTestRule.onNodeWithTag("day-header-20 Dec 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("note-card-a.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithTag("note-card-b.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithTag("note-card-c.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithText("Today").assertIsDisplayed()
    }

    @Test
    fun folderUnavailableShowsMessageAndBothActions() {
        var chooseCount = 0
        var refreshCount = 0
        setContent(
            GalleryUiState(content = GalleryContent.FolderUnavailable),
            GalleryActions(onChooseFolder = { chooseCount++ }, onRefresh = { refreshCount++ }),
        )

        composeTestRule.onNodeWithTag("folder-unavailable").assertIsDisplayed()
        composeTestRule.onNodeWithText("Folder unavailable").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").performClick()
        composeTestRule.onNodeWithTag("choose-folder-button").performClick()

        assertEquals(1, chooseCount)
        assertEquals(1, refreshCount)
    }

    @Test
    fun refreshButtonIsHiddenWithoutFolder() {
        setContent(GalleryUiState(content = GalleryContent.Empty, folderName = null))

        composeTestRule.onNodeWithContentDescription("Refresh").assertDoesNotExist()
    }

    @Test
    fun refreshButtonIsDisabledWhileScanning() {
        setContent(
            GalleryUiState(content = GalleryContent.Empty, folderName = "Handnotes", scanning = true),
        )

        composeTestRule.onNodeWithTag("refresh-button").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Scanning").assertIsDisplayed()
    }
}

private fun note(id: String) =
    Note(
        id = id,
        contentUri = "content://doc/$id",
        capturedAt = 1000L,
        caption = "",
        tags = emptyList(),
        ocrText = "",
        ocrState = OcrState.Pending,
    )
