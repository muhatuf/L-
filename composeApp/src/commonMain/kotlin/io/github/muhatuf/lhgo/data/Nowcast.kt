package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseInstant
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * Rain over the next two hours, in 15-minute steps.
 *
 * Open-Meteo's minutely_15 forecast is built from Météo-France AROME and DWD
 * ICON-D2, which both cover Le Havre at that step. The phone asks for it
 * itself (free, no key, at most every 10 minutes): a nowcast that waited for
 * the data job would always be late. Like the rest of the weather it is for
 * the city centre, so the phone's position never leaves it.
 */

/** Rain falling from [start] to 15 minutes later, in millimetres. */
data class RainSlot(val start: Instant, val mm: Double)

class Nowcast(val fetched: Instant, val slots: List<RainSlot>)

/** What the next two hours hold. */
sealed interface RainOutlook {
    /** Nothing worth an umbrella. */
    data object Dry : RainOutlook
    /** Dry now; rain from [at], [peak] mm in its wettest quarter hour. */
    data class Starts(val at: Instant, val peak: Double) : RainOutlook
    /** Raining now; dry again from [at]. */
    data class Stops(val at: Instant, val peak: Double) : RainOutlook
    /** Raining now and for the whole two hours. */
    data class Lasts(val peak: Double) : RainOutlook
}

/** Less than this per quarter hour is a trace: damp pavements at most. */
const val WET_MM = 0.1

/** Rain heavy enough to be worth a notification: about 2 mm an hour. */
const val REAL_RAIN_MM = 0.5

/** The quarter hour under way and the seven after it, or null if the forecast doesn't reach that far. */
fun nextTwoHours(slots: List<RainSlot>, now: Instant): List<RainSlot>? =
    slots.filter { it.start + 15.minutes > now }.take(8).takeIf { it.size >= 6 }

fun rainOutlook(slots: List<RainSlot>, now: Instant): RainOutlook? {
    val ahead = nextTwoHours(slots, now) ?: return null
    val wet = ahead.map { it.mm >= WET_MM }
    if (wet.none { it }) return RainOutlook.Dry
    if (!wet[0]) {
        val i = wet.indexOf(true)
        val spell = ahead.drop(i).takeWhile { it.mm >= WET_MM }
        return RainOutlook.Starts(ahead[i].start, spell.maxOf { it.mm })
    }
    val peak = ahead.takeWhile { it.mm >= WET_MM }.maxOf { it.mm }
    // Raining now: it stops at the first dry half hour (or a dry last quarter).
    val end = (1 until ahead.size).firstOrNull { j -> !wet[j] && (j + 1 == ahead.size || !wet[j + 1]) }
    return if (end != null) RainOutlook.Stops(ahead[end].start, peak) else RainOutlook.Lasts(peak)
}

/** "Light rain", "Rain" or "Heavy rain", from millimetres per quarter hour (2.4 and 8 mm an hour). */
fun rainWord(mm: Double, fr: Boolean): String = when {
    mm < 0.6 -> if (fr) "Pluie faible" else "Light rain"
    mm < 2.0 -> if (fr) "Pluie" else "Rain"
    else -> if (fr) "Forte pluie" else "Heavy rain"
}

/** Minutes from [now] to [at], rounded to five, at least five. */
private fun minutesTo(at: Instant, now: Instant): Long =
    maxOf(5L, (((at - now).inWholeSeconds / 60.0) / 5.0).roundToLong() * 5)

/** One line for the weather card. */
fun rainLine(o: RainOutlook, now: Instant, fr: Boolean): String = when (o) {
    RainOutlook.Dry -> if (fr) "Pas de pluie d'ici 2 heures" else "No rain for the next 2 hours"
    is RainOutlook.Starts -> {
        val word = rainWord(o.peak, fr)
        val m = minutesTo(o.at, now)
        when {
            o.at <= now + 5.minutes -> if (fr) "$word d'une minute à l'autre" else "$word any minute now"
            m < 60 -> if (fr) "$word dans $m min" else "$word in $m min"
            else -> if (fr) "$word vers ${o.at.hhmm()}" else "$word from about ${o.at.hhmm()}"
        }
    }
    is RainOutlook.Stops -> {
        val m = minutesTo(o.at, now)
        if (m < 60) { if (fr) "Fin de la pluie dans $m min" else "Rain stops in $m min" }
        else { if (fr) "Pluie jusque vers ${o.at.hhmm()}" else "Rain until about ${o.at.hhmm()}" }
    }
    is RainOutlook.Lasts -> if (fr) "${rainWord(o.peak, true)} pendant encore 2 heures au moins"
        else "${rainWord(o.peak, false)} for at least 2 more hours"
}

/**
 * The opt-in "rain soon" notification: real rain (not drizzle) starting within
 * 45 minutes, in the daytime. At most one per three hours, whatever the forecast
 * does in between.
 */
fun rainNotice(o: RainOutlook?, now: Instant, fr: Boolean): Notice? {
    if (o !is RainOutlook.Starts || o.peak < REAL_RAIN_MM || o.at - now > 45.minutes) return null
    val at = o.at.toLocalDateTime(PARIS)
    if (at.hour !in 7..21) return null
    val word = rainWord(o.peak, fr)
    val m = minutesTo(o.at, now)
    val title = if (o.at <= now + 5.minutes) { if (fr) "🌧 $word d'une minute à l'autre" else "🌧 $word any minute now" }
        else { if (fr) "🌧 $word dans $m min" else "🌧 $word in $m min" }
    val body = if (fr) "Vers ${o.at.hhmm()} au Havre : prenez un parapluie." else "Around ${o.at.hhmm()} in Le Havre: take an umbrella."
    return Notice("rain:${at.date}:${at.hour / 3}", title, body)
}

/** Open-Meteo's minutely_15 answer: each value is the rain of the quarter hour *before* its time (GMT). */
internal fun parseRain(text: String): List<RainSlot> {
    val m = Repo.json.parseToJsonElement(text).jsonObject["minutely_15"]?.jsonObject ?: return emptyList()
    val times = m["time"]?.jsonArray ?: return emptyList()
    val mm = m["precipitation"]?.jsonArray ?: return emptyList()
    return times.indices.mapNotNull { i ->
        val end = parseInstant(times[i].jsonPrimitive.content + "Z") ?: return@mapNotNull null
        val v = mm.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        RainSlot(end - 15.minutes, v)
    }
}

internal object LiveRain {
    private const val URL = "https://api.open-meteo.com/v1/forecast"
    private var last: Nowcast? = null
    private val lock = Mutex()

    /** The latest nowcast, or null when there is none less than 45 minutes old. */
    suspend fun get(force: Boolean = false): Nowcast? = lock.withLock {
        last?.let { if (!force && now() - it.fetched < 10.minutes) return@withLock it }
        runCatching {
            val r = Repo.http.get(URL) {
                parameter("latitude", 49.4944)
                parameter("longitude", 0.1079)
                parameter("minutely_15", "precipitation")
                parameter("past_minutely_15", 1)
                parameter("forecast_minutely_15", 10)
                parameter("timezone", "GMT")
            }
            check(r.status.isSuccess()) { "Open-Meteo answered ${r.status}" }
            parseRain(r.bodyAsText()).takeIf { it.isNotEmpty() }?.let { last = Nowcast(now(), it) }
        }
        last?.takeIf { now() - it.fetched < 45.minutes }
    }
}
