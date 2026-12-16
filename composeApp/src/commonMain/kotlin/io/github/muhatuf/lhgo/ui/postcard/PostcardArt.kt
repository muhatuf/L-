package io.github.muhatuf.lhgo.ui.postcard

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.res.Res
import io.github.muhatuf.lhgo.res.caveat_bold
import io.github.muhatuf.lhgo.res.caveat_regular
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.ui.theme.Manche
import org.jetbrains.compose.resources.Font
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

/*
 * Drawing the postcards. Everything is laid out from the card's own size, so
 * the same code draws the preview on screen and the picture that is shared;
 * text is measured in the picture's pixels (density 1), whatever the screen.
 */

/** The typefaces of the cards: the app's titles and stencil, and a handwriting. */
class CardFonts(val titles: FontFamily, val stencil: FontFamily, val hand: FontFamily)

@Composable
fun rememberCardFonts(): CardFonts {
    val titles = MaterialTheme.typography.headlineLarge.fontFamily ?: FontFamily.Default
    val stencil = MaterialTheme.typography.displayLarge.fontFamily ?: FontFamily.Default
    val regular = Font(Res.font.caveat_regular, FontWeight.Normal)
    val bold = Font(Res.font.caveat_bold, FontWeight.Bold)
    return remember(titles, stencil, regular, bold) { CardFonts(titles, stencil, FontFamily(regular, bold)) }
}

private val ONE = Density(1f)

/** How tall Big Shoulders' capitals are, for its font size. */
private const val CAPS = 0.8f

/** Lays out text for the cards, in the language of the app. */
class CardPainter(val fonts: CardFonts, private val measurer: TextMeasurer, val fr: Boolean) {
    fun text(
        text: String, family: FontFamily, px: Float, color: Color,
        weight: FontWeight = FontWeight.Normal, maxWidth: Float = Float.POSITIVE_INFINITY,
        maxLines: Int = 1, lineHeight: Float = 0f, spacing: Float = 0f, align: TextAlign = TextAlign.Start,
    ): TextLayoutResult = measurer.measure(
        text,
        TextStyle(
            color = color, fontSize = px.sp, fontWeight = weight, fontFamily = family, textAlign = align,
            letterSpacing = if (spacing > 0f) spacing.sp else TextUnit.Unspecified,
            lineHeight = if (lineHeight > 0f) lineHeight.sp else TextUnit.Unspecified,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        constraints = if (maxWidth.isFinite()) Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)) else Constraints(),
        density = ONE,
    )

    /** One line as big as fits in [maxWidth], and no bigger than [maxPx]. */
    fun fit(text: String, family: FontFamily, weight: FontWeight, color: Color, maxWidth: Float, maxPx: Float): TextLayoutResult {
        val probe = text(text, family, 100f, color, weight)
        val px = minOf(maxPx, 100f * maxWidth / probe.size.width.coerceAtLeast(1))
        return text(text, family, px, color, weight)
    }
}

/** The size the text of [t] was set in, in pixels. */
private val TextLayoutResult.px: Float get() = layoutInput.style.fontSize.value

/** [content] drawn on a new picture of [size] pixels. */
fun paintPicture(size: IntSize, content: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(size.width, size.height)
    CanvasDrawScope().draw(ONE, LayoutDirection.Ltr, Canvas(bitmap), Size(size.width.toFloat(), size.height.toFloat())) { content() }
    return bitmap
}

/** [image] covering [frame] (see [coverRect]), cut to it. */
fun DrawScope.drawCover(image: ImageBitmap, frame: Rect, zoom: Float = 1f, pan: Offset = Offset.Zero, filter: ColorFilter? = null) {
    val r = coverRect(image.width, image.height, frame, zoom, pan)
    val x = floor(r.left).toInt()
    val y = floor(r.top).toInt()
    clipRect(frame.left, frame.top, frame.right, frame.bottom) {
        drawImage(
            image, dstOffset = IntOffset(x, y),
            dstSize = IntSize(ceil(r.right).toInt() - x, ceil(r.bottom).toInt() - y),
            colorFilter = filter, filterQuality = FilterQuality.High,
        )
    }
}

