package io.github.muhatuf.lhgo.data

/**
 * A minimal GTFS-Realtime TripUpdate decoder.
 *
 * The full protobuf toolchain is heavy for a multiplatform app and we read a
 * handful of fields, so this walks the wire format directly. Field numbers are
 * from gtfs-realtime.proto:
 *
 *   FeedMessage   1 header, 2 entity*
 *   FeedHeader    3 timestamp
 *   FeedEntity    1 id, 3 trip_update
 *   TripUpdate    1 trip, 2 stop_time_update*, 5 delay
 *   TripDescriptor 1 trip_id, 4 schedule_relationship, 5 route_id
 *   StopTimeUpdate 1 stop_sequence, 2 arrival, 3 departure, 4 stop_id, 5 schedule_relationship
 *   StopTimeEvent 1 delay, 2 time
 *
 * Unknown fields are skipped, so the decoder tolerates feed extensions.
 */
class StopTimeUpdate(
    val stopSequence: Int?,
    val stopId: String?,
    val arrivalDelay: Int?,
    val arrivalTime: Long?,
    val departureDelay: Int?,
    val departureTime: Long?,
    val skipped: Boolean,
) {
    val delay: Int? get() = departureDelay ?: arrivalDelay
    val time: Long? get() = departureTime ?: arrivalTime
}

class TripUpdate(
    val tripId: String,
    val routeId: String?,
    val canceled: Boolean,
    val delay: Int?,
    val updates: List<StopTimeUpdate>,
)

class TripUpdateFeed(val timestamp: Long, val trips: Map<String, TripUpdate>)

private class Reader(private val buf: ByteArray, private var pos: Int, private val end: Int) {
    fun hasMore() = pos < end

    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (pos < end) {
            val b = buf[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) break
        }
        return result
    }

    fun tag(): Pair<Int, Int> {
        val t = varint().toInt()
        return (t ushr 3) to (t and 7)
    }

    fun sub(): Reader {
        val len = varint().toInt()
        val r = Reader(buf, pos, minOf(end, pos + len))
        pos += len
        return r
    }

    fun string(): String {
        val len = varint().toInt()
        val s = buf.decodeToString(pos, minOf(end, pos + len))
        pos += len
        return s
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> pos += 8
            // Read the length first: `pos += varint()` would load `pos` before
            // varint() advances it and land inside the length prefix.
            2 -> { val n = varint().toInt(); pos += n }
            5 -> pos += 4
            else -> pos = end // groups are long dead; bail out of this message
        }
    }
}

object GtfsRt {
    fun parseTripUpdates(bytes: ByteArray): TripUpdateFeed {
        val r = Reader(bytes, 0, bytes.size)
        var ts = 0L
        val trips = HashMap<String, TripUpdate>()
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when {
                field == 1 && wire == 2 -> ts = header(r.sub())
                field == 2 && wire == 2 -> entity(r.sub())?.let { trips[it.tripId] = it }
                else -> r.skip(wire)
            }
        }
        return TripUpdateFeed(ts, trips)
    }

    private fun header(r: Reader): Long {
        var ts = 0L
        while (r.hasMore()) {
            val (f, w) = r.tag()
            if (f == 3 && w == 0) ts = r.varint() else r.skip(w)
        }
        return ts
    }

    private fun entity(r: Reader): TripUpdate? {
        var tu: TripUpdate? = null
        while (r.hasMore()) {
            val (f, w) = r.tag()
            if (f == 3 && w == 2) tu = tripUpdate(r.sub()) else r.skip(w)
        }
        return tu
    }

    private fun tripUpdate(r: Reader): TripUpdate? {
        var tripId: String? = null
        var routeId: String? = null
        var canceled = false
        var delay: Int? = null
        val updates = ArrayList<StopTimeUpdate>()
        while (r.hasMore()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 2 -> {
                    val t = r.sub()
                    while (t.hasMore()) {
                        val (tf, tw) = t.tag()
                        when {
                            tf == 1 && tw == 2 -> tripId = t.string()
                            tf == 5 && tw == 2 -> routeId = t.string()
                            tf == 4 && tw == 0 -> canceled = t.varint() == 3L // CANCELED
                            else -> t.skip(tw)
                        }
                    }
                }
                f == 2 && w == 2 -> updates += stopTimeUpdate(r.sub())
                f == 5 && w == 0 -> delay = r.varint().toInt()
                else -> r.skip(w)
            }
        }
        return tripId?.let { TripUpdate(it, routeId, canceled, delay, updates) }
    }

    private fun stopTimeUpdate(r: Reader): StopTimeUpdate {
        var seq: Int? = null
        var stopId: String? = null
        var arr: Pair<Int?, Long?> = null to null
        var dep: Pair<Int?, Long?> = null to null
        var skipped = false
        while (r.hasMore()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 0 -> seq = r.varint().toInt()
                f == 2 && w == 2 -> arr = event(r.sub())
                f == 3 && w == 2 -> dep = event(r.sub())
                f == 4 && w == 2 -> stopId = r.string()
                f == 5 && w == 0 -> skipped = r.varint() == 1L // SKIPPED
                else -> r.skip(w)
            }
        }
        return StopTimeUpdate(seq, stopId, arr.first, arr.second, dep.first, dep.second, skipped)
    }

    /** StopTimeEvent: int32 delay (negative values arrive as 10-byte varints), int64 time. */
    private fun event(r: Reader): Pair<Int?, Long?> {
        var delay: Int? = null
        var time: Long? = null
        while (r.hasMore()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 0 -> delay = r.varint().toInt()
                f == 2 && w == 0 -> time = r.varint().takeIf { it > 0 }
                else -> r.skip(w)
            }
        }
        return delay to time
    }
}
