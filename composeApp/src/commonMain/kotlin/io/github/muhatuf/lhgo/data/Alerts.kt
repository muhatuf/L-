package io.github.muhatuf.lhgo.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhatuf.lhgo.i18n.beachVerdict
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.util.now

/** One notification to show. `key` makes sure the same news is never sent twice. */
class Notice(val key: String, val title: String, val body: String)

/**
 * Opt-in alerts. Only things that are about *you*: disruptions on the lines of
 * your saved stops, real rain about to start, an event you saved happening
 * tonight, and one "beach day" nudge when the Indice Plage is excellent.
 * Nothing promotional, ever.
 */
object Alerts {
    var enabled by mutableStateOf(LocalStore.read("alerts") == "1")
        private set

    fun set(on: Boolean) {
        enabled = on
        LocalStore.write("alerts", if (on) "1" else "0")
    }

    private const val SEEN = "alerts_seen"

    fun seen(): Set<String> = LocalStore.read(SEEN).orEmpty().lines().filter { it.isNotBlank() }.toSet()

    fun markSeen(keys: Collection<String>) {
        if (keys.isEmpty()) return
        // Keep the most recent 300 keys: plenty to cover a week of alerts.
        val all = (LocalStore.read(SEEN).orEmpty().lines().filter { it.isNotBlank() } + keys).takeLast(300)
        LocalStore.write(SEEN, all.joinToString("\n"))
    }

    /** Works out what to notify now, reading favourites and the published data. */
    suspend fun pending(fr: Boolean, hour: Int, date: String): List<Notice> {
        if (!enabled) return emptyList()
        val pulse = runCatching { Repo.pulse(force = true).value }.getOrNull()
        val stops = Favorites.of("stop")
        val stopIds = stops.flatMap { it.stopIds }.toSet()
        val routes = if (stops.isEmpty()) emptySet() else runCatching {
            Repo.network().value.stops.filter { it.id in stopIds }.flatMap { it.routes }.toSet()
        }.getOrDefault(emptySet())
        val savedEvents = Favorites.of("event").map { it.id }.toSet()
        val tonight = if (savedEvents.isEmpty()) emptyList() else runCatching {
            eventsTonight(Repo.events().value).filter { it.id in savedEvents }
        }.getOrDefault(emptyList())
        val rain = runCatching { LiveRain.get() }.getOrNull()
            ?.let { rainNotice(rainOutlook(it.slots, now()), now(), fr) }
        return planNotices(fr, pulse, routes, tonight, hour, date, seen(), stopIds, rain)
    }
}

/** Pure decision logic, kept apart so it can be unit-tested. */
fun planNotices(
    fr: Boolean,
    pulse: Pulse?,
    favouriteRoutes: Set<String>,
    savedTonight: List<Event>,
    hour: Int,
    date: String,
    seen: Set<String>,
    favouriteStops: Set<String> = emptySet(),
    rainSoon: Notice? = null,
): List<Notice> {
    val out = ArrayList<Notice>()
    // The most urgent first: rain is about to start (see rainNotice).
    rainSoon?.let { out += it }
    pulse?.liaAlerts.orEmpty()
        // Network-wide notices (no line, no stop) stay in the app: they are
        // often surveys or display tests, not worth buzzing a phone for.
        .filter { a -> a.routes.any { it in favouriteRoutes } || a.stops.any { it in favouriteStops } }
        .forEach { a ->
            val title = a.title.ifBlank { if (fr) "Perturbation LiA" else "LiA disruption" }
            out += Notice("lia:${a.id}", "🚋 $title", a.text.take(240))
        }
    // Events only in the afternoon/early evening, the beach only in daytime.
    if (hour in 15..20) savedTonight.forEach { e ->
        val end = e.dateEnd?.takeIf { it.isNotBlank() }
        val multiDay = end != null && end != e.dateStart
        // A months-long exhibition would ping every day: for those, only the last day.
        if (multiDay && end != date) return@forEach
        val title = when {
            multiDay -> if (fr) "⏳ Dernier jour : ${e.title}" else "⏳ Last day: ${e.title}"
            fr -> "🎟 Ce soir : ${e.title}"
            else -> "🎟 Tonight: ${e.title}"
        }
        out += Notice("event:${e.id}:$date", title,
            listOfNotNull(e.timeStart, e.venue).filter { it.isNotBlank() }.joinToString(" · "))
    }
    val beach = pulse?.beach
    if (beach != null && beach.score >= 8 && hour in 10..15) {
        out += Notice("beach:$date", if (fr) "🏖 Belle journée plage (${beach.score}/10)" else "🏖 Great beach day (${beach.score}/10)",
            beachVerdict(beach.score, beach.reason, fr))
    }
    return out.filter { it.key !in seen }
}
