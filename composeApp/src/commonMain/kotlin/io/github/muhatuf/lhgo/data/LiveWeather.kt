package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.now
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The weather straight from Open-Meteo, for when the published pulse is late.
 *
 * The data job refreshes the weather every hour, but GitHub's scheduler can
 * skip runs for hours. The phone then asks Open-Meteo itself (free for
 * non-commercial use, no key): at most every 15 minutes, and only while the
 * published weather is old, so a healthy data job costs Open-Meteo nothing.
 */
internal object LiveWeather {
    private const val URL = "https://api.open-meteo.com/v1/forecast"
    private var last: Pair<Instant, Weather>? = null
    private val lock = Mutex()

    /** The weather and when it was fetched; the last good copy if Open-Meteo can't be reached. */
    suspend fun get(force: Boolean = false): Pair<Instant, Weather>? = lock.withLock {
        last?.let { if (!force && now() - it.first < 15.minutes) return@withLock it }
        val fetched = runCatching {
            // The same request as weather() in pipeline/pulse.py.
            val r = Repo.http.get(URL) {
                parameter("latitude", 49.4944)
                parameter("longitude", 0.1079)
                parameter("timezone", "Europe/Paris")
                parameter("current", "temperature_2m,apparent_temperature,weather_code,is_day," +
                    "wind_speed_10m,wind_gusts_10m,wind_direction_10m,precipitation,relative_humidity_2m,cloud_cover")
                parameter("hourly", "temperature_2m,apparent_temperature,precipitation_probability," +
                    "weather_code,wind_speed_10m,uv_index,is_day")
                parameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
                    "uv_index_max,precipitation_probability_max,wind_speed_10m_max")
                parameter("forecast_days", 4)
            }
            check(r.status.isSuccess()) { "Open-Meteo answered ${r.status}" }
            val text = r.bodyAsText()
            withContext(Dispatchers.Default) { parseOpenMeteo(text) }
        }.getOrNull()
        if (fetched != null) last = now() to fetched
        last
    }
}

/** Open-Meteo's forecast JSON as the [Weather] the data job publishes: 24 hours from the current one. */
internal fun parseOpenMeteo(text: String): Weather {
    val j = Repo.json.parseToJsonElement(text).jsonObject
    val c = j["current"]!!.jsonObject
    val h = j["hourly"]!!.jsonObject
    val d = j["daily"]!!.jsonObject

    fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.doubleOrNull
    fun JsonObject.col(k: String): JsonArray = this[k]?.jsonArray ?: JsonArray(emptyList())
    fun JsonArray.num(i: Int) = getOrNull(i)?.jsonPrimitive?.doubleOrNull
    fun JsonArray.text(i: Int) = getOrNull(i)?.jsonPrimitive?.content.orEmpty()

    val times = h.col("time")
    val temp = h.col("temperature_2m"); val feels = h.col("apparent_temperature")
    val rain = h.col("precipitation_probability"); val code = h.col("weather_code")
    val wind = h.col("wind_speed_10m"); val uv = h.col("uv_index"); val isDay = h.col("is_day")
    val start = c["time"]?.jsonPrimitive?.content.orEmpty().take(13)
    val first = (0 until times.size).firstOrNull { times.text(it).take(13) >= start } ?: 0
    val hours = (first until minOf(first + 24, times.size)).map { i ->
        WeatherHour(
            time = times.text(i), temp = temp.num(i) ?: 0.0, feels = feels.num(i) ?: 0.0,
            rain = rain.num(i), code = code.num(i)?.toInt() ?: 0, wind = wind.num(i) ?: 0.0,
            uv = uv.num(i), day = isDay.num(i) == 1.0,
        )
    }

    val dt = d.col("time")
    val days = (0 until dt.size).map { i ->
        WeatherDay(
            date = dt.text(i), code = d.col("weather_code").num(i)?.toInt() ?: 0,
            max = d.col("temperature_2m_max").num(i) ?: 0.0, min = d.col("temperature_2m_min").num(i) ?: 0.0,
            sunrise = d.col("sunrise").text(i), sunset = d.col("sunset").text(i),
            uv = d.col("uv_index_max").num(i), rain = d.col("precipitation_probability_max").num(i),
            wind = d.col("wind_speed_10m_max").num(i),
        )
    }

    return Weather(
        now = WeatherNow(
            temp = c.num("temperature_2m") ?: 0.0, feels = c.num("apparent_temperature") ?: 0.0,
            code = c.num("weather_code")?.toInt() ?: 0, day = c.num("is_day") == 1.0,
            wind = c.num("wind_speed_10m") ?: 0.0, gusts = c.num("wind_gusts_10m") ?: 0.0,
            windDir = c.num("wind_direction_10m") ?: 0.0, rainMm = c.num("precipitation") ?: 0.0,
            humidity = c.num("relative_humidity_2m") ?: 0.0, clouds = c.num("cloud_cover") ?: 0.0,
        ),
        hours = hours,
        days = days,
    )
}
