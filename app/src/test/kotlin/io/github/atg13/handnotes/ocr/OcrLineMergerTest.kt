package io.github.atg13.handnotes.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrLineMergerTest {
    private fun line(
        text: String,
        confidence: Float = 0.5f,
        top: Float = 0.1f,
        bottom: Float = 0.2f,
        left: Float = 0.1f,
        right: Float = 0.8f,
    ) = OcrLine(
        text = text,
        confidence = confidence,
        left = left,
        top = top,
        right = right,
        bottom = bottom,
    )

    @Test
    fun overlappingReadingsKeepTheHigherConfidenceText() {
        val first = listOf(line("andd apb create", confidence = 0.55f))
        val second = listOf(line("android app create", confidence = 0.70f, left = 0.12f, top = 0.11f))

        assertEquals("android app create", mergeOcrLines(listOf(first, second)))
        assertEquals("android app create", mergeOcrLines(listOf(second, first)))
    }

    @Test
    fun nonOverlappingLinesFromEveryPassAreKept() {
        val first = listOf(line("PLAN", top = 0.05f, bottom = 0.15f))
        val second =
            listOf(
                line("ME app", top = 0.45f, bottom = 0.55f),
                line("rate care", top = 0.65f, bottom = 0.75f),
            )

        assertEquals(
            "PLAN\nME app\nrate care",
            mergeOcrLines(listOf(first, second)),
        )
    }

    @Test
    fun linesAreOrderedTopToBottomThenLeftToRight() {
        val lines =
            listOf(
                line("bottom", top = 0.60f, bottom = 0.70f, left = 0.1f, right = 0.5f),
                line("right", top = 0.10f, bottom = 0.20f, left = 0.55f, right = 0.90f),
                line("left", top = 0.10f, bottom = 0.20f, left = 0.10f, right = 0.45f),
            )

        assertEquals("left\nright\nbottom", mergeOcrLines(listOf(lines)))
    }

    @Test
    fun blankReadingsAreIgnored() {
        val passes =
            listOf(
                listOf(line("  "), line("kept")),
                listOf(line("")),
            )

        assertEquals("kept", mergeOcrLines(passes))
    }

    @Test
    fun shiftedBoxesForTheSameLineStillMerge() {
        val first = listOf(line("Sessfons", confidence = 0.4f, left = 0.20f, right = 0.55f))
        val second =
            listOf(line("Sessions", confidence = 0.6f, left = 0.24f, right = 0.58f, top = 0.12f, bottom = 0.21f))

        assertEquals("Sessions", mergeOcrLines(listOf(first, second)))
    }

    @Test
    fun zeroAreaBoxesDoNotCollapseTogether() {
        val lines =
            listOf(
                line("one", left = 0.1f, right = 0.1f, top = 0.1f, bottom = 0.1f),
                line("two", left = 0.1f, right = 0.1f, top = 0.1f, bottom = 0.1f),
            )

        assertEquals("one\ntwo", mergeOcrLines(listOf(lines)))
    }
}
