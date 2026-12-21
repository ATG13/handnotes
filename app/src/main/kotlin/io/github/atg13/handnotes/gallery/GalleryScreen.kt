package io.github.atg13.handnotes.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.Note

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    state: GalleryUiState,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.folderName != null) {
                        RefreshAction(scanning = state.scanning, onRefresh = actions.onRefresh)
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            GalleryBody(state = state, actions = actions)
        }
    }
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
            )
        }

        is GalleryContent.Notes -> {
            NotesGrid(content.sections)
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
    actions: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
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
private fun NotesGrid(sections: List<DaySection>) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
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
                NoteCard(note)
            }
        }
    }
}

@Composable
private fun NoteCard(note: Note) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag("note-card-${note.id}"),
    ) {
        AsyncImage(
            model = note.contentUri,
            contentDescription = stringResource(R.string.note_photo_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
