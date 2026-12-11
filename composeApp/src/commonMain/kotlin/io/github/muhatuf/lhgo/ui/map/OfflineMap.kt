package io.github.muhatuf.lhgo.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.MapStyles
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.onUnmeteredNetwork
import io.github.muhatuf.lhgo.ui.components.IconDot
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.theme.Good
import io.github.muhatuf.lhgo.ui.theme.Manche
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.now
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.compose.offline.DownloadProgress
import org.maplibre.compose.offline.DownloadStatus
import org.maplibre.compose.offline.OfflineManager
import org.maplibre.compose.offline.OfflinePack
import org.maplibre.compose.offline.OfflinePackDefinition
import org.maplibre.compose.offline.rememberOfflineManager
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * The Le Havre map kept on the phone, so the map, the walks and the audio
 * tours work with no connection: a cruise stop without roaming, a basement,
 * a phone abroad. Two MapLibre offline packs over the same area, one per
 * style (light and dark); the tiles they share are stored once.
 *
 * OpenFreeMap rebuilds its tiles every few weeks under a new address, and the
 * map, used online, follows: a pack left on the old address would show an
 * empty map offline. So each pack keeps the addresses it was made from
 * ([PackTag.fp]) and is made again when they change: by itself on Wi-Fi,
 * offered otherwise.
 */

/** Le Havre and Sainte-Adresse, the port out to Port 2000, Harfleur and Montivilliers. */
val OFFLINE_AREA = BoundingBox(
    Position(longitude = 0.060, latitude = 49.455),
    Position(longitude = 0.245, latitude = 49.555),
)

/** Street level. The tiles stop at 14 and are drawn larger beyond, so this costs nothing more. */
private const val TOP_ZOOM = 16

/**
 * About what the download weighs, said before it starts. Measured: 3.9 MB of
 * tiles and 18 MB of letter shapes (three fonts, every alphabet but Chinese,
 * Japanese and Korean), 22 MB on disk for both styles.
 */
const val OFFLINE_MB = 22

/** Written once a download was asked for: the upkeep at launch then leaves everyone else alone. */
private const val FLAG = "offline_map.txt"

/** What a pack was made from, stored with it. [fp]: the addresses of its tiles, sprites and fonts. */
@Serializable
internal data class PackTag(val app: String, val style: String, val fp: String, val at: Long) {
    fun encode(): ByteArray = Repo.json.encodeToString(serializer(), this).encodeToByteArray()

