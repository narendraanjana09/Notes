package com.nsa.notes.data

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalTime::class)
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

@OptIn(ExperimentalTime::class)
private fun ldt(millis: Long): LocalDateTime =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())

private fun Month.short() = name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
private fun Month.full() = name.lowercase().replaceFirstChar { it.uppercase() }
private fun DayOfWeek.full() = name.lowercase().replaceFirstChar { it.uppercase() }

fun timeOf(millis: Long): String {
    val t = ldt(millis)
    val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
    return "$h12:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "AM" else "PM"}"
}

/** "Today, 6:08 PM", "Yesterday", "Dec 2" — the card timestamps used by the design. */
fun friendlyDate(millis: Long, now: Long = nowMillis()): String {
    val d = ldt(millis); val n = ldt(now)
    val dayDiff = n.date.toEpochDays() - d.date.toEpochDays()
    return when {
        dayDiff == 0L -> "Today, ${timeOf(millis)}"
        dayDiff == 1L -> "Yesterday"
        d.year == n.year -> "${d.month.short()} ${d.day}"
        else -> "${d.month.short()} ${d.day}, ${d.year}"
    }
}

/** "Monday, 7 December" header on Home. */
fun todayHeader(now: Long = nowMillis()): String {
    val d = ldt(now)
    return "${d.dayOfWeek.full()}, ${d.day} ${d.month.full()}"
}

/** "12th May, 2026", on a note shared as a picture. */
fun longDate(millis: Long): String {
    val d = ldt(millis)
    val th = if (d.day in 11..13) "th" else when (d.day % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "${d.day}$th ${d.month.full()}, ${d.year}"
}

/** "2026-12-11", used in backup file names. */
fun dateStamp(now: Long = nowMillis()): String {
    val d = ldt(now)
    return "${d.year}-${(d.month.ordinal + 1).toString().padStart(2, '0')}-${d.day.toString().padStart(2, '0')}"
}
