package io.github.muhatuf.lhgo.ui.discover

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.util.webImage
import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.data.OpenState
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.data.minutesToClock
import io.github.muhatuf.lhgo.data.openState
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.components.Pill
import io.github.muhatuf.lhgo.ui.theme.Bad
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Galet
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.CITY_CENTRE
import io.github.muhatuf.lhgo.util.distanceM
import io.github.muhatuf.lhgo.util.formatDistance

class Group(val key: String, val icon: ImageVector, val color: Color, val fr: String, val en: String)

val GROUPS = listOf(
    Group("see", Icons.Rounded.Museum, Escale, "À voir", "Sights"),
    Group("eat", Icons.Rounded.Restaurant, Bad, "Manger", "Eat"),
    Group("drink", Icons.Rounded.LocalBar, Color(0xFF7B4FA0), "Boire un verre", "Drinks"),
    Group("sleep", Icons.Rounded.Hotel, Manche, "Dormir", "Stay"),
    Group("shop", Icons.Rounded.ShoppingBasket, Good, "Courses", "Shops"),
    Group("health", Icons.Rounded.LocalPharmacy, Color(0xFF2E9E6A), "Pharmacies", "Pharmacies"),
    Group("culture", Icons.Rounded.TheaterComedy, Color(0xFFB0457A), "Culture", "Culture"),
    Group("service", Icons.Rounded.LocalAtm, Galet, "Services", "Services"),
)

fun groupOf(key: String) = GROUPS.firstOrNull { it.key == key } ?: GROUPS.first()

fun kindLabel(kind: String, fr: Boolean): String = when (kind) {
    "heritage" -> if (fr) "Patrimoine" else "Heritage"
    "museum" -> if (fr) "Musée" else "Museum"
    "gallery" -> if (fr) "Galerie" else "Gallery"
    "attraction" -> if (fr) "À voir" else "Attraction"
    "viewpoint" -> if (fr) "Point de vue" else "Viewpoint"
    "restaurant" -> if (fr) "Restaurant" else "Restaurant"
    "fast_food" -> if (fr) "Restauration rapide" else "Fast food"
    "cafe" -> if (fr) "Café" else "Café"
    "ice_cream" -> if (fr) "Glacier" else "Ice cream"
    "bar" -> if (fr) "Bar" else "Bar"
    "hotel" -> if (fr) "Hôtel" else "Hotel"
    "aparthotel" -> if (fr) "Appart-hôtel" else "Apart-hotel"
    "guesthouse" -> if (fr) "Chambre d'hôtes" else "Guest house"
    "hostel" -> if (fr) "Auberge" else "Hostel"
    "camping" -> if (fr) "Camping" else "Campsite"
    "bakery" -> if (fr) "Boulangerie" else "Bakery"
    "delicatessen" -> if (fr) "Épicerie fine" else "Delicatessen"
    "grocery" -> if (fr) "Supermarché" else "Grocery"
    "market" -> if (fr) "Marché" else "Market"
    "pharmacy" -> if (fr) "Pharmacie" else "Pharmacy"
    "atm" -> if (fr) "Distributeur" else "Cash machine"
    "post" -> if (fr) "La Poste" else "Post office"
    "cinema" -> if (fr) "Cinéma" else "Cinema"
    "theatre" -> if (fr) "Salle de spectacle" else "Theatre"
    "library" -> if (fr) "Bibliothèque" else "Library"
    else -> kind
}

private val CUISINE_FR = mapOf(
    "french" to "française", "regional" to "régionale", "italian" to "italienne", "pizza" to "pizza",
    "japanese" to "japonaise", "sushi" to "sushi", "chinese" to "chinoise", "asian" to "asiatique",
    "indian" to "indienne", "thai" to "thaïe", "vietnamese" to "vietnamienne", "lebanese" to "libanaise",
    "burger" to "burgers", "seafood" to "fruits de mer", "fish" to "poisson", "crepe" to "crêpes",
    "kebab" to "kebab", "steak_house" to "grill", "mexican" to "mexicaine", "moroccan" to "marocaine",
    "turkish" to "turque", "greek" to "grecque", "spanish" to "espagnole", "coffee_shop" to "café",
    "sandwich" to "sandwichs", "brunch" to "brunch", "vegetarian" to "végétarienne",
)

fun cuisineLabel(c: String, fr: Boolean) =
    (if (fr) CUISINE_FR[c] else null) ?: c.replace('_', ' ')

