package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Beach
import io.github.muhatuf.lhgo.data.Event
import io.github.muhatuf.lhgo.data.LiaAlert
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.data.planNotices
import kotlin.test.Test
import kotlin.test.assertEquals

class AlertsTest {
    private val pulse = Pulse(
        liaAlerts = listOf(
            LiaAlert(id = "a1", title = "Travaux", text = "Arrêt déplacé", routes = listOf("LIA-A")),
            LiaAlert(id = "a2", title = "Autre", routes = listOf("LIA-12")),
            LiaAlert(id = "a3", title = "Enquête"),
            LiaAlert(id = "a4", title = "Arrêt fermé", stops = listOf("S9")),
        ),
        beach = Beach(score = 9, reason = "perfect"),
    )
    private val ev = Event(id = "e1", title = "Concert", venue = "Le Tetris", timeStart = "20:30", dateStart = "d", dateEnd = "d")
    private val expo = Event(id = "x", title = "Expo", dateStart = "2026-09-12", dateEnd = "2026-12-31")

    @Test fun longExhibitionsOnlyOnTheirLastDay() {
        assertEquals(emptyList(), planNotices(true, null, emptySet(), listOf(expo), 17, "2026-12-02", emptySet()).map { it.key })
        val last = planNotices(true, null, emptySet(), listOf(expo), 17, "2026-12-31", emptySet())
        assertEquals(listOf("event:x:2026-12-31"), last.map { it.key })
        assertEquals(true, last[0].title.contains("Dernier jour"))
    }

    @Test fun onlyFavouriteLinesAndUnseen() {
        val n = planNotices(true, pulse, setOf("LIA-A"), emptyList(), hour = 8, date = "2026-12-02", seen = emptySet())
        assertEquals(listOf("lia:a1"), n.map { it.key })
        val byStop = planNotices(true, pulse, emptySet(), emptyList(), 8, "d", emptySet(), favouriteStops = setOf("S9"))
        assertEquals(listOf("lia:a4"), byStop.map { it.key })
        assertEquals(emptyList(), planNotices(true, pulse, setOf("LIA-A"), emptyList(), 8, "2026-12-02", setOf("lia:a1")).map { it.key })
    }

    @Test fun eventsAfternoonBeachDaytime() {
        val noon = planNotices(true, pulse, emptySet(), listOf(ev), hour = 12, date = "d", seen = emptySet()).map { it.key }
        assertEquals(listOf("beach:d"), noon)
        val five = planNotices(true, pulse, emptySet(), listOf(ev), hour = 17, date = "d", seen = emptySet()).map { it.key }
        assertEquals(listOf("event:e1:d"), five)
        assertEquals(emptyList(), planNotices(true, pulse, emptySet(), listOf(ev), hour = 23, date = "d", seen = emptySet()).map { it.key })
    }
}
