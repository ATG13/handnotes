package io.github.atg13.handnotes.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.capture.CaptureRoute
import io.github.atg13.handnotes.crop.CropActions
import io.github.atg13.handnotes.crop.CropScreen
import io.github.atg13.handnotes.gallery.GalleryActions
import io.github.atg13.handnotes.gallery.GalleryScreen
import io.github.atg13.handnotes.gallery.GalleryViewModel
import io.github.atg13.handnotes.settings.SettingsActions
import io.github.atg13.handnotes.settings.SettingsScreen
import io.github.atg13.handnotes.settings.SettingsViewModel
import io.github.atg13.handnotes.viewer.NoteViewerActions
import io.github.atg13.handnotes.viewer.NoteViewerScreen
import io.github.atg13.handnotes.viewer.NoteViewerViewModel
import io.github.atg13.handnotes.viewer.ViewerContent
import io.github.atg13.handnotes.viewer.ViewerPanel

private val INITIAL_FOLDER_HINT =
    "content://com.android.externalstorage.documents/document/primary%3APictures%2FHandnotes".toUri()

@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val galleryVm: GalleryViewModel = hiltViewModel()
    var selectedNoteId by rememberSaveable { mutableStateOf<String?>(null) }
    var captureOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val noteId = selectedNoteId
    when {
        noteId != null -> {
            NoteViewerRoute(
                noteId = noteId,
                onClose = { selectedNoteId = null },
                modifier = modifier,
            )
        }

        captureOpen -> {
            CaptureRoute(
                onBack = { captureOpen = false },
                onSaved = { captureOpen = false },
            )
        }

        settingsOpen -> {
            val settingsVm: SettingsViewModel = hiltViewModel()
            val state by settingsVm.state.collectAsStateWithLifecycle()
            val folderPicker =
                rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                    uri?.let { settingsVm.onFolderChosen(it.toString()) }
                }
            val close = {
                galleryVm.onRefresh()
                settingsOpen = false
            }
            BackHandler { close() }
            SettingsScreen(
                state = state,
                actions =
                    SettingsActions(
                        onBack = close,
                        onThemeSelected = settingsVm::onThemeSelected,
                        onChooseFolder = { folderPicker.launch(INITIAL_FOLDER_HINT) },
                        onRescan = settingsVm::onRescan,
                    ),
                modifier = modifier,
            )
        }

        else -> {
            GalleryRoute(
                viewModel = galleryVm,
                onNoteClick = {
                    captureOpen = false
                    settingsOpen = false
                    selectedNoteId = it
                },
                onCapturePhoto = { captureOpen = true },
                onOpenSettings = {
                    captureOpen = false
                    settingsOpen = true
                },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun GalleryRoute(
    viewModel: GalleryViewModel,
    onNoteClick: (String) -> Unit,
    onCapturePhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let { viewModel.onFolderChosen(it.toString()) }
        }
    val imagePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            viewModel.onImportImagesPicked(uris.map { it.toString() })
        }
    val pendingImportUri = state.pendingImportUri
    if (pendingImportUri != null) {
        BackHandler { if (!state.importing) viewModel.onImportCancelled() }
        CropScreen(
            imageUri = pendingImportUri,
            saving = state.importing,
            actions =
                CropActions(
                    onCancel = viewModel::onImportCancelled,
                    onKeepOriginal = { viewModel.onCropConfirmed(null) },
                    onCrop = viewModel::onCropConfirmed,
                ),
            modifier = modifier,
        )
        return
    }
    GalleryScreen(
        state = state,
        actions =
            GalleryActions(
                onChooseFolder = { folderPicker.launch(INITIAL_FOLDER_HINT) },
                onRefresh = viewModel::onRefresh,
                onQueryChange = viewModel::onQueryChange,
                onNoteClick = onNoteClick,
                onCapturePhoto = onCapturePhoto,
                onImportImage = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onImportErrorShown = viewModel::onImportErrorShown,
                onOpenSettings = onOpenSettings,
            ),
        modifier = modifier,
    )
}

@Composable
private fun NoteViewerRoute(
    noteId: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: NoteViewerViewModel = hiltViewModel()
    LaunchedEffect(noteId) { viewModel.open(noteId) }
    DisposableEffect(noteId) {
        onDispose { viewModel.close() }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareChooserTitle = stringResource(R.string.share_chooser_title)
    val panel = state.panel
    BackHandler(enabled = panel !is ViewerPanel.EditImage) { onClose() }
    LaunchedEffect(state.content) {
        if (state.content == ViewerContent.Missing) onClose()
    }
    if (panel is ViewerPanel.EditImage) {
        val loaded = state.content as? ViewerContent.Loaded
        if (loaded != null) {
            BackHandler { if (!panel.saving) viewModel.onImageEditDismiss() }
            CropScreen(
                imageUri = loaded.note.contentUri,
                saving = panel.saving,
                actions =
                    CropActions(
                        onCancel = viewModel::onImageEditDismiss,
                        onCrop = viewModel::onImageEditConfirmed,
                    ),
                modifier = modifier,
            )
            return
        }
    }
    NoteViewerScreen(
        state = state,
        actions =
            NoteViewerActions(
                onBack = onClose,
                onShare = { note -> shareNote(context, note.contentUri, shareChooserTitle) },
                onRetryOcr = viewModel::onRetryOcr,
                onEdit = viewModel::onEditRequested,
                onEditImage = viewModel::onEditImageRequested,
                onCaptionChange = viewModel::onCaptionChange,
                onTagsChange = viewModel::onTagsChange,
                onOcrTextChange = viewModel::onOcrTextChange,
                onSaveEdits = viewModel::onSaveEdits,
                onDismissPanel = {
                    when (state.panel) {
                        is ViewerPanel.EditDraft -> viewModel.onEditDismiss()
                        ViewerPanel.DeleteConfirm -> viewModel.onDeleteDismiss()
                        is ViewerPanel.EditImage -> viewModel.onImageEditDismiss()
                        null -> Unit
                    }
                },
                onDelete = viewModel::onDeleteRequested,
                onConfirmDelete = viewModel::confirmDelete,
                onPageSelected = viewModel::onPageSelected,
            ),
        modifier = modifier,
    )
}

private fun shareNote(
    context: Context,
    contentUri: String,
    chooserTitle: String,
) {
    val sendIntent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, contentUri.toUri())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    val chooser = Intent.createChooser(sendIntent, chooserTitle)
    context.startActivity(chooser)
}
