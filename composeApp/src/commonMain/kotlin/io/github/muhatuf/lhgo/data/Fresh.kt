package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * The published data is a snapshot, and the data job can run late. These
 * functions turn a snapshot into what is true *now*: nothing that has already
 * happened, and an honest idea of how old things are. They are pure, so the
 * tests can pin the clock.
 */

/** How old the published weather may be before the phone fetches its own. */
val WEATHER_MAX_AGE = 75.minutes

/** True when the published weather is recent enough to show as it is. */
fun Pulse.weatherFresh(now: Instant): Boolean {
    if ("weather" in stale || weather == null) return false
    val at = parseInstant(generatedAt) ?: return false
    return now - at <= WEATHER_MAX_AGE
}

/** How old the published sea may be (waves, water temperature) before the phone fetches its own. */
val SEA_MAX_AGE = 3.hours

/** True when the published sea is recent enough and carries the tide curve. */
fun Pulse.seaFresh(now: Instant): Boolean {
    if ("sea" in stale || sea?.tide?.curve == null) return false
    val at = parseInstant(generatedAt) ?: return false
    return now - at <= SEA_MAX_AGE
}

/** The day the data job made this pulse, in Le Havre. */
fun Pulse.generatedOn(): LocalDate? = parseInstant(generatedAt)?.toLocalDateTime(PARIS)?.date

/**
 * The pulse as of [now]: past hours, tides and sailings dropped, and the
 * Indice Plage worked out again from the hours that are left.
 * Applying it twice changes nothing.
 */
fun Pulse.asOf(now: Instant): Pulse {
    val w = weather?.asOf(now)
    return copy(
        weather = w,
        sea = sea?.let { s -> s.copy(tide = s.tide?.asOf(now)) },
        ferries = ferries.filter { s -> parseInstant(s.depart)?.let { it >= now } ?: true },
        beach = if (w != null) beachIndex(w, sea) else beach,
    )
}

/**
 * Hours from the current one on, days from today on. A forecast made in an
 * earlier hour also gets its "now" from the forecast for this hour, which is
 * closer to the truth than a reading taken hours ago.
 */
fun Weather.asOf(at: Instant): Weather {
    val starts = hours.map { parseInstant(it.time) }
    val upcoming = hours.filterIndexed { i, _ -> starts[i]?.let { it + 60.minutes > at } ?: true }
    val today = at.toLocalDateTime(PARIS).date
    val madeEarlier = starts.firstOrNull()?.let { it + 60.minutes <= at } == true
    val current = upcoming.firstOrNull()
    val reading = if (madeEarlier && current != null) now.copy(
        temp = current.temp, feels = current.feels, code = current.code, day = current.day,
        wind = current.wind,
        gusts = 0.0,    // no hourly gusts: better no warning than an old one
    ) else now
    return copy(
        now = reading,
        hours = upcoming,
        days = days.filter { d -> parseDate(d.date)?.let { it >= today } ?: true },
    )
}

/**
 * Turns of the tide from half an hour ago on (so high water stays listed for
 * a little while), and whether the sea is rising: it is when the next turn is
 * high water.
 */
fun Tide.asOf(at: Instant): Tide {
    val timed = next.mapNotNull { e -> parseInstant(e.time)?.let { it to e } }
    if (timed.isEmpty()) return this
    val nextTurn = timed.firstOrNull { it.first > at }?.second
    return copy(
        next = timed.filter { it.first >= at - 30.minutes }.map { it.second },
        rising = nextTurn?.let { it.type == "high" } ?: rising,
    )
}

/** True when the event is on during [d]: a one-day show, or a day of a longer exhibition. */
fun Event.spans(d: LocalDate): Boolean {
    val a = parseDate(dateStart) ?: return false
    val b = parseDate(dateEnd) ?: a
    return d >= a && d <= b
}

/** Saturday and Sunday of [day]'s weekend; on a Sunday, that is still the current one. */
fun weekendOf(day: LocalDate): Pair<LocalDate, LocalDate> {
    val sat = if (day.dayOfWeek == DayOfWeek.SUNDAY) day.minus(DatePeriod(days = 1))
        else day.plus(DatePeriod(days = (DayOfWeek.SATURDAY.ordinal - day.dayOfWeek.ordinal + 7) % 7))
    return sat to sat.plus(DatePeriod(days = 1))
}

/** The "today in Le Havre" summary, as the data job builds it: free events first, then by start time. */
fun eventsSlice(events: List<Event>, day: LocalDate): EventsSlice {
    val today = events.filter { it.spans(day) }
        .sortedWith(compareBy<Event>({ !it.isFree }, { it.timeStart?.takeIf { t -> t.isNotBlank() } ?: "99" }))
    val (sat, sun) = weekendOf(day)
    return EventsSlice(
        today = today.take(12),
        todayCount = today.size,
        weekendCount = events.count { it.spans(sat) || it.spans(sun) },
    )
}
