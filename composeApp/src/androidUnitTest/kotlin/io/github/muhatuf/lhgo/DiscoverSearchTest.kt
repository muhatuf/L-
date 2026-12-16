package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.GuidePlace
import io.github.muhatuf.lhgo.platform.LatLon
import io.github.muhatuf.lhgo.platform.LocationState
import io.github.muhatuf.lhgo.ui.discover.placeMatches
import io.github.muhatuf.lhgo.ui.discover.searchable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Finding a place in Discover however its name is typed. */
class DiscoverSearchTest {
    private val creperie = GuidePlace(name = "Crêperie L’Atelier", kind = "restaurant", address = "12 rue de Paris", cuisine = listOf("crepe"))

    @Test fun accentsCapitalsAndApostrophesDoNotMatter() {
        assertEquals("creperie l'atelier", searchable("  Crêperie   L’Atelier "))
        assertTrue(placeMatches(creperie, searchable("creperie"), fr = true))
        assertTrue(placeMatches(creperie, searchable("CRÊPERIE l'atelier"), fr = true))
        assertTrue(placeMatches(creperie, searchable("l'atel"), fr = false))
    }

    @Test fun theStreetFindsItToo() {
        assertTrue(placeMatches(creperie, searchable("rue de paris"), fr = true))
        assertFalse(placeMatches(creperie, searchable("rue de la république"), fr = true))
    }

    @Test fun farFromLeHavreDistancesStartAtTheTownHall() {
        assertEquals(LatLon(49.49, 0.12), LocationState(LatLon(49.49, 0.12), true) {}.position)     // in town
        assertEquals(LatLon(49.70, 0.20), LocationState(LatLon(49.70, 0.20), true) {}.position)     // Étretat way
        assertEquals(null, LocationState(LatLon(48.857, 2.352), true) {}.position)                 // Paris
        assertEquals(null, LocationState(LatLon(37.42, -122.08), true) {}.position)                // an emulator's default
    }
}
