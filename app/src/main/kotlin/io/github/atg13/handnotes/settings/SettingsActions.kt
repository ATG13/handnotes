package io.github.atg13.handnotes.settings

data class SettingsActions(
    val onBack: () -> Unit,
    val onThemeSelected: (ThemeMode) -> Unit,
    val onChooseFolder: () -> Unit,
    val onRescan: () -> Unit,
)
