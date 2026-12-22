package io.github.atg13.handnotes.library

private const val FULL_ROTATION = 360
private const val QUARTER_TURN = 90

data class ImageTransform(
    val crop: CropRect = CropRect.Full,
    val rotationDegrees: Int = 0,
) {
    fun normalizedRotationDegrees(): Int = ((rotationDegrees % FULL_ROTATION) + FULL_ROTATION) % FULL_ROTATION

    fun isValid(): Boolean = crop.isValid() && normalizedRotationDegrees() % QUARTER_TURN == 0

    fun isNoOp(): Boolean = crop == CropRect.Full && normalizedRotationDegrees() == 0
}
