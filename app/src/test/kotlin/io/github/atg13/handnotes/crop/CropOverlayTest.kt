package io.github.atg13.handnotes.crop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.atg13.handnotes.library.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h400dp-mdpi")
class CropOverlayTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var crop by mutableStateOf(CropRect.Full)

    private fun setContent(enabled: Boolean = true) {
        crop = CropRect.Full
        composeTestRule.setContent {
            Box(modifier = Modifier.size(400.dp)) {
                CropOverlay(
                    imageSize = IntSize(400, 200),
                    crop = crop,
                    enabled = enabled,
                    onCropChange = { crop = it },
                    modifier = Modifier.fillMaxSize().testTag("crop-overlay"),
                )
            }
        }
    }

    @Test
    fun draggingTopLeftHandleUpdatesNormalizedCrop() {
        setContent()

        // Image is 400x200 fit into 352x352 inside 24px padding: rect (24,112)-(376,288).
        composeTestRule.onNodeWithTag("crop-overlay").performTouchInput {
            swipe(
                start = Offset(24f, 112f),
                end = Offset(124f, 212f),
                durationMillis = 200,
            )
        }

        composeTestRule.runOnIdle {
            assertEquals(0.284f, crop.left, 0.06f)
            assertEquals(0.568f, crop.top, 0.06f)
            assertEquals(1f, crop.right)
            assertEquals(1f, crop.bottom)
        }
    }

    @Test
    fun draggingBottomRightHandleUpdatesNormalizedCrop() {
        setContent()

        composeTestRule.onNodeWithTag("crop-overlay").performTouchInput {
            swipe(
                start = Offset(376f, 288f),
                end = Offset(276f, 188f),
                durationMillis = 200,
            )
        }

        composeTestRule.runOnIdle {
            assertEquals(0f, crop.left)
            assertEquals(0f, crop.top)
            assertEquals(0.716f, crop.right, 0.06f)
            assertEquals(0.432f, crop.bottom, 0.06f)
        }
    }

    @Test
    fun disabledOverlayIgnoresDrags() {
        setContent(enabled = false)

        composeTestRule.onNodeWithTag("crop-overlay").performTouchInput {
            swipe(start = Offset(24f, 112f), end = Offset(124f, 212f), durationMillis = 200)
        }

        composeTestRule.runOnIdle {
            assertEquals(CropRect.Full, crop)
        }
    }

    @Test
    fun accessibilityActionsShrinkAndResetCrop() {
        setContent()

        val node = composeTestRule.onNodeWithTag("crop-overlay").fetchSemanticsNode()
        val actions = node.config[SemanticsActions.CustomActions]
        val shrinkLeft = actions.first { it.label == "Crop from left" }
        composeTestRule.runOnIdle {
            assertTrue(shrinkLeft.action())
        }
        composeTestRule.runOnIdle {
            assertEquals(0.05f, crop.left, 0.0001f)
            assertEquals(1f, crop.right)
        }

        val reset = node.config[SemanticsActions.CustomActions].first { it.label == "Reset crop" }
        composeTestRule.runOnIdle {
            assertTrue(reset.action())
        }
        composeTestRule.runOnIdle {
            assertEquals(CropRect.Full, crop)
        }
    }
}
