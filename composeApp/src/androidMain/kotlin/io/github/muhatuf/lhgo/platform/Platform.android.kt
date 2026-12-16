package io.github.muhatuf.lhgo.platform

import kotlin.math.roundToInt
import androidx.compose.runtime.rememberUpdatedState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.media.ExifInterface
import android.graphics.Matrix
import android.graphics.ImageDecoder
import android.graphics.Canvas
import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import io.github.muhatuf.lhgo.data.CalendarEntry
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

object AndroidApp {
    lateinit var context: Context
}

actual suspend fun onUnmeteredNetwork(): Boolean = runCatching {
    val cm = AndroidApp.context.getSystemService(ConnectivityManager::class.java)
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}.getOrDefault(false)

actual fun createHttpClient(): HttpClient = HttpClient(OkHttp) {
    install(HttpTimeout) { requestTimeoutMillis = 25_000; connectTimeoutMillis = 10_000 }
    install(UserAgent) { agent = "LHGO/2.0 (Android)" }
}

actual object LocalStore {
    private fun file(name: String) = File(AndroidApp.context.filesDir, name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
    actual fun read(name: String): String? = runCatching { file(name).takeIf { it.exists() }?.readText() }.getOrNull()
    actual fun write(name: String, text: String) {
        runCatching {
            val f = file(name)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            tmp.renameTo(f)
        }
    }
}

actual fun directionsUrl(lat: Double, lon: Double): String =
    "https://www.google.com/maps/dir/?api=1&destination=$lat,$lon&travelmode=walking"

actual fun mapsSearchUrl(query: String): String =
    "https://www.google.com/maps/search/?api=1&query=${query.encodeURLParameter()}"

actual fun deviceLanguageIsFrench(): Boolean = Locale.getDefault().language == "fr"

internal fun hasPermission(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun fetchLocation(ctx: Context) {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = lm.getProviders(true)
    providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?.let { SharedLocation.position = LatLon(it.latitude, it.longitude) }

    val onFix: (Location?) -> Unit = { loc -> loc?.let { SharedLocation.position = LatLon(it.latitude, it.longitude) } }
    // Ask every available source; some devices (and emulators) only have one.
    for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { it in providers })
    if (Build.VERSION.SDK_INT >= 30) {
        runCatching { lm.getCurrentLocation(provider, null, ctx.mainExecutor) { onFix(it) } }
    } else {
        // All four callbacks are implemented: before API 30 the extra ones are abstract.
        @Suppress("DEPRECATION")
        runCatching {
            lm.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(location: Location) = onFix(location)
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }, Looper.getMainLooper())
        }
    }
}

@Composable
actual fun rememberLocationState(): LocationState {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        SharedLocation.granted = res.values.any { it }
        if (SharedLocation.granted) fetchLocation(ctx)
    }
    LaunchedEffect(Unit) {
        SharedLocation.granted = hasPermission(ctx)
        if (SharedLocation.granted && SharedLocation.position == null) fetchLocation(ctx)
    }
    return LocationState(SharedLocation.position, SharedLocation.granted) {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

@Composable
actual fun rememberShare(): (String) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) {
        { text: String ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            ctx.startActivity(Intent.createChooser(send, null))
        }
    }
}

@Composable
actual fun rememberShareImage(): (ByteArray, String) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) {
        { png: ByteArray, text: String ->
            // A file in the cache, handed out through the FileProvider declared in the manifest.
            val file = File(File(ctx.cacheDir, "shared").apply { mkdirs() }, "lhgo.png").apply { writeBytes(png) }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, text)
                clipData = ClipData.newRawUri(null, uri)   // the preview in the share sheet
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, null))
        }
    }
}

actual val calendarSupported: Boolean = true

/** The calendar app's "new event" screen, filled in. Needs no calendar permission. */
@Composable
actual fun rememberAddToCalendar(): (CalendarEntry) -> Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        { e: CalendarEntry ->
            val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, e.title)
                .putExtra(CalendarContract.Events.EVENT_LOCATION, e.location)
                .putExtra(CalendarContract.Events.DESCRIPTION, e.notes)
            val start = e.start; val end = e.end; val first = e.firstDay; val last = e.lastDay
            if (start != null && end != null) {
                i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toEpochMilliseconds())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toEpochMilliseconds())
            } else if (first != null && last != null) {
                // All-day events run from midnight UTC to midnight UTC after the last day.
                i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, first.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,
                        last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
            }
            runCatching { ctx.startActivity(i) }.isSuccess
        }
    }
}

actual fun ImageBitmap.encodePng(): ByteArray =
    ByteArrayOutputStream().use { out -> asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out); out.toByteArray() }

actual fun ImageBitmap.encodeJpeg(quality: Int): ByteArray =
    ByteArrayOutputStream().use { out -> asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, quality, out); out.toByteArray() }

