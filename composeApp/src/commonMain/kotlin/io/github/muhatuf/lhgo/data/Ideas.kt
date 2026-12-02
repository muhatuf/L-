package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import kotlinx.datetime.toLocalDateTime

/** Will [p] be open today at [minute] (minutes after midnight), per its published hours? null = unknown. */
fun GuidePlace.openTodayAt(minute: Int): Boolean? {
    val week = hours ?: return null
    if (week.size != 7) return null
    val day = now().toLocalDateTime(PARIS).dayOfWeek.ordinal
    return week[day].any { it.size == 2 && minute >= it[0] && minute < it[1] }
}

fun nowMinute(): Int = now().toLocalDateTime(PARIS).let { it.hour * 60 + it.minute }

/** Events running today that haven't started more than 30 minutes ago. */
fun eventsTonight(all: List<Event>): List<Event> {
    val day = today()
    val nowMin = nowMinute()
    return all.filter { e ->
        val a = parseDate(e.dateStart) ?: return@filter false
        val b = parseDate(e.dateEnd) ?: a
        if (day < a || day > b) return@filter false
        val t = e.timeStart?.takeIf { it.isNotBlank() } ?: return@filter true
        val (h, m) = t.split(":").map { it.toIntOrNull() ?: 0 }.let { it[0] to it.getOrElse(1) { 0 } }
        h * 60 + m >= nowMin - 30
    }.sortedWith(compareBy({ it.timeStart.isNullOrBlank() }, { it.timeStart }))
}

/** Last departure tonight per line and direction, from the stops of one station. */
class LastDeparture(val route: Route?, val routeId: String, val headsign: String, val epoch: Long, val live: Boolean)

/**
 * Tonight's service ends at the first long gap in the timetable: the last
 * departure before a 90-minute hole is the last one tonight. (Taking the latest
 * departure in a fixed window would pick up tomorrow morning's first runs.)
 */
fun lastDepartures(all: List<Departure>, gapSeconds: Long = 90 * 60): List<LastDeparture> {
    val nowS = io.github.muhatuf.lhgo.util.now().epochSeconds
    return all.filter { !it.canceled }
        .groupBy { it.routeId to it.headsign }
        .mapNotNull { (_, ds) ->
            val sorted = ds.sortedBy { it.epoch }
            val first = sorted.firstOrNull() ?: return@mapNotNull null
            if (first.epoch - nowS > gapSeconds) return@mapNotNull null   // nothing more tonight
            var last = first
            for (d in sorted.drop(1)) {
                if (d.epoch - last.epoch > gapSeconds) break
                last = d
            }
            last
        }
        .sortedBy { it.epoch }
        .map { LastDeparture(it.route, it.routeId, it.headsign, it.epoch, it.live) }
}

/** OpenStreetMap sometimes maps one business twice (a point and a building outline). */
fun List<GuidePlace>.withoutDuplicates(): List<GuidePlace> {
    val kept = ArrayList<GuidePlace>()
    for (p in this) {
        val key = p.name.lowercase().filter { it.isLetterOrDigit() }
        val dup = kept.any { k ->
            k.name.lowercase().filter { it.isLetterOrDigit() } == key &&
                io.github.muhatuf.lhgo.util.distanceM(io.github.muhatuf.lhgo.platform.LatLon(k.lat, k.lon), p.lat, p.lon) < 150
        }
        if (!dup) kept += p
    }
    return kept
}

private val INDOOR_HERITAGE = Regex("(?i)mus[ée]e|mus[ée]um|maison|appartement|[ée]glise|cath[ée]drale|abbaye|volcan|biblioth|port center|portique|chapelle")

/** Somewhere dry: museums, galleries, cinemas, theatres, libraries, indoor heritage. */
fun GuidePlace.isIndoor(): Boolean =
    kind in setOf("museum", "cinema", "theatre", "library") ||
        // Map-only galleries are often private artists' studios: keep those with public hours.
        (kind == "gallery" && (source == "ot" || hours != null)) ||
        (kind == "heritage" && INDOOR_HERITAGE.containsMatchIn(name))
