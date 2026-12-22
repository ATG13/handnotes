package io.github.atg13.handnotes.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    state: GalleryUiState,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    val showSearchField =
        state.folderName != null &&
            when (state.content) {
                GalleryContent.Loading, GalleryContent.NoFolder, GalleryContent.FolderUnavailable -> false
                GalleryContent.Empty, GalleryContent.NoResults, is GalleryContent.Notes -> true
            }
    val showAddActions =
        state.folderName != null &&
            when (state.content) {
                GalleryContent.Loading, GalleryContent.NoFolder, GalleryContent.FolderUnavailable -> false
                GalleryContent.Empty, GalleryContent.NoResults, is GalleryContent.Notes -> true
            }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (showAddActions) {
                        IconButton(
                            onClick = actions.onImportImage,
                            modifier = Modifier.testTag("import-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.action_import_image),
                            )
                        }
                    }
                    if (state.folderName != null) {
                        RefreshAction(scanning = state.scanning, onRefresh = actions.onRefresh)
                    }
                    IconButton(
                        onClick = actions.onOpenSettings,
                        modifier = Modifier.testTag("settings-button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (showAddActions) {
                ExtendedFloatingActionButton(
                    onClick = actions.onCapturePhoto,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.AddAPhoto,
                            contentDescription = null,
                        )
                    },
                    text = { Text(stringResource(R.string.action_take_photo)) },
                    modifier = Modifier.testTag("capture-fab"),
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (showSearchField) {
                SearchField(query = state.query, onQueryChange = actions.onQueryChange)
            }
            if (state.importError != null) {
                ImportErrorBanner(
                    error = state.importError,
                    onDismiss = actions.onImportErrorShown,
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                GalleryBody(state = state, actions = actions, showAddActions = showAddActions)
            }
        }
    }
}

@Composable
private fun ImportErrorBanner(
    error: GalleryImportError,
    onDismiss: () -> Unit,
) {
    val message =
        when (error) {
            GalleryImportError.NO_FOLDER -> stringResource(R.string.import_error_no_folder)
            GalleryImportError.UNREADABLE -> stringResource(R.string.import_error_unreadable)
            GalleryImportError.WRITE_FAILED -> stringResource(R.string.import_error_write_failed)
            GalleryImportError.SOME_FAILED -> stringResource(R.string.import_error_some_failed)
        }
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().testTag("import-error"),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("import-error-dismiss"),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_dismiss),
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("clear-search-button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .testTag("search-field"),
    )
}

@Composable
private fun RefreshAction(
    scanning: Boolean,
    onRefresh: () -> Unit,
) {
    val scanningLabel = stringResource(R.string.scanning)
    IconButton(
        onClick = onRefresh,
        enabled = !scanning,
        modifier = Modifier.testTag("refresh-button"),
    ) {
        if (scanning) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp).semantics { contentDescription = scanningLabel },
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.refresh),
            )
        }
    }
}

@Composable
private fun GalleryBody(
    state: GalleryUiState,
    actions: GalleryActions,
    showAddActions: Boolean,
) {
    when (val content = state.content) {
        GalleryContent.Loading -> {
            LoadingIndicator()
        }

        GalleryContent.NoFolder -> {
            MessagePanel(
                title = stringResource(R.string.choose_folder_title),
                body = stringResource(R.string.choose_folder_body),
            ) {
                ChooseFolderButton(onClick = actions.onChooseFolder)
            }
        }

        GalleryContent.FolderUnavailable -> {
            MessagePanel(
                title = stringResource(R.string.folder_unavailable_title),
                body = stringResource(R.string.folder_unavailable_body),
                modifier = Modifier.testTag("folder-unavailable"),
            ) {
                ChooseFolderButton(onClick = actions.onChooseFolder)
                TextButton(onClick = actions.onRefresh) {
                    Text(stringResource(R.string.try_again))
                }
            }
        }

        GalleryContent.Empty -> {
            MessagePanel(
                title = stringResource(R.string.empty_title),
                body = stringResource(R.string.empty_body),
                modifier = Modifier.testTag("gallery-empty"),
                bottomPadding = if (showAddActions) 88.dp else 0.dp,
            )
        }

        GalleryContent.NoResults -> {
            MessagePanel(
                title = stringResource(R.string.gallery_no_results_title),
                body = stringResource(R.string.gallery_no_results_body),
                modifier = Modifier.testTag("gallery-no-results"),
                bottomPadding = if (showAddActions) 88.dp else 0.dp,
            ) {
                TextButton(
                    onClick = { actions.onQueryChange("") },
                    modifier = Modifier.testTag("clear-search-no-results"),
                ) {
                    Text(stringResource(R.string.action_clear_search))
                }
            }
        }

        is GalleryContent.Notes -> {
            NotesGrid(content.sections, actions.onNoteClick, showAddActions)
        }
    }
}

@Composable
private fun LoadingIndicator() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.testTag("gallery-loading"))
    }
}

@Composable
private fun ChooseFolderButton(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.testTag("choose-folder-button")) {
        Text(stringResource(R.string.choose_folder_button))
    }
}

@Composable
private fun MessagePanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    actions: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        actions()
    }
}

@Composable
private fun NotesGrid(
    sections: List<DaySection>,
    onNoteClick: (String) -> Unit,
    showAddActions: Boolean,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding =
            PaddingValues(
                start = 12.dp,
                top = 12.dp,
                end = 12.dp,
                bottom = if (showAddActions) 88.dp else 12.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().testTag("gallery-grid"),
    ) {
        sections.forEach { section ->
            item(
                key = "header-${section.label}",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Text(
                    text = section.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("day-header-${section.label}"),
                )
            }
            items(
                items = section.notes,
                key = { it.id },
            ) { note ->
                NoteCard(note, onClick = { onNoteClick(note.id) })
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: Note,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick)
                .testTag("note-card-${note.id}"),
    ) {
        AsyncImage(
            model = note.contentUri,
            contentDescription = stringResource(R.string.note_photo_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        when (note.ocrState) {
            OcrState.Pending, OcrState.Processing -> {
                NoteBadge(
                    text = stringResource(R.string.note_indexing),
                    tag = "note-indexing-${note.id}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                )
            }

            OcrState.Failed -> {
                NoteBadge(
                    text = stringResource(R.string.note_ocr_failed),
                    tag = "note-ocr-failed-${note.id}",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                )
            }

            OcrState.Done -> {}
        }
    }
}

@Composable
private fun NoteBadge(
    text: String,
    tag: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(4.dp),
        modifier = modifier.testTag(tag),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
