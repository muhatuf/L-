@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhatuf.lhgo.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionModeSpokenAudio
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.AVSpeechUtteranceDefaultSpeechRate
import platform.AVFAudio.setActive
import platform.CoreLocation.kCLDistanceFilterNone
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.CoreLocation.kCLLocationAccuracyHundredMeters
import platform.UIKit.UIApplication
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Tells the narrator when each sentence starts and ends. */
private class SpeechListener(
    private val started: (AVSpeechUtterance) -> Unit,
    private val finished: (AVSpeechUtterance) -> Unit,
) : NSObject(), AVSpeechSynthesizerDelegateProtocol {
    @ObjCSignatureOverride
    override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didStartSpeechUtterance: AVSpeechUtterance) {
        dispatch_async(dispatch_get_main_queue()) { started(didStartSpeechUtterance) }
    }

    @ObjCSignatureOverride
    override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didFinishSpeechUtterance: AVSpeechUtterance) {
        dispatch_async(dispatch_get_main_queue()) { finished(didFinishSpeechUtterance) }
    }
}

/**
 * The iPhone's speech synthesizer. Each sentence is its own utterance, all
 * queued at once; the delegate says which one is being read. Utterances of a
 * story that was stopped are no longer in [utterances], so their late
 * callbacks are ignored.
 */
private class IosNarrator : Narrator {
    override var sentence by mutableIntStateOf(-1)
        private set
    override var speaking by mutableStateOf(false)
        private set

    private val synth = AVSpeechSynthesizer()
    private var utterances: List<AVSpeechUtterance> = emptyList()
    private var first = 0
    private var onDone: () -> Unit = {}

    // The synthesizer holds its delegate weakly: this property keeps it alive.
    private val listener = SpeechListener(
        started = { u ->
            val i = utterances.indexOfFirst { it === u }
            if (i >= 0) { sentence = first + i; speaking = true }
        },
        finished = { u -> if (utterances.isNotEmpty() && utterances.last() === u) finish() },
    )

    init {
        synth.delegate = listener
    }

    /**
     * The best voice for the language: from France (or Britain) first, then a
     * "premium" or "enhanced" one if the person downloaded it. The novelty voices are left out.
     */
    private fun voiceFor(french: Boolean): AVSpeechSynthesisVoice? {
        val language = if (french) "fr" else "en"
        val region = if (french) "fr-FR" else "en-GB"
        val voices = AVSpeechSynthesisVoice.speechVoices().mapNotNull { it as? AVSpeechSynthesisVoice }
            .filter { v ->
                val id = v.identifier.orEmpty()
                v.language.orEmpty().startsWith(language) && "speech.synthesis" !in id && "eloquence" !in id
            }
        return voices.maxByOrNull { v ->
            val id = v.identifier.orEmpty()
            (if (v.language == region) 3 else 0) + when {
                "premium" in id -> 2
                "enhanced" in id -> 1
                else -> 0
            }
        } ?: AVSpeechSynthesisVoice.voiceWithLanguage(region)
    }

    override fun hasVoice(french: Boolean): Boolean = voiceFor(french) != null

    override fun speak(sentences: List<String>, french: Boolean, from: Int, onDone: () -> Unit) {
        stop()
        if (from !in sentences.indices) return
        val voice = voiceFor(french)
        this.onDone = onDone
        first = from
        sentence = from
        utterances = sentences.drop(from).map { s ->
            AVSpeechUtterance(string = s).apply {
                this.voice = voice
                rate = AVSpeechUtteranceDefaultSpeechRate
                postUtteranceDelay = 0.15
            }
        }
        // Plays with the ringer switch on silent (the person asked to listen),
        // and lowers music or a podcast meanwhile instead of stopping it.
        val session = AVAudioSession.sharedInstance()
        session.setCategory(
            category = AVAudioSessionCategoryPlayback,
            mode = AVAudioSessionModeSpokenAudio,
            options = AVAudioSessionCategoryOptionDuckOthers,
            error = null,
        )
        session.setActive(true, error = null)
        speaking = true
        utterances.forEach { synth.speakUtterance(it) }
    }

    override fun stop() {
        val wasOn = utterances.isNotEmpty()
        utterances = emptyList()
        speaking = false
        synth.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
        if (wasOn) letOthersPlay()
    }

    private fun finish() {
        utterances = emptyList()
        speaking = false
        letOthersPlay()
        onDone()
    }

    /** Gives the sound back: music lowered meanwhile comes back up. */
    private fun letOthersPlay() {
        AVAudioSession.sharedInstance().setActive(
            active = false,
            withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
            error = null,
        )
    }
}

@Composable
actual fun rememberNarrator(): Narrator {
    val narrator = remember { IosNarrator() }
    DisposableEffect(narrator) { onDispose { narrator.stop() } }
    return narrator
}

@Composable
actual fun KeepScreenOn() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

@Composable
actual fun LiveLocation() {
    val granted = SharedLocation.granted
    DisposableEffect(granted) {
        if (!granted) return@DisposableEffect onDispose {}
        val m = IosLocation.manager
        m.desiredAccuracy = kCLLocationAccuracyBest
        m.distanceFilter = 3.0
        m.startUpdatingLocation()
        onDispose {
            m.stopUpdatingLocation()
            m.desiredAccuracy = kCLLocationAccuracyHundredMeters
            m.distanceFilter = kCLDistanceFilterNone
        }
    }
}
