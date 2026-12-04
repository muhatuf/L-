package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.Sea
import io.github.muhatuf.lhgo.data.Tide
import io.github.muhatuf.lhgo.data.TideCurve
import io.github.muhatuf.lhgo.data.TideEvent
import io.github.muhatuf.lhgo.data.findTides
import io.github.muhatuf.lhgo.data.highWaterStands
import io.github.muhatuf.lhgo.data.isoParis
import io.github.muhatuf.lhgo.data.levelAt
import io.github.muhatuf.lhgo.data.outlook
import io.github.muhatuf.lhgo.data.parseMarine
import io.github.muhatuf.lhgo.data.points
import io.github.muhatuf.lhgo.data.seaFresh
import io.github.muhatuf.lhgo.util.hhmm
import io.github.muhatuf.lhgo.util.parseInstant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tides worked out on the phone. Expected values come from find_tides() in pipeline/pulse.py. */
class TidesTest {
    private fun at(s: String) = parseInstant(s)!!

    // A clean 12-hour tide every 15 minutes: low −3 m at 00:30, high +2 m at 06:30, low again at 12:30.
    private val cosine = TideCurve(
        start = "2026-07-01T00:00+02:00", step = 15,
        levels = (0..52).map { i -> -0.5 - 2.5 * cos(2 * PI * (i - 2) / 48) },
    )

    @Test fun turnsMatchTheDataJob() {
        val turns = findTides(cosine.points())
        assertEquals(
            listOf(
                TideEvent("2026-07-01T00:30+02:00", "low", -3.0),
                TideEvent("2026-07-01T06:30+02:00", "high", 2.0),
                TideEvent("2026-07-01T12:30+02:00", "low", -3.0),
            ),
            turns,
        )
        // Open-Meteo's own levels around Friday morning's high water, refined between samples.
        val friday = TideCurve("2026-12-04T04:00+01:00", 15, listOf(
            0.44, 0.65, 0.82, 0.97, 1.12, 1.28, 1.44, 1.58, 1.7, 1.79, 1.87, 1.91,
            1.89, 1.81, 1.67, 1.5, 1.3, 1.07, 0.8, 0.52, 0.26, 0.02, -0.21, -0.44,
        ))
        assertEquals(listOf(TideEvent("2026-12-04T06:47+01:00", "high", 1.91)), findTides(friday.points()))
    }

    @Test fun twoHighsCloseTogetherCountAsOne() {
        // A double hump at the top of the tide: the higher one stands.
        val levels = listOf(0.0, 1.0, 1.6, 1.5, 1.55, 1.7, 1.2, 0.0, -1.0, -2.0, -1.0, 0.0)
        assertEquals(
            listOf(TideEvent("2026-12-04T04:43+01:00", "high", 1.72), TideEvent("2026-12-04T09:00+01:00", "low", -2.0)),
            findTides(TideCurve("2026-12-04T00:00+01:00", 60, levels).points()),
        )
    }

    @Test fun theSeaStaysHighForAboutTwoAndAHalfHours() {
        val pts = cosine.points()
        val stand = highWaterStands(pts, findTides(pts)).single()
        // Within a tenth of the 5 m range of the top: 05:16:22 to 07:43:37, as the data job's curve reads.
        assertEquals("05:16", stand.from!!.hhmm())
        assertEquals("07:43", stand.to!!.hhmm())
        assertEquals("2026-07-01T06:30+02:00", stand.high.time)
    }

    @Test fun aStandPastTheEndOfTheCurveIsLeftOpen() {
        val pts = cosine.points().take(29)   // stops at 07:00
        val stand = highWaterStands(pts, findTides(pts)).single()
        assertEquals("05:16", stand.from!!.hhmm())
        assertNull(stand.to)
    }

    @Test fun levelsAreReadBetweenSamples() {
        val pts = cosine.points()
        assertEquals(2.0, pts.levelAt(at("2026-07-01T06:30+02:00"))!!, 1e-9)
        val mid = pts.levelAt(at("2026-07-01T06:37:30+02:00"))!!
        assertTrue(abs(mid - (pts[26].level + pts[27].level) / 2) < 1e-9)
        assertNull(pts.levelAt(at("2026-06-30T23:00+02:00")))
        assertNull(pts.levelAt(at("2026-07-02T00:00+02:00")))
    }

    @Test fun openMeteoMarineIsReadWithItsOffset() {
        val json = """
            {"utc_offset_seconds":0,
             "current":{"wave_height":0.4,"wave_period":5.1,"sea_surface_temperature":10.2},
             "minutely_15":{"time":["2026-12-03T23:00","2026-12-03T23:15","2026-12-03T23:30","2026-12-03T23:45","2026-12-04T00:00"],
               "sea_level_height_msl":[1.0,1.5,1.7,1.5,null]}}
        """.trimIndent()
        val sea = parseMarine(json)
        assertEquals(0.4, sea.waves)
        assertEquals(10.2, sea.waterTemp)
        assertEquals("2026-12-04T00:00+01:00", sea.tide!!.curve!!.start)   // 23:00 GMT
        assertEquals(TideEvent("2026-12-04T00:30+01:00", "high", 1.7), sea.tide.next.single())
        // Asked in Paris time instead, the labels carry the offset the answer gives.
        val paris = parseMarine(json.replace("\"utc_offset_seconds\":0", "\"utc_offset_seconds\":3600"))
        assertEquals("2026-12-03T23:00+01:00", paris.tide!!.curve!!.start)
    }

    @Test fun publishedSeaIsUsedWhileRecentAndWithItsCurve() {
        val p = Pulse(generatedAt = "2026-12-03T09:55+01:00", sea = Sea(tide = Tide(curve = cosine)))
        assertTrue(p.seaFresh(at("2026-12-03T12:50+01:00")))
        assertFalse(p.seaFresh(at("2026-12-03T13:00+01:00")))
        assertFalse(p.copy(sea = Sea(tide = Tide())).seaFresh(at("2026-12-03T10:00+01:00")))   // published before curves
        assertFalse(p.copy(stale = listOf("sea")).seaFresh(at("2026-12-03T10:00+01:00")))
    }

    @Test fun theOutlookFollowsTheCurve() {
        val o = Tide(next = listOf(TideEvent("2026-07-01T06:31+02:00", "high", 2.0)), curve = cosine).outlook()
        assertEquals(3, o.turns.size)
        assertEquals("2026-07-01T06:30+02:00", o.stands.single().high.time)
        // No curve: the published turns, and no stand to show.
        val bare = Tide(next = listOf(TideEvent("2026-07-01T06:31+02:00", "high", 2.0))).outlook()
        assertEquals(1, bare.turns.size)
        assertTrue(bare.stands.isEmpty())
    }

    @Test fun timesAreWrittenInLeHavreTime() {
        assertEquals("2026-12-04T06:47+01:00", at("2026-12-04T05:47:59Z").isoParis())
        assertEquals("2026-07-01T06:30+02:00", at("2026-07-01T04:30Z").isoParis())
    }
}
