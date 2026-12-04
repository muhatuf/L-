package io.github.muhatuf.lhgo.ui.now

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
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.Loaded
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.aqiLabel
import io.github.muhatuf.lhgo.i18n.beachReasonLabel
import io.github.muhatuf.lhgo.i18n.beachVerdict
import io.github.muhatuf.lhgo.i18n.pollenLabel
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.i18n.weatherEmoji
import io.github.muhatuf.lhgo.i18n.weatherLabel
import io.github.muhatuf.lhgo.platform.rememberShare
import io.github.muhatuf.lhgo.data.Favorites
import io.github.muhatuf.lhgo.data.beachOutlook
import io.github.muhatuf.lhgo.data.outlook
import io.github.muhatuf.lhgo.ui.components.Bone
import io.github.muhatuf.lhgo.ui.components.BoneLine
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.MetricTile
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.ui.components.ScoreRing
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.components.SeeAll
import io.github.muhatuf.lhgo.ui.components.Skeleton
import androidx.compose.foundation.shape.CircleShape
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.data.WEATHER_MAX_AGE
import io.github.muhatuf.lhgo.data.asOf
import io.github.muhatuf.lhgo.i18n.staleSourceLabel
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.minutesUntil
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.nowParis
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowScreen(
    contentPadding: PaddingValues,
    onEvent: (Event) -> Unit,
    onAgenda: () -> Unit,
    onPlace: (io.github.muhatuf.lhgo.data.GuidePlace) -> Unit,
    onEvening: () -> Unit = {},
    onRainy: () -> Unit = {},
    onTide: () -> Unit = {},
) {
    var data by remember { mutableStateOf<Loaded<Pulse>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }   // re-renders countdowns
    val scope = rememberCoroutineScope()

    suspend fun load(force: Boolean) {
        runCatching { Repo.pulse(force) }
            .onSuccess { data = it; failed = false }
            .onFailure { if (data == null) failed = true }
    }
    LaunchedEffect(Unit) {
        load(false)
        while (true) {
            delay(60_000); tick++
            if (tick % 10 == 0) load(false)
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { refreshing = true; load(true); refreshing = false } },
        modifier = Modifier.fillMaxSize(),
    ) {
        // Re-checked every minute, so an hour or a tide that has just passed drops off.
        val pulse = remember(data, tick) { data?.value?.asOf(now()) }
        val favs = Favorites.all()
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(pulse, data?.offline == true, tick) }
            // The city right now comes first: the weather, then the beach.
            when {
                pulse != null -> {
                    pulse.weather?.let { item { WeatherHero(pulse) } }
                    pulse.beach?.let { item { BeachCard(pulse) } }
                }
                failed -> item { ErrorState({ scope.launch { load(true) } }) }
                else -> item { NowSkeleton() }
            }
            // Ideas for the moment: the evening planner from 4 pm, indoor ideas when rain is likely.
            val hour = nowParis().hour
            val evening = hour >= 16 || hour < 2
            val rainy = pulse?.weather?.let { w ->
                w.hours.take(4).maxOfOrNull { it.rain ?: 0.0 } ?: 0.0 >= 50.0 ||
                    w.now.code in setOf(51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99)
            } == true
            if (evening || rainy) item { IdeasRow(evening, rainy, onEvening, onRainy) }
            if (favs.isNotEmpty()) item { FavoritesSection(onEvent, onPlace) }
            if (pulse != null) {
                item { SeaAndSky(pulse, tick, onTide) }
                pulse.events?.let { ev ->
                    if (ev.today.isNotEmpty()) item { TodayEvents(pulse, onEvent, onAgenda) }
                }
                if (pulse.liaAlerts.isNotEmpty()) item { AlertsCard(pulse) }
                item { AirAndFerry(pulse) }
            }
            if (favs.isEmpty()) item { FavoritesHint() }
            if (pulse != null) item { Footer(pulse) }
        }
    }
}

