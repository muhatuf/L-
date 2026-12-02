package io.github.muhatuf.lhgo.data

import androidx.compose.runtime.mutableStateListOf
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * Something the user saved: a stop ("stop"), a place ("place") or an event
 * ("event"). Enough is stored to show it offline and find it again.
 */
@Serializable
data class Favorite(
    val type: String,
    val id: String,
    val title: String,
    val sub: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    /** For a stop: every platform id of the station (both directions). */
    val stopIds: List<String> = emptyList(),
    /** For an event: its last day, so it can drop off once it is over. */
    val until: String? = null,
)

/**
 * Favourites live on the phone only: no account, works offline. The list is
 * Compose state, so every screen showing a star updates the moment it changes.
 */
object Favorites {
    private const val FILE = "favorites.json"
    private val items = mutableStateListOf<Favorite>()
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val saved = LocalStore.read(FILE)?.let {
            runCatching { Repo.json.decodeFromString(ListSerializer(Favorite.serializer()), it) }.getOrNull()
        }.orEmpty()
        // Past events are pruned on load: nobody needs yesterday's concert.
        val day = today()
        items.addAll(saved.filter { f -> f.type != "event" || (parseDate(f.until)?.let { it >= day } ?: true) })
        if (items.size != saved.size) save()
    }

    private fun save() {
        LocalStore.write(FILE, Repo.json.encodeToString(ListSerializer(Favorite.serializer()), items.toList()))
    }

    fun all(): List<Favorite> {
        ensureLoaded()
        return items
    }

    fun of(type: String): List<Favorite> = all().filter { it.type == type }

    fun contains(type: String, id: String): Boolean = all().any { it.type == type && it.id == id }

    /** Adds the favourite, or removes it if already saved. Returns the new state. */
    fun toggle(f: Favorite): Boolean {
        ensureLoaded()
        val existing = items.indexOfFirst { it.type == f.type && it.id == f.id }
        return if (existing >= 0) {
            items.removeAt(existing); save(); false
        } else {
            items.add(f); save(); true
        }
    }
}
