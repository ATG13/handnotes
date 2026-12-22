package io.github.atg13.handnotes

import android.os.ParcelFileDescriptor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented end-to-end journey on a real emulator with the seeded notes in
 * `/sdcard/Pictures/Handnotes` (see scripts/e2e.sh). Covers folder picker, scan, on-device ML Kit
 * OCR, search, viewer edit, capture, photo-picker import, crop flow, delete, settings/theme
 * persistence and share.
 */
@RunWith(AndroidJUnit4::class)
class HandnotesE2eTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val device: UiDevice
        get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun fullUserJourney() {
        val packageName = rule.activity.packageName
        shell("pm grant $packageName android.permission.CAMERA")

        // 1. First launch: no folder configured yet.
        awaitText("Choose a folder for your notes")
        rule.onNodeWithTag("choose-folder-button").performClick()
        pickHandnotesFolder()

        // 2. Gallery scans the seeded folder and on-device OCR finishes for all three notes.
        awaitNoteCount(3)
        awaitOcrSettled()

        // 3. Search matches OCR text; no-results state works; clearing restores the grid.
        search("keyboard")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_keyboard.png", useUnmergedTree = true).assertExists()
        search("zzzz-no-such-word")
        awaitTag("gallery-no-results")
        rule.onNodeWithTag("clear-search-no-results").performClick()
        awaitNoteCount(3)

        // 4. Viewer: zoom gesture, edit caption/tags/OCR text, then back to the gallery.
        search("keyboard")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_keyboard.png", useUnmergedTree = true).performClick()
        awaitTag("note-image")
        rule.onNodeWithTag("note-image", useUnmergedTree = true).performTouchInput {
            val centerPoint = center
            pinch(
                start0 = centerPoint + Offset(-20f, 0f),
                end0 = centerPoint + Offset(-80f, 0f),
                start1 = centerPoint + Offset(20f, 0f),
                end1 = centerPoint + Offset(80f, 0f),
            )
        }
        rule.onNodeWithContentDescription("Edit note details", useUnmergedTree = true).performClick()
        awaitTag("caption-field")
        rule.onNodeWithTag("caption-field", useUnmergedTree = true).performTextReplacement("Keyboard plan")
        rule.onNodeWithTag("tags-field", useUnmergedTree = true).performTextReplacement("work, keyboard")
        rule.onNodeWithTag("ocr-text-field", useUnmergedTree = true).performTextReplacement("Keyboard setup reviewed")
        rule.onNodeWithTag("save-details-button", useUnmergedTree = true).performClick()
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag("caption-field", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // Rotate an existing note in place, then swipe between viewer pages.
        val beforeEdit = shellOutput("md5sum /sdcard/Pictures/Handnotes/note_keyboard.png")
        rule.onNodeWithContentDescription("Crop or rotate image", useUnmergedTree = true).performClick()
        awaitTag("crop-screen")
        rule.onNodeWithTag("crop-rotate", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("crop-confirm", useUnmergedTree = true).performClick()
        awaitTag("note-image")
        awaitOcrSettled()
        val afterEdit = shellOutput("md5sum /sdcard/Pictures/Handnotes/note_keyboard.png")
        assertTrue("Existing note image was not rewritten", beforeEdit != afterEdit)
        rule.onNodeWithTag("note-pager", useUnmergedTree = true).performTouchInput { swipeLeft() }
        rule.onNodeWithTag("note-pager", useUnmergedTree = true).performTouchInput { swipeRight() }
        awaitTag("note-image")
        rule.onNodeWithContentDescription("Back", useUnmergedTree = true).performClick()
        awaitTag("gallery-grid")

        // Edited caption, tags and OCR text are searchable.
        search("work")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_keyboard.png", useUnmergedTree = true).assertExists()
        search("reviewed")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_keyboard.png", useUnmergedTree = true).assertExists()
        clearSearch()
        awaitNoteCount(3)

        // 5. Capture with CameraX, then confirm the crop screen, adds a fourth note.
        rule.onNodeWithTag("capture-fab", useUnmergedTree = true).performClick()
        awaitTag("capture-shutter")
        rule.waitUntil(timeoutMillis = 30_000) {
            rule.onAllNodesWithTag("capture-shutter", useUnmergedTree = true).fetchSemanticsNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.Disabled) == null
            }
        }
        rule.onNodeWithTag("capture-shutter", useUnmergedTree = true).performClick()
        awaitTag("crop-screen")
        rule.onNodeWithTag("crop-rotate", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("crop-confirm", useUnmergedTree = true).performClick()
        awaitTag("gallery-grid")
        awaitNoteCount(4)
        awaitOcrSettled()

        // 6. Import through the system photo picker: confirm the pick and keep the original
        // on the crop screen (fifth note).
        rule.onNodeWithTag("import-button", useUnmergedTree = true).performClick()
        assertTrue(
            "Photo picker did not open",
            device.wait(Until.hasObject(By.pkg("com.google.android.photopicker")), 10_000),
        )
        val photo =
            device
                .wait(Until.findObjects(By.descContains("Photo taken")), 10_000)
                .orEmpty()
                .firstOrNull()
        assertNotNull("No photo entry found in the system photo picker", photo)
        requireNotNull(photo).click()
        val confirm =
            device.wait(Until.findObject(By.text("Add")), 5_000)
                ?: device.wait(Until.findObject(By.text("Done")), 2_000)
        confirm?.click()
        awaitTag("crop-screen")
        rule.onNodeWithTag("crop-keep-original", useUnmergedTree = true).performClick()
        awaitNoteCount(5)
        awaitOcrSettled()

        // 7. Delete the edited note: confirm dialog, file removed from folder, gallery updates.
        search("work")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_keyboard.png", useUnmergedTree = true).performClick()
        awaitTag("note-image")
        rule.onNodeWithContentDescription("Delete note", useUnmergedTree = true).performClick()
        awaitTag("confirm-delete-button")
        rule.onNodeWithTag("confirm-delete-button").performClick()
        awaitTag("gallery-no-results")
        val folderListing = shellOutput("ls /sdcard/Pictures/Handnotes")
        assertFalse("Deleted note image still in folder: $folderListing", folderListing.contains("note_keyboard.png"))
        rule.onNodeWithTag("clear-search-no-results").performClick()
        awaitNoteCount(4)

        // 8. Settings: folder info, theme selector persisted across activity recreation.
        openSettings()
        awaitText("4 notes indexed")
        rule.onNodeWithTag("settings-folder-name", useUnmergedTree = true).assertTextEquals("Handnotes")
        rule.onNodeWithTag("settings-note-count", useUnmergedTree = true).assertTextEquals("4 notes indexed")
        rule.onNodeWithTag("theme-dark", useUnmergedTree = true).performScrollTo().performClick()
        awaitThemeSelected("theme-dark")
        rule.onNodeWithTag("rescan-folder-button", useUnmergedTree = true).performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag("settings-scanning", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("settings-back", useUnmergedTree = true).performClick()
        awaitTag("gallery-grid")

        rule.activityRule.scenario.recreate()
        awaitTag("gallery-grid")
        openSettings()
        awaitText("4 notes indexed")
        awaitThemeSelected("theme-dark")
        rule.onNodeWithTag("settings-back", useUnmergedTree = true).performClick()
        awaitTag("gallery-grid")

        // 9. Share opens the system intent resolver and returning keeps the viewer open.
        search("Amazon")
        awaitNoteCount(1)
        rule.onNodeWithTag("note-card-note_amazon.png", useUnmergedTree = true).performClick()
        awaitTag("note-image")
        rule.onNodeWithContentDescription("Share note", useUnmergedTree = true).performClick()
        assertTrue(
            "System share resolver did not open",
            device.wait(Until.hasObject(By.pkg("com.android.intentresolver")), 8_000),
        )
        device.pressBack()
        assertTrue(
            "App did not return to the viewer after dismissing share",
            device.wait(Until.hasObject(By.pkg(packageName)), 5_000),
        )
        awaitTag("note-image")
        rule.onNodeWithContentDescription("Back", useUnmergedTree = true).performClick()
        awaitTag("gallery-grid")
    }

    private fun openSettings() {
        rule.onNodeWithTag("settings-button", useUnmergedTree = true).performClick()
        awaitText("Settings")
    }

    private fun pickHandnotesFolder() {
        val useFolder =
            device.wait(Until.findObject(By.textContains("USE THIS FOLDER")), 10_000)
                ?: device.wait(Until.findObject(By.res("com.google.android.documentsui", "button1")), 5_000)
        requireNotNull(useFolder) { "DocumentsUI 'Use this folder' button not found" }.click()
        val allow =
            device.wait(Until.findObject(By.text("ALLOW")), 5_000)
                ?: device.wait(Until.findObject(By.text("Allow")), 2_000)
        allow?.click()
    }

    private fun search(text: String) {
        clearSearch()
        rule.onNodeWithTag("search-field", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("search-field", useUnmergedTree = true).performTextInput(text)
    }

    private fun clearSearch() {
        if (rule.onAllNodesWithTag("clear-search-button", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("clear-search-button", useUnmergedTree = true).performClick()
        }
    }

    private fun notePhotoCount(): Int =
        rule.onAllNodesWithContentDescription("Note photo", useUnmergedTree = true).fetchSemanticsNodes().size

    private fun awaitNoteCount(expected: Int) {
        rule.waitUntil(timeoutMillis = 20_000) { notePhotoCount() == expected }
    }

    private fun awaitOcrSettled() {
        rule.waitUntil(timeoutMillis = 60_000) {
            rule.onAllNodesWithText("Indexing…", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithText("Text failed", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun awaitTag(tag: String) {
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitText(text: String) {
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitThemeSelected(tag: String) {
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.Selected) == true
            }
        }
        rule.onNodeWithTag(tag, useUnmergedTree = true).assertIsSelected()
    }

    private fun shellOutput(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
            stream.bufferedReader().readText()
        }
    }

    private fun shell(command: String) {
        shellOutput(command)
    }
}
