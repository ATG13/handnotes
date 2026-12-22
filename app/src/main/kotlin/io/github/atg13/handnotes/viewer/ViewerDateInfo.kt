package io.github.atg13.handnotes.viewer

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class ViewerDateInfo(
    val date: String,
    val daysAgo: Int,
)

fun viewerDateInfo(
    capturedAt: Long,
    clock: Clock,
    locale: Locale = Locale.getDefault(),
): ViewerDateInfo {
    val zone = clock.zone
    val date = Instant.ofEpochMilli(capturedAt).atZone(zone).toLocalDate()
    val today = LocalDate.now(clock)
    val daysAgo =
        ChronoUnit.DAYS
            .between(date, today)
            .coerceAtLeast(0)
            .toInt()
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return ViewerDateInfo(date = date.format(formatter), daysAgo = daysAgo)
}
