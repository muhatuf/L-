package io.github.muhatuf.lhgo.ui.explore

import io.github.muhatuf.lhgo.util.cityName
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Anchor
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Places
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Trail
import io.github.muhatuf.lhgo.data.spans
import io.github.muhatuf.lhgo.data.weekendOf
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.categoryLabel
import io.github.muhatuf.lhgo.i18n.monthShort
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.util.webImage
import io.github.muhatuf.lhgo.data.AudioTours
import io.github.muhatuf.lhgo.data.Tour
import io.github.muhatuf.lhgo.data.TrailProgress
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.foundation.clickable
import io.github.muhatuf.lhgo.data.stopKey
import io.github.muhatuf.lhgo.data.ticked
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.parseDate
import io.github.muhatuf.lhgo.util.today
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

private enum class When { All, Today, Weekend }

@Composable
fun ExploreScreen(
    contentPadding: PaddingValues,
    tab: Int,
    onTab: (Int) -> Unit,
    onEvent: (Event) -> Unit,
    onTrail: (Trail) -> Unit,
    onEscale: () -> Unit,
    onTour: (Trail) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 16.dp)) {
            Text(t("Sortir", "Go out"), style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(t("Agenda", "What's on"), t("Balades", "Walks"), t("Havrais", "Locals")).forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = tab == i, onClick = { onTab(i) },
                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                    ) { Text(label) }
                }
            }
        }
        val bottom = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp)
        when (tab) {
            0 -> Agenda(bottom, onEvent)
            1 -> Walks(bottom, onTrail, onEscale, onTour)
            else -> io.github.muhatuf.lhgo.ui.stories.StoriesContent(
                PaddingValues(bottom = contentPadding.calculateBottomPadding()))
        }
    }
}

@Composable
private fun Agenda(padding: PaddingValues, onEvent: (Event) -> Unit) {
    val fr = LocalFrench.current
    var events by remember { mutableStateOf<List<Event>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var whenSel by remember { mutableStateOf(When.All) }
    var freeOnly by remember { mutableStateOf(false) }
    var cat by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        runCatching { Repo.events() }.onSuccess { events = it.value; failed = false }.onFailure { failed = true }
    }
    val all = events
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(whenSel == When.All, { whenSel = When.All }, { Text(t("Tout", "All")) }) }
                item { FilterChip(whenSel == When.Today, { whenSel = When.Today }, { Text(t("Aujourd'hui", "Today")) }) }
                item { FilterChip(whenSel == When.Weekend, { whenSel = When.Weekend }, { Text(t("Ce week-end", "This weekend")) }) }
                item { FilterChip(freeOnly, { freeOnly = !freeOnly }, { Text(t("Gratuit", "Free")) }) }
            }
        }
        item {
            val cats = all.orEmpty().flatMap { it.category.split(',') }.filter { it.isNotBlank() }.distinct().sorted()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cats) { c ->
                    FilterChip(cat == c, { cat = if (cat == c) null else c }, { Text(categoryLabel(c, fr)) })
                }
            }
        }
        when {
            all != null -> {
                val day = today()
                val (sat, sun) = weekendOf(day)
                val shown = all.filter { e ->
                    (whenSel == When.All || (whenSel == When.Today && e.spans(day)) ||
                        (whenSel == When.Weekend && (e.spans(sat) || e.spans(sun)))) &&
                        (!freeOnly || e.isFree) &&
                        (cat == null || cat in e.category.split(','))
                }
                item {
                    Text(t("${shown.size} événements", "${shown.size} events"),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Ongoing events (an exhibition that opened in September) sort as "today",
                // not by their opening date.
                val ordered = shown.sortedWith(compareBy({ effectiveDate(it, day) }, { it.timeStart ?: "99" }))
                items(ordered, key = { it.id }) { e -> EventRow(e) { onEvent(e) } }
            }
            failed -> item { ErrorState({ attempt++ }) }
            else -> item { Loading() }
        }
    }
}

private fun effectiveDate(e: Event, day: LocalDate): LocalDate {
    val start = parseDate(e.dateStart) ?: return day
    return if (start < day) day else start
}

