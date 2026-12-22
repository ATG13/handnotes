package io.github.atg13.handnotes.viewer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class ViewerDateInfoTest {
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

    @Test
    fun formatsImageDateAndCalendarDaysAgo() {
        assertEquals(
            ViewerDateInfo(date = "22 Dec 2026", daysAgo = 0),
            viewerDateInfo(Instant.parse("2026-12-22T08:00:00Z").toEpochMilli(), clock, Locale.US),
        )
        assertEquals(
            ViewerDateInfo(date = "21 Dec 2026", daysAgo = 1),
            viewerDateInfo(Instant.parse("2026-12-21T23:59:00Z").toEpochMilli(), clock, Locale.US),
        )
        assertEquals(
            ViewerDateInfo(date = "19 Dec 2026", daysAgo = 3),
            viewerDateInfo(Instant.parse("2026-12-19T00:01:00Z").toEpochMilli(), clock, Locale.US),
        )
    }

    @Test
    fun futureTimestampClampsDaysAgoToZero() {
        assertEquals(
            ViewerDateInfo(date = "23 Dec 2026", daysAgo = 0),
            viewerDateInfo(Instant.parse("2026-12-23T00:01:00Z").toEpochMilli(), clock, Locale.US),
        )
    }
}
