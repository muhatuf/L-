@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhatuf.lhgo.platform

import kotlin.math.floor
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.CGRectMake
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.http.encodeURLParameter
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLLocationAccuracyHundredMeters
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.preferredLanguages
import platform.Foundation.writeToFile
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

actual fun createHttpClient(): HttpClient = HttpClient(Darwin) {
    install(HttpTimeout) { requestTimeoutMillis = 25_000; connectTimeoutMillis = 10_000 }
    install(UserAgent) { agent = "LHGO/2.0 (iOS)" }
}

private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

actual object LocalStore {
    // Application Support survives app updates and is not purged like Caches.
    private val dir: String by lazy {
        val base = (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String) ?: NSTemporaryDirectory()
        NSFileManager.defaultManager.createDirectoryAtPath(base, withIntermediateDirectories = true, attributes = null, error = null)
        base
    }

    private fun path(name: String) = "$dir/" + name.replace(Regex("[^A-Za-z0-9._-]"), "_")

    actual fun read(name: String): String? = NSData.dataWithContentsOfFile(path(name))?.toByteArray()?.decodeToString()

    actual fun write(name: String, text: String) {
        text.encodeToByteArray().toNSData().writeToFile(path(name), atomically = true)
    }
}

actual fun directionsUrl(lat: Double, lon: Double): String = "https://maps.apple.com/?daddr=$lat,$lon&dirflg=w"

actual fun mapsSearchUrl(query: String): String = "https://maps.apple.com/?q=${query.encodeURLParameter()}"

actual fun deviceLanguageIsFrench(): Boolean =
    (NSLocale.preferredLanguages.firstOrNull() as? String)?.startsWith("fr") == true

// ---------------------------------------------------------------- location

private class LocationDelegate : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val loc = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        loc.coordinate.useContents { SharedLocation.position = LatLon(latitude, longitude) }
    }

    // Required whenever requestLocation() is used, or CoreLocation raises.
    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {}

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        SharedLocation.granted = isGranted(manager)
        if (SharedLocation.granted) manager.requestLocation()
    }
}

private fun isGranted(m: CLLocationManager): Boolean {
    val s = m.authorizationStatus
    return s == kCLAuthorizationStatusAuthorizedWhenInUse || s == kCLAuthorizationStatusAuthorizedAlways
}

private object IosLocation {
    val delegate = LocationDelegate()   // CLLocationManager holds its delegate weakly
    val manager = CLLocationManager().apply {
        delegate = this@IosLocation.delegate
        desiredAccuracy = kCLLocationAccuracyHundredMeters
    }
}

@Composable
actual fun rememberLocationState(): LocationState {
    LaunchedEffect(Unit) {
        val m = IosLocation.manager
        SharedLocation.granted = isGranted(m)
        if (SharedLocation.granted && SharedLocation.position == null) m.requestLocation()
    }
    return LocationState(SharedLocation.position, SharedLocation.granted) {
        IosLocation.manager.requestWhenInUseAuthorization()
    }
}

// ---------------------------------------------------------------- sharing

private fun topController(): UIViewController? {
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (vc?.presentedViewController != null) vc = vc.presentedViewController
    return vc
}

@Composable
actual fun rememberShare(): (String) -> Unit = remember {
    { text: String ->
        val top = topController()
        if (top != null) {
            val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
            sheet.popoverPresentationController?.sourceView = top.view
            top.presentViewController(sheet, animated = true, completion = null)
        }
    }
}

/** iOS has no system back button; screens show their own back arrow. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {}

// ---------------------------------------------------------------- photo picker

private const val FULL_SIDE = 1440.0
private const val THUMB_SIDE = 480.0

/** Redraws the image upright (drawing applies its EXIF orientation), scaled to fit [maxSide]. */
@OptIn(ExperimentalForeignApi::class)
private fun UIImage.redrawn(maxSide: Double): Triple<UIImage, Double, Double>? {
    val (w0, h0) = size.useContents { width to height }
    if (w0 <= 0.0 || h0 <= 0.0) return null
    val k = minOf(1.0, maxSide / maxOf(w0, h0))
    val w = floor(w0 * k).coerceAtLeast(1.0)
    val h = floor(h0 * k).coerceAtLeast(1.0)
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(w, h), true, 1.0)
    drawInRect(CGRectMake(0.0, 0.0, w, h))
    val out = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return out?.let { Triple(it, w, h) }
}

/**
 * Upright JPEG fitting [maxSide] and at most [MAX_PHOTO_BYTES]: lowers the
 * quality first, then the size. Returns the bytes and the pixel size.
 */
private fun UIImage.jpeg(maxSide: Double, quality: Int): Triple<ByteArray, Int, Int>? {
    var side = maxSide
    repeat(8) {
        val (img, w, h) = redrawn(side) ?: return null
        for (q in qualitiesFrom(quality)) {
            val data = UIImageJPEGRepresentation(img, q / 100.0)?.toByteArray() ?: return null
            if (data.size <= MAX_PHOTO_BYTES) return Triple(data, w.toInt(), h.toInt())
        }
        side = maxOf(w, h) * 0.8
    }
    return null
}

private fun prepare(image: UIImage): PickedPhoto? {
    val full = image.jpeg(FULL_SIDE, 85) ?: return null
    val thumb = image.jpeg(THUMB_SIDE, 78) ?: return null
    return PickedPhoto(full.first, thumb.first, full.second, full.third)
}

private class PickerDelegate(private val onResult: (List<PickedPhoto>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, null)
        val results = didFinishPicking.filterIsInstance<PHPickerResult>()
        if (results.isEmpty()) {
            onResult(emptyList())
            return
        }
        val out = arrayOfNulls<PickedPhoto>(results.size)
        var pending = results.size
        results.forEachIndexed { i, result ->
            // "public.image" accepts HEIC too; prepare() re-encodes to JPEG.
            result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                val photo = data?.let { UIImage.imageWithData(it) }?.let { prepare(it) }
                // Collect on the main queue only, in the order the photos were picked.
                dispatch_async(dispatch_get_main_queue()) {
                    out[i] = photo
                    pending -= 1
                    if (pending == 0) onResult(out.filterNotNull())
                }
            }
        }
    }
}

@Composable
actual fun rememberPhotoPicker(max: Int, onResult: (List<PickedPhoto>) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onResult)
    val limit = rememberUpdatedState(max)
    val delegate = remember { PickerDelegate { latest.value(it) } }   // the picker holds it weakly
    return remember {
        {
            val config = PHPickerConfiguration()
            config.filter = PHPickerFilter.imagesFilter
            config.selectionLimit = limit.value.coerceAtLeast(1).toLong()
            val picker = PHPickerViewController(configuration = config)
            picker.delegate = delegate
            topController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

// Background alerts on iOS need native notification + background-fetch code;
// not built yet, so the setting is hidden there.
actual val notificationsSupported: Boolean = false

@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit = { onResult(false) }

// usePlatformInsets and scrimColor are still marked experimental in Compose Multiplatform.
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun immersiveDialogProperties() = androidx.compose.ui.window.DialogProperties(
    usePlatformDefaultWidth = false,
    usePlatformInsets = false,
    scrimColor = androidx.compose.ui.graphics.Color.Black,
)

@Composable
actual fun DarkSystemBars() {}
