@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhatuf.lhgo.platform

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

private class PickerDelegate(private val onResult: (ByteArray?) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, null)
        val result = didFinishPicking.firstOrNull() as? PHPickerResult
        if (result == null) {
            onResult(null)
            return
        }
        // "public.image" accepts HEIC too; re-encode to JPEG for the upload.
        result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
            val jpeg = data?.let { UIImage.imageWithData(it) }?.let { UIImageJPEGRepresentation(it, 0.7) }
            val bytes = jpeg?.toByteArray()
            dispatch_async(dispatch_get_main_queue()) { onResult(bytes) }
        }
    }
}

@Composable
actual fun rememberImagePicker(onResult: (ByteArray?) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onResult)
    val delegate = remember { PickerDelegate { latest.value(it) } }   // the picker holds it weakly
    return remember {
        {
            val config = PHPickerConfiguration()
            config.filter = PHPickerFilter.imagesFilter
            config.selectionLimit = 1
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