/** A drawn harbour at sunset, with the tower of Saint-Joseph: on the stamp, and on the card before a photo is chosen. */
fun DrawScope.drawHarbour(r: Rect) {
    val w = r.width
    val h = r.height
    val horizon = r.top + h * .68f
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFCF84), Color(0xFFF36E56)), startY = r.top, endY = horizon),
        r.topLeft, Size(w, horizon - r.top))
    val sunX = r.left + w * .70f
    val sun = minOf(w, h) * .15f
    drawCircle(Color(0xFFFFEDAC), sun, Offset(sunX, horizon))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF18527C), Color(0xFF0B2D4B)), startY = horizon, endY = r.bottom),
        Offset(r.left, horizon), Size(w, r.bottom - horizon))
    for (k in 0 until 4) {
        val y = horizon + h * (.04f + k * .05f)
        val half = sun * (1f - k * .2f)
        drawLine(Color(0xFFFFD696), Offset(sunX - half, y), Offset(sunX + half, y), strokeWidth = h * .012f)
    }
    val ink = Color(0xFF18223A)
    drawRect(ink, Offset(r.left, horizon - h * .055f), Size(w * .58f, h * .055f))
    val x = r.left + w * .30f
    drawRect(ink, Offset(x - w * .167f, horizon - h * .117f), Size(w * .333f, h * .117f))
    fun tier(bottomHalf: Float, bottom: Float, topHalf: Float, top: Float) = drawPath(Path().apply {
        moveTo(x - bottomHalf, horizon - h * bottom); lineTo(x + bottomHalf, horizon - h * bottom)
        lineTo(x + topHalf, horizon - h * top); lineTo(x - topHalf, horizon - h * top); close()
    }, ink)
    tier(w * .079f, .117f, w * .056f, .42f)    // the tower
    tier(w * .04f, .42f, w * .024f, .494f)     // its lantern
    tier(w * .016f, .494f, 0f, .574f)          // and the spire
}

private val SEPIA = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    .393f, .769f, .189f, 0f, 6f,
    .349f, .686f, .168f, 0f, 6f,
    .272f, .534f, .131f, 0f, 6f,
    0f, 0f, 0f, 1f, 0f,
)))

/** The photo, or the drawn harbour while there is none. */
private fun DrawScope.photo(image: ImageBitmap?, r: Rect, filter: ColorFilter? = null) {
    if (image != null) drawCover(image, r, filter = filter)
    else clipRect(r.left, r.top, r.right, r.bottom) { drawHarbour(r) }
}

/** The small "LH GO" in the top right corner of [r]. */
private fun DrawScope.tag(p: CardPainter, r: Rect, s: Float, background: Color, ink: Color) {
    val t = p.text("LH GO", p.fonts.titles, s * .045f, ink, FontWeight.ExtraBold)
    val padX = s * .022f
    val padY = s * .004f
    val w = t.size.width + padX * 2
    val h = t.size.height + padY * 2
    val corner = Offset(r.right - s * .03f - w, r.top + s * .03f)
    drawRoundRect(background, corner, Size(w, h), CornerRadius(h / 2))
    drawText(t, topLeft = Offset(corner.x + padX, corner.y + padY))
}

/** "Bons baisers du" / "HAVRE" in French; "Greetings from" / "LE HAVRE" in English. */
private fun greeting(fr: Boolean) = if (fr) "Bons baisers du" to "HAVRE" else "Greetings from" to "LE HAVRE"

private val handShadow = Shadow(Color.Black.copy(alpha = .55f), Offset(0f, 3f), 10f)

/** The front of a card, filling this scope: [image] (or the drawn harbour) in [style]. */
fun DrawScope.cardFront(p: CardPainter, image: ImageBitmap?, style: CardStyle, facts: CardFacts) {
    when (style) {
        CardStyle.Classic -> classicFront(p, image)
        CardStyle.Retro -> retroFront(p, image)
        CardStyle.Pop -> popFront(p, image, facts)
    }
}

/** A photo print with a white border, the name in big letters with an orange depth. */
private fun DrawScope.classicFront(p: CardPainter, image: ImageBitmap?) {
    val s = size.minDimension
    drawRect(Color(0xFFFCFAF6))
    val m = s * .04f
    val r = Rect(m, m, size.width - m, size.height - m)
    clipPath(Path().apply { addRoundRect(RoundRect(r, CornerRadius(s * .012f))) }) {
        photo(image, r)
        val from = r.top + r.height * .45f
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xE6061A2E), startY = from, endY = r.bottom),
            Offset(r.left, from), Size(r.width, r.bottom - from))
    }
    val (hello, name) = greeting(p.fr)
    val big = p.fit(name, p.fonts.titles, FontWeight.ExtraBold, Color.White, maxWidth = r.width * .84f, maxPx = r.height * .36f)
    val baseline = r.bottom - s * .055f
    val left = r.left + (r.width - big.size.width) / 2f - s * .006f
    val top = baseline - big.firstBaseline
    val depth = s * .016f
    val steps = 12
    for (i in steps downTo 1) {
        val k = i / steps.toFloat()
        drawText(big, color = lerp(Escale, Color(0xFF9C3517), k), topLeft = Offset(left + depth * k, top + depth * k),
            shadow = if (i == steps) Shadow(Color.Black.copy(alpha = .5f), Offset.Zero, s * .03f) else null)
    }
    drawText(big, color = Color.White, topLeft = Offset(left, top))
    val capTop = baseline - big.px * CAPS
    val line = p.text(hello, p.fonts.hand, s * .1f, Color.White, FontWeight.Bold)
    drawText(line, topLeft = Offset(r.left + (r.width - line.size.width) / 2f, capTop - s * .028f - line.firstBaseline),
        shadow = handShadow)
    tag(p, r, s, Color.White.copy(alpha = .9f), Manche)
}

