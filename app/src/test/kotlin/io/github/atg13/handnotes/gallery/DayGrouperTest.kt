package io.github.atg13.handnotes.gallery

import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.OcrState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class DayGrouperTest {
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)

    private fun note(
        id: String,
        capturedAt: String,
    ) = Note(
        id = id,
        contentUri = "content://notes/$id",
        capturedAt = Instant.parse(capturedAt).toEpochMilli(),
        caption = "",
        tags = emptyList(),
        ocrText = "",
        ocrState = OcrState.Pending,
    )

    @Test
    fun groupsTodayYesterdayAndOlderIntoLabeledSectionsNewestFirst() {
        val notes =
            listOf(
                note("older", "2026-12-19T08:00:00Z"),
                note("today", "2026-12-21T09:00:00Z"),
                note("yesterday", "2026-12-20T23:00:00Z"),
            )

        val sections = groupByDay(notes, clock, Locale.US)

        assertEquals(listOf("Today", "Yesterday", "19 Dec 2026"), sections.map { it.label })
        assertEquals(listOf("today"), sections[0].notes.map { it.id })
        assertEquals(listOf("yesterday"), sections[1].notes.map { it.id })
        assertEquals(listOf("older"), sections[2].notes.map { it.id })
    }

    @Test
    fun ordersNotesWithinADayByCapturedAtDescendingThenIdDescending() {
        val notes =
            listOf(
                note("a", "2026-12-21T08:00:00Z"),
                note("c", "2026-12-21T10:00:00Z"),
                note("b", "2026-12-21T10:00:00Z"),
            )

        val sections = groupByDay(notes, clock, Locale.US)

        assertEquals(listOf("c", "b", "a"), sections.single().notes.map { it.id })
    }
}
