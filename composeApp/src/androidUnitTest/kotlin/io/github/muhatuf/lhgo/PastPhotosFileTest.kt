package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.at
import io.github.muhatuf.lhgo.data.parsePast
import io.github.muhatuf.lhgo.data.parseTours
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The old pictures shipped with the tours: each one there, placed on a real stop, told in both languages and free to use. */
class PastPhotosFileTest {
    private val dir = File("src/commonMain/composeResources/files")
    private val photos = parsePast(File(dir, "past.json").readText())
    private val tours = parseTours(File(dir, "tours.json").readText())

    @Test fun everyPictureIsInTheAppAndNothingElse() {
        assertTrue(photos.size >= 15, "only ${photos.size} pictures")
        val files = File(dir, "past").list().orEmpty().toSet()
        assertEquals(photos.map { it.file }.toSet(), files)
        for (p in photos) {
            val f = File(dir, "past/${p.file}")
            assertTrue(f.length() in 20_000..400_000, "${p.file}: ${f.length()} bytes")
            val image = assertNotNull(ImageIO.read(f), p.file)
            assertEquals(p.w to p.h, image.width to image.height, p.file)
        }
    }

    @Test fun eachIsOnAStopOfATour() {
        for (p in photos) assertNotNull(tours[p.trail]?.stops?.get(p.step.toString()), "${p.file}: no stop ${p.trail}-${p.step}")
        assertEquals(photos.size, photos.map { it.trail to it.step }.toSet().size, "two pictures for one stop")
        val first = photos.first()
        assertEquals(first, photos.at(first.trail, first.step))
        assertNull(photos.at(first.trail, null))
    }

    @Test fun eachIsToldInFrenchAndEnglish() {
        for (p in photos) for (w in listOf(p.date, p.caption, p.credit)) {
            assertTrue(w.fr.isNotBlank() && w.en.isNotBlank(), p.file)
        }
    }

    @Test fun eachIsFreeToUseAndCredited() {
        for (p in photos) {
            assertTrue(p.source.startsWith("https://commons.wikimedia.org/wiki/File:"), p.file)
            when (p.licence) {
                "PD" -> assertNull(p.licenceUrl, p.file)
                "CC BY-SA 4.0" -> assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", p.licenceUrl, p.file)
                else -> error("${p.file}: licence ${p.licence}")
            }
        }
    }
}
