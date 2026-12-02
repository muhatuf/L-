package io.github.muhatuf.lhgo.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.platform.LatLon
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Raster tiles. OpenStreetMap's own servers are fine while developing, but
 * their usage policy does not allow a published app to rely on them: switch
 * this to a tile provider (with its attribution) before going to the stores.
 */
fun tileUrl(z: Int, x: Int, y: Int) = "https://tile.openstreetmap.org/$z/$x/$y.png"
const val TILE_ATTRIBUTION = "© OpenStreetMap"

/** Web Mercator, in pixels of a 256-px tile pyramid at zoom z. */
object Mercator {
    private fun world(z: Double) = 256.0 * 2.0.pow(z)
    fun x(lon: Double, z: Double) = (lon + 180.0) / 360.0 * world(z)
    fun y(lat: Double, z: Double): Double {
        val r = lat * PI / 180.0
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * world(z)
    }
    fun lon(x: Double, z: Double) = x / world(z) * 360.0 - 180.0
    fun lat(y: Double, z: Double): Double {
        val n = PI - 2.0 * PI * y / world(z)
        return 180.0 / PI * atan(0.5 * (exp(n) - exp(-n)))
    }
}

class MapMarker(
    val id: String,
    val lat: Double,
    val lon: Double,
    val color: Color,
    /** Short text inside the marker (a line number); null draws a dot. */
    val label: String? = null,
    val textColor: Color = Color.White,
)

const val MIN_ZOOM = 11.0
const val MAX_ZOOM = 19.0

@Composable
fun TileMap(
    center: LatLon,
    zoom: Double,
    onMove: (LatLon, Double) -> Unit,
    markers: List<MapMarker>,
    me: LatLon?,
    selected: String?,
    onMarker: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c by rememberUpdatedState(center)
    val zm by rememberUpdatedState(zoom)
    val move by rememberUpdatedState(onMove)
    val tapEmpty by rememberUpdatedState(onMarker)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier.clipToBounds().background(Color(0xFFE9E5DC))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val z0 = zm
                    val z1 = (z0 + log2(zoomChange.toDouble())).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    // Pan in the current zoom's pixel space, then re-express at the new zoom.
                    val px = Mercator.x(c.lon, z0) - pan.x
                    val py = Mercator.y(c.lat, z0) - pan.y
                    move(LatLon(Mercator.lat(py, z0), Mercator.lon(px, z0)), z1)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tapEmpty(null) },
                    onDoubleTap = { move(c, (zm + 1).coerceAtMost(MAX_ZOOM)) },
                )
            },
    ) {
        val w = constraints.maxWidth.toDouble()
        val h = constraints.maxHeight.toDouble()
        val z = floor(zoom).toInt()
        val scale = 2.0.pow(zoom - z)
        val zd = z.toDouble()
        val left = Mercator.x(center.lon, zd) - w / 2 / scale
        val top = Mercator.y(center.lat, zd) - h / 2 / scale
        val tileDp: Dp = with(density) { (256 * scale + 1).toFloat().toDp() }
        val n = 1 shl z

        val tx0 = floor(left / 256).toInt()
        val tx1 = floor((left + w / scale) / 256).toInt()
        val ty0 = floor(top / 256).toInt().coerceAtLeast(0)
        val ty1 = floor((top + h / scale) / 256).toInt().coerceAtMost(n - 1)
        for (tx in tx0..tx1) for (ty in ty0..ty1) {
            val wx = ((tx % n) + n) % n
            key(z, tx, ty) {
                AsyncImage(
                    model = tileUrl(z, wx, ty), contentDescription = null,
                    modifier = Modifier
                        .offset { IntOffset(((tx * 256 - left) * scale).roundToInt(), ((ty * 256 - top) * scale).roundToInt()) }
                        .size(tileDp),
                )
            }
        }

        fun screen(lat: Double, lon: Double): Pair<Double, Double> =
            (Mercator.x(lon, zd) - left) * scale to (Mercator.y(lat, zd) - top) * scale

        // Markers: only those on screen, the selected one drawn last (on top).
        val visible = markers.mapNotNull { m ->
            val (sx, sy) = screen(m.lat, m.lon)
            if (sx < -40 || sy < -40 || sx > w + 40 || sy > h + 40) null else Triple(m, sx, sy)
        }.sortedBy { it.first.id == selected }.take(400)

        for ((m, sx, sy) in visible) {
            key(m.id) {
                val isSel = m.id == selected
                val size = when {
                    m.label != null -> 26.dp
                    isSel -> 22.dp
                    else -> 14.dp
                }
                val half = with(density) { (size / 2).roundToPx() }
                Box(
                    Modifier.offset { IntOffset(sx.roundToInt() - half, sy.roundToInt() - half) }
                        .size(size)
                        .clip(if (m.label != null) RoundedCornerShape(7.dp) else CircleShape)
                        .background(m.color)
                        .border(if (isSel) 3.dp else 1.5.dp, Color.White, if (m.label != null) RoundedCornerShape(7.dp) else CircleShape)
                        .clickable { onMarker(m.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (m.label != null) Text(m.label, color = m.textColor, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }

        if (me != null) {
            val (sx, sy) = screen(me.lat, me.lon)
            val half = with(density) { 9.dp.roundToPx() }
            Box(
                Modifier.offset { IntOffset(sx.roundToInt() - half, sy.roundToInt() - half) }.size(18.dp)
                    .clip(CircleShape).background(Color(0xFF1A73E8)).border(3.dp, Color.White, CircleShape),
            )
        }

        Text(
            TILE_ATTRIBUTION, fontSize = 10.sp, color = Color(0xFF333333),
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                .background(Color.White.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}
