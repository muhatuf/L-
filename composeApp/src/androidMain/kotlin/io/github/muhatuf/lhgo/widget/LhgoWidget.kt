package io.github.muhatuf.lhgo.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.muhatuf.lhgo.MainActivity
import io.github.muhatuf.lhgo.data.Favorites
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.departures
import io.github.muhatuf.lhgo.i18n.LangPrefs
import io.github.muhatuf.lhgo.i18n.weatherEmoji
import io.github.muhatuf.lhgo.i18n.weatherLabel
import io.github.muhatuf.lhgo.platform.AndroidApp
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.now
import kotlin.math.roundToInt
import kotlin.time.Instant

private class Dep(val line: String, val color: Color, val text: Color, val headsign: String, val time: String)

private class WidgetData(
    val fr: Boolean,
    val temp: String,
    val emoji: String,
    val label: String,
    val beach: Int?,
    val stop: String?,
    val deps: List<Dep>,
    val updated: String,
)

private fun hex(h: String?, fallback: Color) =
    h?.removePrefix("#")?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: fallback

private suspend fun load(): WidgetData {
    val fr = LangPrefs.load()
    val pulse = runCatching { Repo.pulse().value }.getOrNull()
    val n = pulse?.weather?.now
    val fav = Favorites.of("stop").firstOrNull()
    val deps = if (fav == null) emptyList() else runCatching {
        val routes = Repo.network().value.routes.associateBy { it.id }
        val rt = Repo.tripUpdates()
        fav.stopIds.flatMap { id -> Repo.stopDepartures(id)?.let { departures(it, rt, routes) }.orEmpty() }
            .filter { !it.canceled && it.epoch >= now().epochSeconds }
            .sortedBy { it.epoch }.take(3)
            .map { d ->
                // Clock times, not "3 min": the widget only refreshes every 15 minutes.
                Dep(d.route?.short ?: d.routeId.substringAfter('-'), hex(d.route?.color, Color(0xFF0B3C5D)),
                    hex(d.route?.text, Color.White),
                    d.headsign.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                    Instant.fromEpochSeconds(d.epoch).hhmm())
            }
    }.getOrDefault(emptyList())
    return WidgetData(
        fr = fr,
        temp = n?.temp?.roundToInt()?.toString() ?: "—",
        emoji = n?.let { weatherEmoji(it.code, it.day) } ?: "🌡️",
        label = n?.let { weatherLabel(it.code, fr) } ?: "",
        beach = pulse?.beach?.score,
        stop = fav?.title,
        deps = deps,
        updated = now().hhmm(),
    )
}

class LhgoWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AndroidApp.context = context.applicationContext
        val data = load()
        provideContent { Content(data) }
    }
}

private val White = ColorProvider(Color.White)
private val Soft = ColorProvider(Color(0xFFBDD7EA))

@Composable
private fun Content(d: WidgetData) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(ColorProvider(Color(0xFF0B3C5D)))
            .padding(12.dp).clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(d.emoji, style = TextStyle(fontSize = 22.sp))
            Spacer(GlanceModifier.width(6.dp))
            Text("${d.temp}°", style = TextStyle(color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(8.dp))
            Text(d.label, style = TextStyle(color = Soft, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            if (d.beach != null) {
                Text(
                    (if (d.fr) "Plage " else "Beach ") + "${d.beach}/10",
                    style = TextStyle(color = ColorProvider(Color(0xFFFFB38F)), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (d.stop == null) {
            Text(
                if (d.fr) "Touchez ☆ sur un arrêt dans l'app pour voir ses prochains passages ici."
                else "Tap ☆ on a stop in the app to see its next departures here.",
                style = TextStyle(color = Soft, fontSize = 12.sp),
            )
        } else {
            Text("★ ${d.stop}", style = TextStyle(color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            if (d.deps.isEmpty()) {
                Text(if (d.fr) "Pas de passage prévu pour l'instant." else "No departures right now.",
                    style = TextStyle(color = Soft, fontSize = 12.sp))
            }
            d.deps.forEach { dep ->
                Row(GlanceModifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        " ${dep.line} ",
                        style = TextStyle(color = ColorProvider(dep.text), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        modifier = GlanceModifier.background(ColorProvider(dep.color)).cornerRadius(6.dp).padding(horizontal = 4.dp),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Text(dep.headsign, style = TextStyle(color = White, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Text(dep.time, style = TextStyle(color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Text((if (d.fr) "LH GO · mis à jour " else "LH GO · updated ") + d.updated,
            style = TextStyle(color = Soft, fontSize = 10.sp))
    }
}

class LhgoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LhgoWidget()
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AndroidApp.context = applicationContext
        LhgoWidget().updateAll(applicationContext)
        return Result.success()
    }
}
