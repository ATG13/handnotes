package io.github.atg13.handnotes.gallery

import io.github.atg13.handnotes.library.Note
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun groupByDay(
    notes: List<Note>,
    clock: Clock,
    locale: Locale = Locale.getDefault(),
): List<DaySection> {
    val zone = clock.zone
    val today = LocalDate.now(clock)
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    val sorted = notes.sortedWith(compareByDescending<Note> { it.capturedAt }.thenByDescending { it.id })
    return sorted
        .groupBy { Instant.ofEpochMilli(it.capturedAt).atZone(zone).toLocalDate() }
        .entries
        .sortedByDescending { it.key }
        .map { (day, dayNotes) ->
            DaySection(label = labelFor(day, today, formatter), notes = dayNotes)
        }
}

private fun labelFor(
    day: LocalDate,
    today: LocalDate,
    formatter: DateTimeFormatter,
): String =
    when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(formatter)
    }
