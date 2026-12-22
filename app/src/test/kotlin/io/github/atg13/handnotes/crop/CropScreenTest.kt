package io.github.atg13.handnotes.crop

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import io.github.atg13.handnotes.library.ImageTransform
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
        composeTestRule.onNodeWithTag("crop-rotate").assertIsEnabled()
        composeTestRule.onNodeWithTag("crop-cancel").assertIsEnabled()
        composeTestRule.onNodeWithTag("crop-keep-original").assertIsEnabled()
        composeTestRule.onNodeWithTag("crop-confirm").assertIsEnabled()
    }

    @Test
    fun actionsInvokeCallbacksWithFullCropByDefault() {
        var cancelled = 0
        var kept = 0
        var transformed: ImageTransform? = null
        setContent(
            actions =
                CropActions(
                    onCancel = { cancelled++ },
                    onKeepOriginal = { kept++ },
                    onCrop = { transformed = it },
                ),
        )

        composeTestRule.onNodeWithTag("crop-cancel").performClick()
        composeTestRule.onNodeWithTag("crop-keep-original").performClick()
        composeTestRule.onNodeWithTag("crop-confirm").performClick()

        assertEquals(1, cancelled)
        assertEquals(1, kept)
        assertEquals(ImageTransform(), transformed)
    }

    @Test
    fun rotateCyclesInQuarterTurnsAndConfirmsRotation() {
        var transformed: ImageTransform? = null
        setContent(
            actions =
                CropActions(
                    onCancel = {},
                    onKeepOriginal = {},
                    onCrop = { transformed = it },
                ),
        )

        composeTestRule.onNodeWithContentDescription("Rotate 90°").performClick()
        composeTestRule.onNodeWithTag("crop-confirm").performClick()

        assertEquals(ImageTransform(rotationDegrees = 90), transformed)
    }

    @Test
    fun rotateWrapsAfterFourQuarterTurns() {
        var transformed: ImageTransform? = null
        setContent(
            actions =
                CropActions(
                    onCancel = {},
                    onKeepOriginal = {},
                    onCrop = { transformed = it },
                ),
        )

        repeat(4) { composeTestRule.onNodeWithTag("crop-rotate").performClick() }
        composeTestRule.onNodeWithTag("crop-confirm").performClick()

        assertEquals(ImageTransform(rotationDegrees = 0), transformed)
    }

    @Test
    fun keepOriginalIsHiddenWhenActionIsAbsent() {
        setContent(actions = CropActions(onCancel = {}, onCrop = {}))

        composeTestRule.onNodeWithTag("crop-keep-original").assertDoesNotExist()
    }

    @Test
    fun savingShowsProgressAndDisablesActions() {
        setContent(saving = true)

        composeTestRule.onNodeWithTag("crop-saving").assertIsDisplayed()
        composeTestRule.onNodeWithTag("crop-rotate").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("crop-cancel").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("crop-keep-original").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("crop-confirm").assertIsNotEnabled()
    }

    @Test
    fun previewHelpersKeepRotatedImagesInsideAvailableBounds() {
        val image = IntSize(400, 200)

        assertEquals(image, rotatedSize(image, 0))
        assertEquals(IntSize(200, 400), rotatedSize(image, 90))
        assertEquals(image, rotatedSize(image, 180))
        assertEquals(IntSize(200, 400), rotatedSize(image, 270))

        assertEquals(1f, previewScaleFactor(IntSize(400, 400), image, 90, 24f), 0.0001f)
        assertEquals(0.63768f, previewScaleFactor(IntSize(600, 400), image, 90, 24f), 0.001f)
        assertEquals(1f, previewScaleFactor(IntSize(600, 400), null, 90, 24f), 0.0001f)
    }
}
