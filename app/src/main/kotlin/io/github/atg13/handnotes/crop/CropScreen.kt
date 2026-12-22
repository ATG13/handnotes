package io.github.atg13.handnotes.crop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.CropRect

@Composable
fun CropScreen(
    imageUri: String,
    saving: Boolean,
    actions: CropActions,
    modifier: Modifier = Modifier,
) {
    var imageSize by remember(imageUri) { mutableStateOf<IntSize?>(null) }
    var crop by remember(imageUri) { mutableStateOf(CropRect.Full) }
    Column(modifier = modifier.fillMaxSize().background(Color.Black).testTag("crop-screen")) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = actions.onCancel,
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
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            AsyncImage(
                model = imageUri,
                contentDescription = stringResource(R.string.crop_image_description),
                contentScale = ContentScale.Fit,
                onSuccess = { result ->
                    imageSize = IntSize(result.result.image.width, result.result.image.height)
                },
                modifier = Modifier.fillMaxSize().padding(CROP_PADDING).testTag("crop-image"),
            )
            val loadedSize = imageSize
            if (loadedSize != null) {
                CropOverlay(
                    imageSize = loadedSize,
                    crop = crop,
                    enabled = !saving,
                    onCropChange = { crop = it },
                    modifier = Modifier.fillMaxSize().testTag("crop-overlay"),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = actions.onKeepOriginal,
                enabled = !saving,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                modifier = Modifier.testTag("crop-keep-original"),
            ) {
                Text(stringResource(R.string.crop_keep_original))
            }
            Button(
                onClick = { actions.onCrop(crop) },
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
}
