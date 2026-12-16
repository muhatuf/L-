package io.github.muhatuf.lhgo.ui.essentials

import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.selection.SelectionContainer
import io.github.muhatuf.lhgo.ui.account.CONTACT_EMAIL
import io.github.muhatuf.lhgo.ui.account.LEGAL_URL
import io.github.muhatuf.lhgo.ui.account.PRIVACY_URL
import io.github.muhatuf.lhgo.ui.account.SUPPORT_URL
import io.github.muhatuf.lhgo.ui.account.TERMS_URL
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.foundation.layout.size
import io.github.muhatuf.lhgo.ui.guide.tourTarget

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

/** National French emergency and help numbers. 114 takes texts, not calls. */
private class Emergency(val num: String, val fr: String, val en: String, val sms: Boolean = false)

private val EMERGENCY_112 = Emergency("112", "Urgences, partout en Europe", "Emergency, anywhere in Europe")
private val EMERGENCY = listOf(
    Emergency("15", "SAMU", "Ambulance"),
    Emergency("17", "Police", "Police"),
    Emergency("18", "Pompiers", "Fire brigade"),
    Emergency("114", "Par SMS (sourds)", "By text (deaf)", sms = true),
    Emergency("115", "Sans-abri", "Homeless"),
    Emergency("119", "Enfance en danger", "Child at risk"),
    Emergency("3237", "Pharmacie de garde", "Duty pharmacy"),
)

/** 112 across the top, the other numbers in a grid below: the whole set in a third of a screen. */
@Composable
private fun EmergencyGrid() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("Urgences", "Emergencies"), Icons.Rounded.Call, MaterialTheme.colorScheme.error)
        EmergencyTile(EMERGENCY_112, Modifier.fillMaxWidth(), big = true)
        listOf(EMERGENCY.take(4), EMERGENCY.drop(4)).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { e ->
                    // The last number takes the free cell too.
                    val span = if (row.size == 3 && e === row.last()) 2f else 1f
                    EmergencyTile(e, Modifier.weight(span).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun EmergencyTile(e: Emergency, modifier: Modifier = Modifier, big: Boolean = false) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val label = if (fr) e.fr else e.en
    val bg = if (big) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer
    val fg = if (big) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer
    Box(
        modifier.clip(MaterialTheme.shapes.small).background(bg)
            .clickable(onClickLabel = if (e.sms) t("Écrire au ${e.num}", "Text ${e.num}") else t("Appeler le ${e.num}", "Call ${e.num}")) {
                uri.openUri(if (e.sms) "sms:${e.num}" else "tel:${e.num}")
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (big) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.num, style = MaterialTheme.typography.headlineLarge, color = fg)
                Spacer(Modifier.width(14.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = fg)
                Icon(Icons.Rounded.Call, null, tint = fg)
            }
        } else {
            Column {
                Text(e.num, style = MaterialTheme.typography.headlineSmall, color = fg, maxLines = 1)
                Text(label, style = MaterialTheme.typography.bodySmall, color = fg, maxLines = 3)
            }
        }
    }
}