@Composable
private fun EventRow(e: Event, onClick: () -> Unit) {
    val fr = LocalFrench.current
    val day = today()
    val start = parseDate(e.dateStart)?.let { if (it < day) day else it }
    val end = parseDate(e.dateEnd)
    LCard(onClick = onClick) {
        Row {
            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainer)) {
                val picture = webImage(e.imageUrl)
                if (picture != null) {
                    AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else Icon(Icons.Rounded.Event, null, Modifier.align(Alignment.Center))
                if (start != null) {
                    Column(
                        Modifier.align(Alignment.TopStart).padding(4.dp).clip(MaterialTheme.shapes.small)
                            .background(Color.White).padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${start.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = Manche)
                        Text(monthShort(start.monthNumber, fr), style = MaterialTheme.typography.labelSmall, color = Escale)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(e.venue, e.city?.let { cityName(it) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (e.isFree) Pill(t("Gratuit", "Free"), Good, Color.White)
                    else e.priceMin?.let { Pill(t("dès ${it.roundToInt()} €", "from €${it.roundToInt()}"),
                        MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface) }
                    if (!e.timeStart.isNullOrBlank()) Pill(e.timeStart.replace(":", "h"),
                        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    if (end != null && start != null && end > start) Pill(
                        t("jusqu'au ${end.dayOfMonth} ${monthShort(end.monthNumber, fr)}",
                          "until ${end.dayOfMonth} ${monthShort(end.monthNumber, fr)}"),
                        MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun Walks(padding: PaddingValues, onTrail: (Trail) -> Unit, onEscale: () -> Unit, onTour: (Trail) -> Unit) {
    var places by remember { mutableStateOf<Places?>(null) }
    var tours by remember { mutableStateOf<Map<Int, Tour>>(emptyMap()) }
    LaunchedEffect(Unit) { tours = AudioTours.all() }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) { runCatching { Repo.places() }.onSuccess { places = it.value; failed = false }.onFailure { failed = true } }
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LCard(onClick = onEscale, color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconDot(Icons.Rounded.Anchor, Escale)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Mode Escale", "Port of call mode"), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(t("En croisière ? Dites-nous l'heure du retour à bord, on vous fait un programme.",
                               "On a cruise? Tell us your all-aboard time and we'll plan your day."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
        val p = places
        when {
            p != null -> {
                item {
                    Text(t("Circuits du patrimoine", "Heritage trails"), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 8.dp))
                    Text(t("Tracés officiels de la Ville du Havre, dont le centre reconstruit par Auguste Perret, inscrit à l'UNESCO.",
                           "Official City of Le Havre routes, including Auguste Perret's UNESCO-listed rebuilt centre."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    // The game: one badge per trail, earned by ticking off all its stops.
                    val earned = p.trails.count { TrailProgress.badge(it.num) != null }
                    LCard {
                        Text(t("Vos badges : $earned / ${p.trails.size}", "Your badges: $earned / ${p.trails.size}"),
                            style = MaterialTheme.typography.titleSmall)
                        Text(t("Cochez les étapes pendant la balade : chaque circuit terminé vous donne son badge.",
                               "Tick off the stops as you walk: each trail you finish earns its badge."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            p.trails.forEach { TrailBadge(it.num, earned = TrailProgress.badge(it.num) != null, size = 36.dp) }
                        }
                    }
                }
                // The audio tours, first: the walks told aloud.
                val toured = p.trails.filter { it.num in tours }
                if (toured.isNotEmpty()) item {
                    LCard(onClick = { onTour(toured.first()) }, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconDot(Icons.Rounded.Headphones, Escale)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t("Visites audio guidées", "Audio guided tours"), style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text(t("Votre guide dans la poche : l'histoire de chaque étape, racontée à voix haute dès que vous arrivez. Sans connexion, en français ou en anglais.",
                                       "Your guide in your pocket: each stop's story, told aloud as you arrive. No connection needed, in French or English."),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    toured.forEach { tr ->
                                        Pill("🎧 " + tr.name, MaterialTheme.colorScheme.surface.copy(alpha = .7f), MaterialTheme.colorScheme.onSurface,
                                            Modifier.clickable { onTour(tr) })
                                    }
                                }
                            }
                        }
                    }
                }
                items(p.trails, key = { it.num }) { trail ->
                    val keys = remember(p, trail) { trailStops(p, trail).map(::stopKey) }
                    val stops = keys.size
                    val done = ticked(keys, TrailProgress.visited(trail.num))
                    val badge = TrailProgress.badge(trail.num) != null
                    LCard(onClick = { onTrail(trail) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconDot(if (trail.num == 1) Icons.Rounded.Museum else Icons.AutoMirrored.Rounded.DirectionsWalk,
                                if (trail.num == 1) Escale else Manche)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(trail.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        "${(trail.lengthM / 100) / 10.0} km",
                                        "~${trail.lengthM / 75} min",
                                        if (stops > 0) t("$stops étapes", "$stops stops") else null,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (trail.detail.isNotBlank()) Text(trail.detail, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (trail.num in tours) Icon(Icons.Rounded.Headphones, t("Visite audio", "Audio tour"),
                                Modifier.padding(end = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.tertiary)
                            if (badge) TrailBadge(trail.num, earned = true, size = 30.dp)
                            else if (done > 0) Pill("$done/$stops", Good.copy(alpha = .15f), Good)
                        }
                    }
                }
            }
            failed -> item { ErrorState({ attempt++ }) }
            else -> item { Loading() }
        }
    }
}
