package io.github.atg13.handnotes.settings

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
class SettingsScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun screenshot(
        name: String,
        darkTheme: Boolean = false,
    ) {
        composeTestRule.setContent {
            HandnotesTheme(darkTheme = darkTheme, dynamicColor = false) {
                SettingsScreen(
                    state =
                        SettingsUiState(
                            folderName = "Handnotes",
                            noteCount = 3,
                            themeMode = ThemeMode.SYSTEM,
                        ),
                    actions =
                        SettingsActions(
                            onBack = {},
                            onThemeSelected = {},
                            onChooseFolder = {},
                            onRescan = {},
                        ),
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun settingsLight() {
        screenshot("settings_light")
    }

    @Test
    fun settingsDark() {
        screenshot("settings_dark", darkTheme = true)
    }
}
