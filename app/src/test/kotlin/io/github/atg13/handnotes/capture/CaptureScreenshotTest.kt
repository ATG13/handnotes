package io.github.atg13.handnotes.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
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
class CaptureScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun screenshot(
        state: CaptureUiState,
        name: String,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                CaptureScreen(
                    state = state,
                    actions = CaptureActions(onBack = {}, onShutter = {}),
                    preview = {
                        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF203040)))
                    },
                    cameraReady = true,
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun captureReadyLight() {
        screenshot(CaptureUiState(), "capture_ready_light")
    }

    @Test
    fun captureErrorLight() {
        screenshot(CaptureUiState(error = CaptureError.Unreadable), "capture_error_light")
    }
}
