package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.GtfsRt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VehiclePositionTest {
    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun decodesLiaVehiclesLikeGooglesBindings() {
        val got = GtfsRt.parseVehiclePositions(Base64.decode(VehicleFixture.FEED_B64))
        val exp = Json.parseToJsonElement(VehicleFixture.EXPECTED_JSON).jsonArray
        assertEquals(exp.size, got.size)
        exp.forEachIndexed { i, e ->
            val o = e.jsonObject
            assertEquals(o["route"]!!.jsonPrimitive.content, got[i].routeId)
            assertEquals(o["label"]!!.jsonPrimitive.content, got[i].label)
            assertTrue(abs(o["lat"]!!.jsonPrimitive.double - got[i].lat) < 1e-5, "lat #$i")
            assertTrue(abs(o["lon"]!!.jsonPrimitive.double - got[i].lon) < 1e-5, "lon #$i")
        }
    }
}
