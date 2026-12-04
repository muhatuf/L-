package io.github.muhatuf.lhgo.ui.discover

import io.github.muhatuf.lhgo.util.cityName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.util.webImage
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.data.minutesToClock
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.platform.rememberShare
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.walkMinutes
import kotlinx.datetime.toLocalDateTime

private val DAY_FR = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
private val DAY_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun tagLabel(tag: String, fr: Boolean) = when (tag) {
    "wheelchair" -> if (fr) "♿ Accessible fauteuil" else "♿ Wheelchair access"
    "terrace" -> if (fr) "Terrasse" else "Terrace"
    "vegetarian" -> if (fr) "Végétarien" else "Vegetarian"
    "vegan" -> if (fr) "Vegan" else "Vegan"
    "takeaway" -> if (fr) "À emporter" else "Takeaway"
    else -> tag
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceDetail(p: GuidePlace, bottomPadding: PaddingValues, onBack: () -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val share = rememberShare()
    val here = rememberLocationState().position ?: CITY_CENTRE
    val g = groupOf(p.group)
    val dist = distanceM(here, p.lat, p.lon)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val picture = webImage(p.image)
        Box(Modifier.fillMaxWidth().height(if (picture != null) 280.dp else 150.dp).background(g.color)) {
            if (picture != null) {
                AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(g.icon, null, Modifier.align(Alignment.Center).size(64.dp), tint = Color.White.copy(alpha = .9f))
            }
            Row(Modifier.statusBarsPadding().padding(8.dp)) {
                FilledIconButton(onClick = onBack, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = .5f))) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Retour", "Back"), tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                io.github.muhatuf.lhgo.ui.components.FavoriteStar(
                    io.github.muhatuf.lhgo.data.Favorite(
                        type = "place", id = p.id, title = p.name,
                        sub = kindLabel(p.kind, fr), lat = p.lat, lon = p.lon,
                    ),
                    tint = Color.White, container = Color.Black.copy(alpha = .5f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = {
                    share(listOf(p.name, p.address, "https://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=18/${p.lat}/${p.lon}")
                        .filter { it.isNotBlank() }.joinToString("\n"))
                }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = .5f))) {
                    Icon(Icons.Rounded.Share, t("Partager", "Share"), tint = Color.White)
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(kindLabel(p.kind, fr), g.color, Color.White)
                if (p.unesco) Pill(t("Patrimoine mondial UNESCO", "UNESCO World Heritage"), Manche, Color.White)
                if (p.stars.isNotBlank()) Pill("★".repeat(p.stars.toIntOrNull() ?: 0), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
                openPill(p)?.invoke()
            }
            Text(p.name, style = MaterialTheme.typography.headlineSmall)
            if (p.cuisine.isNotEmpty()) {
                Text(t("Cuisine ", "Cuisine: ") + p.cuisine.joinToString(", ") { cuisineLabel(it, fr) },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { uri.openUri(directionsUrl(p.lat, p.lon)) }) {
                    Icon(Icons.Rounded.Directions, null); Spacer(Modifier.width(6.dp))
                    Text("${formatDistance(dist)} · ${walkMinutes(dist)} min")
                }
                if (p.phone.isNotBlank()) FilledTonalButton(onClick = { uri.openUri("tel:" + p.phone.filter { it.isDigit() || it == '+' }) }) {
                    Icon(Icons.Rounded.Call, null); Spacer(Modifier.width(6.dp)); Text(t("Appeler", "Call"))
                }
            }

            if (p.hours != null && p.hours.size == 7) {
                LCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(t("Horaires", "Opening hours"), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    val today = now().toLocalDateTime(PARIS).dayOfWeek.ordinal
                    p.hours.forEachIndexed { i, spans ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text((if (fr) DAY_FR else DAY_EN)[i], Modifier.weight(1f),
                                fontWeight = if (i == today) FontWeight.Bold else FontWeight.Normal)
                            Text(
                                if (spans.isEmpty()) t("Fermé", "Closed")
                                else if (spans.any { it.size == 2 && it[0] == 0 && it[1] >= 1440 }) t("24h/24", "24 hours")
                                else spans.filter { it.size == 2 }.joinToString("  ") { "${minutesToClock(it[0])}–${minutesToClock(it[1])}" },
                                fontWeight = if (i == today) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            } else if (p.hoursText.isNotBlank() || p.hoursRaw.isNotBlank()) {
                LCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                    ListRow(title = t("Horaires", "Opening hours"), sub = p.hoursText.ifBlank { p.hoursRaw },
                        leading = { Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary) })
                }
            }

            if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodyLarge)

            LCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                val address = listOf(p.address, cityName(p.city))
                    .filter { it.isNotBlank() }.joinToString(", ")
                if (address.isNotBlank()) {
                    ListRow(address, leading = { Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.primary) },
                        trailing = { Icon(Icons.Rounded.Directions, null, tint = MaterialTheme.colorScheme.secondary) },
                        onClick = { uri.openUri(directionsUrl(p.lat, p.lon)) })
                }
                if (p.price.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(p.price.split(" | ").joinToString("\n"),
                        leading = { Icon(Icons.Rounded.Euro, null, tint = MaterialTheme.colorScheme.primary) })
                }
                if (p.website.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(p.website.removePrefix("https://").removePrefix("http://").removeSuffix("/"),
                        leading = { Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { uri.openUri(if (p.website.startsWith("http")) p.website else "https://${p.website}") })
                }
                if (p.capacity.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(p.capacity)
                }
            }

            val chips = p.tags.map { tagLabel(it, fr) } + p.features
            if (chips.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.take(14).forEach { Pill(it, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface) }
                }
            }

            if (p.source == "ot" && p.url.isNotBlank()) {
                FilledTonalButton(onClick = { uri.openUri(p.url) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null); Spacer(Modifier.width(8.dp))
                    Text(t("Fiche de l'Office de Tourisme", "Tourist Office listing"))
                }
            }
            Text(
                if (p.source == "ot") t("Source : Office de Tourisme Le Havre Étretat.", "Source: Le Havre Étretat Tourist Office.")
                else t("Source : © contributeurs OpenStreetMap. Horaires à vérifier sur place.",
                       "Source: © OpenStreetMap contributors. Check hours on site."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(bottomPadding.calculateBottomPadding()))
        }
    }
}
