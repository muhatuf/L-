package io.github.muhatuf.lhgo.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import io.github.muhatuf.lhgo.ui.components.DepartureBones
import io.github.muhatuf.lhgo.ui.components.Skeleton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Departure
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Favorite
import io.github.muhatuf.lhgo.data.Favorites
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.departures
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.FavoriteStar
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.discover.groupOf
import io.github.muhatuf.lhgo.ui.discover.openPill
import io.github.muhatuf.lhgo.ui.move.DepartureRow
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import io.github.muhatuf.lhgo.util.cityName
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** "Mes favoris": right under the weather and the beach once you've saved something. */
@Composable
fun FavoritesSection(onEvent: (Event) -> Unit, onPlace: (GuidePlace) -> Unit) {
    val favs = Favorites.all()
    if (favs.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(t("Mes favoris", "My favourites"))
        favs.filter { it.type == "stop" }.forEach { FavoriteStopCard(it) }
        val places = favs.filter { it.type == "place" }
        if (places.isNotEmpty()) FavoritePlaces(places, onPlace)
        val events = favs.filter { it.type == "event" }
        if (events.isNotEmpty()) FavoriteEvents(events, onEvent)
    }
}

/** Until something is saved: how favourites work, low on the home screen. */
@Composable
fun FavoritesHint() {
    Row(
        Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.StarBorder, null, Modifier.size(18.dp), tint = Escale)
        Spacer(Modifier.width(10.dp))
        Text(
            t("Touchez ☆ sur un arrêt, un lieu ou un événement pour le retrouver en haut de cet écran, avec ses horaires en direct.",
              "Tap ☆ on a stop, place or event to keep it at the top of this screen, with live times."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FavoriteStopCard(f: Favorite) {
    var deps by remember(f.id) { mutableStateOf<List<Departure>?>(null) }
    LaunchedEffect(f.id) {
        while (true) {
            runCatching {
                val routes = Repo.network().value.routes.associateBy { it.id }
                val rt = Repo.tripUpdates()
                deps = coroutineScope {
                    f.stopIds.map { id -> async { Repo.stopDepartures(id)?.let { departures(it, rt, routes) }.orEmpty() } }
                        .awaitAll().flatten().sortedBy { it.epoch }
                }
            }
            delay(30_000)
        }
    }
    LCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(Icons.Rounded.DirectionsBus, Manche, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            Text(f.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            FavoriteStar(f)
        }
        val list = deps
        when {
            list == null -> Skeleton { Column { repeat(2) { DepartureBones() } } }
            list.isEmpty() -> Text(t("Pas de passage dans les prochaines heures.", "No departures in the coming hours."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val soon = list.filter { it.epoch <= now().epochSeconds + 90 * 60 }.take(3)
                (soon.ifEmpty { list.take(1) }).forEach { DepartureRow(it) }
            }
        }
    }
}

@Composable
private fun FavoritePlaces(favs: List<Favorite>, onPlace: (GuidePlace) -> Unit) {
    var byId by remember { mutableStateOf<Map<String, GuidePlace>>(emptyMap()) }
    LaunchedEffect(Unit) { runCatching { byId = Repo.guide().value.places.associateBy { it.id } } }
    LCard {
        Eyebrow(t("Lieux", "Places"))
        favs.forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val place = byId[f.id]
            val g = groupOf(place?.group ?: "see")
            ListRow(
                title = f.title, sub = f.sub,
                leading = { IconDot(g.icon, g.color, size = 34.dp) },
                trailing = { if (place != null) openPill(place)?.invoke() },
                onClick = place?.let { p -> { onPlace(p) } },
            )
        }
    }
}

@Composable
private fun FavoriteEvents(favs: List<Favorite>, onEvent: (Event) -> Unit) {
    val fr = LocalFrench.current
    var byId by remember { mutableStateOf<Map<String, Event>>(emptyMap()) }
    LaunchedEffect(Unit) { runCatching { byId = Repo.events().value.associateBy { it.id } } }
    LCard {
        Eyebrow(t("Événements", "Events"))
        favs.forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val e = byId[f.id]
            val start = parseDate(e?.dateStart)
            val end = parseDate(e?.dateEnd)
            val day = today()
            // An exhibition that opened in September reads "jusqu'au 31 déc.", not "12 sept."
            val date = when {
                start == null -> null
                start < day && end != null && end >= day -> t("jusqu'au ", "until ") + shortDate(end, fr)
                else -> shortDate(start, fr)
            }
            ListRow(
                title = f.title,
                sub = listOfNotNull(date, e?.timeStart?.takeIf { it.isNotBlank() }?.replace(":", "h"),
                    (e?.let { listOfNotNull(it.venue, it.city?.let { c -> cityName(c) }).joinToString(" · ") } ?: f.sub).takeIf { it.isNotBlank() })
                    .joinToString(" · "),
                leading = { IconDot(Icons.Rounded.Event, Escale, size = 34.dp) },
                onClick = e?.let { ev -> { onEvent(ev) } },
            )
        }
    }
}