    companion object {
        const val APP = "lhgo-city"
        fun decode(bytes: ByteArray?): PackTag? = bytes
            ?.let { runCatching { Repo.json.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
            ?.takeIf { it.app == APP }
    }
}

sealed interface OfflineState {
    /** Nothing downloaded. */
    data object Absent : OfflineState
    /** The packs are known but not yet how far they got (a moment, at launch). */
    data object Checking : OfflineState
    /** [fraction] of the files in, [bytes] so far; [running] false while cut short (it carries on). */
    data class Loading(val fraction: Float, val bytes: Long, val running: Boolean) : OfflineState
    data class Ready(val bytes: Long, val at: Long) : OfflineState
    data class Failed(val reason: String) : OfflineState
}

/**
 * Our packs as one: failed if one failed, ready once all are, else how far
 * they got together. The size is the largest pack's: the other shares its
 * tiles and fonts, which each pack counts as its own.
 */
internal fun summarize(packs: List<Pair<PackTag, DownloadProgress>>): OfflineState {
    if (packs.isEmpty()) return OfflineState.Absent
    packs.firstNotNullOfOrNull { it.second as? DownloadProgress.Error }?.let { return OfflineState.Failed(it.reason) }
    packs.firstNotNullOfOrNull { it.second as? DownloadProgress.TileLimitExceeded }?.let { return OfflineState.Failed("tiles > ${it.limit}") }
    if (packs.any { it.second is DownloadProgress.Unknown }) return OfflineState.Checking
    val h = packs.map { it.second as DownloadProgress.Healthy }
    val bytes = h.maxOf { it.completedResourceBytes }
    if (h.all { it.status == DownloadStatus.Complete }) return OfflineState.Ready(bytes, packs.minOf { it.first.at })
    val need = h.sumOf { it.requiredResourceCount }
    val fraction = if (need > 0) (h.sumOf { it.completedResourceCount }.toFloat() / need).coerceIn(0f, .99f) else 0f
    return OfflineState.Loading(fraction, bytes, running = h.any { it.status == DownloadStatus.Downloading })
}

/** "11,4 Mo" / "11.4 MB". */
internal fun sizeLabel(bytes: Long, fr: Boolean): String {
    val tenths = (bytes * 10 + 524_288) / 1_048_576
    return if (fr) "${tenths / 10},${tenths % 10} Mo" else "${tenths / 10}.${tenths % 10} MB"
}

/**
 * What a style's map is made of right now: its sprite and font addresses, and
 * the tile addresses of each source (read through the source's TileJSON when
 * it has one). Null when that can't be read (offline, say).
 */
internal suspend fun styleFingerprint(styleUrl: String, fetch: suspend (String) -> String? = ::fetchText): String? {
    return runCatching {
        val style = Repo.json.parseToJsonElement(fetch(styleUrl) ?: return null).jsonObject
        val parts = mutableListOf<String>()
        style["sprite"]?.let { parts += "sprite=$it" }
        style["glyphs"]?.let { parts += "glyphs=$it" }
        for ((name, source) in style["sources"]?.jsonObject?.entries?.sortedBy { it.key }.orEmpty()) {
            val o = source as? JsonObject ?: continue
            val tiles = o["tiles"] ?: o["url"]?.jsonPrimitive?.contentOrNull?.let { url ->
                Repo.json.parseToJsonElement(fetch(url) ?: return null).jsonObject["tiles"]
            }
            parts += "$name=$tiles"
        }
        parts.joinToString("|")
    }.getOrNull()
}

private suspend fun fetchText(url: String): String? = withTimeoutOrNull(20_000) {
    runCatching { Repo.http.get(url).takeIf { it.status.isSuccess() }?.bodyAsText() }.getOrNull()
}

/** The styles the map draws with today (see [CityMap]): a pack for each. */
private suspend fun currentStyles(): List<String> {
    val s = withTimeoutOrNull(5_000) { runCatching { Repo.settings().value.mapStyle }.getOrNull() } ?: MapStyles()
    return listOf(s.url(dark = false), s.url(dark = true)).distinct()
}

/**
 * The packs, as one switch. One for the app (MapLibre keeps packs app-wide),
 * working in its own scope so a download set going survives leaving the screen;
 * MapLibre itself carries the download on while the app is open.
 */
@Stable
class OfflineMap private constructor(private val manager: OfflineManager) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val ours: List<Pair<OfflinePack, PackTag>>
        get() = manager.packs.mapNotNull { p -> PackTag.decode(p.metadata)?.let { p to it } }

    val state: OfflineState get() = summarize(ours.map { (p, tag) -> tag to p.downloadProgress })

    /** The map's tiles moved on since the download: it needs doing again. */
    var stale by mutableStateOf(false)
        private set

    /** A download being set up: styles read, old packs dropped, new ones made. */
    var preparing by mutableStateOf(false)
        private set

    /** The last try could not reach the map server. */
    var unreachable by mutableStateOf(false)
        private set

    private var checkedAt: Instant? = null
    private val stopped = mutableSetOf<OfflinePack>()

    init {
        // A finished pack is stopped: on Android an active one goes on watching the network.
        scope.launch {
            snapshotFlow { ours.filter { (p, _) -> (p.downloadProgress as? DownloadProgress.Healthy)?.status == DownloadStatus.Complete } }
                .collect { done -> done.forEach { (p, _) -> if (stopped.add(p)) manager.pause(p) } }
        }
    }

    fun download() {
        if (preparing) return
        preparing = true
        unreachable = false
        scope.launch {
            try {
                make()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                unreachable = true
            } finally {
                preparing = false
            }
        }
    }

    private suspend fun make() {
        val made = currentStyles().map { it to styleFingerprint(it) }
        if (made.any { it.second == null }) { unreachable = true; return }
        withContext(Dispatchers.Default) { LocalStore.write(FLAG, "on") }
        ours.forEach { (p, _) -> manager.delete(p) }
        val at = now().toEpochMilliseconds()
        for ((style, fp) in made) {
            val pack = manager.create(
                OfflinePackDefinition.TilePyramid(style, OFFLINE_AREA, minZoom = MIN_ZOOM.toInt(), maxZoom = TOP_ZOOM),
                PackTag(PackTag.APP, style, fp!!, at).encode(),
            )
            manager.resume(pack)
        }
        stale = false
    }

    fun delete() {
        scope.launch {
            ours.forEach { (p, _) -> runCatching { manager.delete(p) } }
            stale = false
            withContext(Dispatchers.Default) { LocalStore.write(FLAG, "off") }
        }
    }

    /** Starts again what stopped short of the end. */
    fun retry() {
        unreachable = false
        ours.forEach { (p, _) ->
            if ((p.downloadProgress as? DownloadProgress.Healthy)?.status != DownloadStatus.Complete) manager.resume(p)
        }
    }

    /**
     * Now and then (at most every half hour): carries on a download the app's
     * closing cut short, and notices new tiles upstream, fetched at once on
     * Wi-Fi and offered otherwise.
     */
    suspend fun check() {
        val t = now()
        checkedAt?.let { if (t - it < 30.minutes) return }
        // The packs are listed, then their progress read, a moment after launch.
        withTimeoutOrNull(5_000) { snapshotFlow { state }.first { it != OfflineState.Absent && it != OfflineState.Checking } }
        val packs = ours
        if (packs.isEmpty()) return
        checkedAt = t
        retry()
        if (state !is OfflineState.Ready) return
        val styles = currentStyles()
        val moved = styles.any { s -> packs.none { it.second.style == s } } ||
            packs.any { (_, tag) -> tag.style !in styles } ||
            packs.any { (_, tag) -> styleFingerprint(tag.style)?.let { it != tag.fp } == true }
        if (moved) {
            stale = true
            if (onUnmeteredNetwork()) download()
        }
    }

    companion object {
        private var one: OfflineMap? = null
        internal fun of(manager: OfflineManager): OfflineMap = one ?: OfflineMap(manager).also { one = it }

        /** Whether this phone ever asked for the offline map: read without waking MapLibre. */
        fun wanted(): Boolean = LocalStore.read(FLAG)?.trim() == "on"
    }
}

@Composable
fun rememberOfflineMap(): OfflineMap {
    val manager = rememberOfflineManager()
    return remember(manager) { OfflineMap.of(manager) }
}

/** At launch, on phones that downloaded the map: keeps it whole and current. Costs nothing elsewhere. */
@Composable
fun OfflineMapUpkeep() {
    var wanted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(6_000)    // after the first screen has settled
        wanted = withContext(Dispatchers.Default) { OfflineMap.wanted() }
    }
    if (wanted) {
        val offline = rememberOfflineMap()
        LaunchedEffect(offline) { offline.check() }
    }
}

