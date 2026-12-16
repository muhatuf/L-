package io.github.muhatuf.lhgo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.Sea
import io.github.muhatuf.lhgo.data.Tide
import io.github.muhatuf.lhgo.data.TideEvent
import io.github.muhatuf.lhgo.data.Weather
import io.github.muhatuf.lhgo.data.WeatherNow
import io.github.muhatuf.lhgo.ui.postcard.cardFacts
import io.github.muhatuf.lhgo.ui.postcard.cardSize
import io.github.muhatuf.lhgo.ui.postcard.clampPan
import io.github.muhatuf.lhgo.ui.postcard.coverRect
import io.github.muhatuf.lhgo.ui.postcard.firstSentence
import io.github.muhatuf.lhgo.ui.postcard.postmarkLines
import io.github.muhatuf.lhgo.ui.postcard.printDate
import io.github.muhatuf.lhgo.ui.postcard.stampDate
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** Postcards and Then & Now: what the postmark says, and how photos fill their frames. */
class PostcardTest {
    private val day = LocalDate(2026, 12, 12)
    private val now = Instant.parse("2026-12-12T10:00:00Z")

    @Test fun postmarkTellsTheWeatherTheSeaAndTheNextHighTide() {
        val pulse = Pulse(
            generatedAt = "2026-12-12T09:30:00Z",
            weather = Weather(now = WeatherNow(temp = 9.6)),
            sea = Sea(waterTemp = 11.2, tide = Tide(next = listOf(
                TideEvent("2026-12-12T09:00:00Z", "high"),   // already past
                TideEvent("2026-12-12T11:40:00Z", "low"),
                TideEvent("2026-12-12T13:32:00Z", "high"),   // 14:32 in Le Havre
            ))),
        )
        val facts = cardFacts(pulse, day, now)
        assertEquals(listOf("10°C · MER 11°C", "PLEINE MER 14H32"), postmarkLines(facts, fr = true))
        assertEquals(listOf("10°C · SEA 11°C", "HIGH TIDE 14:32"), postmarkLines(facts, fr = false))
    }

    @Test fun oldWeatherStaysOffThePostmark() {
        val pulse = Pulse(generatedAt = "2026-12-12T03:00:00Z", weather = Weather(now = WeatherNow(temp = 4.0)), sea = Sea(waterTemp = 10.0))
        val facts = cardFacts(pulse, day, now)
        assertNull(facts.temp)
        assertNull(facts.sea)
        assertEquals(emptyList(), postmarkLines(facts, fr = true))
        // Fetched by the phone a moment ago, it goes on.
        assertEquals(4, cardFacts(pulse.copy(weatherAt = "2026-12-12T09:55:00Z"), day, now).temp)
    }

    @Test fun withNothingKnownTheCardStillHasItsDay() {
        val facts = cardFacts(null, day, now)
        assertEquals(day, facts.date)
        assertEquals(emptyList(), postmarkLines(facts, fr = false))
        assertEquals("12·12·26", stampDate(day))
        assertEquals("12·12·2026", printDate(day))
    }

    @Test fun aPhotoCoversItsFrameWhereverItIsMoved() {
        val frame = Rect(0f, 0f, 300f, 200f)
        val tall = coverRect(1000, 2000, frame)          // as wide as the frame, centred
        assertEquals(300f, tall.width, .01f)
        assertEquals(600f, tall.height, .01f)
        assertEquals(-200f, tall.top, .01f)
        assertEquals(0f, coverRect(1000, 2000, frame, pan = Offset(0f, 5f)).top, .01f)   // stops at the edge
        val pan = clampPan(1000, 2000, 300f, 200f, 1f, Offset(.5f, 5f))
        assertEquals(0f, pan.x, .001f)                    // no room sideways
        assertEquals(1f, pan.y, .001f)                    // a frame's height up or down
        val zoomed = clampPan(1000, 2000, 300f, 200f, 2f, Offset(3f, -9f))
        assertEquals(.5f, zoomed.x, .001f)
        assertEquals(-2.5f, zoomed.y, .001f)
    }

    @Test fun theSharedPictureSaysWhatTheOldOneShows() {
        assertEquals("L'ancien hôtel de ville et son jardin.",
            firstSentence("L'ancien hôtel de ville et son jardin. Construit en 1857, il a été détruit en 1944."))
        assertEquals("Le port", firstSentence("Le port"))
    }

    @Test fun theCardTakesThePhotosShape() {
        assertEquals(IntSize(1080, 1620), cardSize(portrait = true))
        assertEquals(IntSize(1620, 1080), cardSize(portrait = false))
    }
}
