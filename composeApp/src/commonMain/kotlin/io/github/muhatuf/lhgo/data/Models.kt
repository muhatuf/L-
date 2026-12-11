package io.github.muhatuf.lhgo.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

// Mirrors the JSON published by pipeline/ on the `data` branch. Every field has
// a default: an upstream source going quiet must never crash the app.

@Serializable
data class Pulse(
    @SerialName("generated_at") val generatedAt: String = "",
    val stale: List<String> = emptyList(),
    val weather: Weather? = null,
    val sea: Sea? = null,
    val air: Air? = null,
    val fuel: Fuel? = null,
    @SerialName("lia_alerts") val liaAlerts: List<LiaAlert> = emptyList(),
    val voi: Voi? = null,
    val beach: Beach? = null,
    val events: EventsSlice? = null,
    val ferries: List<Sailing> = emptyList(),
    /** Set by the app, never published: when the weather was fetched live because this file was late. */
    @Transient val weatherAt: String = "",
    /** The same for the sea and the tides. */
    @Transient val seaAt: String = "",
)

@Serializable
data class Weather(
    val now: WeatherNow = WeatherNow(),
    val hours: List<WeatherHour> = emptyList(),
    val days: List<WeatherDay> = emptyList(),
)

@Serializable
data class WeatherNow(
    val temp: Double = 0.0,
    val feels: Double = 0.0,
    val code: Int = 0,
    val day: Boolean = true,
    val wind: Double = 0.0,
    val gusts: Double = 0.0,
    @SerialName("wind_dir") val windDir: Double = 0.0,
    @SerialName("rain_mm") val rainMm: Double = 0.0,
    val humidity: Double = 0.0,
    val clouds: Double = 0.0,
)

@Serializable
data class WeatherHour(
    val time: String = "",
    val temp: Double = 0.0,
    val feels: Double = 0.0,
    val rain: Double? = null,
    val code: Int = 0,
    val wind: Double = 0.0,
    val uv: Double? = null,
    val day: Boolean = true,
)

@Serializable
data class WeatherDay(
    val date: String = "",
    val code: Int = 0,
    val max: Double = 0.0,
    val min: Double = 0.0,
    val sunrise: String = "",
    val sunset: String = "",
    val uv: Double? = null,
    val rain: Double? = null,
    val wind: Double? = null,
)

@Serializable
data class Sea(
    val waves: Double? = null,
    @SerialName("wave_period") val wavePeriod: Double? = null,
    @SerialName("water_temp") val waterTemp: Double? = null,
    val tide: Tide? = null,
)

@Serializable
data class Tide(
    val rising: Boolean = false,
    val next: List<TideEvent> = emptyList(),
    val approx: Boolean = true,
    /** The sea level for the next days, to draw the tide and its high-water stands (see Tides.kt). */
    val curve: TideCurve? = null,
)

@Serializable
data class TideEvent(val time: String = "", val type: String = "", val height: Double = 0.0)

@Serializable
data class Air(
    val aqi: Double? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val no2: Double? = null,
    val o3: Double? = null,
    val pollen: Map<String, Double?> = emptyMap(),
    @SerialName("pollen_top") val pollenTop: String? = null,
)

@Serializable
data class Fuel(
    val stations: List<FuelStation> = emptyList(),
    val cheapest: Map<String, Cheapest> = emptyMap(),
)

@Serializable
data class FuelStation(
    val id: String = "",
    val address: String = "",
    val city: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val prices: Map<String, Double> = emptyMap(),
    val updated: String = "",
    val h24: Boolean = false,
)

@Serializable
data class Cheapest(val id: String = "", val price: Double = 0.0)

@Serializable
data class LiaAlert(
    val id: String = "",
    val title: String = "",
    val text: String = "",
    val routes: List<String> = emptyList(),
    val stops: List<String> = emptyList(),
    val effect: String = "",
)

@Serializable
data class Voi(
    val available: Int = 0,
    @SerialName("by_type") val byType: Map<String, Int> = emptyMap(),
    val feed: String = "",
)

