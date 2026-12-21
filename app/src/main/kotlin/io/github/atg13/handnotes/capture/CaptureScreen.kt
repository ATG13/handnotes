package io.github.atg13.handnotes.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.atg13.handnotes.R

@Composable
fun CaptureScreen(
    state: CaptureUiState,
    actions: CaptureActions,
    preview: @Composable BoxScope.() -> Unit,
    cameraReady: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        preview()
        if (!cameraReady) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).testTag("capture-preparing"),
                color = Color.White,
            )
        }
        if (state.error != null) {
            CaptureErrorBanner(
                error = state.error,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            )
        }
        IconButton(
            onClick = actions.onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).testTag("capture-back"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = Color.White,
            )
        }
        IconButton(
            onClick = actions.onShutter,
            enabled = cameraReady && !state.saving && state.savedNoteId == null,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
                    .size(72.dp)
                    .background(Color.White, CircleShape)
                    .testTag("capture-shutter"),
        ) {
            if (state.saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp).testTag("capture-saving"),
                    color = Color.Black,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = stringResource(R.string.action_take_photo),
                    tint = Color.Black,
                )
            }
        }
    }
}

@Composable
private fun CaptureErrorBanner(
    error: CaptureError,
    modifier: Modifier = Modifier,
) {
    val message =
        when (error) {
            CaptureError.NoFolder -> stringResource(R.string.capture_error_no_folder)
            CaptureError.Unreadable -> stringResource(R.string.capture_error_unreadable)
            CaptureError.WriteFailed -> stringResource(R.string.capture_error_write_failed)
        }
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.fillMaxWidth().testTag("capture-error"),
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
