package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.createHttpClient
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.now
import kotlinx.datetime.toLocalDateTime
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class Loaded<T>(val value: T, val offline: Boolean, val at: Instant)

class VoiVehicle(val lat: Double, val lon: Double, val scooter: Boolean)

/**
 * The single source of data for the UI.
 *
 * Everything is fetched from the pipeline's `data` branch, kept in memory for a
 * short time, and written to disk so the app opens instantly — and still works
 * — with no network. If a fetch fails we serve the last copy and say so.
 */
object Repo {
    val DATA = DataConfig.BASE_URL
    private const val LIA_TRIP_UPDATES = "https://opendata.transports-lia.fr/gtfs-rt/TripUpdate.pb"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    private val client by lazy { createHttpClient() }
    internal val http get() = client
    private val memory = HashMap<String, Pair<Instant, Any>>()
    private val lock = Mutex()

    // Parsing (guide.json is ~600 KB) and disk writes stay off the UI thread.
    private suspend fun <T : Any> cached(
        path: String,
        ttl: Duration,
        force: Boolean,
        decoder: DeserializationStrategy<T>,
    ): Loaded<T> = withContext(Dispatchers.Default) {
        cachedOnWorker(path, ttl, force, decoder)
    }

    private suspend fun <T : Any> cachedOnWorker(
        path: String,
        ttl: Duration,
        force: Boolean,
        decoder: DeserializationStrategy<T>,
    ): Loaded<T> {
        val key = path
        lock.withLock {
            val hit = memory[key]
            @Suppress("UNCHECKED_CAST")
            if (!force && hit != null && now() - hit.first < ttl) return Loaded(hit.second as T, false, hit.first)
        }
        val fileName = "cache_" + path.replace('/', '_')
        val text: String? = runCatching {
            val r = client.get(DATA + path)
            if (r.status.isSuccess()) r.bodyAsText() else null
        }.getOrNull()

        if (text != null) {
            val value = json.decodeFromString(decoder, text)
            LocalStore.write(fileName, text)
            val at = now()
            lock.withLock { memory[key] = at to value }
            return Loaded(value, false, at)
        }
        val disk = LocalStore.read(fileName) ?: throw IllegalStateException("offline and no cached $path")
        return Loaded(json.decodeFromString(decoder, disk), true, now())
    }

    /**
     * The city pulse as it is true right now: the weather fetched live when the
     * published copy is late, today's events worked out again when the file is
     * from another day, and nothing that has already happened (see Fresh.kt).
     * The sea and the tides are fetched the same way. Screens that show
     * neither pass [live] = false.
     */
    suspend fun pulse(force: Boolean = false, live: Boolean = true): Loaded<Pulse> {
        val raw = cached("pulse.json", 10.minutes, force, Pulse.serializer())
        var p = raw.value
        val t = now()
        if (live && !p.weatherFresh(t)) {
            LiveWeather.get(force)?.let { (at, w) ->
                p = p.copy(weather = w, stale = p.stale - "weather", weatherAt = at.toString())
            }
        }
        if (live && !p.seaFresh(t)) {
            LiveSea.get(force)?.let { (at, s) ->
                p = p.copy(sea = s, stale = p.stale - "sea", seaAt = at.toString())
            }
        }
        val day = t.toLocalDateTime(PARIS).date
        if (p.generatedOn() != day) {
            runCatching { events().value }.getOrNull()?.let { p = p.copy(events = eventsSlice(it, day)) }
        }
        return Loaded(p.asOf(t), raw.offline, raw.at)
    }
    suspend fun events(force: Boolean = false) =
        cached("events.json", 1.hours, force, ListSerializer(Event.serializer()))
    suspend fun places() = cached("places.json", 12.hours, false, Places.serializer())
    suspend fun guide() = cached("guide.json", 12.hours, false, Guide.serializer())
    suspend fun network() = cached("transit/network.json", 12.hours, false, Network.serializer())
    suspend fun ferries() = cached("ferries.json", 6.hours, false, Ferries.serializer())
    suspend fun settings() = cached("app.json", 12.hours, false, AppSettings.serializer())

    suspend fun stopDepartures(stopId: String): StopDepartures? =
        runCatching { cached("transit/stops/$stopId.json", 30.minutes, false, StopDepartures.serializer()).value }
            .getOrNull()

    private var rtCache: Pair<Instant, TripUpdateFeed>? = null

    /** Live LiA predictions, straight from the operator. Refreshed at most every 20 s. */
    suspend fun tripUpdates(): TripUpdateFeed? {
        rtCache?.let { if (now() - it.first < 20.seconds) return it.second }
        return withContext(Dispatchers.Default) {
            runCatching {
                val bytes = client.get(LIA_TRIP_UPDATES).bodyAsBytes()
                GtfsRt.parseTripUpdates(bytes).also { rtCache = now() to it }
            }.getOrNull() ?: rtCache?.second
        }
    }

    private var vehCache: Pair<kotlin.time.Instant, List<VehiclePos>>? = null

    /** Live LiA vehicle positions for the map. Refreshed at most every 15 s. */
    suspend fun vehicles(): List<VehiclePos> {
        vehCache?.let { if (now() - it.first < 15.seconds) return it.second }
        return withContext(Dispatchers.Default) {
            runCatching {
                GtfsRt.parseVehiclePositions(client.get("https://opendata.transports-lia.fr/gtfs-rt/VehiclePosition.pb").bodyAsBytes())
                    .also { vehCache = now() to it }
            }.getOrNull() ?: vehCache?.second.orEmpty()
        }
    }

    /** Voi's public GBFS feed. Used only to count vehicles near the user. */
    suspend fun voiVehicles(feedUrl: String): List<VoiVehicle> = withContext(Dispatchers.Default) { runCatching {
        val types = HashMap<String, Boolean>()
        runCatching {
            val typesUrl = feedUrl.replace("free_bike_status", "vehicle_types")
            val root = json.parseToJsonElement(client.get(typesUrl).bodyAsText()).jsonObject
            root["data"]!!.jsonObject["vehicle_types"]!!.jsonArray.forEach {
                val o = it.jsonObject
                types[o["vehicle_type_id"]!!.jsonPrimitive.content] =
                    o["form_factor"]?.jsonPrimitive?.content == "scooter"
            }
        }
        val root = json.parseToJsonElement(client.get(feedUrl).bodyAsText()).jsonObject
        root["data"]!!.jsonObject["bikes"]!!.jsonArray.mapNotNull { el ->
            val o: JsonObject = el.jsonObject
            if (o["is_disabled"]?.jsonPrimitive?.booleanOrNull == true ||
                o["is_reserved"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
            VoiVehicle(
                o["lat"]!!.jsonPrimitive.double,
                o["lon"]!!.jsonPrimitive.double,
                types[o["vehicle_type_id"]?.jsonPrimitive?.content] ?: true,
            )
        }
    }.getOrDefault(emptyList()) }
}
