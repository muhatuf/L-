package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.res.Res
import io.github.muhatuf.lhgo.util.distanceM
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.jetbrains.compose.resources.ExperimentalResourceApi

/*
 * Audio tours: a story for each stop of the City's heritage trails, read
 * aloud by the phone's own voice as you reach the stop. The stories ship
 * inside the app (composeResources/files/tours.json), so a tour works
 * offline from the first word to the last.
 */

@Serializable
class Words(val fr: String = "", val en: String = "") {
    fun of(french: Boolean): String = if (french) fr else en
}

@Serializable
class Tour(
    val trail: Int = 0,
    val intro: Words = Words(),
    val outro: Words = Words(),
    /** Each stop's story, by step number ("1", "2"…). */
    val stops: Map<String, Words> = emptyMap(),
)

@Serializable
private class TourFile(val tours: List<Tour> = emptyList())

/** The tours in [text] (the format of tours.json), by trail number. */
fun parseTours(text: String): Map<Int, Tour> =
    Repo.json.decodeFromString(TourFile.serializer(), text).tours.associateBy { it.trail }

object AudioTours {
    private var cache: Map<Int, Tour>? = null
    private val lock = Mutex()

    /** Every tour, by trail number (empty if the file can't be read). */
    @OptIn(ExperimentalResourceApi::class)
    suspend fun all(): Map<Int, Tour> = cache ?: lock.withLock {
        cache ?: runCatching { parseTours(Res.readBytes("files/tours.json").decodeToString()) }
            .getOrDefault(emptyMap())
            .also { cache = it }
    }
}

/** Where each tour was left (its chapter), to pick up there next time. Kept on the phone only. */
object TourResume {
    private const val FILE = "tour_resume.json"
    private val format = MapSerializer(String.serializer(), Int.serializer())
    private var saved: MutableMap<String, Int>? = null

    private fun all(): MutableMap<String, Int> = saved
        ?: (LocalStore.read(FILE)?.let { runCatching { Repo.json.decodeFromString(format, it) }.getOrNull() }.orEmpty())
            .toMutableMap().also { saved = it }

    fun get(trail: Int): Int = all()[trail.toString()] ?: 0

    fun set(trail: Int, chapter: Int) {
        val m = all()
        if (m[trail.toString()] == chapter) return
        m[trail.toString()] = chapter
        LocalStore.write(FILE, Repo.json.encodeToString(format, m))
    }
}

/** One part of a tour: the welcome, a stop, or the farewell. */
class Chapter(
    /** The stop, or null for the welcome and the farewell. */
    val stop: Place?,
    val text: String,
) {
    val sentences: List<String> = sentences(text)
}

/** A tour in walking order: the welcome, each of [stops] (in the trail's order), the farewell. */
fun chapters(tour: Tour, stops: List<Place>, french: Boolean): List<Chapter> = buildList {
    tour.intro.of(french).takeIf { it.isNotBlank() }?.let { add(Chapter(null, it)) }
    for (p in stops) {
        val story = stepOf(p)?.let { tour.stops[it.toString()] }?.of(french)?.takeIf { it.isNotBlank() }
        // A stop the City added after the stories were written still gets its name read out.
        add(Chapter(p, story ?: "${p.name}."))
    }
    tour.outro.of(french).takeIf { it.isNotBlank() }?.let { add(Chapter(null, it)) }
}

/**
 * A story cut into sentences, so the voice can be followed on screen and
 * resumed where it stopped. A sentence ends at . ! ? or … followed by a space
 * (or the end): "6.24" stays whole, and French "Pourquoi ?" ends a sentence.
 */
fun sentences(text: String): List<String> {
    val out = mutableListOf<String>()
    var start = 0
    for (i in text.indices) {
        if (text[i] in ".!?…" && (i == text.lastIndex || text[i + 1].isWhitespace())) {
            text.substring(start, i + 1).trim().let { if (it.isNotEmpty()) out += it }
            start = i + 1
        }
    }
    text.substring(start).trim().let { if (it.isNotEmpty()) out += it }
    return out
}

/** How close counts as being at a stop: street GPS drifts 10-20 m, and two stops can be 50 m apart. */
const val ARRIVAL_M = 40.0

/**
 * The chapter of a stop just reached from [at]: the nearest stop, if it is
 * within [ARRIVAL_M] and not already in [reached]. Standing nearer a stop
 * already reached triggers nothing, even with the next one within range.
 */
fun arrival(chapters: List<Chapter>, at: LatLon, reached: Set<Int>): Int? {
    val nearest = chapters.indices
        .mapNotNull { i -> chapters[i].stop?.let { i to distanceM(at, it.lat, it.lon) } }
        .filter { it.second <= ARRIVAL_M }
        .minByOrNull { it.second } ?: return null
    return nearest.first.takeIf { it !in reached }
}

/** About how long the whole tour takes to hear, in minutes (a voice reads about 150 words a minute). */
fun listenMinutes(tour: Tour, french: Boolean): Int {
    val words = (listOf(tour.intro, tour.outro) + tour.stops.values)
        .sumOf { w -> w.of(french).split(' ').count { it.isNotBlank() } }
    return maxOf(1, (words + 75) / 150)
}

/** How far from its stops a walk's route is still drawn on the tour's map. */
const val ROUTE_REACH_M = 600.0

/**
 * The stretches of a walk's route that run near its stops (within [reach]
 * metres of one). The City's routes can carry links and extensions kilometres
 * from any stop (the World Heritage walk's 9 km take in 3.7 km of them), which
 * would only lead the eye off and pull the map out of shape.
 */
fun trimRoute(parts: List<List<LatLon>>, stops: List<LatLon>, reach: Double = ROUTE_REACH_M): List<List<LatLon>> {
    if (stops.isEmpty()) return parts
    val out = mutableListOf<List<LatLon>>()
    for (part in parts) {
        var run = mutableListOf<LatLon>()
        for (p in part) {
            if (stops.any { distanceM(p, it.lat, it.lon) <= reach }) run += p
            else {
                if (run.size >= 2) out += run
                run = mutableListOf()
            }
        }
        if (run.size >= 2) out += run
    }
    return out
}
