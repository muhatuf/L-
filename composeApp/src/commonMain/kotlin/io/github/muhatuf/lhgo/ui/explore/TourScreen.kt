package io.github.muhatuf.lhgo.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.data.ARRIVAL_M
import io.github.muhatuf.lhgo.data.AudioTours
import io.github.muhatuf.lhgo.data.Chapter
import io.github.muhatuf.lhgo.data.PastPhoto
import io.github.muhatuf.lhgo.data.PastPhotos
import io.github.muhatuf.lhgo.data.Place
import io.github.muhatuf.lhgo.data.Places
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Tour
import io.github.muhatuf.lhgo.data.TourResume
import io.github.muhatuf.lhgo.data.Trail
import io.github.muhatuf.lhgo.data.TrailProgress
import io.github.muhatuf.lhgo.data.arrival
import io.github.muhatuf.lhgo.data.at
import io.github.muhatuf.lhgo.data.chapters
import io.github.muhatuf.lhgo.data.stepOf
import io.github.muhatuf.lhgo.data.stopKey
import io.github.muhatuf.lhgo.data.trimRoute
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.KeepScreenOn
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.LiveLocation
import io.github.muhatuf.lhgo.platform.Narrator
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.platform.rememberNarrator
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.map.AerialToggle
import io.github.muhatuf.lhgo.ui.map.CityMap
import io.github.muhatuf.lhgo.ui.map.MIN_ZOOM
import io.github.muhatuf.lhgo.ui.map.OfflineMapChip
import io.github.muhatuf.lhgo.ui.map.MapMarker
import io.github.muhatuf.lhgo.ui.map.position
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.walkMinutes
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan
import io.github.muhatuf.lhgo.ui.postcard.ThenNowDialog

/*
 * An audio tour of a heritage trail: the route on a map, and the story of
 * each stop read aloud by the phone. On the trail, each story starts as you
 * reach its stop, which is ticked off on the way to the trail's badge. Away
 * from it, "listen in one go" plays the stories back to back, like a podcast.
 */

/** Far from every stop by more than this, the tour starts in "listen in one go". */
private const val AWAY_M = 1_500.0