/** The switch, with how it stands: for Pratique and Mode Escale. */
@Composable
fun OfflineMapCard(modifier: Modifier = Modifier) {
    val fr = LocalFrench.current
    val offline = rememberOfflineMap()
    LaunchedEffect(offline) { offline.check() }
    val st = offline.state
    LCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(if (st is OfflineState.Ready) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                if (st is OfflineState.Ready) Good else Manche)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("Carte hors ligne", "Offline map"), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (st is OfflineState.Ready) t(
                        "Le plan du Havre est sur votre téléphone : la carte, les balades et les visites audio marchent sans connexion.",
                        "The Le Havre map is on your phone: the map, the walks and the audio tours work with no connection.",
                    ) else t(
                        "Gardez le plan du Havre sur votre téléphone : la carte, les balades et les visites audio marcheront sans connexion. Idéal sans forfait à l'étranger.",
                        "Keep the Le Havre map on your phone: the map, the walks and the audio tours will work with no connection. Ideal without a roaming plan.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (st) {
                OfflineState.Absent, is OfflineState.Failed -> {
                    if (st is OfflineState.Failed || offline.unreachable) Text(
                        t("Téléchargement impossible pour l'instant : vérifiez la connexion.", "Can't download right now: check your connection."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = { if (st is OfflineState.Failed) offline.retry() else offline.download() }, enabled = !offline.preparing) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (st is OfflineState.Failed) t("Réessayer", "Try again")
                            else t("Télécharger · environ $OFFLINE_MB Mo", "Download · about $OFFLINE_MB MB")
                        )
                    }
                }
                OfflineState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is OfflineState.Loading -> {
                    LinearProgressIndicator(progress = { st.fraction }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "${(st.fraction * 100).toInt()} % · ${sizeLabel(st.bytes, fr)}" +
                            if (st.running) "" else " · " + t("reprendra dès que possible", "will carry on when it can"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = offline::delete) { Text(t("Annuler", "Cancel")) }
                }
                is OfflineState.Ready -> {
                    val day = shortDate(Instant.fromEpochMilliseconds(st.at).toLocalDateTime(PARIS).date, fr)
                    Text(
                        t("Téléchargée le $day · ${sizeLabel(st.bytes, true)}", "Downloaded $day · ${sizeLabel(st.bytes, false)}"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (offline.stale) {
                        Text(
                            t("Le plan a été mis à jour depuis : téléchargez la nouvelle version.", "The map has been updated since: download the new version."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        )
                        Button(onClick = offline::download, enabled = !offline.preparing) {
                            Text(t("Mettre à jour · environ $OFFLINE_MB Mo", "Update · about $OFFLINE_MB MB"))
                        }
                    } else Text(
                        t("Se met à jour toute seule en Wi-Fi.", "Updates itself on Wi-Fi."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = offline::delete) { Text(t("Supprimer du téléphone", "Remove from the phone")) }
                }
            }
        }
    }
}

/** The same switch, small: under the audio tour's controls. */
@Composable
fun OfflineMapChip(modifier: Modifier = Modifier) {
    val offline = rememberOfflineMap()
    LaunchedEffect(offline) { offline.check() }
    val st = offline.state
    val small = Modifier.size(18.dp)
    when {
        offline.preparing -> AssistChip(
            onClick = {}, modifier = modifier,
            label = { Text(t("Carte hors ligne", "Offline map")) },
            leadingIcon = { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) },
        )
        st == OfflineState.Absent || st is OfflineState.Failed -> AssistChip(
            onClick = { if (st is OfflineState.Failed) offline.retry() else offline.download() }, modifier = modifier,
            label = {
                Text(if (st is OfflineState.Failed || offline.unreachable) t("Carte : réessayer", "Map: try again")
                     else t("Carte hors ligne", "Offline map"))
            },
            leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null, small) },
        )
        st is OfflineState.Loading -> AssistChip(
            onClick = {}, modifier = modifier,
            label = { Text(t("Carte", "Map") + " ${(st.fraction * 100).toInt()} %") },
            leadingIcon = { CircularProgressIndicator(progress = { st.fraction }, modifier = Modifier.size(16.dp), strokeWidth = 2.dp) },
        )
        st is OfflineState.Ready && offline.stale -> AssistChip(
            onClick = offline::download, modifier = modifier,
            label = { Text(t("Mettre la carte à jour", "Update the map")) },
            leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null, small) },
        )
        st is OfflineState.Ready -> AssistChip(
            onClick = {}, modifier = modifier,
            label = { Text(t("Carte hors ligne", "Offline map")) },
            leadingIcon = { Icon(Icons.Rounded.OfflinePin, null, small, tint = Good) },
        )
        else -> {}
    }
}