/** An old print: sepia, a cream border, "Souvenir du HAVRE" beneath. */
private fun DrawScope.retroFront(p: CardPainter, image: ImageBitmap?) {
    val s = size.minDimension
    drawRect(Color(0xFFF3E9D4))
    val m = s * .055f
    val band = s * .24f
    val r = Rect(m, m, size.width - m, size.height - band)
    clipRect(r.left, r.top, r.right, r.bottom) {
        photo(image, r, SEPIA)
        drawRect(Brush.radialGradient(.55f to Color.Transparent, 1f to Color(0x70301A08), center = r.center, radius = r.maxDimension * .72f),
            r.topLeft, r.size)
    }
    val frame = s * .013f
    drawRect(Color(0xCC2B2A3A), Offset(r.left - frame, r.top - frame), Size(r.width + frame * 2, r.height + frame * 2),
        style = Stroke(s * .003f))
    val ink = Color(0xFF1E2A44)
    val red = Color(0xFFB0402A)
    val kicker = p.text(if (p.fr) "Souvenir du" else "Souvenir of", p.fonts.hand, s * .1f, red, FontWeight.Bold)
    val gap = s * .035f
    val big = p.fit(if (p.fr) "HAVRE" else "LE HAVRE", p.fonts.stencil, FontWeight.ExtraBold, ink,
        maxWidth = r.width - kicker.size.width - gap, maxPx = band * .5f)
    val x = (size.width - kicker.size.width - gap - big.size.width) / 2f
    val baseline = size.height - band * .4f
    drawText(kicker, topLeft = Offset(x, baseline - kicker.firstBaseline))
    drawText(big, topLeft = Offset(x + kicker.size.width + gap, baseline - big.firstBaseline))
    val muted = Color(0xFF8A7C66)
    val under = p.text(if (p.fr) "NORMANDIE · FRANCE" else "NORMANDY · FRANCE", p.fonts.titles, s * .032f, muted,
        FontWeight.Bold, spacing = s * .006f)
    drawText(under, topLeft = Offset((size.width - under.size.width) / 2f, baseline + s * .028f))
    val tag = p.text("LH GO", p.fonts.titles, s * .034f, muted, FontWeight.ExtraBold)
    drawText(tag, topLeft = Offset(size.width - m - tag.size.width, size.height - m * .5f - tag.size.height))
}

/** The whole photo, the name in big orange stencil letters, the day in the corner. */
private fun DrawScope.popFront(p: CardPainter, image: ImageBitmap?, facts: CardFacts) {
    val s = size.minDimension
    val r = Rect(Offset.Zero, size)
    photo(image, r)
    drawRect(Brush.verticalGradient(0f to Color(0x59000000), .22f to Color.Transparent, .5f to Color.Transparent,
        1f to Color(0xE60B3C5D)))
    val m = s * .06f
    val (hello, name) = greeting(p.fr)
    val big = p.fit(name, p.fonts.stencil, FontWeight.ExtraBold, Escale, maxWidth = size.width - m * 2, maxPx = size.height * .3f)
    val baseline = size.height - m
    drawText(big, topLeft = Offset(m - s * .004f, baseline - big.firstBaseline),
        shadow = Shadow(Color.Black.copy(alpha = .35f), Offset(0f, s * .006f), s * .02f))
    val capTop = baseline - big.px * CAPS
    val line = p.text(hello, p.fonts.hand, s * .09f, Color.White, FontWeight.Bold)
    drawText(line, topLeft = Offset(m, capTop - s * .03f - line.firstBaseline), shadow = handShadow)
    val day = p.text(printDate(facts.date), p.fonts.stencil, s * .045f, Color(0xFFFFB37A), FontWeight.ExtraBold, spacing = s * .002f)
    drawText(day, topLeft = Offset(m, m * .75f), shadow = Shadow(Color.Black.copy(alpha = .5f), Offset.Zero, s * .012f))
    tag(p, r, s, Escale, Color.White)
}

