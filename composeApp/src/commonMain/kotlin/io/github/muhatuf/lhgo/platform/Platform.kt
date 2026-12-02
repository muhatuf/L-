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

data class LatLon(val lat: Double, val lon: Double)

/** One position for the whole app, so every screen benefits from the first fix. */
object SharedLocation {
    var position by mutableStateOf<LatLon?>(null)
    var granted by mutableStateOf(false)
}

class LocationState(
    /** Null until we have a fix (or forever, if the user said no). */
    val position: LatLon?,
    val permissionGranted: Boolean,
    val request: () -> Unit,
)

@Composable
expect fun rememberLocationState(): LocationState

@Composable
expect fun rememberShare(): (String) -> Unit

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Opens the system photo picker; delivers a JPEG (or null if cancelled). */
@Composable
expect fun rememberImagePicker(onResult: (ByteArray?) -> Unit): () -> Unit

/** Whether this build can post background alerts (Android only for now). */
expect val notificationsSupported: Boolean

/** Asks for permission to post notifications; reports whether they are allowed. */
@Composable
expect fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit
