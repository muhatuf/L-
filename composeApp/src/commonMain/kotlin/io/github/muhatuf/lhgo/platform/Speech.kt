package io.github.muhatuf.lhgo.platform

import androidx.compose.runtime.Composable

/*
 * What the audio tours need from the phone: its own voice, a screen that
 * stays on, and a position that follows you. Implemented in androidMain / iosMain.
 */

/**
 * The phone's own voice (Android's text-to-speech, the iPhone's speech
 * synthesizer) reading a story aloud, one sentence at a time. It needs no
 * network: phones come with French and English voices.
 */
interface Narrator {
    /** The sentence being read: an index into the list last given to [speak], or -1. */
    val sentence: Int
    val speaking: Boolean

    /** Whether this phone has a voice for the language; null until it has said. */
    fun hasVoice(french: Boolean): Boolean?

    /** Reads [sentences] aloud from [from]; [onDone] runs after the last one (not after [stop]). */
    fun speak(sentences: List<String>, french: Boolean, from: Int = 0, onDone: () -> Unit = {})

    fun stop()
}

/** A narrator for the calling screen, silenced and released when the screen goes. */
@Composable
expect fun rememberNarrator(): Narrator

/** Keeps the screen awake while shown: an audio tour is walked phone in hand. */
@Composable
expect fun KeepScreenOn()

/**
 * While shown, follows the position closely (every few metres) instead of the
 * usual single fix, so a tour knows when you reach a stop. Needs the location
 * permission, already granted: it asks for nothing.
 */
@Composable
expect fun LiveLocation()
