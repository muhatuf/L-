package io.github.muhatuf.lhgo.platform

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import java.util.Locale

/**
 * Android's text-to-speech. Each sentence is queued as its own utterance
 * ("generation:index"), so the screen can follow along and a pause can resume
 * at the sentence it stopped in. Callbacks from an older generation (a story
 * that was stopped or replaced) are ignored.
 */
private class AndroidNarrator(context: Context) : Narrator {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    // Music or a podcast playing meanwhile is lowered while the guide talks, not stopped.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    override var sentence by mutableIntStateOf(-1)
        private set
    override var speaking by mutableStateOf(false)
        private set

    /** Whether the speech engine started; null while it starts. */
    private var ready by mutableStateOf<Boolean?>(null)
    private var generation = 0
    private var last = -1
    private var onDone: () -> Unit = {}
    /** A story asked for before the engine was ready. */
    private var waiting: (() -> Unit)? = null

    private val tts = TextToSpeech(context.applicationContext, ::started)

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                main.post { indexOf(utteranceId)?.let { sentence = it; speaking = true } }
            }

            override fun onDone(utteranceId: String?) {
                main.post { if (indexOf(utteranceId) == last) finish(completed = true) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                // Stop rather than skip on: the next story would most likely fail the same way.
                main.post { if (indexOf(utteranceId) != null) finish(completed = false) }
            }
        })
    }

    private fun started(status: Int) {
        // Posted: on a phone with no speech engine this runs inside the constructor.
        main.post {
            ready = status == TextToSpeech.SUCCESS
            if (ready == true) {
                tts.setAudioAttributes(attributes)
                waiting?.invoke()
            }
            waiting = null
        }
    }

    /** The sentence an utterance id stands for, if it belongs to the story being read. */
    private fun indexOf(id: String?): Int? {
        val parts = id?.split(':')?.takeIf { it.size == 2 } ?: return null
        return parts[1].toIntOrNull()?.takeIf { parts[0] == generation.toString() }
    }

    private fun locale(french: Boolean): Locale = if (french) Locale.FRANCE else Locale.UK

    /** The best installed voice for the language: from France (or Britain) first, then the best quality. */
    private fun voiceFor(french: Boolean): Voice? = runCatching {
        val language = if (french) "fra" else "eng"
        val country = if (french) "FRA" else "GBR"
        tts.voices.orEmpty()
            .filter { v ->
                runCatching { v.locale.isO3Language }.getOrNull() == language &&
                    !v.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
            }
            .maxWithOrNull(compareBy<Voice>(
                { runCatching { it.locale.isO3Country }.getOrNull() == country },
                { it.quality },
                { -it.latency },
            ))
    }.getOrNull()

    override fun hasVoice(french: Boolean): Boolean? = when (ready) {
        null -> null
        false -> false
        true -> voiceFor(french) != null ||
            runCatching { tts.isLanguageAvailable(locale(french)) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
    }

    override fun speak(sentences: List<String>, french: Boolean, from: Int, onDone: () -> Unit) {
        stop()
        if (from !in sentences.indices) return
        val gen = generation
        sentence = from
        val read = read@{
            if (gen != generation) return@read      // stopped before the engine was ready
            val voice = voiceFor(french)
            if (voice != null) tts.setVoice(voice) else tts.setLanguage(locale(french))
            this.onDone = onDone
            last = sentences.lastIndex
            audio.requestAudioFocus(focus)
            speaking = true
            for (i in from..sentences.lastIndex) {
                tts.speak(sentences[i], if (i == from) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$gen:$i")
            }
        }
        when (ready) {
            true -> read()
            null -> waiting = read
            false -> Unit                           // no speech engine: the screen says so
        }
    }

    override fun stop() {
        generation++
        waiting = null
        if (ready == true) runCatching { tts.stop() }
        if (speaking) audio.abandonAudioFocusRequest(focus)
        speaking = false
    }

    private fun finish(completed: Boolean) {
        generation++
        speaking = false
        audio.abandonAudioFocusRequest(focus)
        if (completed) onDone()
    }

    fun release() {
        stop()
        runCatching { tts.shutdown() }
    }
}

@Composable
actual fun rememberNarrator(): Narrator {
    val context = LocalContext.current
    val narrator = remember { AndroidNarrator(context) }
    DisposableEffect(narrator) { onDispose { narrator.release() } }
    return narrator
}

@Composable
actual fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@SuppressLint("MissingPermission")
@Composable
actual fun LiveLocation() {
    val context = LocalContext.current
    val granted = SharedLocation.granted
    DisposableEffect(granted) {
        if (!granted || !hasPermission(context)) return@DisposableEffect onDispose {}
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var lastGps = 0L
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val gps = location.provider == LocationManager.GPS_PROVIDER
                if (gps) lastGps = SystemClock.elapsedRealtime()
                // While satellites answer, the coarser network fixes would only make the dot jump.
                else if (SystemClock.elapsedRealtime() - lastGps < 15_000) return
                if (location.hasAccuracy() && location.accuracy > 80f) return
                SharedLocation.position = LatLon(location.latitude, location.longitude)
            }

            // Before API 30 these are abstract.
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        val providers = lm.getProviders(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { it in providers }) {
            runCatching { lm.requestLocationUpdates(p, 2_000L, 2f, listener, Looper.getMainLooper()) }
        }
        onDispose { runCatching { lm.removeUpdates(listener) } }
    }
}