private val PAPER = Color(0xFFFAF6EE)
private val MUTED = Color(0xFF7D7870)
private val PEN = Color(0xFF1E347A)

/**
 * The back of a card: the message, who it is for, a Le Havre stamp and the
 * day's postmark. [hints] shows faint "your message here" lines while empty
 * (on screen; never on the shared picture).
 */
fun DrawScope.cardBack(p: CardPainter, message: String, to: String, facts: CardFacts, hints: Boolean) {
    val s = size.minDimension
    val wide = size.width > size.height
    val m = s * .06f
    drawRect(PAPER)

    val head = p.text(if (p.fr) "CARTE POSTALE" else "POSTCARD", p.fonts.titles, s * .066f, Manche, FontWeight.ExtraBold,
        spacing = s * .004f)
    drawText(head, topLeft = Offset(m, m * .9f))
    val sub = p.text(if (p.fr) "Le Havre · Normandie" else "Le Havre · Normandy", FontFamily.Default, s * .032f, MUTED)
    val subTop = m * .9f + head.size.height
    drawText(sub, topLeft = Offset(m, subTop))

    // Wide cards are split in two, as postcards are: the message on the left.
    val divider = if (wide) size.width * .56f else 0f
    if (wide) drawLine(Color(0xFFD8D1C4), Offset(divider, m), Offset(divider, size.height - m), strokeWidth = s * .003f)

    val stampW = s * .25f
    val stampAt = Rect(size.width - m - stampW, m * .8f, size.width - m, m * .8f + stampW * 1.24f)
    drawRect(Color.Black.copy(alpha = .07f), stampAt.topLeft + Offset(s * .004f, s * .006f), stampAt.size)
    stamp(p, stampAt)
    val radius = s * (if (wide) .1f else .11f)
    // Over the stamp's corner only, so its words stay readable.
    val center = Offset(stampAt.left - radius * .3f, stampAt.bottom + radius * .1f)
    val postmarkBottom = postmark(p, center, radius, facts, leftLimit = if (wide) divider + s * .03f else m)

    // Who it is for, on a dotted line; and who made the card.
    val foot = p.text(if (p.fr) "Envoyée avec LH GO" else "Sent with LH GO", FontFamily.Default, s * .03f, MUTED)
    val footTop = size.height - m * .8f - foot.size.height
    val toLeft = if (wide) divider + s * .04f else m
    val toLine = if (wide) size.height - m - s * .16f else footTop - s * .07f
    val label = p.text(if (p.fr) "Pour :" else "To:", FontFamily.Default, s * .036f, MUTED)
    drawText(label, topLeft = Offset(toLeft, toLine - label.size.height - s * .01f))
    val nameLeft = toLeft + label.size.width + s * .02f
    if (to.isNotBlank()) {
        val name = p.text(to.trim(), p.fonts.hand, s * .07f, PEN, maxWidth = size.width - m - nameLeft)
        drawText(name, topLeft = Offset(nameLeft, toLine - s * .008f - name.firstBaseline))
    }
    var x = nameLeft
    while (x < size.width - m) {
        drawLine(Color(0xFFBDB5A6), Offset(x, toLine), Offset(minOf(x + s * .012f, size.width - m), toLine), strokeWidth = s * .003f)
        x += s * .022f
    }
    if (!wide) drawLine(Color(0xFFD8D1C4), Offset(m, toLine - s * .15f), Offset(size.width - m, toLine - s * .15f), strokeWidth = s * .003f)
    drawText(foot, topLeft = Offset(if (wide) divider + s * .04f else m, footTop))

    // The message, as large as the room allows.
    val area = if (wide) Rect(m, subTop + sub.size.height + s * .06f, divider - s * .04f, size.height - m)
    else Rect(m, maxOf(postmarkBottom, stampAt.bottom) + s * .05f, size.width - m, toLine - s * .19f)
    if (message.isBlank()) {
        if (hints) {
            val hint = p.text(if (p.fr) "Votre message…" else "Your message…", p.fonts.hand, s * .07f, MUTED.copy(alpha = .55f))
            drawText(hint, topLeft = area.topLeft)
        }
    } else {
        var px = s * .072f
        val lines = message.trim()
        var layout = p.text(lines, p.fonts.hand, px, PEN, maxWidth = area.width, maxLines = 30, lineHeight = px * 1.12f)
        while (layout.size.height > area.height && px > s * .042f) {
            px *= .92f
            layout = p.text(lines, p.fonts.hand, px, PEN, maxWidth = area.width, maxLines = 30, lineHeight = px * 1.12f)
        }
        if (layout.size.height > area.height) {
            val fit = (area.height / (px * 1.12f)).toInt().coerceAtLeast(1)
            layout = p.text(lines, p.fonts.hand, px, PEN, maxWidth = area.width, maxLines = fit, lineHeight = px * 1.12f)
        }
        drawText(layout, topLeft = area.topLeft)
    }
}

