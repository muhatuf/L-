package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.util.cityName
import io.github.muhatuf.lhgo.util.formatDistance
import io.github.muhatuf.lhgo.util.webImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    @Test
    fun distancesNeverRoundToAThousandMetres() {
        assertEquals("990 m", formatDistance(994.0))
        assertEquals("1,0 km", formatDistance(996.0))
        assertEquals("1,2 km", formatDistance(1_240.0))
        assertEquals("10 km", formatDistance(9_960.0))
    }

    @Test
    fun placeholderPicturesAreNoPictures() {
        assertNull(webImage("data:image/svg+xml,%3Csvg%20xmlns='http://www.w3.org/2000/svg'%20viewBox='0%200%200%200'%3E%3C/svg%3E"))
        assertNull(webImage(""))
        assertNull(webImage(null))
        assertEquals("https://cdt61.media.tourinsoft.eu/upload/a.jpg?width=550",
            webImage(" https://cdt61.media.tourinsoft.eu/upload/a.jpg?width=550 "))
    }
}
