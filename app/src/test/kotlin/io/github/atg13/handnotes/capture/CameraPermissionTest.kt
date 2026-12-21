package io.github.atg13.handnotes.capture

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
class CameraPermissionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun showsMessageAndInvokesOpenSettingsAndBackCallbacks() {
        var backCount = 0
        var settingsCount = 0
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                CameraPermissionDenied(
                    onBack = { backCount++ },
                    onOpenSettings = { settingsCount++ },
                )
            }
        }

        composeTestRule.onNodeWithTag("camera-permission-denied").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Camera permission is needed to photograph notes.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Open settings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open-settings-button").performClick()
        composeTestRule.onNodeWithTag("camera-permission-back").performClick()

        assertEquals(1, settingsCount)
        assertEquals(1, backCount)
    }
}
