package io.github.atg13.handnotes.capture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun actions() = CaptureActions(onBack = {}, onShutter = {})

    private fun setContent(
        state: CaptureUiState,
        actions: CaptureActions = actions(),
        cameraReady: Boolean = true,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                CaptureScreen(
                    state = state,
                    actions = actions,
                    preview = {
                        Box(modifier = Modifier.fillMaxSize().testTag("fake-preview"))
                    },
                    cameraReady = cameraReady,
                )
            }
        }
    }

    @Test
    fun notReadyDisablesShutterShowsPreparingAndIgnoresClicks() {
        var shutterCount = 0
        setContent(
            CaptureUiState(),
            CaptureActions(onBack = {}, onShutter = { shutterCount++ }),
            cameraReady = false,
        )

        composeTestRule.onNodeWithTag("capture-shutter").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("capture-preparing").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capture-shutter").performClick()

        assertEquals(0, shutterCount)
    }

    @Test
    fun readyEnablesShutterAndHidesPreparing() {
        setContent(CaptureUiState())

        composeTestRule.onNodeWithTag("capture-shutter").assertIsEnabled()
        composeTestRule.onNodeWithTag("capture-preparing").assertDoesNotExist()
    }

    @Test
    fun previewSlotIsRendered() {
        setContent(CaptureUiState())

        composeTestRule.onNodeWithTag("fake-preview").assertIsDisplayed()
    }

    @Test
    fun backAndShutterInvokeCallbacks() {
        var backCount = 0
        var shutterCount = 0
        setContent(
            CaptureUiState(),
            CaptureActions(onBack = { backCount++ }, onShutter = { shutterCount++ }),
        )

        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capture-back").performClick()
        composeTestRule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capture-shutter").performClick()

        assertEquals(1, backCount)
        assertEquals(1, shutterCount)
    }

    @Test
    fun savingShowsProgressAndDisablesShutter() {
        setContent(CaptureUiState(saving = true))

        composeTestRule.onNodeWithTag("capture-saving").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capture-shutter").assertIsNotEnabled()
    }

    @Test
    fun savedNoteIdDisablesShutterWithoutProgress() {
        setContent(CaptureUiState(savedNoteId = "handnote_1.png"))

        composeTestRule.onNodeWithTag("capture-shutter").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("capture-saving").assertDoesNotExist()
    }

    @Test
    fun errorBannerShowsMappedMessagesAndHiddenWhenNoError() {
        val state =
            androidx.compose.runtime.mutableStateOf(CaptureUiState())
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                CaptureScreen(
                    state = state.value,
                    actions = CaptureActions(onBack = {}, onShutter = {}),
                    preview = {},
                    cameraReady = true,
                )
            }
        }

        composeTestRule.onNodeWithTag("capture-error").assertDoesNotExist()

        state.value = CaptureUiState(error = CaptureError.NoFolder)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-error").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose a folder before taking photos.").assertIsDisplayed()

        state.value = CaptureUiState(error = CaptureError.Unreadable)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Couldn't read the photo. Try again.").assertIsDisplayed()

        state.value = CaptureUiState(error = CaptureError.WriteFailed)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Couldn't save the photo to the folder.").assertIsDisplayed()

        state.value = CaptureUiState(error = null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture-error").assertDoesNotExist()
    }
}