@Composable
fun openPill(p: GuidePlace): (@Composable () -> Unit)? {
    return when (val s = p.openState()) {
        is OpenState.Open -> { { Pill(
            if (s.closesAt == null) t("Ouvert 24h/24", "Open 24h")
            else t("Ouvert · ferme à ${minutesToClock(s.closesAt)}", "Open · closes ${minutesToClock(s.closesAt)}"),
            Good.copy(alpha = .15f), Good) } }
        is OpenState.Closed -> { { Pill(
            when {
                s.opensAt == null -> t("Fermé", "Closed")
                s.daysAhead == 0 -> t("Fermé · ouvre à ${minutesToClock(s.opensAt)}", "Closed · opens ${minutesToClock(s.opensAt)}")
                s.daysAhead == 1 -> t("Fermé · ouvre demain ${minutesToClock(s.opensAt)}", "Closed · opens tomorrow ${minutesToClock(s.opensAt)}")
                else -> t("Fermé", "Closed")
            },
            Bad.copy(alpha = .12f), Bad) } }
        OpenState.Unknown -> null
    }
}

@Composable
fun DiscoverScreen(contentPadding: PaddingValues, onMap: (String) -> Unit = {}, onPlace: (GuidePlace) -> Unit) {
    val fr = LocalFrench.current
    val location = rememberLocationState()
    val here: LatLon = location.position ?: CITY_CENTRE
    var places by remember { mutableStateOf<List<GuidePlace>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf("see") }
    var kind by remember { mutableStateOf<String?>(null) }
    var openNow by remember { mutableStateOf(false) }
    // Off to start with, even in accessibility mode: few places are marked either way, and an
    // unmarked place is not an inaccessible one. The mode puts the marked ones first instead.
    var accessibleOnly by remember { mutableStateOf(false) }
    val accessibleFirst = io.github.muhatuf.lhgo.data.Accessibility.enabled
    var query by remember { mutableStateOf("") }

    LaunchedEffect(attempt) {
        runCatching { Repo.guide() }.onSuccess { places = it.value.places; failed = false }.onFailure { failed = true }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Découvrir", "Discover"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                    androidx.compose.material3.FilledTonalButton(onClick = { onMap(group) }) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Map, null)
                        Spacer(Modifier.width(6.dp))
                        Text(t("Carte", "Map"))
                    }
                }
                Text(t("Monuments, restos, hôtels, commerces — autour de vous.",
                       "Sights, food, hotels, shops — around you."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(t("Rechercher : pizza, MuMa, boulangerie…", "Search: pizza, MuMa, bakery…")) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, t("Effacer", "Clear")) } }) else null,
                shape = RoundedCornerShape(50),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GROUPS) { g ->
                    FilterChip(
                        selected = group == g.key && query.isBlank(),
                        onClick = { group = g.key; kind = null; query = "" },
                        leadingIcon = { Icon(g.icon, null, Modifier.size(18.dp)) },
                        label = { Text(if (fr) g.fr else g.en) },
                    )
                }
            }
        }

        val all = places
        when {
            all != null -> {
                val q = searchable(query)
                val inGroup = if (q.isNotEmpty()) all.filter { p -> placeMatches(p, q, fr) }
                else all.filter { it.group == group }
                val kinds = inGroup.map { it.kind }.distinct()
                if (q.isEmpty() && kinds.size > 1) item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(kinds) { k ->
                            FilterChip(kind == k, { kind = if (kind == k) null else k }, { Text(kindLabel(k, fr)) })
                        }
                    }
                }
                val anyHours = inGroup.any { it.hours != null }
                val anyAccessible = inGroup.any { "wheelchair" in it.tags }
                if (anyHours || anyAccessible) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (anyHours) FilterChip(openNow, { openNow = !openNow }, { Text(t("Ouvert maintenant", "Open now")) })
                        if (anyAccessible) FilterChip(accessibleOnly, { accessibleOnly = !accessibleOnly },
                            { Text(t("♿ Accessible", "♿ Accessible")) })
                    }
                }
                val matching = inGroup
                    .filter { kind == null || it.kind == kind || q.isNotEmpty() }
                    .filter { !openNow || it.openState() is OpenState.Open }
                    .filter { !accessibleOnly || "wheelchair" in it.tags }
                val shown = matching.sortedWith(
                    // Accessibility mode: places marked wheelchair-accessible first. Sights: curated
                    // monuments (photo, description) before raw map points such as private
                    // galleries; everything else by distance.
                    compareBy<GuidePlace>({ accessibleFirst && "wheelchair" !in it.tags })
                        .thenBy { group == "see" && q.isEmpty() && it.source != "ot" }
                        .thenBy { distanceM(here, it.lat, it.lon) }
                ).take(80)
                item {
                    Text(
                        (if (matching.size > shown.size) t("${matching.size} lieux · les ${shown.size} plus proches",
                                                           "${matching.size} places · nearest ${shown.size}")
                         else t("${shown.size} lieux", "${shown.size} places")) +
                            if (location.position == null) t(" · distances depuis l'Hôtel de Ville", " · distances from the Town Hall") else "",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (shown.isEmpty()) item {
                    LCard { Text(t("Rien ne correspond. Essayez un autre filtre.", "Nothing matches. Try another filter.")) }
                }
                if (group == "see" && q.isEmpty()) {
                    items(shown, key = { it.id }) { p -> SightCard(p, here) { onPlace(p) } }
                } else {
                    items(shown, key = { it.id }) { p -> PlaceRow(p, here) { onPlace(p) } }
                }
                item {
                    Text(t("Sources : Office de Tourisme Le Havre Étretat · © contributeurs OpenStreetMap.",
                           "Sources: Le Havre Étretat Tourist Office · © OpenStreetMap contributors."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            failed -> item { ErrorState({ attempt++ }) }
            else -> item { Loading() }
        }
    }
}

@Composable
private fun SightCard(p: GuidePlace, here: LatLon, onClick: () -> Unit) {
    val fr = LocalFrench.current
    LCard(onClick = onClick) {
        Box(Modifier.fillMaxWidth().height(170.dp).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)) {
            val picture = webImage(p.image)
            if (picture != null) {
                AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(groupOf(p.group).icon, null, Modifier.align(Alignment.Center).size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .55f)))))
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p.unesco) Pill("UNESCO", Color.White, Manche)
                Pill(formatDistance(distanceM(here, p.lat, p.lon)), Color.Black.copy(alpha = .6f), Color.White)
            }
            Text(p.name, color = Color.White, style = MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(listOf(kindLabel(p.kind, fr), cityName(p.city))
                .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f))
            openPill(p)?.invoke()
        }
        if (p.description.isNotBlank()) {
            Text(p.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlaceRow(p: GuidePlace, here: LatLon, onClick: () -> Unit) {
    val fr = LocalFrench.current
    val g = groupOf(p.group)
    LCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val picture = webImage(p.image)
            if (picture != null) {
                AsyncImage(picture, null, Modifier.size(64.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
            } else {
                IconDot(g.icon, g.color, size = 48.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = listOfNotNull(
                    p.cuisine.firstOrNull()?.let { cuisineLabel(it, fr).replaceFirstChar { c -> c.uppercase() } } ?: kindLabel(p.kind, fr),
                    p.stars.takeIf { it.isNotBlank() }?.let { "★".repeat(it.toIntOrNull() ?: 0) },
                    formatDistance(distanceM(here, p.lat, p.lon)),
                ).joinToString(" · ")
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val pill = openPill(p)
                if (pill != null || p.source == "ot") {
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        pill?.invoke()
                        if (p.source == "ot") Pill(t("Office de Tourisme", "Tourist Office"),
                            MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}

/** [text] for searching: lower case, without accents, one kind of apostrophe and space. */
internal fun searchable(text: String): String {
    val out = StringBuilder()
    for (c in text.trim().lowercase()) when (c) {
        'à', 'â', 'ä', 'á', 'ã' -> out.append('a')
        'é', 'è', 'ê', 'ë' -> out.append('e')
        'î', 'ï', 'í', 'ì' -> out.append('i')
        'ô', 'ö', 'ó', 'ò', 'õ' -> out.append('o')
        'ù', 'û', 'ü', 'ú' -> out.append('u')
        'ÿ' -> out.append('y')
        'ç' -> out.append('c')
        'ñ' -> out.append('n')
        'œ' -> out.append("oe")
        'æ' -> out.append("ae")
        '’', '‘', '`', '´' -> out.append('\'')
        '-', '_', '\u00a0' -> out.append(' ')
        else -> out.append(c)
    }
    return out.toString().replace(Regex(" +"), " ")
}

/** Whether [p] answers the search [q] (already [searchable]): its name, street, kind or cuisine. */
internal fun placeMatches(p: GuidePlace, q: String, fr: Boolean): Boolean =
    searchable(p.name).contains(q) || searchable(p.address).contains(q) ||
        searchable(kindLabel(p.kind, fr)).contains(q) ||
        p.cuisine.any { searchable(it).contains(q) || searchable(cuisineLabel(it, fr)).contains(q) }
