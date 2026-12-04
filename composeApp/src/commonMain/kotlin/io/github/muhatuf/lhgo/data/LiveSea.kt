package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseInstant
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The sea and the tides straight from Open-Meteo Marine, for when the
 * published pulse is late or has no tide curve: the same idea as
 * [LiveWeather], at most every 30 minutes.
 */
internal object LiveSea {
    private const val URL = "https://marine-api.open-meteo.com/v1/marine"
    private var last: Pair<Instant, Sea>? = null
    private val lock = Mutex()

    /** The sea and when it was fetched; the last good copy if Open-Meteo can't be reached. */
    suspend fun get(force: Boolean = false): Pair<Instant, Sea>? = lock.withLock {
        last?.let { if (!force && now() - it.first < 30.minutes) return@withLock it }
        val fetched = runCatching {
            // The same request as sea() in pipeline/pulse.py.
            val r = Repo.http.get(URL) {
                parameter("latitude", 49.49)
                parameter("longitude", 0.09)
                parameter("timezone", "GMT")
                parameter("current", "wave_height,wave_period,sea_surface_temperature")
                parameter("minutely_15", "sea_level_height_msl")
                parameter("past_days", 1)
                parameter("forecast_days", 3)
            }
            check(r.status.isSuccess()) { "Open-Meteo Marine answered ${r.status}" }
            val text = r.bodyAsText()
            withContext(Dispatchers.Default) { parseMarine(text) }
        }.getOrNull()
        if (fetched != null) last = now() to fetched
        last
    }
}

/** Open-Meteo Marine's JSON as the [Sea] the data job publishes, tide curve included. */
internal fun parseMarine(text: String): Sea {
    val j = Repo.json.parseToJsonElement(text).jsonObject
    val c = j["current"]?.jsonObject
    val m = j["minutely_15"]!!.jsonObject
    val times = m["time"]!!.jsonArray
    // Every time is written with the one offset the answer gives, even across a change of clocks.
    val offset = j["utc_offset_seconds"]?.jsonPrimitive?.intOrNull ?: 0
    val start = parseInstant(times.first().jsonPrimitive.content + "Z")!! - offset.seconds
    val curve = TideCurve(
        start = start.isoParis(),
        step = 15,
        levels = m["sea_level_height_msl"]!!.jsonArray.map { it.jsonPrimitive.doubleOrNull },
    )
    fun num(k: String) = c?.get(k)?.jsonPrimitive?.doubleOrNull
    return Sea(
        waves = num("wave_height"),
        wavePeriod = num("wave_period"),
        waterTemp = num("sea_surface_temperature"),
        // Past turns too: Tide.asOf() keeps what is still to come.
        tide = Tide(next = findTides(curve.points()), approx = true, curve = curve),
    )
}
