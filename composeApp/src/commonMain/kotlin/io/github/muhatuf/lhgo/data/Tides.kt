package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.pad
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.round
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * Tides worked out from a curve of the sea level, the way the data job does
 * it (find_tides() in pipeline/pulse.py), so the phone can do it too when the
 * published file is late. The levels come from Open-Meteo's marine model, in
 * metres from mean sea level: good for times, not official SHOM heights.
 */

/** The sea level every [step] minutes from [start] (null where the model has a gap). */
@Serializable
data class TideCurve(
    val start: String = "",
    val step: Int = 15,
    val levels: List<Double?> = emptyList(),
)

data class TidePoint(val at: Instant, val level: Double)

/** Less than this between two turns is a wiggle of the curve, not a tide (the smallest at Le Havre range over 2.5 m). */
private const val MIN_SWING = 0.5

fun TideCurve.points(): List<TidePoint> {
    val t0 = parseInstant(start) ?: return emptyList()
    if (step <= 0) return emptyList()
    return levels.mapIndexedNotNull { i, v -> v?.let { TidePoint(t0 + (step * i).minutes, it) } }
}

/** The level at [at], read straight between the two samples around it; null off the curve. */
fun List<TidePoint>.levelAt(at: Instant): Double? {
    val i = indexOfFirst { it.at >= at }
    if (i < 0) return null
    if (this[i].at == at) return this[i].level
    if (i == 0) return null
    val a = this[i - 1]
    val b = this[i]
    val f = (at - a.at) / (b.at - a.at)
    return a.level + (b.level - a.level) * f
}

/**
 * Turning points of the curve: each sampled extremum refined with a parabola
 * through it and its two neighbours. The long high-water stand at Le Havre
 * can make two shallow maxima with a dip between them: the dip is dropped
 * and two turns of the same kind under 4 h apart become the more extreme
 * one. Times are cut to the minute.
 */
fun findTides(points: List<TidePoint>): List<TideEvent> {
    val out = ArrayList<Pair<Instant, TideEvent>>()
    for (i in 1 until points.size - 1) {
        val (t0, y0) = points[i - 1]
        val (t1, y1) = points[i]
        val (t2, y2) = points[i + 1]
        val high = y1 >= y0 && y1 > y2
        val low = y1 <= y0 && y1 < y2
        if (!high && !low) continue
        val denom = y0 - 2 * y1 + y2
        val offset = (if (denom != 0.0) 0.5 * (y0 - y2) / denom else 0.0).coerceIn(-0.5, 0.5)
        val peak = y1 - 0.25 * (y0 - y2) * offset
        // Samples are evenly spaced; the offset is in steps either side of the middle one.
        val step = if (offset >= 0) t2 - t1 else t1 - t0
        val at = t1 + step * offset
        out += at to TideEvent(at.isoParis(), if (high) "high" else "low", round(peak * 100) / 100)
    }
    val merged = ArrayList<Pair<Instant, TideEvent>>()
    for (t in out) {
        val last = merged.lastOrNull()
        if (last != null && last.second.type == t.second.type) {
            if (parseInstant(t.second.time)!! - parseInstant(last.second.time)!! < 4.hours) {
                val higher = t.second.height > last.second.height
                merged[merged.lastIndex] = if (higher == (t.second.type == "high")) t else last
                continue
            }
        } else if (last != null && abs(t.second.height - last.second.height) < MIN_SWING) {
            continue   // a dip on the stand, not a turn: the next high joins the last one
        }
        merged += t
    }
    return merged.map { it.second }
}

/**
 * How long the sea stays high around [high]: the *tenue du plein* Le Havre is
 * known for. There is no official measure of it, so this is the time the
 * level stays within a tenth of the tide's range of the top. [from] and [to]
 * are null when the curve doesn't reach that far.
 */
data class HighWaterStand(val high: TideEvent, val at: Instant, val from: Instant?, val to: Instant?)

fun highWaterStands(points: List<TidePoint>, turns: List<TideEvent>): List<HighWaterStand> =
    turns.mapIndexedNotNull { i, e ->
        if (e.type != "high") return@mapIndexedNotNull null
        val at = parseInstant(e.time) ?: return@mapIndexedNotNull null
        val lows = listOfNotNull(turns.getOrNull(i - 1), turns.getOrNull(i + 1)).filter { it.type == "low" }
        if (lows.isEmpty() || points.size < 2) return@mapIndexedNotNull null
        val range = e.height - lows.map { it.height }.average()
        if (range <= 0) return@mapIndexedNotNull null
        val line = e.height - range / 10
        // Start from the highest sample near the turn and walk out each way.
        val near = points.indices.filter { (points[it].at - at).absoluteValue <= 1.hours }
        val top = near.maxByOrNull { points[it].level } ?: return@mapIndexedNotNull null
        if (points[top].level < line) return@mapIndexedNotNull null
        var a = top
        while (a > 0 && points[a - 1].level >= line) a--
        var b = top
        while (b < points.lastIndex && points[b + 1].level >= line) b++
        HighWaterStand(
            high = e, at = at,
            from = if (a > 0) crossing(points[a - 1], points[a], line) else null,
            to = if (b < points.lastIndex) crossing(points[b], points[b + 1], line) else null,
        )
    }

/** When the level passes [line] between two samples, read straight between them. */
private fun crossing(p: TidePoint, q: TidePoint, line: Double): Instant {
    if (q.level == p.level) return p.at
    val f = ((line - p.level) / (q.level - p.level)).coerceIn(0.0, 1.0)
    return p.at + (q.at - p.at) * f
}

/** "2026-12-04T06:47+01:00": Le Havre time to the minute, as the data job writes it. */
fun Instant.isoParis(): String {
    val t = toLocalDateTime(PARIS)
    return "${t.date}T${t.hour.pad()}:${t.minute.pad()}${PARIS.offsetAt(this)}"
}

/** What the tide screen shows: the curve, its turns, and the stand at each high water. */
data class TideOutlook(val points: List<TidePoint>, val turns: List<TideEvent>, val stands: List<HighWaterStand>)

/** Turns come from the curve when there is one, so they sit on it; otherwise the published ones. */
fun Tide.outlook(): TideOutlook {
    val pts = curve?.points().orEmpty()
    val turns = if (pts.size >= 3) findTides(pts) else next
    return TideOutlook(pts, turns, highWaterStands(pts, turns))
}