@Serializable
data class Beach(
    val score: Int = 0,
    val reason: String = "",
    val feels: Double? = null,
    val wind: Double? = null,
    val rain: Double? = null,
    val uv: Double? = null,
    val water: Double? = null,
)

@Serializable
data class EventsSlice(
    val today: List<Event> = emptyList(),
    @SerialName("today_count") val todayCount: Int = 0,
    @SerialName("weekend_count") val weekendCount: Int = 0,
)

@Serializable
data class Event(
    val id: String = "",
    val title: String = "",
    val category: String = "",
    val url: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    val city: String? = null,
    val venue: String? = null,
    val street: String? = null,
    @SerialName("full_address") val fullAddress: String? = null,
    @SerialName("date_start") val dateStart: String? = null,
    @SerialName("date_end") val dateEnd: String? = null,
    @SerialName("time_start") val timeStart: String? = null,
    @SerialName("date_label") val dateLabel: String? = null,
    val price: String? = null,
    @SerialName("price_min") val priceMin: Double? = null,
    @SerialName("is_free") val isFree: Boolean = false,
    val description: String? = null,
    @SerialName("ticket_url") val ticketUrl: String? = null,
    val phone: String? = null,
)

@Serializable
data class Sailing(
    val depart: String = "",
    val arrive: String = "",
    val from: String = "",
    val to: String = "",
    val outbound: Boolean = true,
)

@Serializable
data class Ferries(val sailings: List<Sailing> = emptyList(), val operator: String = "")

@Serializable
data class Places(
    @SerialName("generated_at") val generatedAt: String = "",
    val categories: Map<String, CatLabel> = emptyMap(),
    val places: List<Place> = emptyList(),
    val trails: List<Trail> = emptyList(),
)

@Serializable
data class CatLabel(val fr: String = "", val en: String = "")

@Serializable
data class Place(
    val id: String = "",
    val cat: String = "",
    val name: String = "",
    val sub: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val extra: JsonObject? = null,
)

@Serializable
data class Trail(
    val num: Int = 0,
    val name: String = "",
    val detail: String = "",
    @SerialName("length_m") val lengthM: Int = 0,
    val line: List<List<Double>> = emptyList(),
    /** The route as separate stretches of [lat, lon] points, for drawing it on a map. */
    val parts: List<List<List<Double>>> = emptyList(),
)

@Serializable
data class Network(
    val routes: List<Route> = emptyList(),
    val stops: List<Stop> = emptyList(),
)

@Serializable
data class Route(
    val id: String = "",
    val short: String = "",
    val long: String = "",
    val type: String = "bus",
    val color: String = "0B3C5D",
    val text: String = "FFFFFF",
)

@Serializable
data class Stop(
    val id: String = "",
    val name: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val routes: List<String> = emptyList(),
    val access: Boolean = false,
)

/** One stop's file: service date -> [secs, route_id, headsign, trip_id, stop_sequence]. */
@Serializable
data class StopDepartures(
    val stop: String = "",
    val tz: String = "Europe/Paris",
    val days: Map<String, List<JsonArray>> = emptyMap(),
)

/**
 * app.json: switches the data job can flip without an app update. Today only
 * the map style: OpenFreeMap may stop one day, and any MapLibre style URL
 * (another provider, or tiles hosted by us) can then be put here.
 */
@Serializable
data class AppSettings(@SerialName("map_style") val mapStyle: MapStyles = MapStyles())

@Serializable
data class MapStyles(val light: String = LIGHT, val dark: String = DARK) {
    /** The style to draw with; an address that is not https falls back to OpenFreeMap's. */
    fun url(dark: Boolean): String =
        (if (dark) this.dark else light).takeIf { it.startsWith("https://") } ?: if (dark) DARK else LIGHT

    companion object {
        const val LIGHT = "https://tiles.openfreemap.org/styles/positron"
        const val DARK = "https://tiles.openfreemap.org/styles/dark"
    }
}
