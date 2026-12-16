@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhatuf.lhgo.platform

import kotlin.math.floor
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.CGRectMake
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import io.github.muhatuf.lhgo.data.CalendarEntry
import io.github.muhatuf.lhgo.util.PARIS
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlin.time.Instant
import platform.EventKit.EKAlarm
import platform.EventKit.EKEvent
import platform.EventKit.EKEventStore
import platform.EventKitUI.EKEventEditViewAction
import platform.EventKitUI.EKEventEditViewController
import platform.EventKitUI.EKEventEditViewDelegateProtocol
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIDevice
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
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
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.posix.memcpy
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter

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

// ---------------------------------------------------------------- network

/** The network in use, kept current by the system once first asked. Read and written on the main queue. */
private object NetPath {
    var known = false
    var unmetered = false
    private val monitor = nw_path_monitor_create()   // held here: a monitor nobody holds is let go

    init {
        val m = monitor
        nw_path_monitor_set_update_handler(m) { path ->
            val up = nw_path_get_status(path) == nw_path_status_satisfied
            // Expensive: mobile data, or Wi-Fi from a phone's hotspot. Constrained: Low Data Mode.
            unmetered = up && !nw_path_is_expensive(path) && !nw_path_is_constrained(path)
            known = true
        }
        nw_path_monitor_set_queue(m, dispatch_get_main_queue())
        nw_path_monitor_start(m)
    }

    fun touch() = Unit
}

actual suspend fun onUnmeteredNetwork(): Boolean {
    NetPath.touch()
    kotlinx.coroutines.withTimeoutOrNull(3_000) { while (!NetPath.known) kotlinx.coroutines.delay(100) }
    return NetPath.unmetered
}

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

internal object IosLocation {
    private val delegate = LocationDelegate()   // CLLocationManager holds its delegate weakly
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

@Composable
actual fun rememberShareImage(): (ByteArray, String) -> Unit = remember {
    { png: ByteArray, text: String ->
        val top = topController()
        val image = UIImage.imageWithData(png.toNSData())
        if (top != null) {
            val sheet = UIActivityViewController(activityItems = listOfNotNull(image, text), applicationActivities = null)
            sheet.popoverPresentationController?.sourceView = top.view
            top.presentViewController(sheet, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberShareJpegs(): (List<ByteArray>, String) -> Unit = remember {
    { jpegs: List<ByteArray>, text: String ->
        val top = topController()
        val images = jpegs.mapNotNull { UIImage.imageWithData(it.toNSData()) }
        if (top != null && images.isNotEmpty()) {
            val sheet = UIActivityViewController(activityItems = images + text, applicationActivities = null)
            sheet.popoverPresentationController?.sourceView = top.view
            top.presentViewController(sheet, animated = true, completion = null)
        }
    }
}

// ---------------------------------------------------------------- calendar

/**
 * From iOS 17 Apple's event editor runs outside the app and needs no calendar
 * permission at all; earlier versions would, so the button is hidden there.
 */
actual val calendarSupported: Boolean
    get() = (UIDevice.currentDevice.systemVersion.substringBefore('.').toIntOrNull() ?: 0) >= 17

private val eventStore by lazy { EKEventStore() }
private var editorDelegate: NSObject? = null   // kept alive while the editor is up

private class EditorDelegate : NSObject(), EKEventEditViewDelegateProtocol {
    override fun eventEditViewController(controller: EKEventEditViewController, didCompleteWithAction: EKEventEditViewAction) {
        controller.dismissViewControllerAnimated(true, completion = null)
        editorDelegate = null
    }
}

private fun Instant.toNSDate(): NSDate = NSDate.dateWithTimeIntervalSince1970(toEpochMilliseconds() / 1000.0)

@Composable
actual fun rememberAddToCalendar(): (CalendarEntry) -> Boolean = remember {
    { e: CalendarEntry ->
        val top = topController()
        if (top == null || !calendarSupported) false
        else {
            val event = EKEvent.eventWithEventStore(eventStore)
            event.title = e.title
            event.location = e.location
            event.notes = e.notes
            val start = e.start; val end = e.end; val first = e.firstDay; val last = e.lastDay
            if (start != null && end != null) {
                event.startDate = start.toNSDate()
                event.endDate = end.toNSDate()
                event.addAlarm(EKAlarm.alarmWithRelativeOffset(-3600.0))   // a reminder an hour before
            } else if (first != null && last != null) {
                event.allDay = true
                event.startDate = LocalDateTime(first, LocalTime(12, 0)).toInstant(PARIS).toNSDate()
                event.endDate = LocalDateTime(last, LocalTime(12, 0)).toInstant(PARIS).toNSDate()
            }
            val editor = EKEventEditViewController()
            editor.eventStore = eventStore
            editor.event = event
            val delegate = EditorDelegate()
            editorDelegate = delegate
            editor.editViewDelegate = delegate
            top.presentViewController(editor, animated = true, completion = null)
            true
        }
    }
}

actual fun ImageBitmap.encodePng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)

actual fun ImageBitmap.encodeJpeg(quality: Int): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, quality)?.bytes ?: ByteArray(0)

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

// ---------------------------------------------------------------- camera

private class CameraDelegate(private val onResult: (PickedPhoto?) -> Unit) : NSObject(),
    UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true, null)
        // Turning a full-size photo into a JPEG takes a moment: off the main thread, like the picker's.
        MainScope().launch { onResult(withContext(Dispatchers.Default) { image?.let { prepare(it) } }) }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, null)
        onResult(null)
    }
}

@Composable
actual fun rememberCamera(onResult: (PickedPhoto?) -> Unit): (() -> Unit)? {
    val latest = rememberUpdatedState(onResult)
    val delegate = remember { CameraDelegate { latest.value(it) } }   // the picker holds it weakly
    val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    if (!UIImagePickerController.isSourceTypeAvailable(camera)) return null
    return remember {
        {
            val picker = UIImagePickerController()
            picker.sourceType = camera
            picker.delegate = delegate
            topController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

// Alerts: iOS wakes the app for short background checks (see IosAlerts.kt and
// iOSApp.swift), which then post local notifications.
actual val notificationsSupported: Boolean = true

@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onResult)
    return remember {
        {
            // Asks once; after a refusal iOS answers false at once, and the card
            // then points to the phone settings.
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
            ) { granted, _ ->
                dispatch_async(dispatch_get_main_queue()) { latest.value(granted) }
            }
        }
    }
}

// usePlatformInsets and scrimColor are still marked experimental in Compose Multiplatform.
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun immersiveDialogProperties() = androidx.compose.ui.window.DialogProperties(
    usePlatformDefaultWidth = false,
    usePlatformInsets = false,
    scrimColor = androidx.compose.ui.graphics.Color.Black,
)

@Composable
actual fun DarkSystemBars() {}
