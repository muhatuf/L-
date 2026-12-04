package io.github.muhatuf.lhgo.data

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlin.math.round

/** The Indice Plage for an afternoon to come, shown at night instead of "it's dark". */
data class BeachOutlook(val day: LocalDate, val tomorrow: Boolean, val beach: Beach)

/**
 * After dark the score only says "night". Score the next afternoon instead,
 * 14:00–18:00: tomorrow's once today's has begun, today's in the small hours.
 * Null when the forecast doesn't reach that far.
 */
fun beachOutlook(w: Weather, sea: Sea?, at: LocalDateTime): BeachOutlook? {
    val tomorrow = at.hour >= 14
    val day = if (tomorrow) at.date.plus(DatePeriod(days = 1)) else at.date
    val from = "${day}T14:00"
    val hours = w.hours.dropWhile { it.time < from }.take(4)
    if (hours.size < 4 || !hours.first().time.startsWith(from)) return null
    val beach = beachIndex(w.copy(hours = hours), sea) ?: return null
    return BeachOutlook(day, tomorrow, beach)
}

/**
 * The Indice Plage: a 0–10 "should I go to the beach?" score for the next four
 * hours. Start at 10, take points off for whatever would spoil the outing, and
 * name the biggest culprit as the reason.
 *
 * The same rules as beach_index() in pipeline/pulse.py — keep the two in step.
 * The app works it out itself so the score always matches the hours on screen,
 * even when the published data is late. [round] rounds halves to even, like
 * Python's round(), so both give the same score.
 */
fun beachIndex(w: Weather, sea: Sea?): Beach? {
    val hours = w.hours.take(4)
    if (hours.isEmpty()) return null
    val feels = hours.sumOf { it.feels } / hours.size
    val wind = hours.maxOf { it.wind }
    val rain = hours.maxOf { it.rain ?: 0.0 }
    val uv = hours.maxOf { it.uv ?: 0.0 }
    val daylight = hours.count { it.day }
    val water = sea?.waterTemp
    val waves = sea?.waves

    val penalties = ArrayList<Pair<Double, String>>()
    when {
        feels < 8 -> penalties += 5.0 to "cold"
        feels < 12 -> penalties += 3.5 to "cold"
        feels < 16 -> penalties += 2.0 to "cool"
        feels < 19 -> penalties += 0.75 to "cool"
        feels > 30 -> penalties += 1.0 to "hot"
    }
    when {
        wind >= 45 -> penalties += 3.5 to "storm"
        wind >= 32 -> penalties += 2.5 to "wind"
        wind >= 22 -> penalties += 1.25 to "breeze"
    }
    when {
        rain >= 70 -> penalties += 3.5 to "rain"
        rain >= 40 -> penalties += 1.75 to "showers"
    }
    if (waves != null && waves >= 2) penalties += 1.5 to "waves"
    if (water != null && water < 13 && feels >= 19) penalties += 0.5 to "cold_water"

    var score = 10 - penalties.sumOf { it.first }
    if (daylight == 0) {
        score = minOf(score, 3.0)
        penalties += 99.0 to "night"
    }
    return Beach(
        score = round(score.coerceIn(0.0, 10.0)).toInt(),
        reason = penalties.maxByOrNull { it.first }?.second ?: "perfect",
        feels = round(feels * 10) / 10,
        wind = round(wind),
        rain = rain,
        uv = round(uv * 10) / 10,
        water = water,
    )
}
