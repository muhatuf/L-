package io.github.muhatuf.lhgo.ui.postcard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import io.github.muhatuf.lhgo.data.Pulse
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.pad
import io.github.muhatuf.lhgo.util.parseInstant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/*
 * Postcards (Maintenant → Carte postale): one of the person's photos becomes a
 * postcard, front and back (PostcardArt.kt draws them), shared as two JPEGs.
 * Then & Now (ThenNow.kt): at an audio-tour stop with an old picture, their own
 * photo of the same place beside it. Both stay on the phone until shared.
 */

/** How the front of a postcard looks. */
enum class CardStyle { Classic, Retro, Pop }

/** What the postmark tells: the day, and the weather and the sea when known. */
class CardFacts(
    val date: LocalDate,
    /** Air temperature, °C. */
    val temp: Int? = null,
    /** Sea temperature, °C. */
    val sea: Int? = null,
    /** The next high tide, Paris time: hour and minute. */
    val highTide: Pair<Int, Int>? = null,
)

/** How old the weather and the sea may be to go on a postmark. */
private val FACTS_MAX_AGE = 3.hours

/** Whether what was read at [at] (fetched by the phone) or [published] is recent enough. */
private fun recent(at: String, published: String, now: Instant): Boolean {
    val t = parseInstant(at.ifBlank { published }) ?: return false
    return now - t <= FACTS_MAX_AGE
}

/** The facts for [date] from the Now data: the weather and the sea only while recent, the next high tide. */
fun cardFacts(pulse: Pulse?, date: LocalDate, now: Instant): CardFacts {
    val p = pulse ?: return CardFacts(date)
    val high = p.sea?.tide?.next.orEmpty().filter { it.type == "high" }
        .mapNotNull { parseInstant(it.time) }.firstOrNull { it > now }?.toLocalDateTime(PARIS)
    return CardFacts(
        date = date,
        temp = p.weather?.takeIf { "weather" !in p.stale && recent(p.weatherAt, p.generatedAt, now) }?.now?.temp?.roundToInt(),
        sea = p.sea?.takeIf { "sea" !in p.stale && recent(p.seaAt, p.generatedAt, now) }?.waterTemp?.roundToInt(),
        highTide = high?.let { it.hour to it.minute },
    )
}

/** The postmark's lines, in capitals as cancellations are: "10°C · MER 11°C", "PLEINE MER 14H32". */
fun postmarkLines(f: CardFacts, fr: Boolean): List<String> = buildList {
    val weather = listOfNotNull(f.temp?.let { "$it°C" }, f.sea?.let { (if (fr) "MER " else "SEA ") + "$it°C" })
    if (weather.isNotEmpty()) add(weather.joinToString(" · "))
    f.highTide?.let { (h, m) -> add(if (fr) "PLEINE MER ${h.pad()}H${m.pad()}" else "HIGH TIDE ${h.pad()}:${m.pad()}") }
}

/** "12·12·26", as on French date stamps. */
fun stampDate(d: LocalDate): String = "${d.dayOfMonth.pad()}·${d.monthNumber.pad()}·${(d.year % 100).pad()}"

/** "12·12·2026", like a camera's date in the corner of a print. */
fun printDate(d: LocalDate): String = "${d.dayOfMonth.pad()}·${d.monthNumber.pad()}·${d.year}"

/** The shared card's size in pixels: 2:3, or 3:2 for a photo wider than tall. */
fun cardSize(portrait: Boolean): IntSize = if (portrait) IntSize(1080, 1620) else IntSize(1620, 1080)

/** Within [low]..[high], or halfway when rounding has crossed them. */
private fun Float.within(low: Float, high: Float) = if (low <= high) coerceIn(low, high) else (low + high) / 2

/**
 * Where a picture of [imageW]×[imageH] goes to cover [frame] entirely, [zoom]
 * times closer (1 = just covering), moved by [pan] (fractions of the frame's
 * size), never so far that an edge of the frame shows.
 */
fun coverRect(imageW: Int, imageH: Int, frame: Rect, zoom: Float = 1f, pan: Offset = Offset.Zero): Rect {
    val k = max(frame.width / imageW, frame.height / imageH) * zoom.coerceAtLeast(1f)
    val w = imageW * k
    val h = imageH * k
    val left = (frame.left + (frame.width - w) / 2 + pan.x * frame.width).within(frame.right - w, frame.left)
    val top = (frame.top + (frame.height - h) / 2 + pan.y * frame.height).within(frame.bottom - h, frame.top)
    return Rect(left, top, left + w, top + h)
}

/** [pan] kept to what [coverRect] can show without uncovering the frame. */
fun clampPan(imageW: Int, imageH: Int, frameW: Float, frameH: Float, zoom: Float, pan: Offset): Offset {
    if (frameW <= 0f || frameH <= 0f) return Offset.Zero
    val k = max(frameW / imageW, frameH / imageH) * zoom.coerceAtLeast(1f)
    val spareX = ((imageW * k - frameW) / 2 / frameW).coerceAtLeast(0f)
    val spareY = ((imageH * k - frameH) / 2 / frameH).coerceAtLeast(0f)
    return Offset(pan.x.coerceIn(-spareX, spareX), pan.y.coerceIn(-spareY, spareY))
}

/** The first sentence of [text]: "L'ancien hôtel de ville et son jardin." */
fun firstSentence(text: String): String {
    val end = text.indexOf(". ")
    return (if (end < 0) text else text.substring(0, end + 1)).trim()
}
