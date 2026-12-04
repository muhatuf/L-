package io.github.muhatuf.lhgo.ui.now

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.ui.theme.Galet
import io.github.muhatuf.lhgo.ui.theme.Manche

/** What goes on the shared Indice Plage picture, already in the reader's language. */
class BeachPicture(
    val score: Int,
    val heading: String,   // "Le Havre · demain après-midi"
    val verdict: String,
    val details: String,   // "Ressenti 6° · Vent 8 km/h · …"
    val date: String,      // "Vendredi 4 décembre"
    val eyebrow: String,   // "INDICE PLAGE"
    val tagline: String,   // "Le Havre, en direct"
)

private const val W = 1080f
private const val H = 1350f   // 4:5, the shape Instagram and WhatsApp show whole
private val ONE = Density(1f)  // so 1.sp is one pixel of the picture

/** Draws [BeachPicture]s with the app's own typefaces. */
@Composable
fun rememberBeachPainter(): (BeachPicture) -> ImageBitmap {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val numbers = MaterialTheme.typography.displayLarge.fontFamily
    val titles = MaterialTheme.typography.headlineLarge.fontFamily
    return remember(measurer, numbers, titles) { { p -> paintBeach(p, measurer, numbers, titles) } }
}

private fun paintBeach(p: BeachPicture, m: TextMeasurer, numbers: FontFamily?, titles: FontFamily?): ImageBitmap {
    val bitmap = ImageBitmap(W.toInt(), H.toInt())
    CanvasDrawScope().draw(ONE, LayoutDirection.Ltr, Canvas(bitmap), Size(W, H)) {
        fun layout(text: String, style: TextStyle, width: Int = (W - 160).toInt(), lines: Int = 1): TextLayoutResult =
            m.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = lines,
                constraints = Constraints(maxWidth = width), density = ONE)
        fun DrawScope.centred(t: TextLayoutResult, top: Float) = drawText(t, topLeft = Offset((W - t.size.width) / 2, top))

        // The sea, then the beach in a wave along the bottom.
        drawRect(Brush.verticalGradient(listOf(Manche, Color(0xFF1B6A93), Color(0xFF4A9BC4))))
        val foam = Path().apply {
            moveTo(0f, 1098f); cubicTo(300f, 1040f, 560f, 1150f, 820f, 1086f); cubicTo(930f, 1060f, 1010f, 1064f, W, 1080f)
            lineTo(W, H); lineTo(0f, H); close()
        }
        drawPath(foam, Color.White.copy(alpha = .35f))
        val sand = Path().apply {
            moveTo(0f, 1122f); cubicTo(300f, 1064f, 560f, 1174f, 820f, 1110f); cubicTo(930f, 1084f, 1010f, 1088f, W, 1104f)
            lineTo(W, H); lineTo(0f, H); close()
        }
        drawPath(sand, Color(0xFFF2E6CC))

        // Heading.
        drawText(layout(p.eyebrow, TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp,
            color = Color.White.copy(alpha = .75f))), topLeft = Offset(80f, 86f))
        drawText(layout(p.heading, TextStyle(fontFamily = titles, fontWeight = FontWeight.ExtraBold, fontSize = 66.sp,
            color = Color.White)), topLeft = Offset(80f, 134f))

        // The score ring, as in the app, in colours that read on the sea.
        val ring = when {
            p.score >= 7 -> Color(0xFF4CD39A)
            p.score >= 4 -> Color(0xFFFFC233)
            else -> Color(0xFFFF7A7A)
        }
        val stroke = 46f
        val d = 500f
        val tl = Offset((W - d) / 2, 300f)
        drawArc(Color.White.copy(alpha = .18f), 135f, 270f, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(ring, 135f, 270f * p.score.coerceIn(0, 10) / 10f, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        val score = layout("${p.score}", TextStyle(fontFamily = numbers, fontWeight = FontWeight.ExtraBold, fontSize = 280.sp,
            color = Color.White))
        centred(score, 300f + d / 2 - score.size.height / 2 - 24f)
        centred(layout("/10", TextStyle(fontSize = 50.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = .7f))),
            300f + d - 120f)

        // What it means, then the numbers behind it.
        val verdict = layout(p.verdict, TextStyle(fontSize = 54.sp, lineHeight = 66.sp, fontWeight = FontWeight.Bold,
            color = Color.White, textAlign = TextAlign.Center), lines = 3)
        centred(verdict, 858f)
        centred(layout(p.details, TextStyle(fontSize = 34.sp, color = Color.White.copy(alpha = .85f), textAlign = TextAlign.Center),
            lines = 2), 858f + verdict.size.height + 26f)

        // On the sand: who made it, and when.
        drawText(layout("LH GO", TextStyle(fontFamily = titles, fontWeight = FontWeight.ExtraBold, fontSize = 80.sp, color = Manche)),
            topLeft = Offset(80f, 1176f))
        drawText(layout(p.tagline, TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Galet)),
            topLeft = Offset(80f, 1266f))
        val date = layout(p.date, TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Galet), width = 520)
        drawText(date, topLeft = Offset(W - 80f - date.size.width, 1266f))
    }
    return bitmap
}