@Composable
fun EssentialsScreen(contentPadding: PaddingValues, french: Boolean, onGuide: () -> Unit, onLanguage: (Boolean) -> Unit) {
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
        item {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Pratique", "Essentials"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                // The app guide: the tour again, and "I want to…".
                FilledTonalButton(onClick = onGuide, modifier = tourTarget("guide")) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Guide", "Guide"))
                }
            }
        }

        item { EmergencyGrid() }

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

        item { SectionTitle(t("Hors ligne", "Offline")) }
        item { io.github.muhatuf.lhgo.ui.map.OfflineMapCard() }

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
                Credits.forEach { c ->
                    Text(t(c.name, c.nameEn), style = MaterialTheme.typography.titleSmall)
                    Text(t(c.what, c.whatEn), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                Text(t("LH GO est un projet indépendant, édité par TOUFIK Mohammed, non affilié à la Ville du Havre ni à LiA.",
                       "LH GO is an independent project, published by TOUFIK Mohammed, not affiliated with the City of Le Havre or LiA."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // The address in plain text too: copyable, and the only way in on a phone without a mail app.
                SelectionContainer {
                    Text(t("Contact : $CONTACT_EMAIL", "Contact: $CONTACT_EMAIL"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("LH GO 2.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { runCatching { uri.openUri(SUPPORT_URL) } }) { Text(t("Nous écrire", "Email us")) }
                    TextButton(onClick = { uri.openUri(TERMS_URL) }) { Text(t("Conditions", "Terms")) }
                    TextButton(onClick = { uri.openUri(PRIVACY_URL) }) { Text(t("Confidentialité", "Privacy")) }
                    TextButton(onClick = { uri.openUri(LEGAL_URL) }) { Text(t("Mentions légales", "Legal notice")) }
                }
            }
        }
    }
}

/** Where the data comes from and under which licence, in French and in English. */
private class Credit(val name: String, val what: String, val nameEn: String, val whatEn: String)

private val Credits = listOf(
    Credit("Open-Meteo", "Météo, mer, qualité de l'air — CC BY 4.0 · open-meteo.com",
        "Open-Meteo", "Weather, sea, air quality — CC BY 4.0 · open-meteo.com"),
    Credit("LiA / Le Havre Seine Métropole", "Réseau et temps réel (GTFS, GTFS-RT) — ODbL",
        "LiA / Le Havre Seine Métropole", "Network and real time (GTFS, GTFS-RT) — ODbL"),
    Credit("Ville du Havre, Le Havre Seine Métropole", "Équipements, patrimoine, stationnement — Licence Ouverte",
        "City of Le Havre, Le Havre Seine Métropole", "Facilities, heritage, parking — Licence Ouverte (open licence)"),
    Credit("Voi", "Vélos et trottinettes en libre-service (GBFS)",
        "Voi", "Shared bikes and scooters (GBFS)"),
    Credit("Brittany Ferries", "Horaires des traversées (GTFS, transport.data.gouv.fr)",
        "Brittany Ferries", "Crossing timetables (GTFS, transport.data.gouv.fr)"),
    Credit("Ministère de l'Économie", "Prix des carburants — Licence Ouverte",
        "French Ministry of the Economy", "Fuel prices — Licence Ouverte (open licence)"),
    Credit("Office de Tourisme Le Havre Étretat", "Agenda des événements · lehavre-etretat-tourisme.com",
        "Le Havre Étretat Tourist Office", "What's on · lehavre-etretat-tourisme.com"),
    Credit("OpenStreetMap", "Carte et lieux — © contributeurs OpenStreetMap, ODbL · openstreetmap.org/copyright",
        "OpenStreetMap", "Map and places — © OpenStreetMap contributors, ODbL · openstreetmap.org/copyright"),
    Credit("OpenFreeMap · MapLibre", "Fond de carte (tuiles OpenMapTiles) et son affichage — openfreemap.org · maplibre.org",
        "OpenFreeMap · MapLibre", "Base map (OpenMapTiles tiles) and how it is drawn — openfreemap.org · maplibre.org"),
    Credit("IGN", "Photographies aériennes 1950-1965 (BD ORTHO® Historique) — Licence Ouverte 2.0 · data.gouv.fr",
        "IGN", "Aerial photographs 1950-1965 (BD ORTHO® Historique) — Licence Ouverte 2.0 (open licence) · data.gouv.fr"),
    Credit("Images d'autrefois des visites audio",
        "Photos, cartes postales et tableaux du domaine public (Library of Congress, Gallica — BnF et Bibliothèque municipale du Havre, Musée Marmottan Monet…) ; autochromes du Musée départemental Albert-Kahn — CC BY-SA 4.0. Via Wikimedia Commons, images réduites ; auteur et source de chacune dans la visite.",
        "The audio tours' pictures of the past",
        "Public-domain photos, postcards and paintings (Library of Congress, Gallica — BnF and Bibliothèque municipale du Havre, Musée Marmottan Monet…); autochromes from the Musée départemental Albert-Kahn — CC BY-SA 4.0. Via Wikimedia Commons, resized; each one's author and source in the tour."),
    Credit("Polices Big Shoulders et Caveat", "Titres, chiffres et écriture des cartes postales — SIL Open Font License 1.1 · Google Fonts",
        "Big Shoulders and Caveat typefaces", "Titles, figures and the postcards' handwriting — SIL Open Font License 1.1 · Google Fonts"),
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
                Text(t("Perturbations sur les lignes de vos arrêts favoris, la pluie qui arrive (quand elle vaut un parapluie), vos événements enregistrés le soir même, et les très belles journées plage. Rien d'autre.",
                       "Disruptions on the lines of your saved stops, rain about to start (when it's worth an umbrella), your saved events on the day, and excellent beach days. Nothing else."),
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
