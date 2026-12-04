package io.github.muhatuf.lhgo.ui.move

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.ElectricScooter
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Departure
import io.github.muhatuf.lhgo.data.Network
import io.github.muhatuf.lhgo.data.Places
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Station
import io.github.muhatuf.lhgo.data.VoiVehicle
import io.github.muhatuf.lhgo.data.departures
import io.github.muhatuf.lhgo.data.nearbyStations
import io.github.muhatuf.lhgo.i18n.fuelLabel
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.ui.components.RouteBadge
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseInstant
import io.github.muhatuf.lhgo.util.walkMinutes
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt

private class StationBoard(val station: Station, val departures: List<Departure>)

@Composable
fun MoveScreen(contentPadding: PaddingValues, onMap: () -> Unit = {}) {
    val location = rememberLocationState()
    val here = location.position ?: CITY_CENTRE
    var network by remember { mutableStateOf<Network?>(null) }
    var pulse by remember { mutableStateOf<Pulse?>(null) }
    var places by remember { mutableStateOf<Places?>(null) }
    var boards by remember { mutableStateOf<List<StationBoard>?>(null) }
    var voi by remember { mutableStateOf<List<VoiVehicle>?>(null) }
    var fuel by remember { mutableStateOf("e10") }

    LaunchedEffect(Unit) {
        runCatching { network = Repo.network().value }
        runCatching { pulse = Repo.pulse(liveWeather = false).value }   // ferries only, no weather
        runCatching { places = Repo.places().value }
    }

    // Live board: refresh every 30 s while this tab is on screen.
    val a11y = io.github.muhatuf.lhgo.data.Accessibility.enabled
    LaunchedEffect(network, here, a11y) {
        val net = network ?: return@LaunchedEffect
        val routes = net.routes.associateBy { it.id }
        val usable = if (a11y) net.copy(stops = net.stops.filter { it.access }) else net
        val stations = nearbyStations(usable, here)
        while (true) {
            val rt = Repo.tripUpdates()
            boards = coroutineScope {
                stations.map { st ->
                    async {
                        val deps = st.stops.map { s ->
                            async { Repo.stopDepartures(s.id)?.let { departures(it, rt, routes) }.orEmpty() }
                        }.awaitAll().flatten().sortedBy { it.epoch }
                        StationBoard(st, deps)
                    }
                }.awaitAll()
            }
            delay(30_000)
        }
    }

    LaunchedEffect(pulse?.voi?.feed, here) {
        val feed = pulse?.voi?.feed ?: return@LaunchedEffect
        voi = Repo.voiVehicles(feed).filter { distanceM(here, it.lat, it.lon) <= 400 }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Bouger", "Get around"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.FilledTonalButton(onClick = onMap) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Map, null)
                    Spacer(Modifier.width(6.dp))
                    Text(t("Carte en direct", "Live map"))
                }
            }
        }
        if (location.position == null) item { LocationBanner(location.permissionGranted, location.request) }

        item { SectionTitle(t("Prochains passages", "Next departures")) }
        val b = boards
        when {
            network == null || b == null -> item { io.github.muhatuf.lhgo.ui.components.DeparturesSkeleton() }
            b.isEmpty() -> item {
                LCard { Text(t("Aucun arrêt LiA à moins de 700 m.", "No LiA stop within 700 m.")) }
            }
            else -> items(b, key = { it.station.name }) { StationCard(it, here) }
        }

        item { VoiCard(voi, pulse) }

        pulse?.fuel?.let { f ->
            item {
                SectionTitle(t("Carburant le moins cher", "Cheapest fuel"))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("e10", "sp95", "gazole", "sp98", "e85", "gplc")) { k ->
                        FilterChip(selected = fuel == k, onClick = { fuel = k }, label = { Text(fuelLabel(k)) })
                    }
                }
            }
            item {
                val uri = LocalUriHandler.current
                val list = f.stations.filter { fuel in it.prices }.sortedBy { it.prices[fuel] }.take(6)
                LCard {
                    if (list.isEmpty()) Text(t("Pas de prix publié pour ce carburant.", "No price published for this fuel."))
                    list.forEachIndexed { i, s ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val dist = if (s.lat != null && s.lon != null) formatDistance(distanceM(here, s.lat, s.lon)) else ""
                        ListRow(
                            title = s.address.ifBlank { s.city },
                            sub = listOf(s.city, dist, if (s.h24) "24/24" else "").filter { it.isNotBlank() }.joinToString(" · "),
                            leading = { IconDot(Icons.Rounded.LocalGasStation, if (i == 0) Good else MaterialTheme.colorScheme.outline) },
                            trailing = {
                                Text("${s.prices[fuel]?.let { p -> (p * 1000).roundToInt() / 1000.0 }} €",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (i == 0) Good else MaterialTheme.colorScheme.onSurface)
                            },
                            onClick = if (s.lat != null && s.lon != null) ({ uri.openUri(directionsUrl(s.lat, s.lon)) }) else null,
                        )
                    }
                }
            }
        }

        places?.let { pl ->
            item { SectionTitle(t("Se garer, recharger", "Park & charge")) }
            item {
                val uri = LocalUriHandler.current
                val parks = pl.places.filter { it.cat == "parking" }.sortedBy { distanceM(here, it.lat, it.lon) }.take(4)
                val evs = pl.places.filter { it.cat == "ev" }.sortedBy { distanceM(here, it.lat, it.lon) }.take(2)
                LCard {
                    (parks + evs).forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val cap = p.extra?.get("capacity")?.toString()?.trim('"')?.takeIf { it != "null" }
                        ListRow(
                            title = p.name,
                            sub = listOfNotNull(p.sub.takeIf { it.isNotBlank() }, cap?.let { t("$it places", "$it spaces") },
                                formatDistance(distanceM(here, p.lat, p.lon))).joinToString(" · "),
                            leading = {
                                if (p.cat == "ev") IconDot(Icons.Rounded.EvStation, Good)
                                else IconDot(Icons.Rounded.LocalParking, Manche)
                            },
                            onClick = { uri.openUri(directionsUrl(p.lat, p.lon)) },
                        )
                    }
                }
            }
        }

        pulse?.ferries?.takeIf { it.isNotEmpty() }?.let { sailings ->
            item { SectionTitle(t("Ferries Le Havre ⇄ Portsmouth", "Ferries Le Havre ⇄ Portsmouth")) }
            item {
                LCard {
                    sailings.forEachIndexed { i, s ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val dep = parseInstant(s.depart)
                        ListRow(
                            title = "${s.from} → ${s.to}",
                            sub = dep?.let { d ->
                                io.github.muhatuf.lhgo.i18n.shortDate(d.toLocalDateTime(io.github.muhatuf.lhgo.util.PARIS).date,
                                    io.github.muhatuf.lhgo.i18n.LocalFrench.current) + " · " + d.hhmm()
                            },
                            leading = { IconDot(Icons.Rounded.DirectionsBoat, if (s.outbound) Escale else Manche) },
                        )
                    }
                    Text("Brittany Ferries", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LocationBanner(granted: Boolean, request: () -> Unit) {
    LCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MyLocation, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                if (granted) t("Recherche de votre position… En attendant : centre-ville.", "Finding you… Showing the city centre meanwhile.")
                else t("Partagez votre position pour voir les arrêts et services autour de vous. Sinon : centre-ville.",
                       "Share your location to see stops and services around you. Otherwise: city centre."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
        }
        if (!granted) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = request) { Text(t("Me localiser", "Use my location")) }
        }
    }
}

@Composable
private fun StationCard(board: StationBoard, here: LatLon) {
    val uri = LocalUriHandler.current
    LCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    board.station.name + if (board.station.stops.all { it.access }) "  ♿" else "",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${formatDistance(board.station.distance)} · ${walkMinutes(board.station.distance)} min " + t("à pied", "walk"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            io.github.muhatuf.lhgo.ui.components.FavoriteStar(
                io.github.muhatuf.lhgo.data.Favorite(
                    type = "stop", id = board.station.name.lowercase(), title = board.station.name,
                    lat = board.station.lat, lon = board.station.lon, stopIds = board.station.stops.map { it.id },
                )
            )
            androidx.compose.material3.TextButton(onClick = { uri.openUri(directionsUrl(board.station.lat, board.station.lon)) }) {
                Text(t("Y aller", "Go"))
            }
        }
        Spacer(Modifier.height(6.dp))
        val soonLimit = now().epochSeconds + 90 * 60
        val list = board.departures.filter { it.epoch <= soonLimit }.take(6)
        if (list.isEmpty()) {
            val first = board.departures.firstOrNull()
            if (first == null) {
                Text(t("Pas de passage prévu dans les prochaines heures.", "No departures in the coming hours."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(t("Rien dans l'heure et demie. Premier passage :", "Nothing in the next 90 min. First departure:"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DepartureRow(first)
            }
        }
        list.forEach { d -> DepartureRow(d) }
    }
}

@Composable
fun DepartureRow(d: Departure) {
    val mins = ((d.epoch - now().epochSeconds) / 60.0).roundToInt()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).alpha(if (d.canceled) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RouteBadge(d.route, d.routeId.substringAfter('-'))
        Spacer(Modifier.width(10.dp))
        Text(
            d.headsign.lowercase().replaceFirstChar { it.uppercase() }.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
            Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textDecoration = if (d.canceled) TextDecoration.LineThrough else null,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (d.canceled) {
            Pill(t("Supprimé", "Cancelled"), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
        } else {
            if (d.live) LiveDot()
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    mins <= 0 -> t("à quai", "now")
                    mins < 60 -> "$mins min"
                    else -> Instant.fromEpochSeconds(d.epoch).hhmm()
                },
                fontWeight = FontWeight.Bold,
                color = if (d.live) Good else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Pulses while a departure is backed by live GPS data rather than the timetable. */
@Composable
private fun LiveDot() {
    val pulse = rememberInfiniteTransition()
    val a by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Good))
}

@Composable
private fun VoiCard(near: List<VoiVehicle>?, pulse: Pulse?) {
    val scooters = near?.count { it.scooter } ?: 0
    val bikes = near?.count { !it.scooter } ?: 0
    LCard {
        Eyebrow(t("Vélos et trottinettes Voi", "Voi bikes & scooters"))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconDot(Icons.Rounded.ElectricScooter, Escale)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(if (near == null) "…" else "$scooters", style = MaterialTheme.typography.titleLarge)
                    Text(t("trottinettes", "scooters"), style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconDot(Icons.Rounded.PedalBike, Manche)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(if (near == null) "…" else "$bikes", style = MaterialTheme.typography.titleLarge)
                    Text(t("vélos", "bikes"), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            t("À moins de 400 m · ${pulse?.voi?.available ?: "—"} disponibles en ville",
              "Within 400 m · ${pulse?.voi?.available ?: "—"} available city-wide"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
