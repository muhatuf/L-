package io.github.muhatuf.lhgo.util

import io.github.muhatuf.lhgo.platform.LatLon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Hôtel de Ville du Havre — used when the user hasn't shared a location. */
val CITY_CENTRE = LatLon(49.4944, 0.1079)

fun distanceM(a: LatLon, lat: Double, lon: Double): Double {
    val r = 6_371_000.0
    val dLat = (lat - a.lat) * PI180
    val dLon = (lon - a.lon) * PI180
    val h = sin(dLat / 2) * sin(dLat / 2) +
        cos(a.lat * PI180) * cos(lat * PI180) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * atan2(sqrt(h), sqrt(1 - h))
}

private const val PI180 = kotlin.math.PI / 180

fun formatDistance(m: Double): String = when {
    // 995 m would round to "1000 m": from there on, kilometres.
    m < 995 -> "${(m / 10).roundToInt() * 10} m"
    m < 9_950 -> {
        val tenths = (m / 100).roundToInt()
        "${tenths / 10},${tenths % 10} km"
    }
    else -> "${(m / 1000).roundToInt()} km"
}

/** 4.5 km/h, the pace of someone looking around. */
fun walkMinutes(m: Double): Int = maxOf(1, (m / 75.0).roundToInt())

/**
 * "LE HAVRE" -> "Le Havre", "SAINTE-ADRESSE" -> "Sainte-Adresse",
 * "GONFREVILLE-L'ORCHER" -> "Gonfreville-l'Orcher". Mixed-case input is left alone.
 */
fun cityName(raw: String?): String {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty() || s != s.uppercase()) return s
    val small = setOf("de", "du", "des", "la", "le", "les", "sur", "en", "l", "d")
    val out = StringBuilder()
    var word = StringBuilder()
    var first = true
    fun flush(sep: Char?) {
        if (word.isNotEmpty()) {
            val w = word.toString().lowercase()
            out.append(if (!first && w in small) w else w.replaceFirstChar { it.uppercase() })
            first = false
            word = StringBuilder()
        }
        if (sep != null) out.append(sep)
    }
    for (c in s) if (c == ' ' || c == '-' || c == '\'' || c == '’') flush(c) else word.append(c)
    flush(null)
    return out.toString()
}

/**
 * A picture address the app can load, or null. Scraped pages sometimes give a
 * lazy-loading placeholder ("data:image/svg+xml,...", an empty image) instead
 * of the real picture: better the category icon than a blank grey box.
 */
fun webImage(url: String?): String? =
    url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
