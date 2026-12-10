package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Words
import io.github.muhatuf.lhgo.data.parseTours
import io.github.muhatuf.lhgo.data.sentences
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The stories shipped in the app: complete, in both languages, and easy for a voice to read. */
class ToursFileTest {
    private val tours = parseTours(File("src/commonMain/composeResources/files/tours.json").readText())

    private fun texts(): List<Pair<String, Words>> = tours.values.flatMap { t ->
        listOf("${t.trail} intro" to t.intro, "${t.trail} outro" to t.outro) + t.stops.map { (k, v) -> "${t.trail}:$k" to v }
    }

    @Test fun bothWalksAreToldStopByStop() {
        assertEquals(setOf(1, 3), tours.keys)
        assertEquals((1..15).map(Int::toString).toSet(), tours.getValue(1).stops.keys)
        // The seafront walk has no step 14 in the City's data.
        assertEquals(((1..13) + 15).map(Int::toString).toSet(), tours.getValue(3).stops.keys)
    }

    @Test fun everyTextIsInFrenchAndEnglish() {
        for ((where, w) in texts()) assertTrue(w.fr.isNotBlank() && w.en.isNotBlank(), where)
    }

    @Test fun nothingAVoiceWouldMisread() {
        // Roman numerals (XIXe, Ier), abbreviations, digits grouped by spaces, markup.
        val bad = Regex("""\b[IVX]+(e|er|ème)\b|\bSt\.|\bBd\b|\d[   ]\d{3}\b|[<>*_#\[\]]""")
        for ((where, w) in texts()) for (text in listOf(w.fr, w.en)) {
            assertNull(bad.find(text)?.value, where)
            assertTrue(sentences(text).all { it.length < 400 }, "$where: a sentence too long to follow")
        }
    }
}
