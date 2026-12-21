package io.github.atg13.handnotes.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteViewerScreen(
    state: NoteViewerUiState,
    actions: NoteViewerActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { ViewerTopBar(state = state, actions = actions) },
    ) { padding ->
        ViewerBody(
            state = state,
            actions = actions,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
    ViewerPanels(panel = state.panel, actions = actions)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerTopBar(
    state: NoteViewerUiState,
    actions: NoteViewerActions,
) {
    TopAppBar(
        title = { Text(stringResource(R.string.viewer_title)) },
        navigationIcon = {
            IconButton(onClick = actions.onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = {
            val loaded = state.content as? ViewerContent.Loaded
            if (loaded != null) {
                IconButton(onClick = { actions.onShare(loaded.note) }) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.action_share),
                    )
                }
                IconButton(onClick = actions.onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                    )
                }
                IconButton(onClick = actions.onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                    )
                }
            }
        },
    )
}

@Composable
private fun ViewerBody(
    state: NoteViewerUiState,
    actions: NoteViewerActions,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        when (val content = state.content) {
            ViewerContent.Loading -> {
                CircularProgressIndicator(modifier = Modifier.testTag("viewer-loading"))
            }

            ViewerContent.Missing -> {
                Box(modifier = Modifier.fillMaxSize().testTag("viewer-missing"))
            }

            is ViewerContent.Loaded -> {
                LoadedViewer(
                    note = content.note,
                    deleteFailed = state.deleteFailed,
                    onRetryOcr = actions.onRetryOcr,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun LoadedViewer(
    note: Note,
    deleteFailed: Boolean,
    onRetryOcr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (deleteFailed) {
            DeleteErrorBanner()
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
        ) {
            ZoomableNoteImage(
                contentUri = note.contentUri,
                contentDescription = stringResource(R.string.note_image_description),
                modifier = Modifier.fillMaxSize(),
            )
        }
        OcrStatus(ocrState = note.ocrState, onRetryOcr = onRetryOcr)
    }
}

@Composable
private fun DeleteErrorBanner() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth().testTag("viewer-delete-error"),
    ) {
        Text(
            text = stringResource(R.string.viewer_delete_failed),
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun OcrStatus(
    ocrState: OcrState,
    onRetryOcr: () -> Unit,
) {
    when (ocrState) {
        OcrState.Failed -> {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    text = stringResource(R.string.viewer_ocr_failed),
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                TextButton(
                    onClick = onRetryOcr,
                    modifier = Modifier.testTag("retry-ocr-button"),
                ) {
                    Text(stringResource(R.string.action_retry_ocr))
                }
            }
        }

        OcrState.Pending, OcrState.Processing -> {
            Text(
                text = stringResource(R.string.note_indexing),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("viewer-indexing"),
            )
        }

        OcrState.Done -> {
            Unit
        }
    }
}

@Composable
private fun ViewerPanels(
    panel: ViewerPanel?,
    actions: NoteViewerActions,
) {
    when (panel) {
        ViewerPanel.DeleteConfirm -> DeleteConfirmDialog(actions = actions)
        is ViewerPanel.EditDraft -> EditDetailsSheet(draft = panel, actions = actions)
        null -> Unit
    }
}

@Composable
private fun DeleteConfirmDialog(actions: NoteViewerActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissPanel,
        title = { Text(stringResource(R.string.delete_dialog_title)) },
        text = { Text(stringResource(R.string.delete_dialog_body)) },
        confirmButton = {
            Button(
                onClick = actions.onConfirmDelete,
                modifier = Modifier.testTag("confirm-delete-button"),
            ) {
                Text(stringResource(R.string.action_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onDismissPanel,
                modifier = Modifier.testTag("cancel-delete-button"),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditDetailsSheet(
    draft: ViewerPanel.EditDraft,
    actions: NoteViewerActions,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = actions.onDismissPanel,
        sheetState = sheetState,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft.caption,
                onValueChange = actions.onCaptionChange,
                label = { Text(stringResource(R.string.edit_caption_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("caption-field"),
            )
            OutlinedTextField(
                value = draft.tagsInput,
                onValueChange = actions.onTagsChange,
                label = { Text(stringResource(R.string.edit_tags_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tags-field"),
            )
            OutlinedTextField(
                value = draft.ocrText,
                onValueChange = actions.onOcrTextChange,
                label = { Text(stringResource(R.string.edit_ocr_label)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("ocr-text-field"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = actions.onDismissPanel) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = actions.onSaveEdits,
                    enabled = !draft.saving,
                    modifier = Modifier.testTag("save-details-button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}
