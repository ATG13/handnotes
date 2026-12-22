package io.github.atg13.handnotes.crop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.atg13.handnotes.R
import io.github.atg13.handnotes.library.CropRect
import kotlin.math.min

internal val CROP_PADDING: Dp = 24.dp
private val HANDLE_RADIUS = 7.dp
private val HANDLE_TOUCH_RADIUS = 32.dp
private const val MIN_CROP_FRACTION = 0.05f
private const val CROP_STEP = 0.05f
private const val SCRIM_ALPHA = 0.55f
private const val GRID_DIVISIONS = 3f

private enum class CropCorner {
    TopLeft,
    TopRight,
    BottomLeft,
    BottomRight,
}

@Composable
fun CropOverlay(
    imageSize: IntSize,
    crop: CropRect,
    enabled: Boolean,
    onCropChange: (CropRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestCrop = rememberUpdatedState(crop)
    val latestEnabled = rememberUpdatedState(enabled)
    val latestOnCropChange = rememberUpdatedState(onCropChange)
    val description = stringResource(R.string.crop_overlay_description)
    val shrinkLeft = stringResource(R.string.crop_shrink_left)
    val shrinkRight = stringResource(R.string.crop_shrink_right)
    val shrinkTop = stringResource(R.string.crop_shrink_top)
    val shrinkBottom = stringResource(R.string.crop_shrink_bottom)
    val reset = stringResource(R.string.crop_reset)

    Canvas(
        modifier =
            modifier
                .semantics {
                    contentDescription = description
                    customActions =
                        listOf(
                            CustomAccessibilityAction(shrinkLeft) {
                                adjustCrop(latestEnabled.value, latestCrop.value, latestOnCropChange.value) {
                                    it.shrinkLeft()
                                }
                            },
                            CustomAccessibilityAction(shrinkRight) {
                                adjustCrop(latestEnabled.value, latestCrop.value, latestOnCropChange.value) {
                                    it.shrinkRight()
                                }
                            },
                            CustomAccessibilityAction(shrinkTop) {
                                adjustCrop(latestEnabled.value, latestCrop.value, latestOnCropChange.value) {
                                    it.shrinkTop()
                                }
                            },
                            CustomAccessibilityAction(shrinkBottom) {
                                adjustCrop(latestEnabled.value, latestCrop.value, latestOnCropChange.value) {
                                    it.shrinkBottom()
                                }
                            },
                            CustomAccessibilityAction(reset) {
                                adjustCrop(latestEnabled.value, latestCrop.value, latestOnCropChange.value) {
                                    CropRect.Full
                                }
                            },
                        )
                }.pointerInput(imageSize) {
                    detectCropDrags(
                        imageSize = imageSize,
                        enabled = { latestEnabled.value },
                        crop = { latestCrop.value },
                        onCropChange = { latestOnCropChange.value(it) },
                    )
                },
    ) {
        drawCropOverlay(imageSize = imageSize, crop = crop)
    }
}

private fun adjustCrop(
    enabled: Boolean,
    crop: CropRect,
    onCropChange: (CropRect) -> Unit,
    transform: (CropRect) -> CropRect,
): Boolean {
    if (!enabled) return false
    onCropChange(transform(crop))
    return true
}

private suspend fun PointerInputScope.detectCropDrags(
    imageSize: IntSize,
    enabled: () -> Boolean,
    crop: () -> CropRect,
    onCropChange: (CropRect) -> Unit,
) {
    var activeCorner: CropCorner? = null
    detectDragGestures(
        onDragStart = { offset ->
            activeCorner =
                if (enabled()) {
                    val imageRect = imageDisplayRect(size, imageSize, CROP_PADDING.toPx())
                    findCorner(offset, crop().toPixelRect(imageRect), HANDLE_TOUCH_RADIUS.toPx())
                } else {
                    null
                }
        },
        onDragEnd = { activeCorner = null },
        onDragCancel = { activeCorner = null },
        onDrag = { change, _ ->
            val corner = activeCorner ?: return@detectDragGestures
            if (!enabled()) return@detectDragGestures
            val imageRect = imageDisplayRect(size, imageSize, CROP_PADDING.toPx())
            if (imageRect.width <= 0f || imageRect.height <= 0f) return@detectDragGestures
            change.consume()
            val x = ((change.position.x - imageRect.left) / imageRect.width).coerceIn(0f, 1f)
            val y = ((change.position.y - imageRect.top) / imageRect.height).coerceIn(0f, 1f)
            onCropChange(crop().moveCorner(corner, x, y))
        },
    )
}

private fun findCorner(
    touch: Offset,
    cropRect: Rect,
    radius: Float,
): CropCorner? =
    CropCorner.entries
        .map { corner -> corner to corner.point(cropRect) }
        .filter { (_, point) -> (touch - point).getDistance() <= radius }
        .minByOrNull { (_, point) -> (touch - point).getDistance() }
        ?.first

private fun CropCorner.point(rect: Rect): Offset =
    when (this) {
        CropCorner.TopLeft -> rect.topLeft
        CropCorner.TopRight -> rect.topRight
        CropCorner.BottomLeft -> rect.bottomLeft
        CropCorner.BottomRight -> rect.bottomRight
    }

private fun CropRect.toPixelRect(imageRect: Rect): Rect =
    Rect(
        left = imageRect.left + left * imageRect.width,
        top = imageRect.top + top * imageRect.height,
        right = imageRect.left + right * imageRect.width,
        bottom = imageRect.top + bottom * imageRect.height,
    )

private fun CropRect.moveCorner(
    corner: CropCorner,
    x: Float,
    y: Float,
): CropRect =
    when (corner) {
        CropCorner.TopLeft -> {
            copy(
                left = x.coerceIn(0f, right - MIN_CROP_FRACTION),
                top = y.coerceIn(0f, bottom - MIN_CROP_FRACTION),
            )
        }

        CropCorner.TopRight -> {
            copy(
                right = x.coerceIn(left + MIN_CROP_FRACTION, 1f),
                top = y.coerceIn(0f, bottom - MIN_CROP_FRACTION),
            )
        }

        CropCorner.BottomLeft -> {
            copy(
                left = x.coerceIn(0f, right - MIN_CROP_FRACTION),
                bottom = y.coerceIn(top + MIN_CROP_FRACTION, 1f),
            )
        }

        CropCorner.BottomRight -> {
            copy(
                right = x.coerceIn(left + MIN_CROP_FRACTION, 1f),
                bottom = y.coerceIn(top + MIN_CROP_FRACTION, 1f),
            )
        }
    }

private fun CropRect.shrinkLeft(): CropRect = copy(left = (left + CROP_STEP).coerceAtMost(right - MIN_CROP_FRACTION))

private fun CropRect.shrinkRight(): CropRect = copy(right = (right - CROP_STEP).coerceAtLeast(left + MIN_CROP_FRACTION))

private fun CropRect.shrinkTop(): CropRect = copy(top = (top + CROP_STEP).coerceAtMost(bottom - MIN_CROP_FRACTION))

private fun CropRect.shrinkBottom(): CropRect =
    copy(bottom = (bottom - CROP_STEP).coerceAtLeast(top + MIN_CROP_FRACTION))

private fun imageDisplayRect(
    container: IntSize,
    imageSize: IntSize,
    paddingPx: Float,
): Rect {
    if (imageSize.width <= 0 || imageSize.height <= 0) return Rect.Zero
    val availableWidth = container.width - paddingPx * 2f
    val availableHeight = container.height - paddingPx * 2f
    if (availableWidth <= 0f || availableHeight <= 0f) return Rect.Zero
    val scale = min(availableWidth / imageSize.width, availableHeight / imageSize.height)
    val width = imageSize.width * scale
    val height = imageSize.height * scale
    val left = (container.width - width) / 2f
    val top = (container.height - height) / 2f
    return Rect(left = left, top = top, right = left + width, bottom = top + height)
}

private fun DrawScope.drawCropOverlay(
    imageSize: IntSize,
    crop: CropRect,
) {
    val imageRect = imageDisplayRect(IntSize(size.width.toInt(), size.height.toInt()), imageSize, CROP_PADDING.toPx())
    if (imageRect.width <= 0f || imageRect.height <= 0f) return
    val cropRect = crop.toPixelRect(imageRect)
    val scrim = Color.Black.copy(alpha = SCRIM_ALPHA)
    drawRect(scrim, topLeft = imageRect.topLeft, size = Size(imageRect.width, cropRect.top - imageRect.top))
    drawRect(scrim, topLeft = cropRect.bottomLeft, size = Size(imageRect.width, imageRect.bottom - cropRect.bottom))
    drawRect(
        scrim,
        topLeft = imageRect.topLeft.copy(y = cropRect.top),
        size = Size(cropRect.left - imageRect.left, cropRect.height),
    )
    drawRect(scrim, topLeft = cropRect.topRight, size = Size(imageRect.right - cropRect.right, cropRect.height))

    val gridColor = Color.White.copy(alpha = 0.35f)
    val gridStroke = 1.dp.toPx()
    for (i in 1..2) {
        val x = cropRect.left + cropRect.width * i / GRID_DIVISIONS
        drawLine(gridColor, Offset(x, cropRect.top), Offset(x, cropRect.bottom), strokeWidth = gridStroke)
        val y = cropRect.top + cropRect.height * i / GRID_DIVISIONS
        drawLine(gridColor, Offset(cropRect.left, y), Offset(cropRect.right, y), strokeWidth = gridStroke)
    }
    drawRect(
        color = Color.White,
        topLeft = cropRect.topLeft,
        size = cropRect.size,
        style = Stroke(width = 2.dp.toPx()),
    )
    val handleRadius = HANDLE_RADIUS.toPx()
    CropCorner.entries.forEach { corner ->
        val point = corner.point(cropRect)
        drawCircle(Color.White, radius = handleRadius, center = point)
        drawCircle(Color.Black, radius = handleRadius, center = point, style = Stroke(width = 2.dp.toPx()))
    }
}
