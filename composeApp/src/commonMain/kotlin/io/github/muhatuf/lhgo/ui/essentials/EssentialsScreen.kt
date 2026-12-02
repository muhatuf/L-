package io.github.muhatuf.lhgo.ui.essentials

import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessible
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Places
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.directionsUrl
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.Eyebrow
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.ListRow
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.SectionTitle
import io.github.muhatuf.lhgo.ui.theme.Bad
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Galet
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.walkMinutes

private class Cat(val key: String, val icon: ImageVector, val color: androidx.compose.ui.graphics.Color)

private val A11Y_CATS = listOf(
    Cat("pmr", Icons.Rounded.Accessible, Manche),
    Cat("crossing", Icons.AutoMirrored.Rounded.VolumeUp, Galet),
)

private val BASE_CATS = listOf(
    Cat("aed", Icons.Rounded.MonitorHeart, Bad),
    Cat("toilets", Icons.Rounded.Wc, Manche),
    Cat("parks", Icons.Rounded.Park, Good),
    Cat("play", Icons.Rounded.Toys, Escale),
    Cat("heritage", Icons.Rounded.Museum, Escale),
    Cat("sport", Icons.Rounded.SportsSoccer, Manche),
    Cat("nature", Icons.Rounded.Hiking, Good),
    Cat("recycling", Icons.Rounded.Recycling, Good),
    Cat("dogs", Icons.Rounded.Pets, Galet),
)

// Accessibility categories come first when the mode is on, last otherwise.
private fun cats(a11y: Boolean) = if (a11y) A11Y_CATS + BASE_CATS else BASE_CATS + A11Y_CATS

/** National French emergency and help numbers. */
private val EMERGENCY = listOf(
    Triple("112", "Urgences (Europe)", "Emergency (EU-wide)"),
    Triple("15", "SAMU — urgence médicale", "Ambulance — medical"),
    Triple("17", "Police secours", "Police"),
    Triple("18", "Pompiers", "Fire brigade"),
    Triple("114", "Urgences par SMS (sourds, malentendants)", "Emergency by text (deaf, hard of hearing)"),
    Triple("115", "Samu social — sans abri", "Homeless emergency"),
    Triple("119", "Enfance en danger", "Child at risk"),
    Triple("3237", "Pharmacie de garde", "Duty pharmacy"),
)

