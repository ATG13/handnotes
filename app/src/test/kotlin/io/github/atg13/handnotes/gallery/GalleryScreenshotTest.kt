package io.github.atg13.handnotes.gallery

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class GalleryScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun render(
        state: GalleryUiState,
        darkTheme: Boolean = false,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = darkTheme, dynamicColor = false) {
                GalleryScreen(
                    state = state,
                    actions =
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
                )
            }
        }
    }

    private fun screenshot(
        state: GalleryUiState,
        name: String,
        darkTheme: Boolean = false,
    ) {
        render(state, darkTheme)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun notesState(): GalleryUiState {
        val today =
            listOf(
                note("today-1.jpg", 1797853200000L),
                note("today-2.jpg", 1797853100000L),
                note("today-3.jpg", 1797853000000L),
            )
        val yesterday = listOf(note("yesterday-1.jpg", 1797766800000L), note("yesterday-2.jpg", 1797766700000L))
        return GalleryUiState(
            content =
                GalleryContent.Notes(
                    listOf(
                        DaySection("Today", today),
                        DaySection("Yesterday", yesterday),
                    ),
                ),
            folderName = "Handnotes",
        )
    }

    private fun note(
        id: String,
        capturedAt: Long,
        ocrState: OcrState = OcrState.Pending,
    ) = Note(
        id = id,
        contentUri = "content://doc/$id",
        capturedAt = capturedAt,
        caption = "",
        tags = emptyList(),
        ocrText = "",
        ocrState = ocrState,
    )

    @Test
    fun noFolder() {
        screenshot(GalleryUiState(content = GalleryContent.NoFolder), "gallery_no_folder")
    }

    @Test
    fun empty() {
        screenshot(
            GalleryUiState(content = GalleryContent.Empty, folderName = "Handnotes"),
            "gallery_empty",
        )
    }

    @Test
    fun notesLight() {
        screenshot(notesState(), "gallery_notes_light")
    }

    @Test
    fun notesDark() {
        screenshot(notesState(), "gallery_notes_dark", darkTheme = true)
    }

    @Test
    fun folderUnavailable() {
        screenshot(
            GalleryUiState(content = GalleryContent.FolderUnavailable, folderName = "Handnotes"),
            "gallery_folder_unavailable",
        )
    }

    @Test
    fun noResults() {
        screenshot(
            GalleryUiState(
                content = GalleryContent.NoResults,
                folderName = "Handnotes",
                query = "astronomy",
            ),
            "gallery_no_results",
        )
    }

    @Test
    fun notesIndexingLight() {
        val today =
            listOf(
                note("pending.jpg", 1797853200000L, OcrState.Pending),
                note("processing.jpg", 1797853100000L, OcrState.Processing),
                note("failed.jpg", 1797853000000L, OcrState.Failed),
                note("done.jpg", 1797852900000L, OcrState.Done),
            )
        screenshot(
            GalleryUiState(
                content = GalleryContent.Notes(listOf(DaySection("Today", today))),
                folderName = "Handnotes",
                query = "chem",
            ),
            "gallery_notes_indexing_light",
        )
    }
}
