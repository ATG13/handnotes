package io.github.atg13.handnotes.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.atg13.handnotes.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = actions.onBack,
                        modifier = Modifier.testTag("settings-back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        ) {
            state.error?.let { ErrorBanner(it) }
            StorageSection(state, actions)
            AppearanceSection(state.themeMode, actions.onThemeSelected)
            SearchableTextSection()
            AboutSection()
        }
    }
}

@Composable
private fun ErrorBanner(error: SettingsError) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("settings-error"),
    ) {
        Text(
            text =
                when (error) {
                    SettingsError.FolderUnavailable -> {
                        stringResource(R.string.settings_error_folder_unavailable)
                    }
                },
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun StorageSection(
    state: SettingsUiState,
    actions: SettingsActions,
) {
    SectionHeader(stringResource(R.string.settings_storage), topPadding = 0.dp)
    Text(
        text = state.folderName ?: stringResource(R.string.settings_no_folder),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).testTag("settings-folder-name"),
    )
    BodyText(stringResource(R.string.settings_storage_body), topPadding = 4.dp)
    Row(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = actions.onChooseFolder,
            modifier = Modifier.testTag("change-folder-button"),
        ) {
            Text(stringResource(R.string.settings_change_folder))
        }
        OutlinedButton(
            onClick = actions.onRescan,
            enabled = !state.scanning && state.folderName != null,
            modifier = Modifier.testTag("rescan-folder-button"),
        ) {
            Text(stringResource(R.string.settings_rescan))
        }
    }
    if (state.scanning) {
        CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.padding(top = 8.dp).size(24.dp).testTag("settings-scanning"),
        )
    }
    Text(
        text = noteCountText(state.noteCount),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 8.dp).testTag("settings-note-count"),
    )
}

@Composable
private fun noteCountText(count: Int): String =
    if (count == 0) {
        stringResource(R.string.settings_no_notes)
    } else {
        pluralStringResource(R.plurals.settings_note_count, count, count)
    }

@Composable
private fun AppearanceSection(
    themeMode: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit,
) {
    SectionHeader(stringResource(R.string.settings_appearance))
    BodyText(stringResource(R.string.settings_appearance_body), topPadding = 4.dp)
    ThemeRow(
        tag = "theme-system",
        label = stringResource(R.string.settings_theme_system),
        selected = themeMode == ThemeMode.SYSTEM,
        onClick = { onThemeSelected(ThemeMode.SYSTEM) },
    )
    ThemeRow(
        tag = "theme-light",
        label = stringResource(R.string.settings_theme_light),
        selected = themeMode == ThemeMode.LIGHT,
        onClick = { onThemeSelected(ThemeMode.LIGHT) },
    )
    ThemeRow(
        tag = "theme-dark",
        label = stringResource(R.string.settings_theme_dark),
        selected = themeMode == ThemeMode.DARK,
        onClick = { onThemeSelected(ThemeMode.DARK) },
    )
}

@Composable
private fun ThemeRow(
    tag: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                .testTag(tag)
                .padding(vertical = 8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun SearchableTextSection() {
    SectionHeader(stringResource(R.string.settings_searchable_text))
    BodyText(stringResource(R.string.settings_searchable_text_body), topPadding = 4.dp)
}

@Composable
private fun AboutSection() {
    SectionHeader(stringResource(R.string.settings_about))
    BodyText(stringResource(R.string.settings_version), topPadding = 8.dp)
    BodyText(stringResource(R.string.settings_license), topPadding = 4.dp)
    Text(
        text = stringResource(R.string.settings_privacy),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
    )
}

@Composable
private fun SectionHeader(
    text: String,
    topPadding: Dp = 24.dp,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = topPadding),
    )
}

@Composable
private fun BodyText(
    text: String,
    topPadding: Dp,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = topPadding),
    )
}
