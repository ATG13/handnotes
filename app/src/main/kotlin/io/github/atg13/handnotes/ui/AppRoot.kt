package io.github.atg13.handnotes.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.atg13.handnotes.gallery.GalleryActions
import io.github.atg13.handnotes.gallery.GalleryScreen
import io.github.atg13.handnotes.gallery.GalleryViewModel

private val INITIAL_FOLDER_HINT =
    "content://com.android.externalstorage.documents/document/primary%3APictures%2FHandnotes".toUri()

@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val viewModel: GalleryViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let { viewModel.onFolderChosen(it.toString()) }
        }
    GalleryScreen(
        state = state,
        actions =
            GalleryActions(
                onChooseFolder = { folderPicker.launch(INITIAL_FOLDER_HINT) },
                onRefresh = viewModel::onRefresh,
                onQueryChange = viewModel::onQueryChange,
            ),
        modifier = modifier,
    )
}