@Composable
private fun Header(pulse: Pulse?, offline: Boolean, tick: Int) {
    val fr = LocalFrench.current
    val clock = remember(tick) { nowParis() }
    val greet = when (clock.hour) {
        in 5..11 -> t("Bonjour", "Good morning")
        in 12..17 -> t("Bon après-midi", "Good afternoon")
        in 18..23 -> t("Bonsoir", "Good evening")
        else -> t("Bonne nuit", "Good night")
    }
    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
        Text(shortDate(clock.date, fr).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$greet, Le Havre", style = MaterialTheme.typography.headlineLarge)
        // "Live" only when the newest data really is recent: the published
        // file, or the weather the phone fetched itself when that file was late.
        val live = parseInstant(pulse?.weatherAt)
        val latest = listOfNotNull(parseInstant(pulse?.generatedAt), live).maxOrNull()
        if (latest != null) {
            val cut = offline && live == null
            val fresh = !cut && now() - latest <= WEATHER_MAX_AGE
            val stamp = dataTime(latest, fr)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(MaterialTheme.shapes.extraLarge).background(if (fresh) Good else Escale))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        cut -> t("Hors ligne — données $stamp", "Offline — data $stamp")
                        fresh -> t("En direct · mis à jour à ${latest.hhmm()}", "Live · updated at ${latest.hhmm()}")
                        else -> t("Données $stamp", "Data $stamp")
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** When some data is from: "de 09:55" today, "du mer. 2 déc. à 22:30" another day. */
private fun dataTime(at: Instant, fr: Boolean): String {
    val day = at.toLocalDateTime(PARIS).date
    return when {
        day == nowParis().date -> if (fr) "de ${at.hhmm()}" else "from ${at.hhmm()}"
        fr -> "du ${shortDate(day, true)} à ${at.hhmm()}"
        else -> "from ${shortDate(day, false)}, ${at.hhmm()}"
    }
}

/** Stand-ins with the shape of the weather and the Indice Plage, while they load. */
@Composable
private fun NowSkeleton() {
    Skeleton {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Bone(Modifier.fillMaxWidth().height(262.dp), MaterialTheme.shapes.large, MaterialTheme.colorScheme.primaryContainer)
            LCard {
                BoneLine(0.3f, 10.dp)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bone(Modifier.size(96.dp), CircleShape)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoneLine(0.95f, 16.dp)
                        BoneLine(0.6f, 16.dp)
                        BoneLine(0.5f, 10.dp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(4) { Bone(Modifier.weight(1f).height(54.dp)) }
                }
            }
        }
    }
}

@Composable
private fun WeatherHero(p: Pulse) {
    val fr = LocalFrench.current
    val w = p.weather!!
    val n = w.now
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(Manche, Color(0xFF1B6A93))))
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(weatherEmoji(n.code, n.day), fontSize = 26.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(weatherLabel(n.code, fr), color = Color.White,
                            style = MaterialTheme.typography.titleMedium)
                    }
                    // The temperature in the stencil cut: the screen's one big number.
                    Text("${n.temp.roundToInt()}°", color = Color.White,
                        style = MaterialTheme.typography.displayLarge)
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 4.dp)) {
                    w.days.firstOrNull()?.let {
                        Text("↑ ${it.max.roundToInt()}°  ↓ ${it.min.roundToInt()}°", color = Color.White,
                            style = MaterialTheme.typography.titleSmall)
                    }
                    Text(t("Ressenti ${n.feels.roundToInt()}°", "Feels ${n.feels.roundToInt()}°"),
                        color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                    Text(t("Vent ${n.wind.roundToInt()} km/h", "Wind ${n.wind.roundToInt()} km/h"),
                        color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                    if (n.gusts >= 40) Text(t("Rafales ${n.gusts.roundToInt()}", "Gusts ${n.gusts.roundToInt()}"),
                        color = Color(0xFFFFC9B5), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(w.hours.take(12)) { h ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(h.time.substring(11, 13) + "h", color = Color.White.copy(alpha = .75f),
                            style = MaterialTheme.typography.labelMedium)
                        Text(weatherEmoji(h.code, h.day), fontSize = 20.sp)
                        Text("${h.temp.roundToInt()}°", color = Color.White, fontWeight = FontWeight.Bold)
                        val rain = h.rain?.roundToInt() ?: 0
                        Text(if (rain >= 20) "$rain%" else " ", color = Color(0xFFBDE3FF),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun BeachCard(p: Pulse) {
    val fr = LocalFrench.current
    val share = rememberShare()
    // After dark, the next afternoon's score rather than a red "3/10: it's night".
    val outlook = remember(p) {
        p.weather?.takeIf { p.beach?.reason == "night" }?.let { beachOutlook(it, p.sea, nowParis()) }
    }
    val b = outlook?.beach ?: p.beach!!
    val verdict = beachVerdict(b.score, b.reason, fr)
    val ahead = outlook?.let { if (it.tomorrow) t("demain après-midi", "tomorrow afternoon") else t("cet après-midi", "this afternoon") }
    LCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(t("Indice Plage", "Beach index") + (ahead?.let { " · $it" } ?: ""))
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = {
                val whenText = ahead?.let { " $it" } ?: ""
                share(
                    if (fr) "Indice Plage au Havre$whenText : ${b.score}/10 — $verdict\nvia LH GO"
                    else "Le Havre beach index$whenText: ${b.score}/10 — $verdict\nvia LH GO"
                )
            }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Share, t("Partager", "Share"), Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(b.score)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(verdict, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    t("Principal facteur : ", "Main factor: ") + beachReasonLabel(b.reason, fr),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(t("Ressenti", "Feels"), "${b.feels?.roundToInt() ?: "—"}°", Modifier.weight(1f))
            MetricTile(t("Vent", "Wind"), "${b.wind?.roundToInt() ?: "—"}", Modifier.weight(1f), unit = "km/h")
            MetricTile(t("Pluie", "Rain"), "${b.rain?.roundToInt() ?: "—"}%", Modifier.weight(1f))
            MetricTile(t("Eau", "Water"), b.water?.let { "${it.roundToInt()}°" } ?: "—", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SeaAndSky(p: Pulse, tick: Int, onTide: () -> Unit) {
    val fr = LocalFrench.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Tides: a glimpse of the curve; the whole of it one tap away.
        LCard(Modifier.weight(1f), onClick = onTide) {
            val tide = p.sea?.tide
            val outlook = remember(tide) { tide?.outlook() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(t("Marée", "Tide"), Icons.Rounded.Waves)
                Spacer(Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, t("Voir les marées", "See the tides"),
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            if (tide == null || tide.next.isEmpty()) {
                Text("—")
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (tide.rising) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                        null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(if (tide.rising) t("Montante", "Rising") else t("Descendante", "Falling"),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis)
                }
                if (outlook != null && outlook.points.size >= 2) {
                    val clock = remember(tick) { now() }
                    Spacer(Modifier.height(8.dp))
                    TideChart(outlook.points, outlook.turns, outlook.stands, clock - 2.hours, clock + 10.hours, clock,
                        Modifier.fillMaxWidth().height(40.dp), detailed = false)
                }
                Spacer(Modifier.height(6.dp))
                tide.next.take(2).forEach { e ->
                    val at = parseInstant(e.time)
                    Text(
                        (if (e.type == "high") t("Pleine mer ", "High tide ") else t("Basse mer ", "Low tide ")) +
                            (at?.hhmm() ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(6.dp))
                val waves = p.sea.waves?.let { w -> ((w * 10).roundToInt() / 10.0).toString().let { if (fr) it.replace('.', ',') else it } } ?: "—"
                Text(
                    t("Eau ${p.sea.waterTemp?.roundToInt() ?: "—"}° · vagues $waves m",
                      "Water ${p.sea.waterTemp?.roundToInt() ?: "—"}° · waves $waves m"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(t("Horaires indicatifs", "Approximate times"), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Sunset over the sea: the beach faces west.
        LCard(Modifier.weight(1f), color = MaterialTheme.colorScheme.secondaryContainer) {
            Eyebrow(t("Coucher de soleil", "Sunset"), Icons.Rounded.WbTwilight, MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.height(8.dp))
            val days = p.weather?.days.orEmpty()
            val next = remember(tick, days) {
                days.mapNotNull { parseInstant(it.sunset) }.firstOrNull { minutesUntil(it) > -10 }
            }
            if (next == null) Text("—") else {
                Text(next.hhmm(), style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                val mins = minutesUntil(next)
                Text(
                    when {
                        mins <= 0 -> t("C'est maintenant !", "It's happening now!")
                        mins < 60 -> t("dans $mins min", "in $mins min")
                        else -> t("dans ${mins / 60} h ${(mins % 60).toString().padStart(2, '0')}", "in ${mins / 60}h ${(mins % 60).toString().padStart(2, '0')}")
                    },
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    t("Heure dorée dès ${(next - kotlin.time.Duration.parse("1h")).hhmm()}, face à la mer.",
                      "Golden hour from ${(next - kotlin.time.Duration.parse("1h")).hhmm()}, facing the sea."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** "Ce soir au Havre" and "Il pleut ?": full cards alone, side by side and shorter together. */
@Composable
private fun IdeasRow(evening: Boolean, rainy: Boolean, onEvening: () -> Unit, onRainy: () -> Unit) {
    val both = evening && rainy
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (evening) EveningCard(onEvening, Modifier.weight(1f), compact = both)
        if (rainy) RainyCard(onRainy, Modifier.weight(1f), compact = both)
    }
}

@Composable
private fun TodayEvents(p: Pulse, onEvent: (Event) -> Unit, onAgenda: () -> Unit) {
    val ev = p.events!!
    Column {
        SectionTitle(t("Aujourd'hui au Havre", "Today in Le Havre")) { SeeAll(onAgenda) }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ev.today, key = { it.id }) { e -> EventChipCard(e) { onEvent(e) } }
        }
    }
}

@Composable
fun EventChipCard(e: Event, onClick: () -> Unit) {
    LCard(Modifier.width(220.dp), onClick = onClick) {
        Box(Modifier.fillMaxWidth().height(110.dp).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)) {
            if (!e.imageUrl.isNullOrBlank()) {
                AsyncImage(model = e.imageUrl, contentDescription = null, modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else {
                Icon(Icons.Rounded.Event, null, Modifier.align(Alignment.Center).size(36.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (e.isFree) Pill(t("Gratuit", "Free"), Good, Color.White)
                if (!e.timeStart.isNullOrBlank()) Pill(e.timeStart.replace(":", "h"), Color.Black.copy(alpha = .65f), Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(e.venue ?: cityName(e.city), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AlertsCard(p: Pulse) {
    LCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Eyebrow(t("Infos réseau LiA", "LiA network info"), Icons.Rounded.Warning, Escale)
        p.liaAlerts.take(4).forEach { a ->
            Spacer(Modifier.height(8.dp))
            Text(a.title, style = MaterialTheme.typography.titleSmall)
            if (a.text.isNotBlank() && a.text != a.title) {
                Text(a.text, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AirAndFerry(p: Pulse) {
    val fr = LocalFrench.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LCard(Modifier.weight(1f)) {
            Eyebrow(t("Air", "Air"), Icons.Rounded.Air)
            Spacer(Modifier.height(8.dp))
            Text(aqiLabel(p.air?.aqi, fr), style = MaterialTheme.typography.titleLarge)
            Text("${t("Indice européen", "European AQI")} ${p.air?.aqi?.roundToInt() ?: "—"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            p.air?.pollenTop?.let {
                Text(t("Pollen : ", "Pollen: ") + pollenLabel(it, fr), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LCard(Modifier.weight(1f)) {
            Eyebrow(t("Ferry", "Ferry"), Icons.Rounded.DirectionsBoat)
            Spacer(Modifier.height(8.dp))
            val out = p.ferries.firstOrNull { it.outbound }
            if (out == null) Text(t("Pas de départ prévu", "No sailing scheduled"), style = MaterialTheme.typography.bodyMedium)
            else {
                val at = parseInstant(out.depart)
                Text(at?.hhmm() ?: "—", style = MaterialTheme.typography.displaySmall)
                Text(t("→ ${out.to}", "→ ${out.to}"), style = MaterialTheme.typography.bodyMedium)
                at?.let {
                    val local = it.toLocalDateTime(PARIS)
                    val today = nowParis().date
                    val day = when (local.date) {
                        today -> if (local.hour >= 17) t("Ce soir", "Tonight") else t("Aujourd'hui", "Today")
                        today.plus(DatePeriod(days = 1)) -> t("Demain", "Tomorrow")
                        else -> shortDate(local.date, fr)
                    }
                    Text(
                        "$day · Brittany Ferries",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Footer(p: Pulse) {
    val fr = LocalFrench.current
    val late = p.stale.map { staleSourceLabel(it, fr) }.joinToString()
    // When the phone fetched the weather or the sea itself, say how old everything else is.
    val live = listOfNotNull(t("météo", "weather").takeIf { p.weatherAt.isNotEmpty() },
        t("mer", "sea").takeIf { p.seaAt.isNotEmpty() }).joinToString(t(" et ", " and "))
    val rest = parseInstant(p.generatedAt)?.takeIf { live.isNotEmpty() }?.let { dataTime(it, fr) }
    Text(
        t("Sources : Open-Meteo, LiA, Voi, Brittany Ferries, prix-carburants.gouv.fr, Office de Tourisme Le Havre Étretat. Marées calculées, indicatives.",
          "Sources: Open-Meteo, LiA, Voi, Brittany Ferries, prix-carburants.gouv.fr, Le Havre Étretat Tourist Office. Tide times are computed estimates.") +
            (if (late.isNotEmpty()) t(" Données en retard : $late.", " Delayed: $late.") else "") +
            (rest?.let { t(" ${live.replaceFirstChar { c -> c.uppercase() }} en direct ; autres données $it.", " Live $live; everything else $it.") } ?: ""),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}