@Composable
fun EssentialsScreen(contentPadding: PaddingValues, french: Boolean, onLanguage: (Boolean) -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val location = rememberLocationState()
    val here = location.position ?: CITY_CENTRE
    var places by remember { mutableStateOf<Places?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val a11y = io.github.muhatuf.lhgo.data.Accessibility.enabled
    var cat by remember { mutableStateOf("aed") }
    val CATS = cats(a11y)
    LaunchedEffect(attempt) { runCatching { Repo.places() }.onSuccess { places = it.value; failed = false }.onFailure { failed = true } }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(t("Pratique", "Essentials"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 8.dp)) }

        item {
            LCard(color = MaterialTheme.colorScheme.errorContainer) {
                Eyebrow(t("Urgences", "Emergencies"), Icons.Rounded.Call, MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.height(4.dp))
                EMERGENCY.forEach { (num, frLabel, enLabel) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(num, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.width(64.dp))
                        Text(if (fr) frLabel else enLabel, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                        androidx.compose.material3.IconButton(onClick = { uri.openUri("tel:$num") }) {
                            Icon(Icons.Rounded.Call, t("Appeler $num", "Call $num"), tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        item { SectionTitle(t("Le plus proche de vous", "Nearest to you")) }
        item {
            val labels = places?.categories.orEmpty()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CATS) { c ->
                    FilterChip(
                        selected = cat == c.key, onClick = { cat = c.key },
                        leadingIcon = { Icon(c.icon, null) },
                        label = { Text(labels[c.key]?.let { if (fr) it.fr else it.en } ?: c.key) },
                    )
                }
            }
        }
        if (location.position == null && !location.permissionGranted) {
            item {
                Text(t("Distances depuis l'Hôtel de Ville. Activez la localisation pour des distances depuis vous.",
                       "Distances from the Town Hall. Enable location for distances from you."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val p = places
        when {
            p != null -> item {
                val c = CATS.first { it.key == cat }
                val list = p.places.filter { it.cat == cat }.sortedBy { distanceM(here, it.lat, it.lon) }.take(12)
                LCard {
                    if (list.isEmpty()) Text(t("Rien trouvé dans cette catégorie.", "Nothing in this category."))
                    list.forEachIndexed { i, pl ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val d = distanceM(here, pl.lat, pl.lon)
                        // Disabled parking: say how usable it is, straight from the city's survey.
                        val access = pl.extra?.get("access")?.toString()?.trim('"')?.takeIf { it.isNotBlank() && it != "null" }
                        ListRow(
                            title = pl.name,
                            sub = listOfNotNull(pl.sub.takeIf { it.isNotBlank() }, access, "${formatDistance(d)} · ${walkMinutes(d)} min")
                                .joinToString(" · "),
                            leading = { IconDot(c.icon, c.color) },
                            trailing = { Icon(Icons.Rounded.Directions, null, tint = MaterialTheme.colorScheme.secondary) },
                            onClick = { uri.openUri(directionsUrl(pl.lat, pl.lon)) },
                        )
                    }
                }
            }
            failed -> item { ErrorState({ attempt++ }) }
            else -> item { Loading() }
        }

        item { SectionTitle(t("Accessibilité", "Accessibility")) }
        item {
            LCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconDot(Icons.Rounded.Accessible, Manche)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Mode fauteuil roulant", "Wheelchair mode"), style = MaterialTheme.typography.titleSmall)
                        Text(t("Arrêts accessibles uniquement, lieux accessibles en premier, places PMR et traversées sonorisées en tête.",
                               "Step-free stops only, accessible places first, disabled parking and audible crossings up top."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = a11y, onCheckedChange = {
                        io.github.muhatuf.lhgo.data.Accessibility.set(it)
                        if (it) cat = "pmr"
                    })
                }
            }
        }

        if (io.github.muhatuf.lhgo.platform.notificationsSupported) {
            item { SectionTitle(t("Alertes", "Alerts")) }
            item { AlertsCard() }
        }

        item { SectionTitle(t("Langue", "Language")) }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(french, { onLanguage(true) }, SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Rounded.Language, null) }) { Text("Français") }
                SegmentedButton(!french, { onLanguage(false) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
            }
        }

        item { SectionTitle(t("Données et crédits", "Data & credits")) }
        item {
            LCard {
                Credits.forEach { (name, what) ->
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                Text(t("LH GO est un projet indépendant, non affilié à la Ville du Havre ni à LiA.",
                       "LH GO is an independent project, not affiliated with the City of Le Havre or LiA."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("LH GO 2.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val Credits = listOf(
    "Open-Meteo" to "Météo, mer, qualité de l'air — CC BY 4.0 · open-meteo.com",
    "LiA / Le Havre Seine Métropole" to "Réseau et temps réel (GTFS, GTFS-RT) — ODbL",
    "Ville du Havre, Le Havre Seine Métropole" to "Équipements, patrimoine, stationnement — Licence Ouverte",
    "Voi" to "Vélos et trottinettes en libre-service (GBFS)",
    "Brittany Ferries" to "Horaires des traversées (GTFS, transport.data.gouv.fr)",
    "Ministère de l'Économie" to "Prix des carburants — Licence Ouverte",
    "Office de Tourisme Le Havre Étretat" to "Agenda des événements · lehavre-etretat-tourisme.com",
)

@Composable
private fun AlertsCard() {
    val on = io.github.muhatuf.lhgo.data.Alerts.enabled
    var denied by remember { mutableStateOf(false) }
    val ask = io.github.muhatuf.lhgo.platform.rememberNotificationPermission { ok ->
        denied = !ok
        io.github.muhatuf.lhgo.data.Alerts.set(ok)
    }
    LCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(Icons.Rounded.NotificationsActive, Manche)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("Me prévenir", "Notify me"), style = MaterialTheme.typography.titleSmall)
                Text(t("Perturbations sur les lignes de vos arrêts favoris, vos événements enregistrés le soir même, et les très belles journées plage. Rien d'autre.",
                       "Disruptions on the lines of your saved stops, your saved events on the day, and excellent beach days. Nothing else."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (denied) Text(t("Notifications refusées : activez-les dans les réglages du téléphone.",
                                   "Notifications are blocked: allow them in the phone settings."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            androidx.compose.material3.Switch(checked = on, onCheckedChange = {
                if (it) ask() else io.github.muhatuf.lhgo.data.Alerts.set(false)
            })
        }
    }
}
