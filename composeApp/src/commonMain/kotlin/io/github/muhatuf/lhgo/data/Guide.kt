package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.now
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Guide(
    @SerialName("generated_at") val generatedAt: String = "",
    val places: List<GuidePlace> = emptyList(),
)

/** A place to see, eat, sleep, drink or shop. `source` is "ot" (tourist office) or "osm". */
@Serializable
data class GuidePlace(
    val id: String = "",
    val group: String = "",
    val kind: String = "",
    val source: String = "",
    val name: String = "",
    val city: String = "",
    val image: String = "",
    val url: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    val website: String = "",
    val description: String = "",
    @SerialName("hours_text") val hoursText: String = "",
    @SerialName("hours_raw") val hoursRaw: String = "",
    /** Mon..Sun, each a list of [startMin, endMin]; end may pass 1440 (after midnight). */
    val hours: List<List<List<Int>>>? = null,
    val price: String = "",
    val features: List<String> = emptyList(),
    val capacity: String = "",
    val cuisine: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val stars: String = "",
    val unesco: Boolean = false,
)

sealed interface OpenState {
    data class Open(val closesAt: Int?) : OpenState      // minutes after midnight, null = 24 h
    data class Closed(val opensAt: Int?, val daysAhead: Int) : OpenState
    data object Unknown : OpenState
}

/** Is it open right now, and until when (or from when)? */
fun GuidePlace.openState(): OpenState {
    val week = hours ?: return OpenState.Unknown
    if (week.size != 7) return OpenState.Unknown
    val t = now().toLocalDateTime(PARIS)
    val day = t.dayOfWeek.ordinal                      // 0 = Monday
    val minute = t.hour * 60 + t.minute

    // Spans that started yesterday and run past midnight (bars until 2 a.m.).
    val yesterday = week[(day + 6) % 7]
    for (s in yesterday) if (s.size == 2 && s[1] > 1440 && minute < s[1] - 1440) return OpenState.Open(s[1] - 1440)
    for (s in week[day]) {
        if (s.size != 2) continue
        if (s[0] == 0 && s[1] >= 1440) return OpenState.Open(null)
        if (minute >= s[0] && minute < s[1]) return OpenState.Open(s[1] % 1440)
    }
    // Next opening: later today, else the next day with hours.
    week[day].filter { it.size == 2 && it[0] > minute }.minByOrNull { it[0] }?.let { return OpenState.Closed(it[0], 0) }
    for (ahead in 1..7) {
        val first = week[(day + ahead) % 7].filter { it.size == 2 }.minByOrNull { it[0] }
        if (first != null) return OpenState.Closed(first[0], ahead)
    }
    return OpenState.Closed(null, 0)
}

fun minutesToClock(m: Int): String = "${(m / 60) % 24}h" + (m % 60).toString().padStart(2, '0')
