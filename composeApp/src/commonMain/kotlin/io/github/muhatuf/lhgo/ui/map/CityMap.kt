package io.github.muhatuf.lhgo.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.data.AERIAL_1950
import io.github.muhatuf.lhgo.data.MapStyles
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.LatLon
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.maplibre.compose.camera.CameraState
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.condition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.convertToColor
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.layers.RasterLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.map.GestureOptions
import org.maplibre.compose.map.MapOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.OrnamentOptions
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.TileSetOptions
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.sources.rememberRasterSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.ClickResult
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/*
 * The city map: OpenFreeMap's vector tiles (OpenStreetMap data, free, no key)
 * drawn by MapLibre, the same code on Android and iPhone. Our points are one
 * GeoJSON source styled by a few layers, so hundreds of bus stops cost nothing.
 */

/** A point drawn on the map. */
class MapMarker(
    val id: String,
    val lat: Double,
    val lon: Double,
    val color: Color,
    /** Short text inside the marker (a line number); null draws a dot. */
    val label: String? = null,
    val textColor: Color = Color.White,
    /** A small point shown only once zoomed in (bus and tram stops). */
    val minor: Boolean = false,
)

const val MIN_ZOOM = 10.0
const val MAX_ZOOM = 19.0

/** Close enough to see the streets, and the stops. */
const val STREET_ZOOM = 15.5

private const val MINOR_FROM_ZOOM = 15f
private const val ATTRIBUTION = "OpenFreeMap © OpenMapTiles © OpenStreetMap"
private const val ATTRIBUTION_URL = "https://www.openstreetmap.org/copyright"
/** The 1950s photographs' credit, added while they show. */
private const val AERIAL_CREDIT = " · Photos 1950-1965 © IGN"

// Layer ids: also what a tap looks for.
private const val ROUTE = "lhgo-route"
private const val AERIAL = "lhgo-aerial-1950"
private const val HALO = "lhgo-halo"
private const val MINOR = "lhgo-minor"
private const val DOTS = "lhgo-dots"
private const val BADGES = "lhgo-badges"
private const val LABELS = "lhgo-labels"
private const val ME = "lhgo-me"
private val TAPPABLE = setOf(MINOR, DOTS, BADGES, LABELS)

/** How far from a marker a finger may land and still pick it. */
private val TOUCH = 18.dp

fun LatLon.position() = Position(longitude = lon, latitude = lat)

@Composable
fun CityMap(
    camera: CameraState,
    markers: List<MapMarker>,
    me: LatLon?,
    selected: String?,
    onMarker: (String?) -> Unit,
    modifier: Modifier = Modifier,
    /** Room kept free at the bottom (the navigation bar), for the credits. */
    bottomInset: Dp = 0.dp,
    /** Routes drawn under the markers (a walk), each a run of points. */
    lines: List<List<LatLon>> = emptyList(),
    lineColor: Color = Color(0xFF0B3C5D),
    /** How much of IGN's 1950s aerial photographs shows over today's map: 0 none, 1 only them. */
    aerial: Float = 0f,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val pick by rememberUpdatedState(onMarker)
    val uri = LocalUriHandler.current

    // The style comes from the published app.json when it can, so another
    // provider can be swapped in without an app update; else OpenFreeMap.
    var styles by remember { mutableStateOf<MapStyles?>(null) }
    LaunchedEffect(Unit) {
        styles = withTimeoutOrNull(2_000) { runCatching { Repo.settings().value.mapStyle }.getOrNull() } ?: MapStyles()
    }
    var failed by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var kick by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }

    Box(modifier.background(if (dark) Color(0xFF1C1F24) else Color(0xFFEDEBE6)).drawBehind { kick }) {
        val s = styles
        if (s != null) {
            val url = s.url(dark)
            val points = remember(markers) { GeoJsonData.JsonString(geoJson(markers)) }
            val route = remember(lines) { GeoJsonData.JsonString(linesJson(lines)) }
            val here = remember(me) { GeoJsonData.JsonString(geoJson(listOfNotNull(me?.let { MapMarker("me", it.lat, it.lon, Color.Unspecified) }))) }
            key(url, attempt) {
                MaplibreMap(
                    modifier = Modifier.fillMaxSize(),
                    baseStyle = BaseStyle.Uri(url),
                    cameraState = camera,
                    zoomRange = MIN_ZOOM.toFloat()..MAX_ZOOM.toFloat(),
                    options = MapOptions(
                        gestureOptions = GestureOptions.RotationLocked,
                        // Our own credits line below, readable and tappable.
                        ornamentOptions = OrnamentOptions.AllDisabled,
                    ),
                    onMapClick = { _, at ->
                        val id = markerAt(camera, at)
                        pick(id)
                        if (id != null) ClickResult.Consume else ClickResult.Pass
                    },
                    onMapLoadFailed = { failed = true; settled = true },
                    onMapLoadFinished = { failed = false; settled = true },
                ) {
                    // The 1950s photographs, over today's map and under all the rest. Hidden,
                    // they are not fetched at all.
                    RasterLayer(
                        id = AERIAL,
                        source = rememberRasterSource(listOf(AERIAL_1950), TileSetOptions(maxZoom = 18), 256),
                        visible = aerial > 0f,
                        opacity = const(aerial.coerceIn(0f, 1f)),
                    )
                    // The route first: everything else is drawn over it.
                    LineLayer(
                        id = ROUTE, source = rememberGeoJsonSource(route),
                        color = const(lineColor), opacity = const(.75f), width = const(5.dp),
                        cap = const(LineCap.Round), join = const(LineJoin.Round),
                    )
                    val source = rememberGeoJsonSource(points)
                    val kind = feature["kind"].asString()
                    // A soft ring under the tapped marker.
                    CircleLayer(
                        id = HALO, source = source,
                        filter = feature["lhgo"].asString() eq const(selected ?: ""),
                        color = feature["color"].convertToColor(),
                        opacity = const(.3f),
                        radius = switch(condition(kind eq const("badge"), const(22.dp)), fallback = const(16.dp)),
                    )
                    CircleLayer(
                        id = MINOR, source = source, minZoom = MINOR_FROM_ZOOM,
                        filter = kind eq const("minor"),
                        color = feature["color"].convertToColor(),
                        radius = const(5.dp),
                        strokeColor = const(Color.White), strokeWidth = const(1.5.dp),
                    )
                    CircleLayer(
                        id = DOTS, source = source,
                        filter = kind eq const("dot"),
                        color = feature["color"].convertToColor(),
                        radius = const(7.dp),
                        strokeColor = const(Color.White), strokeWidth = const(1.5.dp),
                    )
                    CircleLayer(
                        id = BADGES, source = source,
                        filter = kind eq const("badge"),
                        color = feature["color"].convertToColor(),
                        radius = const(13.dp),
                        strokeColor = const(Color.White), strokeWidth = const(1.5.dp),
                    )
                    SymbolLayer(
                        id = LABELS, source = source,
                        filter = kind eq const("badge"),
                        textField = feature["label"].asString(),
                        textColor = feature["text"].convertToColor(),
                        // A font OpenFreeMap serves; the style's glyphs draw it.
                        textFont = const(listOf("Noto Sans Bold")),
                        textSize = const(11.sp),
                        textAllowOverlap = const(true),
                        textIgnorePlacement = const(true),
                    )
                    CircleLayer(
                        id = ME, source = rememberGeoJsonSource(here),
                        color = const(Color(0xFF1A73E8)),
                        radius = const(8.dp),
                        strokeColor = const(Color.White), strokeWidth = const(3.dp),
                    )
                }
                // MapLibre's drawing surface is made at the window's first redraw after the map
                // joins it. A screen where nothing else moves (offline, no location) may not redraw
                // for minutes, leaving the map blank: redraw a few times until it says it loaded.
                LaunchedEffect(Unit) {
                    settled = false
                    repeat(24) {
                        if (settled) return@LaunchedEffect
                        delay(250)
                        kick++
                    }
                }
            }
        }

        if (failed) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    t("Le fond de carte ne se charge pas. Vérifiez votre connexion.",
                        "The map can't load. Check your connection."),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = { failed = false; attempt++ }) { Text(t("Réessayer", "Try again")) }
            }
        }

        Text(
            if (aerial > 0f) ATTRIBUTION + AERIAL_CREDIT else ATTRIBUTION, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).padding(bottom = bottomInset)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .8f), RoundedCornerShape(4.dp))
                .clickable { uri.openUri(ATTRIBUTION_URL) }
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

