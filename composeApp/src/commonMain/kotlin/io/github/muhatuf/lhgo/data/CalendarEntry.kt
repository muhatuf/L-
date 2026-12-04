package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.cityName
import io.github.muhatuf.lhgo.util.parseDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * An event as the phone's calendar takes it: either timed ([start]–[end]) or
 * all-day ([firstDay]–[lastDay], both included). The calendar app opens with it
 * filled in; nothing is saved until the person taps Save there.
 */
class CalendarEntry(
    val title: String,
    val location: String,
    val notes: String,
    val start: Instant? = null,
    val end: Instant? = null,
    val firstDay: LocalDate? = null,
    val lastDay: LocalDate? = null,
)

private val CLOCK = Regex("""(\d{1,2}):(\d{2})""")

/**
 * A one-day event with a start time becomes two hours from that time (the
 * agenda never says when things end). Anything else becomes all-day: a
 * months-long exhibition from today, not from the day it opened.
 */
fun calendarEntry(e: Event, today: LocalDate): CalendarEntry? {
    val first = parseDate(e.dateStart) ?: return null
    val last = parseDate(e.dateEnd)?.takeIf { it >= first } ?: first
    if (last < today) return null
    val place = e.fullAddress?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(e.venue?.takeIf { it.isNotBlank() }, e.city?.let(::cityName)?.takeIf { it.isNotBlank() }).joinToString(", ")
    val notes = listOfNotNull(e.dateLabel, e.price, e.url.takeIf { it.isNotBlank() })
        .filter { it.isNotBlank() }.joinToString("\n")
    val clock = e.timeStart?.trim()?.let { CLOCK.matchEntire(it) }
    if (first == last && clock != null) {
        val (h, m) = clock.destructured
        val begin = LocalDateTime(first, LocalTime(h.toInt().coerceIn(0, 23), m.toInt().coerceIn(0, 59))).toInstant(PARIS)
        return CalendarEntry(e.title, place, notes, start = begin, end = begin + 2.hours)
    }
    return CalendarEntry(e.title, place, notes, firstDay = maxOf(first, today), lastDay = last)
}
