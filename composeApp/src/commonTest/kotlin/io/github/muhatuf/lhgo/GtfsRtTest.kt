package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.GtfsRt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GtfsRtTest {
    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun decodesLiaFeedExactlyLikeGooglesBindings() {
        val feed = GtfsRt.parseTripUpdates(Base64.decode(LiaFixture.FEED_B64))
        val expected = Json.parseToJsonElement(LiaFixture.EXPECTED_JSON).jsonObject

        assertEquals(LiaFixture.TIMESTAMP, feed.timestamp)
        assertEquals(expected.keys, feed.trips.keys)
        for ((tripId, exp) in expected) {
            val got = assertNotNull(feed.trips[tripId])
            assertEquals(exp.jsonObject["route"]!!.jsonPrimitive.content, got.routeId)
            val ups = exp.jsonObject["updates"]!!.jsonArray
            assertEquals(ups.size, got.updates.size, "update count for $tripId")
            ups.forEachIndexed { i, u ->
                val a = u.jsonArray
                val g = got.updates[i]
                assertEquals(a[0].jsonPrimitive.content, g.stopId)
                assertEquals(a[1].jsonPrimitive.intOrNull, g.stopSequence)
                assertEquals(a[2].jsonPrimitive.intOrNull, g.delay, "delay $tripId #$i")
                assertEquals(a[3].jsonPrimitive.longOrNull, g.time, "time $tripId #$i")
                assertEquals(a[4].jsonPrimitive.booleanOrNull, g.skipped)
            }
        }
        assertTrue(feed.trips.isNotEmpty())
    }

    @Test
    fun decodesNegativeDelaysAsTenByteVarints() {
        // StopTimeEvent { delay: -90 } : field 1, varint, two's complement over 10 bytes.
        val delayMinus90 = byteArrayOf(0x08, 0xA6.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x01)
        // StopTimeUpdate { stop_id: "S", departure: <event> }
        val stu = byteArrayOf(0x22, 0x01, 'S'.code.toByte(), 0x1A, delayMinus90.size.toByte()) + delayMinus90
        // TripUpdate { trip { trip_id: "T" }, stop_time_update: <stu> }
        val trip = byteArrayOf(0x0A, 0x03, 0x0A, 0x01, 'T'.code.toByte(), 0x12, stu.size.toByte()) + stu
        val entity = byteArrayOf(0x0A, 0x01, 'e'.code.toByte(), 0x1A, trip.size.toByte()) + trip
        val msg = byteArrayOf(0x12, entity.size.toByte()) + entity
        val feed = GtfsRt.parseTripUpdates(msg)
        assertEquals(-90, feed.trips["T"]!!.updates.single().delay)
    }
}
