package io.github.muhatuf.lhgo.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Umbrella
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.data.LastDeparture
import io.github.muhatuf.lhgo.data.OpenState
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Station
import io.github.muhatuf.lhgo.data.departures
import io.github.muhatuf.lhgo.data.eventsTonight
import io.github.muhatuf.lhgo.data.isIndoor
import io.github.muhatuf.lhgo.data.lastDepartures
import io.github.muhatuf.lhgo.data.withoutDuplicates
import io.github.muhatuf.lhgo.data.nearbyStations
import io.github.muhatuf.lhgo.data.nowMinute
import io.github.muhatuf.lhgo.data.openState
import io.github.muhatuf.lhgo.data.openTodayAt
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.RouteBadge
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.discover.cuisineLabel
import io.github.muhatuf.lhgo.ui.discover.groupOf
import io.github.muhatuf.lhgo.ui.discover.kindLabel
import io.github.muhatuf.lhgo.ui.discover.openPill
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.cityName
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import kotlin.time.Instant

// ---------------------------------------------------------------- cards on Maintenant

@Composable
fun IdeaCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,   // half width, next to another idea: title only
) {
    LCard(modifier, onClick = onClick, color = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(icon, Manche, size = if (compact) 32.dp else 38.dp)
            Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 2)
                if (!compact) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
fun EveningCard(onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) = IdeaCard(
    Icons.Rounded.NightsStay, t("Ce soir au Havre", "Tonight in Le Havre"),
    t("Sorties, restos ouverts, dernier tram pour rentrer", "What's on, open restaurants, last tram home"), onClick,
    modifier, compact,
)

@Composable
fun RainyCard(onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) = IdeaCard(
    Icons.Rounded.Umbrella, if (compact) t("Idées à l'abri", "Indoor ideas") else t("Il pleut ? Idées à l'abri", "Rainy? Indoor ideas"),
    t("Musées, cinémas, expos — ouverts maintenant", "Museums, cinemas, exhibitions — open now"), onClick,
    modifier, compact,
)

// ---------------------------------------------------------------- shared rows

@Composable
private fun PlaceLine(p: GuidePlace, here: LatLon, onPlace: (GuidePlace) -> Unit) {
    val fr = LocalFrench.current
    val g = groupOf(p.group)
    ListRow(
        title = p.name,
        sub = listOfNotNull(
            p.cuisine.firstOrNull()?.let { cuisineLabel(it, fr).replaceFirstChar { c -> c.uppercase() } } ?: kindLabel(p.kind, fr),
            formatDistance(distanceM(here, p.lat, p.lon)),
        ).joinToString(" · "),
        leading = { IconDot(g.icon, g.color, size = 34.dp) },
        trailing = { openPill(p)?.invoke() },
        onClick = { onPlace(p) },
    )
}

@Composable
private fun EventLine(e: Event, onEvent: (Event) -> Unit) {
    ListRow(
        title = e.title,
        sub = listOfNotNull(e.timeStart?.takeIf { it.isNotBlank() }?.replace(":", "h"), e.venue, e.city?.let { cityName(it) })
            .joinToString(" · "),
        leading = { IconDot(Icons.Rounded.Event, Escale, size = 34.dp) },
        onClick = { onEvent(e) },
    )
}

@Composable
private fun <T> Section(title: String, items: List<T>, empty: String, row: @Composable (T) -> Unit) {
    SectionTitle(title)
    LCard {
        if (items.isEmpty()) Text(empty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            row(item)
        }
    }
}

// ---------------------------------------------------------------- Ce soir

@Composable
fun EveningScreen(bottom: PaddingValues, onBack: () -> Unit, onEvent: (Event) -> Unit, onPlace: (GuidePlace) -> Unit) {
    val here = rememberLocationState().position ?: CITY_CENTRE
    var events by remember { mutableStateOf<List<Event>?>(null) }
    var places by remember { mutableStateOf<List<GuidePlace>?>(null) }
    var station by remember { mutableStateOf<Station?>(null) }
    var lasts by remember { mutableStateOf<List<LastDeparture>?>(null) }

    LaunchedEffect(Unit) { runCatching { events = eventsTonight(Repo.events().value) } }
    LaunchedEffect(Unit) { runCatching { places = Repo.guide().value.places.withoutDuplicates() } }
    LaunchedEffect(here) {
        runCatching {
            val net = Repo.network().value
            val routes = net.routes.associateBy { it.id }
            val st = nearbyStations(net, here, radiusM = 900.0, max = 1).firstOrNull() ?: return@runCatching
            station = st
            val rt = Repo.tripUpdates()
            val all = st.stops.flatMap { s -> Repo.stopDepartures(s.id)?.let { departures(it, rt, routes, horizonMin = 9 * 60) }.orEmpty() }
            lasts = lastDepartures(all)
        }
    }

    // Dinner is judged at 20:00, or right now if it's already later.
    val dinner = maxOf(20 * 60, nowMinute())
    Column(Modifier.fillMaxSize()) {
        BackBar(t("Ce soir au Havre", "Tonight in Le Havre"), onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val ev = events
            val pl = places
            if (ev == null || pl == null) { item { Loading() }; return@LazyColumn }
            item {
                Section(t("Sorties ce soir", "What's on tonight"), ev.take(6),
                    t("Rien d'annoncé ce soir dans l'agenda.", "Nothing announced tonight.")) { EventLine(it, onEvent) }
            }
            val restos = pl.filter { it.group == "eat" && it.kind == "restaurant" && it.openTodayAt(dinner) == true }
                .sortedBy { distanceM(here, it.lat, it.lon) }.take(8)
            item {
                Section(t("Restos ouverts ce soir", "Restaurants open tonight"), restos,
                    t("Aucun horaire publié pour ce soir autour de vous.", "No published hours for tonight near you.")) {
                    PlaceLine(it, here, onPlace)
                }
            }
            val bars = pl.filter { it.group == "drink" && it.openTodayAt(maxOf(22 * 60, nowMinute())) == true }
                .sortedBy { distanceM(here, it.lat, it.lon) }.take(5)
            item {
                Section(t("Un verre ensuite ?", "A drink after?"), bars,
                    t("Aucun bar avec horaires publiés autour de vous.", "No bars with published hours near you.")) {
                    PlaceLine(it, here, onPlace)
                }
            }
            item {
                SectionTitle(t("Rentrer", "Getting home"))
                LCard {
                    val st = station
                    val l = lasts
                    when {
                        st == null || l == null -> Text("…")
                        l.isEmpty() -> Text(t("Plus de départ ce soir depuis ${st.name}.", "No more departures tonight from ${st.name}."))
                        else -> {
                            Text(t("Derniers départs depuis ${st.name}", "Last departures from ${st.name}"),
                                style = MaterialTheme.typography.titleSmall)
                            l.forEach { d ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RouteBadge(d.route, d.routeId.substringAfter('-'))
                                    Spacer(Modifier.width(10.dp))
                                    Text(d.headsign.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t("dernier ", "last ") + Instant.fromEpochSeconds(d.epoch).hhmm(), fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(t("D'après les horaires LiA, corrigés en direct quand c'est possible.",
                                   "From LiA timetables, live-corrected where possible."),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Il pleut ?

@Composable
fun RainyScreen(bottom: PaddingValues, onBack: () -> Unit, onEvent: (Event) -> Unit, onPlace: (GuidePlace) -> Unit) {
    val here = rememberLocationState().position ?: CITY_CENTRE
    var events by remember { mutableStateOf<List<Event>?>(null) }
    var places by remember { mutableStateOf<List<GuidePlace>?>(null) }
    LaunchedEffect(Unit) { runCatching { events = Repo.events().value } }
    LaunchedEffect(Unit) { runCatching { places = Repo.guide().value.places.withoutDuplicates() } }

    Column(Modifier.fillMaxSize()) {
        BackBar(t("Il pleut ? À l'abri", "Rainy? Stay dry"), onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val ev = events
            val pl = places
            if (ev == null || pl == null) { item { Loading() }; return@LazyColumn }
            // Open now first; places without published hours after, so nothing useful is hidden.
            // Unknown hours are fine by day; at night only places confirmed open.
            val late = nowMinute().let { it >= 20 * 60 || it < 8 * 60 }
            val indoor = pl.filter { it.isIndoor() }
                .filter { if (late) it.openState() is OpenState.Open else it.openState() !is OpenState.Closed }
                .sortedWith(compareBy({ it.openState() !is OpenState.Open }, { distanceM(here, it.lat, it.lon) }))
                .take(12)
            item {
                Section(t("À l'abri près de vous", "Indoors near you"), indoor,
                    t("Rien d'ouvert à l'abri autour de vous pour l'instant.", "Nothing indoor open near you right now.")) {
                    PlaceLine(it, here, onPlace)
                }
            }
            val day = today()
            val expos = ev.filter { e ->
                "expositions" in e.category &&
                    (parseDate(e.dateStart)?.let { a -> (parseDate(e.dateEnd) ?: a).let { b -> day >= a && day <= b } } ?: false)
            }.take(6)
            item {
                Section(t("Expos du moment", "Current exhibitions"), expos,
                    t("Pas d'exposition en cours dans l'agenda.", "No exhibition on right now.")) { EventLine(it, onEvent) }
            }
            val cafes = pl.filter { it.kind == "cafe" && it.openState() is OpenState.Open }
                .sortedBy { distanceM(here, it.lat, it.lon) }.take(5)
            item {
                Section(t("Un café au chaud", "A warm coffee"), cafes,
                    t("Aucun café ouvert avec horaires publiés autour de vous.", "No open café with published hours near you.")) {
                    PlaceLine(it, here, onPlace)
                }
            }
        }
    }
}
