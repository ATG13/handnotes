package io.github.atg13.handnotes.ocr

private const val MIN_VERTICAL_OVERLAP = 0.5f
private const val MIN_HORIZONTAL_OVERLAP = 0.5f
private const val SCORE_QUALITY_WEIGHT = 0.2f
private const val SCORE_LENGTH_WEIGHT = 0.001f
private const val MAX_LENGTH_BONUS_CHARS = 80

internal data class OcrLine(
    val text: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Merges line results from OCR passes over differently preprocessed copies of the same image.
 * Lines covering the same spot keep the best-scoring reading; lines only found by one pass are
 * retained. Coordinates are normalized to the image size so boxes stay comparable across passes.
 */
internal fun mergeOcrLines(passes: List<List<OcrLine>>): String {
    val clusters = mutableListOf<MutableList<OcrLine>>()
    for (line in passes.flatten()) {
        if (line.text.isBlank()) continue
        val cluster = clusters.firstOrNull { existing -> sameLine(existing.first(), line) }
        if (cluster == null) {
            clusters += mutableListOf(line)
        } else {
            cluster += line
            if (lineScore(line) > lineScore(cluster.first())) {
                cluster.removeAt(0)
                cluster.add(0, line)
            }
        }
    }
    return clusters
        .map { it.first() }
        .sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })
        .joinToString("\n") { it.text }
}

private fun sameLine(
    first: OcrLine,
    second: OcrLine,
): Boolean {
    if (!hasArea(first) || !hasArea(second)) return false
    val verticalOverlap = minOf(first.bottom, second.bottom) - maxOf(first.top, second.top)
    val horizontalOverlap = minOf(first.right, second.right) - maxOf(first.left, second.left)
    val minHeight = minOf(first.bottom - first.top, second.bottom - second.top)
    val minWidth = minOf(first.right - first.left, second.right - second.left)
    return verticalOverlap / minHeight >= MIN_VERTICAL_OVERLAP &&
        horizontalOverlap / minWidth >= MIN_HORIZONTAL_OVERLAP
}

private fun hasArea(line: OcrLine): Boolean = line.bottom > line.top && line.right > line.left

private fun lineScore(line: OcrLine): Float =
    line.confidence +
        textQuality(line.text) * SCORE_QUALITY_WEIGHT +
        minOf(line.text.length, MAX_LENGTH_BONUS_CHARS) * SCORE_LENGTH_WEIGHT

private fun textQuality(text: String): Float {
    val visible = text.count { !it.isWhitespace() }
    if (visible == 0) return 0f
    val alphanumeric = text.count { it.isLetterOrDigit() }
    return alphanumeric.toFloat() / visible
}
