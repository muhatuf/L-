package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.Place
import io.github.muhatuf.lhgo.data.stopKey
import io.github.muhatuf.lhgo.data.tickStop
import io.github.muhatuf.lhgo.data.ticked
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrailProgressTest {
    private val stops = listOf("2:1", "2:2", "2:3")

    @Test fun badgeOnTheLastStopOnly() {
        var (v, done) = tickStop(emptySet(), "2:1", true, stops, hasBadge = false)
        assertFalse(done)
        v = tickStop(v, "2:3", true, stops, false).first
        // The order doesn't matter: the last stop ticked finishes the trail.
        val (all, finished) = tickStop(v, "2:2", true, stops, false)
        assertTrue(finished)
        assertEquals(3, ticked(stops, all))
    }

    @Test fun unTickingAndSecondWalksEarnNoNewBadge() {
        val (v, done) = tickStop(setOf("2:1", "2:2", "2:3"), "2:2", false, stops, hasBadge = true)
        assertFalse(done)
        assertEquals(setOf("2:1", "2:3"), v)
        // Walking it again with the badge already earned.
        assertFalse(tickStop(v, "2:2", true, stops, hasBadge = true).second)
    }

    @Test fun removedStopsDontCount() {
        assertEquals(1, ticked(stops, setOf("2:1", "2:9", "heritage-4")))
        assertFalse(tickStop(emptySet(), "x", true, emptyList(), false).second)
    }

    @Test fun keysUseTrailAndStep() {
        fun place(trail: Int?, step: String?) = Place(id = "heritage-7", cat = "heritage", extra = buildJsonObject {
            trail?.let { put("trail", JsonPrimitive(it)) }; step?.let { put("step", JsonPrimitive(it)) }
        })
        assertEquals("2:20", stopKey(place(2, "20")))
        assertEquals("1:1", stopKey(place(1, "01")))
        assertEquals("heritage-7", stopKey(place(1, null)))
    }
}
