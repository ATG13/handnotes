package io.github.atg13.handnotes.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.atg13.handnotes.ui.theme.HandnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun noopActions() =
        SettingsActions(
            onBack = {},
            onThemeSelected = {},
            onChooseFolder = {},
            onRescan = {},
        )

    private fun setContent(
        state: SettingsUiState = SettingsUiState(),
        actions: SettingsActions = noopActions(),
    ) {
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(state = state, actions = actions)
            }
        }
    }

    @Test
    fun showsTitleAndBackInvokesCallback() {
        var backCount = 0
        setContent(actions = noopActions().copy(onBack = { backCount++ }))

        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings-back").performClick()

        assertEquals(1, backCount)
    }

    @Test
    fun showsNoFolderAndNoNotesWhenStateIsEmpty() {
        setContent()

        composeTestRule.onNodeWithTag("settings-folder-name").assertIsDisplayed()
        composeTestRule.onNodeWithText("No folder chosen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings-note-count").assertIsDisplayed()
        composeTestRule.onNodeWithText("No notes indexed yet").assertIsDisplayed()
    }

    @Test
    fun showsFolderNameAndNoteCountFromState() {
        val state =
            mutableStateOf(
                SettingsUiState(folderName = "Handnotes", noteCount = 0),
            )
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(state = state.value, actions = noopActions())
            }
        }

        composeTestRule.onNodeWithText("Handnotes").assertIsDisplayed()
        composeTestRule.onNodeWithText("No notes indexed yet").assertIsDisplayed()

        state.value = state.value.copy(noteCount = 3)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("3 notes indexed").assertIsDisplayed()
    }

    @Test
    fun storageSectionShowsDescriptionAndChangeFolderInvokesCallback() {
        var chooseCount = 0
        setContent(
            SettingsUiState(folderName = "Handnotes"),
            noopActions().copy(onChooseFolder = { chooseCount++ }),
        )

        composeTestRule.onNodeWithText("Storage").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Note photos are saved as plain image files in this folder.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("change-folder-button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Change folder").performClick()

        assertEquals(1, chooseCount)
    }

    @Test
    fun rescanButtonEnabledOnlyWithFolderAndNotScanningAndInvokesCallback() {
        var rescanCount = 0
        val state =
            mutableStateOf(
                SettingsUiState(folderName = null, scanning = false),
            )
        val actions = noopActions().copy(onRescan = { rescanCount++ })
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(state = state.value, actions = actions)
            }
        }

        composeTestRule.onNodeWithTag("rescan-folder-button").assertIsNotEnabled()

        state.value = SettingsUiState(folderName = "Handnotes", scanning = true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rescan-folder-button").assertIsNotEnabled()

        state.value = SettingsUiState(folderName = "Handnotes", scanning = false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rescan-folder-button").assertIsEnabled()
        composeTestRule.onNodeWithText("Rescan folder").performClick()

        assertEquals(1, rescanCount)
    }

    @Test
    fun scanningShowsProgressIndicator() {
        val state = mutableStateOf(SettingsUiState(folderName = "Handnotes", scanning = false))
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(state = state.value, actions = noopActions())
            }
        }

        composeTestRule.onNodeWithTag("settings-scanning").assertDoesNotExist()

        state.value = state.value.copy(scanning = true)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings-scanning").assertIsDisplayed()
    }

    @Test
    fun errorBannerIsShownOnlyWhenErrorPresent() {
        val state = mutableStateOf(SettingsUiState(folderName = "Handnotes"))
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(state = state.value, actions = noopActions())
            }
        }

        composeTestRule.onNodeWithTag("settings-error").assertDoesNotExist()

        state.value = state.value.copy(error = SettingsError.FolderUnavailable)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings-error").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Couldn't read the folder. Pick it again or choose another.")
            .assertIsDisplayed()
    }

    @Test
    fun themeRowsReflectSelectionAndInvokeOnThemeSelected() {
        var selected: ThemeMode? = null
        val state = mutableStateOf(SettingsUiState(themeMode = ThemeMode.SYSTEM))
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(
                    state = state.value,
                    actions = noopActions().copy(onThemeSelected = { selected = it }),
                )
            }
        }

        composeTestRule.onNodeWithTag("theme-system").assertIsSelected()
        composeTestRule.onNodeWithTag("theme-light").assertIsNotSelected()
        composeTestRule.onNodeWithTag("theme-dark").assertIsNotSelected()

        composeTestRule.onNodeWithTag("theme-light").performClick()
        assertEquals(ThemeMode.LIGHT, selected)
        state.value = state.value.copy(themeMode = ThemeMode.LIGHT)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme-light").assertIsSelected()
        composeTestRule.onNodeWithTag("theme-system").assertIsNotSelected()
        composeTestRule.onNodeWithTag("theme-dark").assertIsNotSelected()

        composeTestRule.onNodeWithTag("theme-dark").performClick()
        assertEquals(ThemeMode.DARK, selected)
        state.value = state.value.copy(themeMode = ThemeMode.DARK)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme-dark").assertIsSelected()

        composeTestRule.onNodeWithTag("theme-system").performClick()
        assertEquals(ThemeMode.SYSTEM, selected)
    }

    @Test
    fun showsAppearanceSearchableTextAndAboutSections() {
        setContent(SettingsUiState(folderName = "Handnotes", noteCount = 3))

        composeTestRule.onNodeWithText("Appearance").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Choose how Handnotes looks. Material You colors follow your wallpaper on Android 12 and newer.",
            ).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Searchable text").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "English text recognition runs on this device with ML Kit. OCR text stays editable on each note.",
            ).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("About").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Handnotes 1.2.1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Free software under GPL-3.0-or-later.").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "No internet permission. Notes, captions, tags and OCR text never leave this device.",
            ).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("System default").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Light").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Dark").performScrollTo().assertIsDisplayed()
    }
}
