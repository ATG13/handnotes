package io.github.atg13.handnotes.crop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.ImageTransform
import kotlin.math.min

private const val QUARTER_TURN_DEGREES = 90
private const val HALF_ROTATION_DEGREES = 180
private const val FULL_ROTATION_DEGREES = 360

@Composable
fun CropScreen(
    imageUri: String,
    saving: Boolean,
    actions: CropActions,
    modifier: Modifier = Modifier,
) {
    var imageSize by remember(imageUri) { mutableStateOf<IntSize?>(null) }
    var crop by remember(imageUri) { mutableStateOf(CropRect.Full) }
    var rotation by remember(imageUri) { mutableIntStateOf(0) }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("crop-screen"),
    ) {
        CropHeader(
            saving = saving,
            onCancel = actions.onCancel,
            onRotate = {
                rotation = (rotation + QUARTER_TURN_DEGREES) % FULL_ROTATION_DEGREES
                crop = CropRect.Full
            },
        )
        CropPreview(
            imageUri = imageUri,
            imageSize = imageSize,
            crop = crop,
            rotation = rotation,
            saving = saving,
            onImageSize = { imageSize = it },
            onCropChange = { crop = it },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        CropFooter(
            saving = saving,
            onKeepOriginal = actions.onKeepOriginal,
            onCrop = { actions.onCrop(ImageTransform(crop = crop, rotationDegrees = rotation)) },
        )
    }
}

@Composable
private fun CropHeader(
    saving: Boolean,
    onCancel: () -> Unit,
    onRotate: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onCancel,
            enabled = !saving,
            modifier = Modifier.testTag("crop-cancel"),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_cancel),
                tint = Color.White,
            )
        }
        Text(
            text = stringResource(R.string.crop_title),
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onRotate,
            enabled = !saving,
            modifier = Modifier.testTag("crop-rotate"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.RotateRight,
                contentDescription = stringResource(R.string.crop_rotate),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun CropPreview(
    imageUri: String,
    imageSize: IntSize?,
    crop: CropRect,
    rotation: Int,
    saving: Boolean,
    onImageSize: (IntSize) -> Unit,
    onCropChange: (CropRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val paddingPx = with(density) { CROP_PADDING.toPx() }
        val containerSize = IntSize(constraints.maxWidth, constraints.maxHeight)
        val rotatedImageSize = imageSize?.let { rotatedSize(it, rotation) }
        val scaleFactor = previewScaleFactor(containerSize, imageSize, rotation, paddingPx)
        AsyncImage(
            model = imageUri,
            contentDescription = stringResource(R.string.crop_image_description),
            contentScale = ContentScale.Fit,
            onSuccess = { result ->
                onImageSize(IntSize(result.result.image.width, result.result.image.height))
            },
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(CROP_PADDING)
                    .graphicsLayer {
                        rotationZ = rotation.toFloat()
                        scaleX = scaleFactor
                        scaleY = scaleFactor
                    }.testTag("crop-image"),
        )
        if (rotatedImageSize != null) {
            CropOverlay(
                imageSize = rotatedImageSize,
                crop = crop,
                enabled = !saving,
                onCropChange = onCropChange,
                modifier = Modifier.fillMaxSize().testTag("crop-overlay"),
            )
        }
    }
}

@Composable
private fun CropFooter(
    saving: Boolean,
    onKeepOriginal: (() -> Unit)?,
    onCrop: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onKeepOriginal?.let { keepOriginal ->
            TextButton(
                onClick = keepOriginal,
                enabled = !saving,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                modifier = Modifier.testTag("crop-keep-original"),
            ) {
                Text(stringResource(R.string.crop_keep_original))
            }
        }
        Button(
            onClick = onCrop,
            enabled = !saving,
            modifier = Modifier.testTag("crop-confirm"),
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp).testTag("crop-saving"),
                    strokeWidth = 2.dp,
                )
            } else {
                Text(stringResource(R.string.action_crop))
            }
        }
    }
}

internal fun rotatedSize(
    size: IntSize,
    rotationDegrees: Int,
): IntSize =
    if (rotationDegrees % HALF_ROTATION_DEGREES == 0) {
        size
    } else {
        IntSize(size.height, size.width)
    }

internal fun previewScaleFactor(
    containerSize: IntSize,
    imageSize: IntSize?,
    rotationDegrees: Int,
    paddingPx: Float,
): Float {
    if (imageSize == null || imageSize.width <= 0 || imageSize.height <= 0) return 1f
    val availableWidth = containerSize.width - paddingPx * 2f
    val availableHeight = containerSize.height - paddingPx * 2f
    if (availableWidth <= 0f || availableHeight <= 0f) return 1f
    val baseScale = min(availableWidth / imageSize.width, availableHeight / imageSize.height)
    if (baseScale <= 0f) return 1f
    val rotated = rotatedSize(imageSize, rotationDegrees)
    val rotatedScale = min(availableWidth / rotated.width, availableHeight / rotated.height)
    return rotatedScale / baseScale
}