@Composable
actual fun rememberShareJpegs(): (List<ByteArray>, String) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) {
        { jpegs: List<ByteArray>, text: String ->
            // New names each time, so no app shows a picture it kept from an earlier share.
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            dir.listFiles { f -> f.name.startsWith("LH-GO-") }?.forEach { it.delete() }
            val stamp = System.currentTimeMillis()
            val uris = jpegs.mapIndexed { i, bytes ->
                val file = File(dir, "LH-GO-$stamp-${i + 1}.jpg").apply { writeBytes(bytes) }
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            }
            if (uris.isNotEmpty()) {
                val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                send.type = "image/jpeg"
                send.putExtra(Intent.EXTRA_TEXT, text)
                send.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, null))
            }
        }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

@Composable
actual fun rememberPhotoPicker(max: Int, onResult: (List<PickedPhoto>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(onResult)
    val handle: (List<Uri>) -> Unit = { uris ->
        if (uris.isEmpty()) latest.value(emptyList())
        else scope.launch {
            val photos = withContext(Dispatchers.Default) {
                uris.take(max).mapNotNull { runCatching { preparePhoto(ctx, it) }.getOrNull() }
            }
            latest.value(photos)
        }
    }
    // Contracts are remembered: a new instance would re-register the launcher on every recomposition.
    val singleContract = remember { ActivityResultContracts.PickVisualMedia() }
    val multiContract = remember(max) { ActivityResultContracts.PickMultipleVisualMedia(max.coerceAtLeast(2)) }
    val single = rememberLauncherForActivityResult(singleContract) { handle(listOfNotNull(it)) }
    val multi = rememberLauncherForActivityResult(multiContract) { handle(it) }
    return remember(single, multi, max) {
        {
            val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            if (max <= 1) single.launch(request) else multi.launch(request)
        }
    }
}

/**
 * The camera app of the phone, writing its photo into a file of ours (handed
 * over through the FileProvider: no camera permission needed).
 */
@Composable
actual fun rememberCamera(onResult: (PickedPhoto?) -> Unit): (() -> Unit)? {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(onResult)
    val file = remember(ctx) { File(File(ctx.cacheDir, "camera").apply { mkdirs() }, "photo.jpg") }
    val uri = remember(file) { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file) }
    val contract = remember { ActivityResultContracts.TakePicture() }
    val launcher = rememberLauncherForActivityResult(contract) { taken ->
        if (!taken) latest.value(null)
        else scope.launch {
            val photo = withContext(Dispatchers.Default) { runCatching { preparePhoto(ctx, uri) }.getOrNull() }
            file.delete()
            latest.value(photo)
        }
    }
    val hasCamera = remember(ctx) { ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    if (!hasCamera) return null
    return remember(launcher) {
        {
            file.delete()
            if (runCatching { launcher.launch(uri) }.isFailure) latest.value(null)
        }
    }
}

private const val FULL_SIDE = 1440
private const val THUMB_SIDE = 480

/** Upright, downscaled JPEGs: big enough for a phone screen, kind to data plans. */
private fun preparePhoto(ctx: Context, uri: Uri): PickedPhoto? {
    val big = decodeUpright(ctx, uri, FULL_SIDE)?.scaledDown(FULL_SIDE) ?: return null
    val (full, fullBitmap) = big.toJpegThatFits(85)
    val (thumb, _) = big.scaledDown(THUMB_SIDE).toJpegThatFits(78)
    return PickedPhoto(full, thumb, fullBitmap.width, fullBitmap.height)
}

/** A JPEG of at most [MAX_PHOTO_BYTES]: lowers the quality first, then the size. Returns the bitmap it encoded too. */
private fun Bitmap.toJpegThatFits(quality: Int): Pair<ByteArray, Bitmap> {
    var img = this
    repeat(8) {
        for (q in qualitiesFrom(quality)) {
            val out = img.toJpeg(q)
            if (out.size <= MAX_PHOTO_BYTES) return out to img
        }
        img = img.scaledDown((maxOf(img.width, img.height) * 0.8).roundToInt().coerceAtLeast(1))
    }
    return img.toJpeg(55) to img
}

private fun decodeUpright(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
    val cr = ctx.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder applies the camera's EXIF rotation and decodes straight to a smaller size.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val k = maxSide.toDouble() / maxOf(w, h)
            if (k < 1.0) decoder.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val raw = cr.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val degrees = cr.openInputStream(uri)?.use {
        when (runCatching { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } ?: 0
    if (degrees == 0) return raw
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}

private fun Bitmap.scaledDown(maxSide: Int): Bitmap {
    val k = maxSide.toDouble() / maxOf(width, height)
    if (k >= 1.0) return this
    return Bitmap.createScaledBitmap(this, (width * k).roundToInt().coerceAtLeast(1), (height * k).roundToInt().coerceAtLeast(1), true)
}

private fun Bitmap.toJpeg(quality: Int): ByteArray {
    // JPEG has no transparency: flatten onto white rather than black.
    val src = if (!hasAlpha()) this else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(this@toJpeg, 0f, 0f, null) }
    }
    return ByteArrayOutputStream().also { src.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
}

actual val notificationsSupported: Boolean = true

@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return remember(launcher) {
        {
            // Before Android 13 posting needs no runtime permission.
            if (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) onResult(true)
            else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

actual fun immersiveDialogProperties() =
    androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

@Composable
actual fun DarkSystemBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
}
