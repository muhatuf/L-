package io.github.muhatuf.lhgo.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.client.HttpClient

/** Things each OS does its own way. Implemented in androidMain / iosMain. */

expect fun createHttpClient(): HttpClient

/** Small persistent key-value file store, used as the offline cache. */
expect object LocalStore {
    fun read(name: String): String?
    fun write(name: String, text: String)
}

/** Walking directions in the platform's own maps app. */
expect fun directionsUrl(lat: Double, lon: Double): String

/** A place search (for addresses we have no coordinates for). */
expect fun mapsSearchUrl(query: String): String

expect fun deviceLanguageIsFrench(): Boolean

/** On Wi-Fi or another network that costs nothing per megabyte; false on mobile data or offline. */
expect suspend fun onUnmeteredNetwork(): Boolean

data class LatLon(val lat: Double, val lon: Double)

/** One position for the whole app, so every screen benefits from the first fix. */
object SharedLocation {
    var position by mutableStateOf<LatLon?>(null)
    var granted by mutableStateOf(false)
}

class LocationState(
    fix: LatLon?,
    val permissionGranted: Boolean,
    val request: () -> Unit,
) {
    /**
     * Where the person is: null until we have a fix (or forever, if they said
     * no), and while they are far from Le Havre, planning a visit from home:
     * screens then measure from the town hall rather than from another city.
     */
    val position: LatLon? = fix?.takeIf { nearLeHavre(it) }
}

/** How far from the town hall a position still counts as being in Le Havre. */
const val NEAR_LE_HAVRE_M = 50_000.0

fun nearLeHavre(p: LatLon): Boolean =
    io.github.muhatuf.lhgo.util.distanceM(io.github.muhatuf.lhgo.util.CITY_CENTRE, p.lat, p.lon) <= NEAR_LE_HAVRE_M

@Composable
expect fun rememberLocationState(): LocationState

@Composable
expect fun rememberShare(): (String) -> Unit

/** Shares a PNG picture, with [text] alongside for the apps that take both. */
@Composable
expect fun rememberShareImage(): (png: ByteArray, text: String) -> Unit

/** Whether this phone can open its calendar with an event filled in (iPhone: iOS 17 and later). */
expect val calendarSupported: Boolean

/** Opens the phone's calendar with the entry filled in, for the person to save; false if nothing can. */
@Composable
expect fun rememberAddToCalendar(): (io.github.muhatuf.lhgo.data.CalendarEntry) -> Boolean

/** The picture as PNG bytes. */
expect fun androidx.compose.ui.graphics.ImageBitmap.encodePng(): ByteArray

/** The picture as JPEG bytes (for photos: far smaller than PNG). */
expect fun androidx.compose.ui.graphics.ImageBitmap.encodeJpeg(quality: Int): ByteArray

/** Shares JPEG pictures, in this order, with [text] alongside for the apps that take both. */
@Composable
expect fun rememberShareJpegs(): (jpegs: List<ByteArray>, text: String) -> Unit

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * A photo ready to share: a large JPEG (longest side 1440 px) for viewing, a
 * small one (480 px) for grids and circles, and the large one's size. Rotation
 * from the camera is already applied, and each JPEG is at most [MAX_PHOTO_BYTES].
 */
class PickedPhoto(val full: ByteArray, val thumb: ByteArray, val width: Int, val height: Int)

/**
 * Largest JPEG we save. Photos are kept in Firestore documents, which hold at
 * most 1 MiB (firestore.rules allows 900 KiB); a typical 1440 px photo is
 * 200-500 KB, and busier ones get a lower quality or a smaller size to fit.
 */
const val MAX_PHOTO_BYTES = 900_000

/** JPEG qualities to try, best first, until a photo fits [MAX_PHOTO_BYTES]. */
internal fun qualitiesFrom(start: Int): List<Int> = (listOf(start) + listOf(75, 65, 55).filter { it < start })

/** Opens the system photo picker for up to [max] photos; delivers them in order (empty if cancelled). */
@Composable
expect fun rememberPhotoPicker(max: Int, onResult: (List<PickedPhoto>) -> Unit): () -> Unit

/**
 * Opens the camera for one photo, delivered like a picked one (null if the
 * person cancels). Null when the phone has no camera.
 */
@Composable
expect fun rememberCamera(onResult: (PickedPhoto?) -> Unit): (() -> Unit)?

/** Whether this build can post background alerts (Android only for now). */
expect val notificationsSupported: Boolean

/** Asks for permission to post notifications; reports whether they are allowed. */
@Composable
expect fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit

/** For full-screen photo viewers: a dialog that also covers the status and navigation bars. */
expect fun immersiveDialogProperties(): androidx.compose.ui.window.DialogProperties

/** Call inside such a dialog: light system-bar icons over its black background. */
@Composable
expect fun DarkSystemBars()
