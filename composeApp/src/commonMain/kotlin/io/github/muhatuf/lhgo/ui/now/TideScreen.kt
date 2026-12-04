package io.github.muhatuf.lhgo.ui.now

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.HighWaterStand
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.Sea
import io.github.muhatuf.lhgo.data.TideEvent
import io.github.muhatuf.lhgo.data.TidePoint
import io.github.muhatuf.lhgo.data.levelAt
import io.github.muhatuf.lhgo.data.outlook
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The tides for the next days: the curve, the turns, and how long the sea stays high. */
@Composable
fun TideScreen(bottom: PaddingValues, onBack: () -> Unit) {
    var sea by remember { mutableStateOf<Sea?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var clock by remember { mutableStateOf(now()) }
    LaunchedEffect(attempt) {
        failed = false
        runCatching { Repo.pulse().value.sea }
            .onSuccess { sea = it; failed = it?.tide == null }
            .onFailure { failed = true }
    }
    LaunchedEffect(Unit) { while (true) { delay(60_000); clock = now() } }

    val outlook = remember(sea) { sea?.tide?.outlook() }
    Column(Modifier.fillMaxSize()) {
        BackBar(t("Marées au Havre", "Tides in Le Havre"), onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val o = outlook
            if (o == null) {
                item { if (failed) ErrorState(onRetry = { attempt++ }) else Loading() }
                return@LazyColumn
            }
            val upcoming = o.turns.filter { e -> parseInstant(e.time)?.let { it >= clock - 30.minutes } == true }
            item { TideHero(sea!!, o.turns, o.stands, clock) }
            if (o.points.size >= 2) item {
                LCard {
                    val from = maxOf(clock - 4.hours, o.points.first().at)
                    val to = minOf(from + 36.hours, o.points.last().at)
                    TideChart(o.points, o.turns, o.stands, from, to, clock, Modifier.fillMaxWidth().height(210.dp))
                }
            }
            val today = clock.toLocalDateTime(PARIS).date
            upcoming.groupBy { parseInstant(it.time)!!.toLocalDateTime(PARIS).date }.forEach { (day, turns) ->
                item { SectionTitle(dayTitle(day, today)) }
                item {
                    LCard {
                        turns.forEach { e -> TurnRow(e, o.stands.firstOrNull { it.high == e }) }
                    }
                }
            }
            item {
                Text(
                    t("Heures estimées d'après le modèle marin d'Open-Meteo, pas l'annuaire officiel du SHOM : " +
                        "à ne pas utiliser pour naviguer. La tenue du plein est ici le temps où la mer reste " +
                        "à moins d'un dixième du marnage de son plus haut.",
                      "Times estimated from Open-Meteo's marine model, not SHOM's official tables: not for " +
                        "navigation. The high-water stand here is the time the sea stays within a tenth of the " +
                        "tide's range of its peak."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TideHero(sea: Sea, turns: List<TideEvent>, stands: List<HighWaterStand>, clock: Instant) {
    val fr = LocalFrench.current
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    val next = turns.firstOrNull { e -> parseInstant(e.time)?.let { it > clock } == true }
    val standNow = stands.firstOrNull { s -> s.from != null && s.to != null && clock >= s.from && clock <= s.to }
    val nextHigh = turns.firstOrNull { e -> e.type == "high" && parseInstant(e.time)?.let { it > clock } == true }
    val nextStand = stands.firstOrNull { it.high == nextHigh }
    LCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Eyebrow(t("Maintenant", "Now"), Icons.Rounded.Waves, on)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                standNow != null -> t("Tenue du plein", "High-water stand")
                next?.type == "high" -> t("Mer montante", "Rising tide")
                next?.type == "low" -> t("Mer descendante", "Falling tide")
                else -> "—"
            },
            style = MaterialTheme.typography.headlineMedium, color = on,
        )
        if (standNow != null) {
            Text(t("La mer reste haute jusqu'à ${standNow.to!!.hhmm()} environ.",
                   "The sea stays high until about ${standNow.to!!.hhmm()}."),
                style = MaterialTheme.typography.titleMedium, color = on)
        } else if (next != null) {
            val at = parseInstant(next.time)!!
            Text("${turnName(next)} ${t("à", "at")} ${at.hhmm()} · ${inTime((at - clock).inWholeMinutes, fr)}",
                style = MaterialTheme.typography.titleMedium, color = on)
        }
        if (standNow == null && nextStand?.from != null && nextStand.to != null) {
            Text(t("Tenue du plein : environ ${nextStand.from.hhmm()} – ${nextStand.to.hhmm()}",
                   "High-water stand: about ${nextStand.from.hhmm()} – ${nextStand.to.hhmm()}"),
                style = MaterialTheme.typography.bodyMedium, color = on)
        }
        Spacer(Modifier.height(8.dp))
        val waves = sea.waves?.let { w -> ((w * 10).roundToInt() / 10.0).toString().let { if (fr) it.replace('.', ',') else it } } ?: "—"
        Text(t("Eau ${sea.waterTemp?.roundToInt() ?: "—"}° · vagues $waves m", "Water ${sea.waterTemp?.roundToInt() ?: "—"}° · waves $waves m"),
            style = MaterialTheme.typography.bodySmall, color = on)
    }
}

@Composable
private fun TurnRow(e: TideEvent, stand: HighWaterStand?) {
    val high = e.type == "high"
    val at = parseInstant(e.time) ?: return
    ListRow(
        title = turnName(e),
        sub = if (stand?.from != null && stand.to != null)
            t("Tenue du plein ${stand.from.hhmm()} – ${stand.to.hhmm()}", "High-water stand ${stand.from.hhmm()} – ${stand.to.hhmm()}")
        else null,
        leading = {
            IconDot(if (high) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                bg = if (high) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                fg = if (high) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                size = 34.dp)
        },
        trailing = { Text(at.hhmm(), style = MaterialTheme.typography.titleLarge) },
    )
}

@Composable
private fun turnName(e: TideEvent) = if (e.type == "high") t("Pleine mer", "High tide") else t("Basse mer", "Low tide")

@Composable
private fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> t("Aujourd'hui", "Today")
    today.plus(DatePeriod(days = 1)) -> t("Demain", "Tomorrow")
    else -> shortDate(day, LocalFrench.current).replaceFirstChar { it.uppercase() }
}

private fun inTime(mins: Long, fr: Boolean): String = when {
    mins < 60 -> if (fr) "dans $mins min" else "in $mins min"
    fr -> "dans ${mins / 60} h ${(mins % 60).toString().padStart(2, '0')}"
    else -> "in ${mins / 60}h ${(mins % 60).toString().padStart(2, '0')}"
}

/**
 * The sea level between [from] and [to]: the high-water stands shaded, now
 * marked. [detailed] adds the times of the turns and an hour axis; without
 * it the chart is a small sparkline for the Now screen.
 */
@Composable
internal fun TideChart(
    points: List<TidePoint>,
    turns: List<TideEvent>,
    stands: List<HighWaterStand>,
    from: Instant,
    to: Instant,
    now: Instant,
    modifier: Modifier = Modifier,
    detailed: Boolean = true,
) {
    val fr = LocalFrench.current
    val visible = remember(points, from, to) { points.filter { it.at >= from - 15.minutes && it.at <= to + 15.minutes } }
    if (visible.size < 2 || to <= from) return
    val curve = MaterialTheme.colorScheme.primary
    val band = MaterialTheme.colorScheme.primaryContainer
    val mark = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ring = MaterialTheme.colorScheme.surface
    val turnStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = MaterialTheme.typography.bodySmall.letterSpacing)
    val measurer = rememberTextMeasurer()
    val shown = turns.mapNotNull { e -> parseInstant(e.time)?.takeIf { it in from..to }?.let { it to e } }
    val highWord = t("pleine mer", "high tide")
    val lowWord = t("basse mer", "low tide")
    val said = t("Courbe de la marée", "Tide curve") + ": " +
        shown.joinToString { (at, e) -> (if (e.type == "high") highWord else lowWord) + " " + at.hhmm() }
    val lo = visible.minOf { it.level }
    val hi = visible.maxOf { it.level }

    Canvas(modifier.clipToBounds().semantics { contentDescription = said }) {
        val axis = if (detailed) 16.dp.toPx() else 0f
        val top = if (detailed) 22.dp.toPx() else 3.dp.toPx()
        val bottom = size.height - axis - (if (detailed) 20.dp.toPx() else 3.dp.toPx())
        val span = to - from
        fun x(t: Instant) = ((t - from) / span).toFloat() * size.width
        fun y(v: Double) = top + ((hi - v) / (hi - lo).coerceAtLeast(0.1)).toFloat() * (bottom - top)

        // How long the sea stays high, shaded behind the curve.
        stands.forEach { s ->
            val a = s.from ?: return@forEach
            val b = s.to ?: return@forEach
            if (b < from || a > to) return@forEach
            drawRect(band, topLeft = Offset(x(a), 0f), size = Size(x(b) - x(a), size.height - axis))
        }

        if (detailed) {
            // Every six hours a faint line, and the day's name at midnight.
            var h = Instant.fromEpochSeconds(((from.epochSeconds + 3599) / 3600) * 3600)
            while (h <= to) {
                val local = h.toLocalDateTime(PARIS)
                if (local.hour % 6 == 0) {
                    val hx = x(h)
                    drawLine(grid.copy(alpha = if (local.hour == 0) 0.9f else 0.45f), Offset(hx, 0f), Offset(hx, size.height - axis),
                        strokeWidth = 1.dp.toPx(), pathEffect = if (local.hour == 0) null else PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                    val label = if (local.hour == 0) shortDate(local.date, fr).substringBefore(' ')
                        else if (fr) "${local.hour} h" else "${local.hour}:00"
                    val l = measurer.measure(label, axisStyle)
                    val lx = (hx - l.size.width / 2f).coerceIn(0f, size.width - l.size.width)
                    drawText(l, topLeft = Offset(lx, size.height - l.size.height))
                }
                h += 1.hours
            }
        }

        val line = Path()
        visible.forEachIndexed { i, p -> if (i == 0) line.moveTo(x(p.at), y(p.level)) else line.lineTo(x(p.at), y(p.level)) }
        val fill = Path().apply {
            addPath(line)
            lineTo(x(visible.last().at), size.height - axis)
            lineTo(x(visible.first().at), size.height - axis)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(curve.copy(alpha = 0.24f), curve.copy(alpha = 0.04f)), startY = top, endY = size.height - axis))
        drawPath(line, curve, style = Stroke(width = (if (detailed) 2.5.dp else 2.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        if (detailed) shown.forEach { (at, e) ->
            val l = measurer.measure(at.hhmm(), turnStyle)
            val py = y(e.height).let { if (e.type == "high") it - l.size.height - 3.dp.toPx() else it + 3.dp.toPx() }
            val px = (x(at) - l.size.width / 2f).coerceIn(0f, size.width - l.size.width)
            drawText(l, topLeft = Offset(px, py.coerceIn(0f, size.height - axis - l.size.height)))
        }

        if (now in from..to) {
            val nx = x(now)
            drawLine(mark.copy(alpha = 0.6f), Offset(nx, 0f), Offset(nx, size.height - axis), strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
            visible.levelAt(now)?.let { v ->
                val c = Offset(nx, y(v))
                drawCircle(ring, (if (detailed) 7.dp else 5.dp).toPx(), c)
                drawCircle(mark, (if (detailed) 5.dp else 3.5.dp).toPx(), c)
            }
        }
    }
}
