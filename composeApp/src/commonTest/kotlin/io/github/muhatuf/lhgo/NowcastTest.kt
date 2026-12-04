package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.RainOutlook
import io.github.muhatuf.lhgo.data.RainSlot
import io.github.muhatuf.lhgo.data.parseRain
import io.github.muhatuf.lhgo.data.planNotices
import io.github.muhatuf.lhgo.data.rainLine
import io.github.muhatuf.lhgo.data.rainNotice
import io.github.muhatuf.lhgo.data.rainOutlook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class NowcastTest {
    // 14:00 in Paris (13:00 GMT) on a winter day.
    private val t0 = Instant.parse("2026-12-04T13:00:00Z")

    /** Quarter hours from 13:00 GMT holding [mm]. */
    private fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> RainSlot(t0 + (15 * i).minutes, v) }

    @Test fun dryWhenNothingFalls() {
        assertEquals(RainOutlook.Dry, rainOutlook(slots(0.0, 0.0, 0.05, 0.0, 0.0, 0.0, 0.0, 0.0), t0 + 7.minutes))
    }

    @Test fun rainStartingLater() {
        val o = rainOutlook(slots(0.0, 0.0, 0.3, 0.8, 0.2, 0.0, 0.0, 0.0), t0 + 7.minutes)
        assertEquals(RainOutlook.Starts(t0 + 30.minutes, 0.8), o)
        assertEquals("Pluie dans 25 min", rainLine(o!!, t0 + 7.minutes, fr = true))
        assertEquals("Rain in 25 min", rainLine(o, t0 + 7.minutes, fr = false))
        // Times are shown in Paris time: 14:30 GMT is 15:30 in December.
        assertEquals("Pluie faible vers 15:30",
            rainLine(RainOutlook.Starts(t0 + 90.minutes, 0.2), t0, fr = true))
    }

    @Test fun rainStoppingAfterADryHalfHour() {
        // A one-quarter gap is not the end; two dry quarters are.
        val o = rainOutlook(slots(1.0, 0.4, 0.0, 0.3, 0.0, 0.0, 0.0, 0.0), t0 + 3.minutes)
        assertEquals(RainOutlook.Stops(t0 + 60.minutes, 1.0), o)
        assertEquals("Fin de la pluie dans 55 min", rainLine(o!!, t0 + 3.minutes, fr = true))
        assertEquals("Pluie jusque vers 15:30",
            rainLine(RainOutlook.Stops(t0 + 90.minutes, 1.0), t0, fr = true))
    }

    @Test fun rainAllAlong() {
        val o = rainOutlook(slots(2.5, 2.1, 1.0, 0.5, 0.4, 0.3, 0.2, 0.2), t0)
        assertIs<RainOutlook.Lasts>(o)
        assertEquals("Forte pluie pendant encore 2 heures au moins", rainLine(o, t0, fr = true))
    }

    @Test fun nothingSaidWithoutEnoughForecast() {
        assertNull(rainOutlook(slots(0.0, 0.0, 0.0), t0))
        // An old forecast whose quarters have all gone by says nothing either.
        assertNull(rainOutlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), t0 + 180.minutes))
    }

    @Test fun parsesOpenMeteoQuarterHours() {
        // Each value is the rain of the quarter hour before its (GMT) time.
        val json = """{"minutely_15":{"time":["2026-12-04T13:15","2026-12-04T13:30"],"precipitation":[0.0,0.7]}}"""
        assertEquals(listOf(RainSlot(t0, 0.0), RainSlot(t0 + 15.minutes, 0.7)), parseRain(json))
    }

    @Test fun notifiesRealRainSoonOnly() {
        val soon = RainOutlook.Starts(t0 + 20.minutes, 0.9)
        val n = rainNotice(soon, t0, fr = true)!!
        assertEquals("🌧 Pluie dans 20 min", n.title)
        assertEquals("Vers 14:20 au Havre : prenez un parapluie.", n.body)
        assertEquals("rain:2026-12-04:4", n.key)
        // Drizzle, rain still an hour away, or the middle of the night: no buzz.
        assertNull(rainNotice(RainOutlook.Starts(t0 + 20.minutes, 0.2), t0, fr = true))
        assertNull(rainNotice(RainOutlook.Starts(t0 + 60.minutes, 0.9), t0, fr = true))
        val night = Instant.parse("2026-12-04T02:00:00Z")
        assertNull(rainNotice(RainOutlook.Starts(night + 20.minutes, 0.9), night, fr = true))
        // Once sent, the same three hours stay quiet.
        assertEquals(emptyList(),
            planNotices(true, null, emptySet(), emptyList(), 14, "2026-12-04", setOf(n.key), rainSoon = n))
        assertEquals(listOf(n.key),
            planNotices(true, null, emptySet(), emptyList(), 14, "2026-12-04", emptySet(), rainSoon = n).map { it.key })
    }
}