/** A Le Havre stamp: the harbour at sunset, perforated edges in the paper's colour. */
private fun DrawScope.stamp(p: CardPainter, r: Rect) {
    drawRect(Color.White, r.topLeft, r.size)
    val hole = r.width * .036f
    val across = 11
    for (i in 0..across) {
        val x = r.left + r.width * i / across
        drawCircle(PAPER, hole, Offset(x, r.top)); drawCircle(PAPER, hole, Offset(x, r.bottom))
    }
    val down = (across * r.height / r.width).toInt()
    for (i in 0..down) {
        val y = r.top + r.height * i / down
        drawCircle(PAPER, hole, Offset(r.left, y)); drawCircle(PAPER, hole, Offset(r.right, y))
    }
    val inset = r.width * .085f
    val art = Rect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset)
    clipRect(art.left, art.top, art.right, art.bottom) { drawHarbour(art) }
    val name = p.text("LE HAVRE", p.fonts.titles, art.width * .17f, Color.White, FontWeight.ExtraBold)
    drawText(name, topLeft = Offset(art.right - art.width * .05f - name.size.width, art.top + art.height * .01f))
    val year = p.text("1517", p.fonts.titles, art.width * .14f, Color.White, FontWeight.Bold)
    drawText(year, topLeft = Offset(art.right - art.width * .05f - year.size.width, art.bottom - art.height * .01f - year.size.height))
}

/** A wavy cancellation line from [x0] to [x1]. */
private fun wave(x0: Float, x1: Float, y: Float, amplitude: Float, period: Float) = Path().apply {
    moveTo(x0, y)
    var x = x0
    while (x < x1) {
        x = minOf(x + period / 10f, x1)
        lineTo(x, y + amplitude * sin((x - x0) / period * 2 * PI).toFloat())
    }
}

/**
 * The postmark: a round date stamp centred on [c], tilted as if stamped by
 * hand, and to its left the day's weather and tide between wavy lines (kept
 * right of [leftLimit]). Returns how far down it reaches.
 */
private fun DrawScope.postmark(p: CardPainter, c: Offset, radius: Float, facts: CardFacts, leftLimit: Float): Float {
    val ink = Color(0xFF242A48).copy(alpha = .74f)
    rotate(8f, pivot = c) {
        drawCircle(ink, radius, c, style = Stroke(radius * .055f))
        drawCircle(ink, radius * .84f, c, style = Stroke(radius * .028f))
        fun centred(t: TextLayoutResult, y: Float) = drawText(t, topLeft = Offset(c.x - t.size.width / 2f, y - t.size.height / 2f))
        centred(p.text("LE HAVRE", p.fonts.titles, radius * .3f, ink, FontWeight.Bold), c.y - radius * .42f)
        centred(p.text(stampDate(facts.date), p.fonts.titles, radius * .44f, ink, FontWeight.ExtraBold), c.y + radius * .02f)
        centred(p.text("76600", p.fonts.titles, radius * .26f, ink, FontWeight.Bold), c.y + radius * .44f)
        val lines = postmarkLines(facts, p.fr)
        if (lines.isNotEmpty()) {
            val right = c.x - radius * 1.12f
            var px = radius * .4f
            var texts = lines.map { p.text(it, p.fonts.titles, px, ink, FontWeight.ExtraBold) }
            val room = right - leftLimit - radius * .3f
            val widest = texts.maxOf { it.size.width }.toFloat()
            if (widest > room && room > 0f) {
                px *= room / widest
                texts = lines.map { p.text(it, p.fonts.titles, px, ink, FontWeight.ExtraBold) }
            }
            val w = texts.maxOf { it.size.width } + radius * .3f
            val left = right - w
            for (y in listOf(c.y - radius * .78f, c.y + radius * .78f)) {
                drawPath(wave(left, right, y, radius * .07f, radius * .5f), ink, style = Stroke(radius * .045f))
            }
            texts.forEachIndexed { i, t ->
                val y = c.y + (i - (texts.size - 1) / 2f) * px * 1.15f
                drawText(t, topLeft = Offset(left + (w - t.size.width) / 2f, y - t.size.height / 2f))
            }
        }
    }
    return c.y + radius * 1.1f
}
