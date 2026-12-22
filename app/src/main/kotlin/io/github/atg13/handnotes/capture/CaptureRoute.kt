package io.github.atg13.handnotes.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.atg13.handnotes.crop.CropActions
import io.github.atg13.handnotes.crop.CropScreen

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun CaptureRoute(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: CaptureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            granted = allowed
            denied = !allowed
        }
    var shutterTrigger by remember { mutableIntStateOf(0) }
    var cameraReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.onEnter()
    }
    LaunchedEffect(Unit) {
        if (!granted && !denied) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    LaunchedEffect(state.savedNoteId) {
        if (state.savedNoteId != null) {
            viewModel.onSavedHandled()
            onSaved()
        }
    }

    val pendingPhotoUri = state.pendingPhotoUri
    if (pendingPhotoUri != null) {
        CaptureCrop(
            imageUri = pendingPhotoUri,
            saving = state.saving,
            actions =
                CropActions(
                    onCancel = viewModel::onCropCancelled,
                    onKeepOriginal = { viewModel.onCropConfirmed(null) },
                    onCrop = viewModel::onCropConfirmed,
                ),
        )
        return
    }
    BackHandler(onBack = onBack)

    when {
        granted -> {
            CaptureCamera(
                state = state,
                shutterTrigger = shutterTrigger,
                cameraReady = cameraReady,
                onBack = onBack,
                onShutter = { shutterTrigger++ },
                onPhotoCaptured = { uri ->
                    cameraReady = false
                    shutterTrigger = 0
                    viewModel.onPhotoCaptured(uri)
                },
                onCaptureFailed = viewModel::onCaptureFailed,
                onCameraReady = { cameraReady = true },
            )
        }

        denied -> {
            CaptureDenied(onBack = onBack)
        }

        else -> {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }
    }
}

@Composable
private fun CaptureCrop(
    imageUri: String,
    saving: Boolean,
    actions: CropActions,
) {
    BackHandler { if (!saving) actions.onCancel() }
    CropScreen(
        imageUri = imageUri,
        saving = saving,
        actions = actions,
    )
}

@Composable
private fun CaptureCamera(
    state: CaptureUiState,
    shutterTrigger: Int,
    cameraReady: Boolean,
    onBack: () -> Unit,
    onShutter: () -> Unit,
    onPhotoCaptured: (String) -> Unit,
    onCaptureFailed: () -> Unit,
    onCameraReady: () -> Unit,
) {
    CaptureScreen(
        state = state,
        actions = CaptureActions(onBack = onBack, onShutter = onShutter),
        preview = {
            CameraCapturePreview(
                captureTrigger = shutterTrigger,
                onPhotoCaptured = onPhotoCaptured,
                onCaptureFailed = onCaptureFailed,
                onReady = onCameraReady,
                modifier = Modifier.fillMaxSize(),
            )
        },
        cameraReady = cameraReady,
    )
}

@Composable
private fun CaptureDenied(onBack: () -> Unit) {
    val context = LocalContext.current
    CameraPermissionDenied(
        onBack = onBack,
        onOpenSettings = {
            val intent =
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri(),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
        },
    )
}
