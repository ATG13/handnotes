package io.github.atg13.handnotes.library

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun isValid(): Boolean = left >= 0f && top >= 0f && right <= 1f && bottom <= 1f && left < right && top < bottom

    companion object {
        val Full = CropRect(left = 0f, top = 0f, right = 1f, bottom = 1f)
    }
}