/** The marker nearest to a tap, if one is close enough: small dots stay easy to hit. */
private fun markerAt(camera: CameraState, at: DpOffset): String? {
    val projection = camera.projection ?: return null
    val box = DpRect(at.x - TOUCH, at.y - TOUCH, at.x + TOUCH, at.y + TOUCH)
    val hits = runCatching { projection.queryRenderedFeatures(box, TAPPABLE) }.getOrNull().orEmpty()
    return hits
        .mapNotNull { f ->
            val id = f.properties?.get("lhgo")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val p = (f.geometry as? Point)?.let { projection.screenLocationFromPosition(it.coordinates) }
            val d = if (p == null) Float.MAX_VALUE else (p.x - at.x).value.let { it * it } + (p.y - at.y).value.let { it * it }
            id to d
        }
        .minByOrNull { it.second }?.first
}

/** Our markers as GeoJSON for MapLibre: position, and what the layers style them by. */
private fun geoJson(markers: List<MapMarker>): String = JsonObject(
    mapOf(
        "type" to JsonPrimitive("FeatureCollection"),
        "features" to JsonArray(markers.map { m ->
            buildJsonObject {
                put("type", "Feature")
                put("geometry", buildJsonObject {
                    put("type", "Point")
                    put("coordinates", buildJsonArray { add(JsonPrimitive(m.lon)); add(JsonPrimitive(m.lat)) })
                })
                put("properties", buildJsonObject {
                    put("lhgo", m.id)
                    put("kind", when { m.label != null -> "badge"; m.minor -> "minor"; else -> "dot" })
                    if (m.color != Color.Unspecified) put("color", m.color.hex())
                    if (m.label != null) {
                        put("label", m.label)
                        put("text", m.textColor.hex())
                    }
                })
            }
        }),
    ),
).toString()

/** Routes as GeoJSON lines (longitude first, as GeoJSON wants). */
private fun linesJson(lines: List<List<LatLon>>): String = JsonObject(
    mapOf(
        "type" to JsonPrimitive("FeatureCollection"),
        "features" to JsonArray(lines.filter { it.size >= 2 }.map { line ->
            buildJsonObject {
                put("type", "Feature")
                put("geometry", buildJsonObject {
                    put("type", "LineString")
                    put("coordinates", buildJsonArray {
                        line.forEach { p -> add(buildJsonArray { add(JsonPrimitive(p.lon)); add(JsonPrimitive(p.lat)) }) }
                    })
                })
                put("properties", buildJsonObject {})
            }
        }),
    ),
).toString()

private fun Color.hex() = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')
