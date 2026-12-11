package io.github.muhatuf.lhgo.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.data.Network
import io.github.muhatuf.lhgo.data.Place
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.VehiclePos
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.hexColor
import io.github.muhatuf.lhgo.ui.discover.GROUPS
import io.github.muhatuf.lhgo.ui.discover.groupOf
import io.github.muhatuf.lhgo.ui.discover.kindLabel
import io.github.muhatuf.lhgo.ui.discover.openPill
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.theme.Bad
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.walkMinutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState

private class Layer(val key: String, val icon: ImageVector, val fr: String, val en: String)

private val LAYERS = listOf(Layer("transit", Icons.Rounded.DirectionsBus, "Bus & tram en direct", "Live buses & trams")) +
    GROUPS.map { Layer(it.key, it.icon, it.fr, it.en) } +
    Layer("essentials", Icons.Rounded.HealthAndSafety, "Défibrillateurs & toilettes", "Defibrillators & toilets")

@Composable
fun MapScreen(
    bottom: PaddingValues, initialLayer: String, onBack: () -> Unit, onPlace: (GuidePlace) -> Unit,
    /** Open with the 1950s aerial photographs showing. */
    initialPast: Boolean = false,
) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val loc = rememberLocationState()
    val scope = rememberCoroutineScope()
    val camera = rememberCameraState(CameraPosition(target = (loc.position ?: CITY_CENTRE).position(), zoom = STREET_ZOOM))
    // Asked for "my location" before there was a fix: go there once it comes.
    var goToMe by remember { mutableStateOf(false) }
    var layer by remember { mutableStateOf(initialLayer) }
    var selected by remember { mutableStateOf<String?>(null) }
    // The 1950s aerial photographs: shown or not, and how much of them over today's map.
    var past by remember { mutableStateOf(initialPast) }
    var pastLevel by remember { mutableFloatStateOf(1f) }

    var guide by remember { mutableStateOf<List<GuidePlace>>(emptyList()) }
    var city by remember { mutableStateOf<List<Place>>(emptyList()) }
    var network by remember { mutableStateOf<Network?>(null) }
    var vehicles by remember { mutableStateOf<List<VehiclePos>>(emptyList()) }

    LaunchedEffect(Unit) { runCatching { guide = Repo.guide().value.places } }
    LaunchedEffect(Unit) { runCatching { city = Repo.places().value.places } }
    LaunchedEffect(Unit) { runCatching { network = Repo.network().value } }
    LaunchedEffect(layer) {
        if (layer != "transit") return@LaunchedEffect
        while (true) { vehicles = Repo.vehicles(); delay(15_000) }
    }
    fun zoomTo(zoom: Double, at: LatLon? = null) = scope.launch {
        val now = camera.position
        camera.animateTo(now.copy(target = at?.position() ?: now.target, zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)))
    }
    LaunchedEffect(loc.position, goToMe) {
        val p = loc.position
        if (goToMe && p != null) { goToMe = false; zoomTo(maxOf(camera.position.zoom, 16.0), p) }
    }

    val routes = network?.routes.orEmpty().associateBy { it.id }
    val markers: List<MapMarker> = when (layer) {
        "transit" -> buildList {
            // Stops show once zoomed in enough to be useful; vehicles always.
            network?.stops?.forEach { add(MapMarker("s:${it.id}", it.lat, it.lon, Color(0xFF5B6470), minor = true)) }
            vehicles.forEach { v ->
                val r = routes[v.routeId]
                add(MapMarker("v:${v.label}:${v.tripId}", v.lat, v.lon, hexColor(r?.color ?: "0B3C5D"),
                    label = r?.short ?: v.routeId.substringAfter('-'), textColor = hexColor(r?.text ?: "FFFFFF", Color.White)))
            }
        }
        "essentials" -> city.filter { it.cat == "aed" || it.cat == "toilets" }
            .map { MapMarker("c:${it.id}", it.lat, it.lon, if (it.cat == "aed") Bad else Manche) }
        else -> guide.filter { it.group == layer }.map { MapMarker("g:${it.id}", it.lat, it.lon, groupOf(it.group).color) }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(t("Carte", "Map"), onBack)
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LAYERS) { l ->
                FilterChip(layer == l.key, { layer = l.key; selected = null },
                    leadingIcon = { Icon(l.icon, null) }, label = { Text(if (fr) l.fr else l.en) })
            }
        }
        if (past) AerialSlider(pastLevel, { pastLevel = it }, Modifier.padding(top = 4.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            CityMap(
                camera = camera,
                markers = markers, me = loc.position, selected = selected,
                onMarker = { selected = it },
                modifier = Modifier.fillMaxSize(),
                bottomInset = bottom.calculateBottomPadding(),
                aerial = if (past) pastLevel else 0f,
            )
            Column(
                Modifier.align(Alignment.TopEnd).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End,
            ) {
                FilledTonalIconButton(onClick = { zoomTo(camera.position.zoom + 1) }) { Icon(Icons.Rounded.Add, t("Zoomer", "Zoom in")) }
                FilledTonalIconButton(onClick = { zoomTo(camera.position.zoom - 1) }) { Icon(Icons.Rounded.Remove, t("Dézoomer", "Zoom out")) }
                FilledTonalIconButton(onClick = {
                    val p = loc.position
                    if (p != null) zoomTo(maxOf(camera.position.zoom, 16.0), p) else { goToMe = true; loc.request() }
                }) { Icon(Icons.Rounded.MyLocation, t("Ma position", "My location")) }
                AerialToggle(past, { past = !past })
            }
            if (layer == "transit") {
                Text(
                    when (val n = vehicles.size) {
                        0 -> t("Aucun véhicule en circulation", "No vehicles running")
                        1 -> t("1 véhicule en circulation", "1 vehicle running")
                        else -> t("$n véhicules en circulation", "$n vehicles running")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = .9f), MaterialTheme.shapes.small)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            // Details for the tapped marker.
            val sel = selected
            if (sel != null) {
                val here = loc.position ?: CITY_CENTRE
                Box(Modifier.align(Alignment.BottomCenter).padding(12.dp).padding(bottom = bottom.calculateBottomPadding())) {
                    LCard {
                        when {
                            sel.startsWith("g:") -> guide.firstOrNull { it.id == sel.removePrefix("g:") }?.let { p ->
                                Text(p.name, style = MaterialTheme.typography.titleMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${kindLabel(p.kind, fr)} · ${formatDistance(distanceM(here, p.lat, p.lon))}",
                                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    openPill(p)?.invoke()
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onPlace(p) }) { Text(t("Voir", "Details")) }
                                    OutlinedButton(onClick = { uri.openUri(directionsUrl(p.lat, p.lon)) }) {
                                        Text("${walkMinutes(distanceM(here, p.lat, p.lon))} min " + t("à pied", "walk"))
                                    }
                                }
                            }
                            sel.startsWith("c:") -> city.firstOrNull { it.id == sel.removePrefix("c:") }?.let { p ->
                                Text(p.name, style = MaterialTheme.typography.titleMedium)
                                if (p.sub.isNotBlank()) Text(p.sub, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = { uri.openUri(directionsUrl(p.lat, p.lon)) }) {
                                    Text("${formatDistance(distanceM(here, p.lat, p.lon))} · ${walkMinutes(distanceM(here, p.lat, p.lon))} min")
                                }
                            }
                            sel.startsWith("s:") -> network?.stops?.firstOrNull { it.id == sel.removePrefix("s:") }?.let { s ->
                                Text(s.name + if (s.access) "  ♿" else "", style = MaterialTheme.typography.titleMedium)
                                Text(t("Lignes ", "Lines ") + s.routes.mapNotNull { routes[it]?.short }.distinct().joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            sel.startsWith("v:") -> vehicles.firstOrNull { "v:${it.label}:${it.tripId}" == sel }?.let { v ->
                                val r = routes[v.routeId]
                                Text(t("Ligne ", "Line ") + (r?.short ?: v.routeId) + " · " + (r?.long ?: ""),
                                    style = MaterialTheme.typography.titleMedium)
                                Text(t("Position en direct · véhicule ", "Live position · vehicle ") + v.label,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