@Composable
fun TourScreen(trail: Trail, bottomPadding: PaddingValues, onBack: () -> Unit) {
    var places by remember { mutableStateOf<Places?>(null) }
    var tours by remember { mutableStateOf<Map<Int, Tour>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { tours = AudioTours.all() }
    LaunchedEffect(attempt) {
        runCatching { Repo.places().value }
            .onSuccess { places = it; failed = false }
            .onFailure { failed = true }
    }
    KeepScreenOn()
    Column(Modifier.fillMaxSize()) {
        BackBar(trail.name, onBack)
        val p = places
        val tour = tours?.get(trail.num)
        when {
            p != null && tour != null -> TourPlayer(trail, tour, trailStops(p, trail), bottomPadding, Modifier.weight(1f))
            tours != null && tour == null -> Text(
                t("Pas encore de visite audio pour ce circuit.", "No audio tour for this trail yet."),
                Modifier.padding(24.dp),
            )
            failed -> ErrorState({ attempt++ })
            else -> Loading()
        }
    }
}

@Composable
private fun TourPlayer(trail: Trail, tour: Tour, stops: List<Place>, bottomPadding: PaddingValues, modifier: Modifier) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val haptics = LocalHapticFeedback.current
    val location = rememberLocationState()
    if (location.permissionGranted) LiveLocation()
    val here = location.position
    val narrator = rememberNarrator()
    val chapters = remember(tour, stops, fr) { chapters(tour, stops, fr) }
    val keys = remember(stops) { stops.map(::stopKey) }
    val state = remember(chapters) { TourState(trail.num, chapters, narrator, fr) }
    DisposableEffect(state) { onDispose { state.leave() } }
    var finished by remember { mutableStateOf(false) }    // the badge dialog
    val colour = if (trail.num == 1) Escale else Manche
    val visited = TrailProgress.visited(trail.num)
    // The same places before the war, and the 1950s aerial photographs over the map.
    val past by produceState(emptyList<PastPhoto>()) { value = PastPhotos.all() }
    var viewing by remember { mutableStateOf<PastPhoto?>(null) }
    var retaking by remember { mutableStateOf<PastPhoto?>(null) }   // Then & Now, over the tour
    var aerial by remember { mutableStateOf(false) }

    // Away from the trail, the stories play back to back; on it, each waits for its stop.
    // Guessed from the position until the listener starts or chooses (the first fix can be an old one).
    LaunchedEffect(state, here) {
        if (!state.oneGoChosen && !state.started) state.oneGo = here == null || stops.none { distanceM(here, it.lat, it.lon) < AWAY_M }
    }

    // Reaching a stop: a buzz, the stop ticked off, and its story.
    LaunchedEffect(here, state) {
        val at = here ?: return@LaunchedEffect
        val i = arrival(chapters, at, state.reached) ?: return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        chapters[i].stop?.let { s ->
            val key = stopKey(s)
            if (key !in TrailProgress.visited(trail.num) && TrailProgress.tick(trail.num, key, true, keys)) finished = true
        }
        state.arrive(i)
    }

    val route = remember(trail, stops) {
        trimRoute(trail.parts.map { part -> part.filter { it.size >= 2 }.map { LatLon(it[0], it[1]) } }, stops.map { LatLon(it.lat, it.lon) })
    }

    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(220.dp)) {
            // Each chapter's view: a stop up close; the welcome, you and the start (the whole walk
            // from afar); the farewell, the whole walk.
            fun view(i: Int): CameraPosition {
                val s = chapters[i].stop
                if (s != null) return CameraPosition(target = LatLon(s.lat, s.lon).position(), zoom = 16.0)
                val first = stops.firstOrNull()?.let { LatLon(it.lat, it.lon) }
                val near = here != null && first != null && distanceM(here, first.lat, first.lon) < AWAY_M
                val points = if (i == 0 && near) listOfNotNull(here, first) else route.flatten() + stops.map { LatLon(it.lat, it.lon) }
                return fit(points, maxWidth.value, maxHeight.value)
            }
            val camera = rememberCameraState(view(state.current))
            var placed by remember { mutableStateOf(false) }
            LaunchedEffect(state.current) {
                if (!placed) { placed = true; return@LaunchedEffect }      // the first view is the camera's start
                val to = view(state.current)
                runCatching {
                    camera.animateTo(if (chapters[state.current].stop == null) to else to.copy(zoom = maxOf(camera.position.zoom, 16.0)))
                }
            }
            CityMap(
                camera = camera,
                markers = chapters.mapIndexedNotNull { i, c ->
                    c.stop?.let { s ->
                        MapMarker("c$i", s.lat, s.lon, if (stopKey(s) in visited) Good else colour, label = (stepOf(s) ?: i).toString())
                    }
                },
                me = here,
                selected = "c${state.current}",
                onMarker = { id -> id?.removePrefix("c")?.toIntOrNull()?.let(state::show) },
                modifier = Modifier.fillMaxSize(),
                lines = route,
                lineColor = colour,
                aerial = if (aerial) 1f else 0f,
            )
            val photo = past.at(trail.num, chapters[state.current].stop?.let(::stepOf))
            if (photo != null) PastThumb(photo, { viewing = photo }, Modifier.align(Alignment.TopStart).padding(10.dp))
            AerialToggle(aerial, { aerial = !aerial }, Modifier.align(Alignment.TopEnd).padding(10.dp), accent = colour)
        }

        val chapter = state.chapter
        val stop = chapter.stop
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            LinearProgressIndicator(
                progress = { (state.current + 1f) / chapters.size },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                color = colour,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                drawStopIndicator = {},
            )
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val ticked = stop != null && stopKey(stop) in visited
                Box(Modifier.size(40.dp).clip(CircleShape).background(if (ticked) Good else colour), contentAlignment = Alignment.Center) {
                    when {
                        stop == null -> Icon(Icons.Rounded.Headphones, null, Modifier.size(22.dp), tint = Color.White)
                        ticked -> Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = Color.White)
                        else -> Text("${stepOf(stop) ?: ""}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val n = stops.indexOfFirst { it.id == stop?.id } + 1
                    Text(
                        when {
                            stop != null -> t("Étape $n sur ${stops.size}", "Stop $n of ${stops.size}")
                            state.current == 0 -> t("Introduction", "Introduction")
                            else -> t("Pour finir", "Wrapping up")
                        },
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stop?.name ?: if (state.current == 0) t("Bienvenue", "Welcome") else t("Fin de la visite", "End of the tour"),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (stop != null && here != null) {
                        val d = distanceM(here, stop.lat, stop.lon)
                        Text(
                            when {
                                d <= ARRIVAL_M -> t("Vous y êtes", "You're here")
                                d > 5_000 -> formatDistance(d)          // a walking time would be silly
                                else -> "${formatDistance(d)} · ${walkMinutes(d)} min " + t("à pied", "walk")
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (stop != null) IconButton(onClick = { uri.openUri(directionsUrl(stop.lat, stop.lon)) }) {
                    Icon(Icons.Rounded.Directions, t("Itinéraire", "Directions"), tint = MaterialTheme.colorScheme.secondary)
                }
            }

            if (narrator.hasVoice(fr) == false) Text(
                t("Aucune voix française n'est installée sur ce téléphone : lisez le récit ci-dessous, ou ajoutez-en une dans les réglages (synthèse vocale).",
                  "No English voice is installed on this phone: read the story below, or add one in the settings (text-to-speech)."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )

            // The story, the sentence being read lit up. A tap on a sentence reads from there.
            Story(chapter, state.lit, onSentence = { state.play(state.current, it) }, Modifier.weight(1f))

            when {
                !state.oneGo && !location.permissionGranted -> TextButton(onClick = location.request) {
                    Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(t("Activer la localisation : chaque histoire démarrera à votre arrivée",
                           "Turn on location: each story will start as you arrive"),
                        style = MaterialTheme.typography.bodySmall)
                }
                !state.oneGo && !state.playing && stop != null && state.current !in state.reached -> Text(
                    t("L'histoire démarrera à votre arrivée. Pour l'écouter tout de suite, touchez Lecture.",
                      "The story will start as you arrive. To hear it now, press play."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = state::previous, enabled = state.current > 0 || state.lit > 0) {
                    Icon(Icons.Rounded.SkipPrevious, t("Précédent", "Previous"))
                }
                Spacer(Modifier.width(24.dp))
                FilledIconButton(
                    onClick = state::toggle, modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = colour),
                ) {
                    Icon(
                        if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (state.playing) t("Pause", "Pause") else t("Lecture", "Play"),
                        Modifier.size(36.dp), tint = Color.White,
                    )
                }
                Spacer(Modifier.width(24.dp))
                FilledTonalIconButton(onClick = state::next, enabled = state.current < chapters.lastIndex) {
                    Icon(Icons.Rounded.SkipNext, t("Suivant", "Next"))
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                FilterChip(
                    selected = state.oneGo, onClick = { state.chooseOneGo(!state.oneGo) },
                    label = { Text(t("Écouter d'une traite", "Listen in one go")) },
                    leadingIcon = { Icon(if (state.oneGo) Icons.Rounded.Check else Icons.Rounded.Headphones, null, Modifier.size(18.dp)) },
                )
                // Ashore without roaming, the map goes on working too.
                OfflineMapChip()
            }
            Spacer(Modifier.height(bottomPadding.calculateBottomPadding()))
        }
    }

    if (finished) TrailFinishedDialog(trail, stops.size) { finished = false }
    viewing?.let { v -> PastViewer(v, onRetake = { retaking = v; viewing = null }) { viewing = null } }
    retaking?.let { ThenNowDialog(it) { retaking = null } }
}

/** A chapter's text, the sentence being read ([lit]) highlighted and kept in view. */
@Composable
private fun Story(chapter: Chapter, lit: Int, onSentence: (Int) -> Unit, modifier: Modifier) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sentences = chapter.sentences
    // Where each sentence starts in the text below (they're joined by one space).
    val starts = remember(chapter) { sentences.runningFold(0) { at, s -> at + s.length + 1 }.dropLast(1) }
    val litBack = MaterialTheme.colorScheme.primaryContainer
    val litText = MaterialTheme.colorScheme.onPrimaryContainer
    val read = MaterialTheme.colorScheme.onSurfaceVariant
    val text = buildAnnotatedString {
        sentences.forEachIndexed { i, s ->
            if (i > 0) append(" ")
            when {
                i == lit -> withStyle(SpanStyle(background = litBack, color = litText)) { append(s) }
                i < lit -> withStyle(SpanStyle(color = read)) { append(s) }
                else -> append(s)
            }
        }
    }
    LaunchedEffect(chapter) { scroll.scrollTo(0) }
    LaunchedEffect(lit, layout) {
        val l = layout ?: return@LaunchedEffect
        if (lit !in starts.indices) return@LaunchedEffect
        val top = l.getLineTop(l.getLineForOffset(starts[lit]))
        scroll.animateScrollTo((top - with(density) { 40.dp.toPx() }).toInt().coerceAtLeast(0))
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
        onTextLayout = { layout = it },
        modifier = modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = 10.dp)
            .pointerInput(chapter) {
                detectTapGestures { at ->
                    val l = layout ?: return@detectTapGestures
                    val i = starts.indexOfLast { it <= l.getOffsetForPosition(at) }
                    if (i >= 0) onSentence(i)
                }
            },
    )
}

/**
 * The camera that frames [points] in a map of [width] × [height] dp, with
 * [margin] dp around them. Web Mercator: the world is 512 dp wide at zoom 0,
 * twice as wide at each zoom level.
 */
internal fun fit(points: List<LatLon>, width: Float, height: Float, margin: Float = 32f): CameraPosition {
    if (points.isEmpty()) return CameraPosition(target = CITY_CENTRE.position(), zoom = 14.0)
    fun y(lat: Double) = ln(tan(PI / 4 + lat * PI / 360))
    val west = points.minOf { it.lon }
    val east = points.maxOf { it.lon }
    val south = y(points.minOf { it.lat })
    val north = y(points.maxOf { it.lat })
    val w = max(1f, width - 2 * margin)
    val h = max(1f, height - 2 * margin)
    val across = max(1e-7, (east - west) * PI / 180)
    val up = max(1e-7, north - south)
    val zoom = log2(min(w * 2 * PI / (across * 512), h * 2 * PI / (up * 512)))
    val lat = (2 * atan(exp((south + north) / 2)) - PI / 2) * 180 / PI
    return CameraPosition(target = LatLon(lat, (west + east) / 2).position(), zoom = zoom.coerceIn(MIN_ZOOM, 16.5))
}

/**
 * The player: which chapter is shown, whether the voice is reading, and the
 * stops reached on this walk. The voice follows the listener's choices; on
 * the trail, reaching a stop reads its story (after the one being read, if any).
 */
private class TourState(
    private val trail: Int,
    val chapters: List<Chapter>,
    private val narrator: Narrator,
    private val french: Boolean,
) {
    /** The chapter shown, and read when playing. Opens where the tour was left last time. */
    var current by mutableIntStateOf(TourResume.get(trail).takeIf { it in chapters.indices } ?: 0)
        private set

    /** The sentence a paused chapter picks up from. */
    private var resume by mutableIntStateOf(0)

    /** Whether the voice is meant to be reading. */
    var playing by mutableStateOf(false)
        private set

    /** The chapters play back to back: for listening away from the trail. */
    var oneGo by mutableStateOf(false)

    /** Whether the listener set [oneGo] themselves (then it is no longer guessed). */
    var oneGoChosen = false
        private set

    /** Stops reached on this walk, by chapter. */
    var reached by mutableStateOf(emptySet<Int>())
        private set

    /** Chapters heard to the end on this walk. */
    private var heard = emptySet<Int>()

    /** Stops reached while another story was being read: read next, in the order reached. */
    private val queue = ArrayDeque<Int>()

    /** Play was pressed once: until then, a stop reached waits its turn. */
    var started = false
        private set

    val chapter: Chapter get() = chapters[current]

    /** The sentence lit on screen: the one being read, or where a pause will resume; -1 for none. */
    val lit: Int get() = if (playing) narrator.sentence else if (resume > 0) resume else -1

    fun chooseOneGo(on: Boolean) {
        oneGo = on
        oneGoChosen = true
    }

    fun play(i: Int = current, from: Int = 0) {
        started = true
        current = i
        resume = from
        playing = true
        TourResume.set(trail, i)
        narrator.speak(chapters[i].sentences, french, from) { done(i) }
    }

    fun pause() {
        resume = narrator.sentence.coerceAtLeast(0)
        narrator.stop()
        playing = false
    }

    fun toggle() = if (playing) pause() else play(current, resume)

    /** Reads chapter [i] from its start: the listener chose it. */
    fun go(i: Int) {
        if (i !in chapters.indices) return
        queue.clear()
        play(i)
    }

    /** Shows chapter [i] (a stop tapped on the map), and reads it if the voice was reading. */
    fun show(i: Int) {
        if (i !in chapters.indices) return
        if (playing) go(i) else {
            current = i
            resume = 0
            TourResume.set(trail, i)
        }
    }

    /** Into a story, starts it again; at its start, goes back one. */
    fun previous() = if (current == 0 || lit > 0) go(current) else go(current - 1)

    fun next() = go(current + 1)

    private fun done(i: Int) {
        heard = heard + i
        playing = false
        resume = 0
        val next = queue.removeFirstOrNull() ?: (i + 1).takeIf { oneGo && it < chapters.size }
        when {
            next != null -> play(next)
            // The end: next time, the tour starts afresh.
            i == chapters.lastIndex -> TourResume.set(trail, 0)
            // On the trail: the next stop's story waits for the walker.
            else -> {
                current = i + 1
                TourResume.set(trail, i + 1)
            }
        }
    }

    /** The walker reached chapter [i]'s stop: its story now, or once the one being read ends. */
    fun arrive(i: Int) {
        reached = reached + i
        when {
            playing && current == i -> Unit
            playing || !started -> if (i !in queue) queue.addLast(i)
            i in heard -> {
                current = i
                resume = 0
            }
            else -> play(i)
        }
    }

    /** Leaving the screen: silence. */
    fun leave() = narrator.stop()
}
