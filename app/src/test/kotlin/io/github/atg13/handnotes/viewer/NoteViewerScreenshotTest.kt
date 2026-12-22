package io.github.atg13.handnotes.viewer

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
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class NoteViewerScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

    private fun actions() =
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

    private fun note(ocrState: OcrState) =
        Note(
            id = "a.jpg",
            contentUri = "content://doc/a.jpg",
            capturedAt = 1797853200000L,
            caption = "Chemistry",
            tags = listOf("school", "exam"),
            ocrText = "H2O",
            ocrState = ocrState,
        )

    private fun screenshot(
        state: NoteViewerUiState,
        name: String,
        darkTheme: Boolean = false,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = darkTheme, dynamicColor = false) {
                NoteViewerScreen(state = state, actions = actions(), clock = fixedClock)
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun viewerLoadedLight() {
        screenshot(
            NoteViewerUiState(content = ViewerContent.Loaded(note(OcrState.Done))),
            "viewer_loaded_light",
        )
    }

    @Test
    fun viewerLoadedDark() {
        screenshot(
            NoteViewerUiState(content = ViewerContent.Loaded(note(OcrState.Done))),
            "viewer_loaded_dark",
            darkTheme = true,
        )
    }

    @Test
    fun viewerOcrFailedLight() {
        screenshot(
            NoteViewerUiState(content = ViewerContent.Loaded(note(OcrState.Failed))),
            "viewer_ocr_failed_light",
        )
    }
}
