package io.github.muhatuf.lhgo.util

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

val PARIS: TimeZone = TimeZone.of("Europe/Paris")

fun now(): Instant = Clock.System.now()

fun nowParis(): LocalDateTime = now().toLocalDateTime(PARIS)

private val ISO = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?(Z|[+-]\d{2}:\d{2})?""")

/**
 * Parses the timestamps the pipeline emits: "2026-12-02T17:13+01:00" (offset)
 * or "2026-12-02T17:02" (Paris local, as Open-Meteo returns them).
 */
fun parseInstant(s: String?): Instant? {
    val m = ISO.matchEntire(s?.trim() ?: return null) ?: return null
    val g = m.groupValues
    val ldt = LocalDateTime(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt(), g[5].toInt(),
        g[6].ifEmpty { "0" }.toInt())
    val off = g[7]
    return when {
        off.isEmpty() -> ldt.toInstant(PARIS)
        off == "Z" -> ldt.toInstant(UtcOffset.ZERO)
        else -> {
            val sign = if (off[0] == '-') -1 else 1
            ldt.toInstant(UtcOffset(hours = sign * off.substring(1, 3).toInt(),
                minutes = sign * off.substring(4, 6).toInt()))
        }
    }
}

fun parseDate(s: String?): LocalDate? = runCatching { LocalDate.parse(s!!.take(10)) }.getOrNull()

fun serviceDayStart(date: LocalDate): Instant = date.atStartOfDayIn(PARIS)

fun Instant.hhmm(): String {
    val t = toLocalDateTime(PARIS)
    return "${t.hour.pad()}:${t.minute.pad()}"
}

fun Int.pad() = toString().padStart(2, '0')

fun minutesUntil(i: Instant): Long = (i - now()).inWholeMinutes

fun today(): LocalDate = nowParis().date
