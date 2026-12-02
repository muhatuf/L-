package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.util.cityName
import kotlin.test.Test
import kotlin.test.assertEquals

class CityNameTest {
    @Test
    fun formatsShoutedFrenchPlaceNames() {
        assertEquals("Le Havre", cityName("LE HAVRE"))
        assertEquals("Sainte-Adresse", cityName("SAINTE-ADRESSE"))
        assertEquals("Gonfreville-l'Orcher", cityName("GONFREVILLE-L'ORCHER"))
        assertEquals("Saint-Jouin-Bruneval", cityName("SAINT-JOUIN-BRUNEVAL"))
        assertEquals("Octeville-sur-Mer", cityName("OCTEVILLE-SUR-MER"))
        assertEquals("Étretat", cityName("ÉTRETAT"))
        assertEquals("Le Havre", cityName("Le Havre"))   // already fine: untouched
        assertEquals("", cityName(null))
    }
}
