package io.github.muhatuf.lhgo.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.data.AudioTours
import io.github.muhatuf.lhgo.data.Tour
import io.github.muhatuf.lhgo.data.TrailProgress
import io.github.muhatuf.lhgo.data.listenMinutes
import io.github.muhatuf.lhgo.ui.components.IconDot
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayCircle
import io.github.muhatuf.lhgo.data.stopKey
import io.github.muhatuf.lhgo.data.ticked
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.EventAvailable
import io.github.muhatuf.lhgo.data.calendarEntry
import io.github.muhatuf.lhgo.platform.calendarSupported
import io.github.muhatuf.lhgo.platform.rememberAddToCalendar
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Place
import io.github.muhatuf.lhgo.data.Places
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Trail
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.mapsSearchUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.platform.rememberShare
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import io.github.muhatuf.lhgo.util.walkMinutes
import io.github.muhatuf.lhgo.util.webImage
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes

@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Retour", "Back")) }
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun EventDetail(e: Event, bottomPadding: PaddingValues, onBack: () -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val share = rememberShare()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(280.dp).background(MaterialTheme.colorScheme.surfaceContainer)) {
            val picture = webImage(e.imageUrl)
            if (picture != null) {
                // The image CDN only serves the size it publishes; other widths return 502.
                AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else Icon(Icons.Rounded.Event, null, Modifier.align(Alignment.Center).size(56.dp))
            Row(Modifier.statusBarsPadding().padding(8.dp)) {
                FilledIconButton(onClick = onBack, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = .5f))) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Retour", "Back"), tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                io.github.muhatuf.lhgo.ui.components.FavoriteStar(
                    io.github.muhatuf.lhgo.data.Favorite(
                        type = "event", id = e.id, title = e.title,
                        sub = listOfNotNull(e.venue, e.city?.let { io.github.muhatuf.lhgo.util.cityName(it) }).joinToString(" · "),
                        until = e.dateEnd ?: e.dateStart,
                    ),
                    tint = Color.White, container = Color.Black.copy(alpha = .5f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = {
                    share(e.title + "\n" + (e.dateLabel ?: e.dateStart ?: "") + "\n" + (e.venue ?: e.city ?: "") + "\n" + e.url)
                }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = .5f))) {
                    Icon(Icons.Rounded.Share, t("Partager", "Share"), tint = Color.White)
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.isFree) Pill(t("Gratuit", "Free"), Good, Color.White)
                e.category.split(',').filter { it.isNotBlank() }.forEach {
                    Pill(io.github.muhatuf.lhgo.i18n.categoryLabel(it, fr), MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Text(e.title, style = MaterialTheme.typography.headlineSmall)
            LCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                val start = parseDate(e.dateStart)
                ListRow(
                    title = e.dateLabel?.takeIf { it.isNotBlank() }
                        ?: listOfNotNull(start?.let { shortDate(it, fr) }, e.timeStart).joinToString(" · "),
                    leading = { Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.primary) },
                )
                val address = e.fullAddress ?: listOfNotNull(e.venue, e.city).joinToString(", ")
                if (address.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(
                        title = e.venue ?: address, sub = if (e.venue != null) address else null,
                        leading = { Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.primary) },
                        trailing = { Icon(Icons.Rounded.Directions, t("Itinéraire", "Directions"), tint = MaterialTheme.colorScheme.secondary) },
                        onClick = { uri.openUri(mapsSearchUrl(address)) },
                    )
                }
                if (!e.price.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(
                        title = e.price.split(" | ").joinToString("\n"),
                        leading = { Icon(Icons.Rounded.ConfirmationNumber, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
            if (!e.description.isNullOrBlank()) {
                Text(e.description, style = MaterialTheme.typography.bodyLarge)
            }
            if (!e.ticketUrl.isNullOrBlank()) {
                Button(onClick = { uri.openUri(e.ticketUrl) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.ConfirmationNumber, null); Spacer(Modifier.width(8.dp))
                    Text(t("Réserver", "Book tickets"))
                }
            }
            val entry = remember(e) { if (calendarSupported) calendarEntry(e, today()) else null }
            if (entry != null) {
                val addToCalendar = rememberAddToCalendar()
                var noCalendar by remember(e) { mutableStateOf(false) }
                OutlinedButton(onClick = { noCalendar = !addToCalendar(entry) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.EventAvailable, null); Spacer(Modifier.width(8.dp))
                    Text(t("Ajouter à mon agenda", "Add to my calendar"))
                }
                if (noCalendar) Text(t("Aucune application d'agenda sur ce téléphone.", "No calendar app on this phone."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (e.url.isNotBlank()) {
                OutlinedButton(onClick = { uri.openUri(e.url) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null); Spacer(Modifier.width(8.dp))
                    Text(t("Fiche de l'Office de Tourisme", "Tourist Office listing"))
                }
            }
            Spacer(Modifier.height(bottomPadding.calculateBottomPadding()))
        }
    }
}

fun trailStops(places: Places, trail: Trail): List<Place> =
    places.places.filter { it.cat == "heritage" && it.extra?.get("trail")?.toString() == trail.num.toString() }
        .sortedBy { it.extra?.get("step")?.toString()?.trim('"')?.filter { c -> c.isDigit() }?.toIntOrNull() ?: 999 }

@Composable
fun TrailDetail(trail: Trail, bottomPadding: PaddingValues, onBack: () -> Unit, onTour: () -> Unit = {}) {
    val uri = LocalUriHandler.current
    val location = rememberLocationState()
    val here = location.position ?: CITY_CENTRE
    var places by remember { mutableStateOf<Places?>(null) }
    var finished by remember { mutableStateOf(false) }       // the badge dialog
    var restarting by remember { mutableStateOf(false) }     // "walk it again?"
    var tour by remember { mutableStateOf<Tour?>(null) }
    LaunchedEffect(Unit) { runCatching { places = Repo.places().value } }
    LaunchedEffect(Unit) { tour = AudioTours.all()[trail.num] }
    Column(Modifier.fillMaxSize()) {
        BackBar(trail.name, onBack)
        val p = places
        if (p == null) { Loading(); return@Column }
        val stops = trailStops(p, trail)
        val keys = remember(stops) { stops.map(::stopKey) }
        val visited = TrailProgress.visited(trail.num)
        val done = ticked(keys, visited)
        val badge = TrailProgress.badge(trail.num)
        val colour = if (trail.num == 1) Escale else Manche
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                LCard(color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        "${(trail.lengthM / 100) / 10.0} km · ~${trail.lengthM / 75} min · ${stops.size} " + t("étapes", "stops"),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (trail.detail.isNotBlank()) Text(trail.detail, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (stops.isNotEmpty()) {
                        // The game: tick each stop off on the way; the trail's badge waits at the end.
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TrailBadge(trail.num, earned = badge != null, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (badge != null) t("Badge obtenu le ${shortDate(badge, true)}", "Badge earned on ${shortDate(badge, false)}")
                                    else t("$done / ${stops.size} étapes visitées", "$done / ${stops.size} stops visited"),
                                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                LinearProgressIndicator(
                                    progress = { done / stops.size.toFloat() },
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    color = if (done == stops.size) Good else colour,
                                    trackColor = MaterialTheme.colorScheme.surface.copy(alpha = .6f),
                                    drawStopIndicator = {},
                                )
                            }
                        }
                        if (badge == null) Text(
                            t("Cochez chaque étape une fois sur place : le badge du circuit vous attend au bout.",
                              "Tick each stop off once you're there: the trail's badge awaits at the end."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    stops.firstOrNull()?.let { first ->
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { uri.openUri(directionsUrl(first.lat, first.lon)) }) {
                            Icon(Icons.Rounded.Directions, null); Spacer(Modifier.width(8.dp))
                            Text(t("Aller au départ (${formatDistance(distanceM(here, first.lat, first.lon))})",
                                   "Go to the start (${formatDistance(distanceM(here, first.lat, first.lon))})"))
                        }
                    }
                }
            }
            tour?.let { tr -> item { AudioTourCard(tr, colour, onTour) } }
            items(stops, key = { it.id }) { s ->
                val key = stopKey(s)
                val on = key in visited
                // Within 60 m of a stop not yet ticked: say so, it's the moment to tick it.
                val there = !on && location.position?.let { distanceM(it, s.lat, s.lon) <= 60.0 } == true
                LCard(onClick = { uri.openUri(directionsUrl(s.lat, s.lon)) },
                    color = if (there) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(if (on) Good else colour),
                            contentAlignment = Alignment.Center) {
                            if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color.White)
                            else Text(s.extra?.get("step")?.toString()?.trim('"') ?: "•", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall)
                            if (there) Text(t("Vous y êtes ! Cochez l'étape", "You're here! Tick it off"),
                                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer)
                            else Text(formatDistance(distanceM(here, s.lat, s.lon)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.Directions, null, tint = MaterialTheme.colorScheme.secondary)
                        IconToggleButton(checked = on, onCheckedChange = { v ->
                            if (TrailProgress.tick(trail.num, key, v, keys)) finished = true
                        }) {
                            Icon(
                                if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                if (on) t("Étape visitée : ${s.name}", "Visited: ${s.name}") else t("Cocher l'étape : ${s.name}", "Tick off: ${s.name}"),
                                tint = if (on) Good else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (visited.isNotEmpty()) item {
                TextButton(onClick = { restarting = true }) { Text(t("Recommencer le circuit", "Walk it again")) }
            }
            item {
                Text(t("Source : Ville du Havre, open data.", "Source: City of Le Havre open data."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (finished) TrailFinishedDialog(trail, stops.size) { finished = false }
        if (restarting) AlertDialog(
            onDismissRequest = { restarting = false },
            title = { Text(t("Recommencer le circuit ?", "Walk it again?")) },
            text = {
                Text(if (badge != null) t("Les étapes cochées repartent de zéro. Votre badge reste.", "Your ticks start again from zero. Your badge stays.")
                     else t("Les étapes cochées repartent de zéro.", "Your ticks start again from zero."))
            },
            confirmButton = { TextButton(onClick = { TrailProgress.restart(trail.num); restarting = false }) { Text(t("Recommencer", "Start again")) } },
            dismissButton = { TextButton(onClick = { restarting = false }) { Text(t("Annuler", "Cancel")) } },
        )
    }
}

/** The badge moment: all of a trail's stops ticked. Offers to share it. */
@Composable
fun TrailFinishedDialog(trail: Trail, stops: Int, onDismiss: () -> Unit) {
    val fr = LocalFrench.current
    val share = rememberShare()
    val km = "${(trail.lengthM / 100) / 10.0} km"
    val text = if (fr) "🏅 J'ai terminé le circuit « ${trail.name} » au Havre : $stops étapes, $km. Avec LH GO."
        else "🏅 I finished the “${trail.name}” trail in Le Havre: $stops stops, $km. With LH GO."
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { TrailBadge(trail.num, earned = true, size = 72.dp) },
        title = { Text(t("Circuit terminé !", "Trail complete!"), textAlign = TextAlign.Center) },
        text = {
            Text(t("Vous avez visité les $stops étapes de « ${trail.name} ». Son badge est à vous.",
                   "You've visited all $stops stops of “${trail.name}”. Its badge is yours."),
                textAlign = TextAlign.Center)
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Super !", "Great!")) } },
        dismissButton = {
            TextButton(onClick = { share(text) }) {
                Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(t("Partager", "Share"))
            }
        },
    )
}

/** The way into a trail's audio tour. */
@Composable
fun AudioTourCard(tour: Tour, colour: Color, onClick: () -> Unit) {
    val fr = LocalFrench.current
    val on = MaterialTheme.colorScheme.onTertiaryContainer
    LCard(onClick = onClick, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(Icons.Rounded.Headphones, colour)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("Visite audio guidée", "Audio guided tour"), style = MaterialTheme.typography.titleMedium, color = on)
                Text(t("L'histoire de chaque étape, racontée à voix haute dès que vous arrivez. Sans connexion.",
                       "Each stop's story, told aloud as you arrive. No connection needed."),
                    style = MaterialTheme.typography.bodySmall, color = on)
                Text("~${listenMinutes(tour, fr)} min " + t("d'écoute", "of listening") + " · " +
                    t("${tour.stops.size} récits", "${tour.stops.size} stories") + " · FR / EN",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = on,
                    modifier = Modifier.padding(top = 4.dp))
            }
            Icon(Icons.Rounded.PlayCircle, t("Écouter", "Listen"), Modifier.size(40.dp), tint = on)
        }
    }
}

/** A trail's badge: a gold medal with the trail's number once earned, a grey one before. */
@Composable
fun TrailBadge(num: Int, earned: Boolean, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (earned) Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFE0A100), Color(0xFFB37F00)))
                else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh))
            .border((size.value / 16).dp, if (earned) Color(0xFFFFF1C2) else MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("$num", color = if (earned) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.42f).sp)
    }
}

/**
 * Mode Escale: given an all-aboard time, build a plan from real trail lengths,
 * real site counts and today's real events. Nothing here is invented content.
 */
@Composable
fun EscaleScreen(bottomPadding: PaddingValues, onBack: () -> Unit, onTrail: (Trail) -> Unit, onEvent: (Event) -> Unit) {
    val fr = LocalFrench.current
    val here = rememberLocationState().position ?: CITY_CENTRE
    var places by remember { mutableStateOf<Places?>(null) }
    var events by remember { mutableStateOf<List<Event>>(emptyList()) }
    val defaultBoard = remember {
        val t0 = now() + 360.minutes
        Instant.fromEpochSeconds((t0.epochSeconds / 900) * 900)
    }
    var allAboard by remember { mutableStateOf(defaultBoard) }
    LaunchedEffect(Unit) {
        runCatching { places = Repo.places().value }
        runCatching { events = Repo.events().value }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(t("Mode Escale", "Port of call"), onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LCard(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Eyebrow(t("Retour à bord", "All aboard"), color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { if (allAboard - 15.minutes > now() + 30.minutes) allAboard -= 15.minutes }) {
                            Icon(Icons.Rounded.Remove, "-15 min")
                        }
                        Text(allAboard.hhmm(), style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        FilledTonalIconButton(onClick = { allAboard += 15.minutes }) { Icon(Icons.Rounded.Add, "+15 min") }
                    }
                }
            }
            // No roaming ashore: the map and the audio tours, kept on the phone before landing.
            item { io.github.muhatuf.lhgo.ui.map.OfflineMapCard() }
            val p = places
            if (p == null) { item { Loading() }; return@LazyColumn }
            // Keep 45 minutes in hand to get back to the ship.
            val leaveBy = allAboard - 45.minutes
            val budget = ((leaveBy - now()).inWholeMinutes).toInt()
            item {
                LCard {
                    Text(
                        if (budget <= 0) t("Il est temps de rentrer au navire.", "Time to head back to the ship.")
                        else t("Vous avez ${budget / 60} h ${(budget % 60).toString().padStart(2, '0')} devant vous.",
                               "You have ${budget / 60}h ${(budget % 60).toString().padStart(2, '0')} ahead of you."),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(t("Repartez vers le port au plus tard à ${leaveBy.hhmm()} (45 min de marge).",
                           "Head back to the port by ${leaveBy.hhmm()} at the latest (45 min margin)."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (budget > 0) {
                // A trail "costs" its walking time plus ~6 minutes to look at each stop.
                val options = p.trails.map { tr ->
                    val n = trailStops(p, tr).size
                    Triple(tr, n, tr.lengthM / 75 + n * 6)
                }.filter { it.third <= budget }.sortedWith(compareBy({ it.first.num != 1 }, { -it.third }))
                item { Text(t("Notre programme", "Your plan"), style = MaterialTheme.typography.titleLarge) }
                if (options.isEmpty()) {
                    item {
                        val near = p.places.filter { it.cat == "heritage" }.sortedBy { distanceM(here, it.lat, it.lon) }.take(4)
                        LCard {
                            Text(t("Peu de temps : restez près de vous.", "Short on time: stay close."), style = MaterialTheme.typography.titleMedium)
                            near.forEach { s ->
                                ListRow(s.name, "${formatDistance(distanceM(here, s.lat, s.lon))} · ${walkMinutes(distanceM(here, s.lat, s.lon))} min")
                            }
                        }
                    }
                } else {
                    var used = 0
                    val chosen = options.takeWhile { o -> (used + o.third <= budget).also { if (it) used += o.third } }.take(2)
                    items(chosen, key = { it.first.num }) { (tr, n, mins) ->
                        LCard(onClick = { onTrail(tr) }) {
                            Text(tr.name, style = MaterialTheme.typography.titleMedium)
                            Text(t("~$mins min avec les arrêts · $n étapes · ${(tr.lengthM / 100) / 10.0} km",
                                   "~$mins min with stops · $n stops · ${(tr.lengthM / 100) / 10.0} km"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val day = today()
                val todays = events.filter { e ->
                    val a = parseDate(e.dateStart); val b = parseDate(e.dateEnd) ?: a
                    a != null && b != null && day >= a && day <= b
                }.filter { e ->
                    // On foot from the ship: Le Havre itself and Sainte-Adresse next door.
                    val c = (e.city ?: "").uppercase()
                    "HAVRE" in c || "SAINTE-ADRESSE" in c
                }.filter { e ->
                    val tm = e.timeStart?.takeIf { it.isNotBlank() } ?: return@filter true
                    val hh = tm.substringBefore(':').toIntOrNull() ?: return@filter true
                    hh < leaveBy.toLocalDateTime(PARIS).hour
                }.take(4)
                if (todays.isNotEmpty()) {
                    item { Text(t("Aujourd'hui, avant votre départ", "Today, before you sail"), style = MaterialTheme.typography.titleLarge) }
                    items(todays, key = { "ev" + it.id }) { e ->
                        LCard(onClick = { onEvent(e) }) {
                            Text(e.title, style = MaterialTheme.typography.titleSmall)
                            Text(listOfNotNull(e.timeStart, e.venue).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
