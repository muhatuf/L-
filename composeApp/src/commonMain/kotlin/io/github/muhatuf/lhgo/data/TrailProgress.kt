package io.github.muhatuf.lhgo.data

import androidx.compose.runtime.mutableStateMapOf
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * The heritage trails as a game: tick off each stop as you visit it, and earn
 * the trail's badge once every stop is ticked. Kept on the phone only, like
 * favourites. A badge stays for good, even when you walk the trail again.
 */
object TrailProgress {
    @Serializable
    private class Saved(val visited: Map<String, List<String>> = emptyMap(), val badges: Map<String, String> = emptyMap())

    private const val FILE = "trails.json"
    private val visited = mutableStateMapOf<Int, Set<String>>()
    private val badges = mutableStateMapOf<Int, String>()   // trail number → the day it was finished
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val saved = LocalStore.read(FILE)?.let { runCatching { Repo.json.decodeFromString(Saved.serializer(), it) }.getOrNull() }
            ?: return
        saved.visited.forEach { (k, v) -> k.toIntOrNull()?.let { visited[it] = v.toSet() } }
        saved.badges.forEach { (k, v) -> k.toIntOrNull()?.let { badges[it] = v } }
    }

    private fun save() {
        LocalStore.write(FILE, Repo.json.encodeToString(Saved.serializer(),
            Saved(visited.mapKeys { it.key.toString() }.mapValues { it.value.toList() }, badges.mapKeys { it.key.toString() })))
    }

    /** The stops of [trail] ticked so far, by [stopKey]. */
    fun visited(trail: Int): Set<String> { ensureLoaded(); return visited[trail].orEmpty() }

    /** The day [trail]'s badge was earned, or null. */
    fun badge(trail: Int): LocalDate? { ensureLoaded(); return badges[trail]?.let(::parseDate) }

    /** Ticks a stop on or off. True when that tick finished the trail for the first time: time for its badge. */
    fun tick(trail: Int, stop: String, on: Boolean, stops: List<String>): Boolean {
        ensureLoaded()
        val (now, finished) = tickStop(visited[trail].orEmpty(), stop, on, stops, hasBadge = trail in badges)
        visited[trail] = now
        if (finished) badges[trail] = today().toString()
        save()
        return finished
    }

    /** Clears the ticks, to walk the trail again. The badge stays. */
    fun restart(trail: Int) {
        ensureLoaded()
        visited.remove(trail)
        save()
    }
}

/** A stop's lasting name: its trail and step number, which survive the city reordering its data. */
fun stopKey(p: Place): String {
    val trail = p.extra?.get("trail")?.toString()?.trim('"')
    val step = stepOf(p)
    return if (trail != null && step != null) "$trail:$step" else p.id
}

/** A trail stop's step number ("01" → 1), or null for other places. */
fun stepOf(p: Place): Int? = p.extra?.get("step")?.toString()?.trim('"')?.filter { it.isDigit() }?.toIntOrNull()

/** The stops of [stops] (by key) already ticked in [visited]. Ticks of stops the city has since removed don't count. */
fun ticked(stops: List<String>, visited: Set<String>): Int = stops.count { it in visited }

/** The pure part of [TrailProgress.tick]: the new ticks, and whether they finish the trail for the first time. */
internal fun tickStop(visited: Set<String>, stop: String, on: Boolean, stops: List<String>, hasBadge: Boolean): Pair<Set<String>, Boolean> {
    val now = if (on) visited + stop else visited - stop
    return now to (on && !hasBadge && stops.isNotEmpty() && stops.all { it in now })
}
