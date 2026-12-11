package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.ui.map.styleFingerprint
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The offline map is made again when the addresses its tiles come from change. */
class OfflineFingerprintTest {
    private val style = """{"version":8,"sprite":"https://x/sprites/ofm_f384/ofm","glyphs":"https://x/fonts/{fontstack}/{range}.pbf",
        "sources":{"openmaptiles":{"type":"vector","url":"https://x/planet"},"ne":{"type":"raster","tiles":["https://x/ne/{z}/{x}/{y}.png"]}},"layers":[]}"""
    private var planet = """{"tilejson":"3.0.0","tiles":["https://x/planet/20261122_124456_pt/{z}/{x}/{y}.pbf"]}"""

    private fun web(url: String): String? = when (url) {
        "https://x/style" -> style
        "https://x/planet" -> planet
        else -> null
    }

    @Test fun followsTheTileAddresses() = runBlocking {
        val before = styleFingerprint("https://x/style") { web(it) }
        assertNotNull(before)
        assertTrue("20261122_124456_pt" in before && "ne/{z}" in before && "ofm_f384" in before, before)
        assertEquals(before, styleFingerprint("https://x/style") { web(it) })
        planet = planet.replace("20261122_124456_pt", "20261206_101010_pt")
        assertNotEquals(before, styleFingerprint("https://x/style") { web(it) })
    }

    @Test fun saysNothingWhenItCannotLook() = runBlocking {
        assertNull(styleFingerprint("https://x/style") { if (it.endsWith("planet")) null else web(it) })
        assertNull(styleFingerprint("https://x/style") { null })
        assertNull(styleFingerprint("https://x/style") { "<html>captive portal</html>" })
    }
}
