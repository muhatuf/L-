package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.serviceDayStart
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

class Departure(
    val route: Route?,
    val routeId: String,
    val headsign: String,
    val epoch: Long,
    val scheduled: Long,
    /** True when a live prediction from LiA applies to this departure. */
    val live: Boolean,
    val canceled: Boolean,
    val stopId: String,
)

/** Stops that share a name within a short walk: both sides of the street. */
class Station(val name: String, val lat: Double, val lon: Double, val stops: List<Stop>, val distance: Double)

fun nearbyStations(network: Network, at: LatLon, radiusM: Double = 700.0, max: Int = 5): List<Station> {
    val close = network.stops
        .map { it to distanceM(at, it.lat, it.lon) }
        .filter { it.second <= radiusM }
        .sortedBy { it.second }
    val groups = LinkedHashMap<String, MutableList<Pair<Stop, Double>>>()
    for (pair in close) groups.getOrPut(pair.first.name.lowercase()) { mutableListOf() } += pair
    return groups.values.take(max).map { g ->
        Station(g.first().first.name, g.first().first.lat, g.first().first.lon, g.map { it.first }, g.minOf { it.second })
    }
}

/**
 * Scheduled departures at [stopId], corrected with live data.
 *
 * GTFS-RT rules: an explicit `time` wins; otherwise apply the `delay` for this
 * stop; otherwise propagate the delay of the closest *upstream* stop that has
 * one; otherwise the trip-level delay. A SKIPPED stop or CANCELED trip is shown
 * struck through rather than hidden, so people know not to wait.
 */
fun departures(
    file: StopDepartures,
    rt: TripUpdateFeed?,
    routes: Map<String, Route>,
    horizonMin: Int = 12 * 60,
): List<Departure> {
    val nowS = now().epochSeconds
    val out = ArrayList<Departure>()
    for ((day, rows) in file.days) {
        val start = serviceDayStart(parseDate(day) ?: continue).epochSeconds
        for (row in rows) {
            if (row.size < 4) continue
            val secs = row[0].jsonPrimitive.int
            val routeId = row[1].jsonPrimitive.content
            val headsign = row[2].jsonPrimitive.content
            val tripId = row[3].jsonPrimitive.content
            val seq = row.getOrNull(4)?.jsonPrimitive?.intOrNull
            val sched = start + secs
            if (sched < nowS - 20 * 60 || sched > nowS + horizonMin * 60) continue

            val tu = rt?.trips?.get(tripId)
            var epoch = sched
            var live = false
            var canceled = false
            if (tu != null) {
                live = true
                canceled = tu.canceled
                val own = tu.updates.firstOrNull { it.stopId == file.stop || (seq != null && it.stopSequence == seq) }
                when {
                    own?.skipped == true -> canceled = true
                    own?.time != null -> epoch = own.time!!
                    own?.delay != null -> epoch = sched + own.delay!!
                    else -> {
                        val upstream = tu.updates
                            .filter { it.delay != null && it.stopSequence != null && seq != null && it.stopSequence <= seq }
                            .maxByOrNull { it.stopSequence!! }
                        when {
                            upstream != null -> epoch = sched + upstream.delay!!
                            tu.delay != null -> epoch = sched + tu.delay
                            else -> live = false
                        }
                    }
                }
            }
            if (epoch < nowS - 30) continue
            out += Departure(routes[routeId], routeId, headsign, epoch, sched, live, canceled, file.stop)
        }
    }
    return out.sortedBy { it.epoch }
}
