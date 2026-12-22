package io.github.atg13.handnotes.crop

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CropScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setContent(
        saving: Boolean = false,
        actions: CropActions = CropActions(onCancel = {}, onKeepOriginal = {}, onCrop = {}),
    ) {
        composeTestRule.setContent {
            HandnotesTheme(dynamicColor = false) {
                CropScreen(
                    imageUri = "content://missing/photo",
                    saving = saving,
                    actions = actions,
                )
            }
        }
    }

    @Test
    fun showsTitleImageAndActions() {
        setContent()

        composeTestRule.onNodeWithTag("crop-screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Crop photo").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Photo to crop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("crop-cancel").assertIsEnabled()
        composeTestRule.onNodeWithTag("crop-keep-original").assertIsEnabled()
        composeTestRule.onNodeWithTag("crop-confirm").assertIsEnabled()
    }

    @Test
    fun actionsInvokeCallbacksWithFullCropByDefault() {
        var cancelled = 0
        var kept = 0
        var cropped: CropRect? = null
        setContent(
            actions =
                CropActions(
                    onCancel = { cancelled++ },
                    onKeepOriginal = { kept++ },
                    onCrop = { cropped = it },
                ),
        )

        composeTestRule.onNodeWithTag("crop-cancel").performClick()
        composeTestRule.onNodeWithTag("crop-keep-original").performClick()
        composeTestRule.onNodeWithTag("crop-confirm").performClick()

        assertEquals(1, cancelled)
        assertEquals(1, kept)
        assertEquals(CropRect.Full, cropped)
    }

    @Test
    fun savingShowsProgressAndDisablesActions() {
        setContent(saving = true)

        composeTestRule.onNodeWithTag("crop-saving").assertIsDisplayed()
        composeTestRule.onNodeWithTag("crop-cancel").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("crop-keep-original").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("crop-confirm").assertIsNotEnabled()
    }
}
