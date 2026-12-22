package io.github.atg13.handnotes.gallery

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
        actions: GalleryActions =
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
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
            GalleryActions(
                onChooseFolder = { chooseCount++ },
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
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
            GalleryActions(
                onChooseFolder = { chooseCount++ },
                onRefresh = { refreshCount++ },
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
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

    @Test
    fun searchFieldIsShownForNotesWhenFolderConfigured() {
        val sections = listOf(DaySection("Today", listOf(note("a.jpg"))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("search-field").assertIsDisplayed()
        composeTestRule.onNodeWithText("Search notes").assertIsDisplayed()
    }

    @Test
    fun searchFieldIsShownForEmptyAndNoResultsWhenFolderConfigured() {
        setContent(
            GalleryUiState(content = GalleryContent.Empty, folderName = "Handnotes"),
        )
        composeTestRule.onNodeWithTag("search-field").assertIsDisplayed()
    }

    @Test
    fun searchFieldIsShownForNoResultsWhenFolderConfigured() {
        setContent(
            GalleryUiState(content = GalleryContent.NoResults, folderName = "Handnotes", query = "xyz"),
        )
        composeTestRule.onNodeWithTag("search-field").assertIsDisplayed()
    }

    @Test
    fun searchFieldIsHiddenWhileLoading() {
        setContent(
            GalleryUiState(content = GalleryContent.Loading, folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("search-field").assertDoesNotExist()
    }

    @Test
    fun searchFieldIsHiddenWithoutFolder() {
        setContent(
            GalleryUiState(content = GalleryContent.Empty, folderName = null),
        )

        composeTestRule.onNodeWithTag("search-field").assertDoesNotExist()
    }

    @Test
    fun searchFieldIsHiddenForNoFolder() {
        setContent(
            GalleryUiState(content = GalleryContent.NoFolder, folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("search-field").assertDoesNotExist()
    }

    @Test
    fun searchFieldIsHiddenForFolderUnavailable() {
        setContent(
            GalleryUiState(content = GalleryContent.FolderUnavailable, folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("search-field").assertDoesNotExist()
    }

    @Test
    fun typingInSearchFieldInvokesOnQueryChange() {
        var latestQuery: String? = null
        val sections = listOf(DaySection("Today", listOf(note("a.jpg"))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = { latestQuery = it },
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
        )

        composeTestRule.onNodeWithTag("search-field").performTextInput("chemistry")

        assertEquals("chemistry", latestQuery)
    }

    @Test
    fun clearSearchButtonInvokesOnQueryChangeWithEmptyString() {
        var latestQuery: String? = null
        val sections = listOf(DaySection("Today", listOf(note("a.jpg"))))
        setContent(
            GalleryUiState(
                content = GalleryContent.Notes(sections),
                folderName = "Handnotes",
                query = "chem",
            ),
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = { latestQuery = it },
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
        )

        composeTestRule.onNodeWithContentDescription("Clear search").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear-search-button").performClick()

        assertEquals("", latestQuery)
    }

    @Test
    fun noResultsShowsMessageAndClearSearchInvokesOnQueryChange() {
        var latestQuery: String? = null
        setContent(
            GalleryUiState(
                content = GalleryContent.NoResults,
                folderName = "Handnotes",
                query = "astronomy",
            ),
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = { latestQuery = it },
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
        )

        composeTestRule.onNodeWithTag("gallery-no-results").assertIsDisplayed()
        composeTestRule.onNodeWithText("No notes match your search").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Try a different word from the caption, tags or OCR text.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear-search-no-results").performClick()

        assertEquals("", latestQuery)
    }

    @Test
    fun pendingAndProcessingNotesShowIndexingBadge() {
        val sections =
            listOf(
                DaySection(
                    label = "Today",
                    notes =
                        listOf(
                            note("p.jpg", OcrState.Pending),
                            note("q.jpg", OcrState.Processing),
                        ),
                ),
            )
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("note-indexing-p.jpg", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("note-indexing-q.jpg", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Indexing…").assertCountEquals(2)
    }

    @Test
    fun failedNoteShowsTextFailedBadge() {
        val sections = listOf(DaySection(label = "Today", notes = listOf(note("f.jpg", OcrState.Failed))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("note-ocr-failed-f.jpg", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Text failed").assertIsDisplayed()
    }

    @Test
    fun doneNoteShowsNoBadge() {
        val sections = listOf(DaySection(label = "Today", notes = listOf(note("d.jpg", OcrState.Done))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
        )

        composeTestRule.onNodeWithTag("note-indexing-d.jpg").assertDoesNotExist()
        composeTestRule.onNodeWithTag("note-ocr-failed-d.jpg").assertDoesNotExist()
        composeTestRule.onNodeWithText("Indexing…").assertDoesNotExist()
        composeTestRule.onNodeWithText("Text failed").assertDoesNotExist()
    }

    @Test
    fun clickingNoteCardInvokesOnNoteClickWithId() {
        var clickedId: String? = null
        val sections = listOf(DaySection("Today", listOf(note("a.jpg"), note("b.jpg"))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = { clickedId = it },
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
        )

        composeTestRule.onNodeWithTag("note-card-b.jpg").performClick()

        assertEquals("b.jpg", clickedId)
    }

    @Test
    fun captureAndImportActionsVisibleOnlyForNotesEmptyAndNoResultsWhenFolderConfigured() {
        val actions =
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = {},
            )
        val state =
            androidx.compose.runtime.mutableStateOf(
                GalleryUiState(
                    content = GalleryContent.Notes(listOf(DaySection("Today", listOf(note("a.jpg"))))),
                    folderName = "Handnotes",
                ),
            )
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                GalleryScreen(state = state.value, actions = actions)
            }
        }

        composeTestRule.onNodeWithTag("capture-fab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("import-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.Empty, folderName = "Handnotes")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("import-button").assertIsDisplayed()

        state.value =
            GalleryUiState(
                content = GalleryContent.NoResults,
                folderName = "Handnotes",
                query = "xyz",
            )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("import-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.Loading, folderName = "Handnotes")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import-button").assertDoesNotExist()

        state.value = GalleryUiState(content = GalleryContent.NoFolder)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import-button").assertDoesNotExist()

        state.value =
            GalleryUiState(content = GalleryContent.FolderUnavailable, folderName = "Handnotes")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import-button").assertDoesNotExist()

        state.value = GalleryUiState(content = GalleryContent.Empty, folderName = null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import-button").assertDoesNotExist()
    }

    @Test
    fun clickingCaptureFabAndImportButtonInvokesCallbacks() {
        var captureCount = 0
        var importCount = 0
        val sections = listOf(DaySection("Today", listOf(note("a.jpg"))))
        setContent(
            GalleryUiState(content = GalleryContent.Notes(sections), folderName = "Handnotes"),
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = { captureCount++ },
                onImportImage = { importCount++ },
                onImportErrorShown = {},
                onOpenSettings = {},
            ),
        )

        composeTestRule.onNodeWithTag("capture-fab").performClick()
        composeTestRule.onNodeWithTag("import-button").performClick()

        assertEquals(1, captureCount)
        assertEquals(1, importCount)
    }

    @Test
    fun importErrorBannerShowsMappedMessageAndDismissInvokesCallback() {
        var dismissCount = 0
        val actions =
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = { dismissCount++ },
                onOpenSettings = {},
            )
        val state =
            androidx.compose.runtime.mutableStateOf(
                GalleryUiState(
                    content = GalleryContent.Empty,
                    folderName = "Handnotes",
                    importError = GalleryImportError.NO_FOLDER,
                ),
            )
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                GalleryScreen(state = state.value, actions = actions)
            }
        }

        composeTestRule.onNodeWithTag("import-error").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose a folder first.").assertIsDisplayed()

        state.value = state.value.copy(importError = GalleryImportError.UNREADABLE)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Couldn't read that image.").assertIsDisplayed()

        state.value = state.value.copy(importError = GalleryImportError.WRITE_FAILED)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Couldn't save the image to the folder.").assertIsDisplayed()

        state.value = state.value.copy(importError = GalleryImportError.SOME_FAILED)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Some images couldn't be imported.").assertIsDisplayed()

        composeTestRule.onNodeWithTag("import-error-dismiss").performClick()
        assertEquals(1, dismissCount)

        state.value = state.value.copy(importError = null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("import-error").assertDoesNotExist()
    }

    @Test
    fun settingsButtonIsVisibleInEveryStateAndInvokesCallback() {
        var settingsCount = 0
        val actions =
            GalleryActions(
                onChooseFolder = {},
                onRefresh = {},
                onQueryChange = {},
                onNoteClick = {},
                onCapturePhoto = {},
                onImportImage = {},
                onImportErrorShown = {},
                onOpenSettings = { settingsCount++ },
            )
        val state = mutableStateOf(GalleryUiState(content = GalleryContent.Loading))
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                GalleryScreen(state = state.value, actions = actions)
            }
        }

        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.NoFolder)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.FolderUnavailable)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.Empty)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()

        state.value = GalleryUiState(content = GalleryContent.NoResults, folderName = "Handnotes", query = "x")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()

        state.value =
            GalleryUiState(
                content = GalleryContent.Notes(listOf(DaySection("Today", listOf(note("a.jpg"))))),
                folderName = "Handnotes",
            )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings-button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings-button").performClick()

        assertEquals(1, settingsCount)
    }
}

private fun note(
    id: String,
    ocrState: OcrState = OcrState.Pending,
) = Note(
    id = id,
    contentUri = "content://doc/$id",
    capturedAt = 1000L,
    caption = "",
    tags = emptyList(),
    ocrText = "",
    ocrState = ocrState,
)
