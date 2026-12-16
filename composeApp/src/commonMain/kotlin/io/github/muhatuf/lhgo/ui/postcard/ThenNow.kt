package io.github.muhatuf.lhgo.ui.postcard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.muhatuf.lhgo.data.PastPhoto
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.DarkSystemBars
import io.github.muhatuf.lhgo.platform.PickedPhoto
import io.github.muhatuf.lhgo.platform.encodeJpeg
import io.github.muhatuf.lhgo.platform.immersiveDialogProperties
import io.github.muhatuf.lhgo.platform.rememberCamera
import io.github.muhatuf.lhgo.platform.rememberPhotoPicker
import io.github.muhatuf.lhgo.platform.rememberShareJpegs
import io.github.muhatuf.lhgo.ui.explore.rememberPastImage
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.util.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

private val GOLD = Color(0xFFF2C28B)
private val NIGHT = Color(0xFF101114)

/** The old picture's licence, in words. */
private fun licence(past: PastPhoto, fr: Boolean) =
    if (past.publicDomain) (if (fr) "domaine public" else "public domain") else past.licence

/**
 * Then & Now, opened from an audio tour's old picture: the person takes the
 * same view today; the two are compared with a slider, then shared side by
 * side with the old picture's credit (its full source goes in the text).
 */
@Composable
fun ThenNowDialog(past: PastPhoto, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = immersiveDialogProperties()) {
        DarkSystemBars()
        ThenNow(past, onClose)
    }
}

@Composable
private fun ThenNow(past: PastPhoto, onClose: () -> Unit) {
    val fr = LocalFrench.current
    val old = rememberPastImage(past)
    val scope = rememberCoroutineScope()
    val fonts = rememberCardFonts()
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val painter = remember(fonts, measurer, fr) { CardPainter(fonts, measurer, fr) }

    var mine by remember { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var split by remember { mutableFloatStateOf(.5f) }

    fun use(picked: PickedPhoto?) {
        if (picked == null) return
        loading = true
        scope.launch {
            picked.decoded()?.let { mine = it; zoom = 1f; pan = Offset.Zero; split = .5f }
            loading = false
        }
    }
    val camera = rememberCamera { use(it) }
    val pick = rememberPhotoPicker(1) { use(it.firstOrNull()) }
    val share = rememberShareJpegs()

    fun send() {
        val then = old ?: return
        val now = mine ?: return
        sending = true
        scope.launch {
            val picture = paintPicture(thenNowSize(past.w.toFloat() / past.h)) { thenNowPicture(painter, past, then, now, zoom, pan, today()) }
            val jpeg = withContext(Dispatchers.Default) { runCatching { picture.encodeJpeg(90) }.getOrNull() }
            sending = false
            if (jpeg != null && jpeg.isNotEmpty()) share(listOf(jpeg), thenNowText(past, fr))
        }
    }

    Box(Modifier.fillMaxSize().background(NIGHT)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Retour", "Back"), tint = Color.White) }
                Text(t("Avant / Maintenant", "Then & Now"), color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val image = mine
                Box(
                    Modifier.fillMaxWidth().aspectRatio(past.w.toFloat() / past.h).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF2B2A28))
                        .pointerInput(image) {
                            if (image == null) return@pointerInput
                            detectTransformGestures { _, move, change, _ ->
                                zoom = (zoom * change).coerceIn(1f, 5f)
                                pan = clampPan(image.width, image.height, size.width.toFloat(), size.height.toFloat(), zoom,
                                    pan + Offset(move.x / size.width, move.y / size.height))
                            }
                        }
                        .semantics {
                            contentDescription = if (image == null) past.caption.of(fr)
                            else if (fr) "Photo d'époque et votre photo, comparées" else "The old picture and yours, compared"
                        },
                ) {
                    Canvas(Modifier.fillMaxSize()) { compare(old, image, zoom, pan, split) }
                    Label(past.date.of(fr), Color.Black.copy(alpha = .6f), Modifier.align(Alignment.TopStart).padding(10.dp))
                    if (image != null) Label(t("Aujourd'hui", "Today"), Escale, Modifier.align(Alignment.TopEnd).padding(10.dp))
                    if (old == null || loading) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                }
                if (image == null) {
                    Text(
                        t("Retrouvez l'endroit d'où cette vue a été prise, cadrez comme elle, et prenez votre photo : l'app les compare, puis les met côte à côte pour les partager.",
                          "Find the spot this view was taken from, frame it the same way and take your photo: the app compares them, then puts them side by side to share."),
                        color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium,
                    )
                    if (camera != null) Button(
                        onClick = camera, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White),
                    ) { Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(t("Prendre la photo", "Take the photo")) }
                    OutlinedButton(
                        onClick = pick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = .45f)),
                    ) { Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text(t("Choisir dans mes photos", "Choose from my photos")) }
                } else {
                    Slider(
                        split, { split = it },
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = GOLD, inactiveTrackColor = Color.White.copy(alpha = .3f)),
                        modifier = Modifier.semantics { contentDescription = if (fr) "Curseur autrefois, aujourd'hui" else "Then and now slider" },
                    )
                    Text(
                        t("Glissez le curseur pour comparer. Pincez et déplacez votre photo pour l'aligner sur l'ancienne.",
                          "Slide to compare. Pinch and move your photo to line it up with the old one."),
                        color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall,
                    )
                    Button(
                        onClick = ::send, enabled = !sending && old != null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White),
                    ) {
                        if (sending) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Share, null)
                        Spacer(Modifier.width(8.dp))
                        Text(t("Partager côte à côte", "Share side by side"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (camera != null) TextButton(onClick = camera) {
                            Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp), tint = GOLD); Spacer(Modifier.width(6.dp))
                            Text(t("Reprendre", "Retake"), color = GOLD)
                        }
                        TextButton(onClick = pick) {
                            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp), tint = GOLD); Spacer(Modifier.width(6.dp))
                            Text(t("Changer de photo", "Change photo"), color = GOLD)
                        }
                    }
                }
                Text(past.caption.of(fr), color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    past.credit.of(fr) + " · " + licence(past, fr),
                    color = Color.White.copy(alpha = .55f), style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** A word on the picture, on a dark or coloured pill. */
@Composable
private fun Label(text: String, background: Color, modifier: Modifier) {
    Text(
        text, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        modifier = modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The comparison: the new photo under the old one, which shows left of [split]. */
private fun DrawScope.compare(old: ImageBitmap?, mine: ImageBitmap?, zoom: Float, pan: Offset, split: Float) {
    val frame = Rect(Offset.Zero, size)
    if (mine != null) drawCover(mine, frame, zoom, pan)
    val cut = if (mine == null) size.width else size.width * split
    if (old != null) clipRect(right = cut) { drawCover(old, frame) }
    if (mine == null) return
    val x = size.width * split
    val knob = 15.dp.toPx()
    val y = size.height / 2f
    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
    drawCircle(Color.White, knob, Offset(x, y))
    val a = knob * .45f
    val ink = Color(0xFF2B2A28)
    drawPath(Path().apply { moveTo(x - a * .3f, y - a); lineTo(x - a * 1.3f, y); lineTo(x - a * .3f, y + a); close() }, ink)
    drawPath(Path().apply { moveTo(x + a * .3f, y - a); lineTo(x + a * 1.3f, y); lineTo(x + a * .3f, y + a); close() }, ink)
}

/** Where things go on the shared picture: the two photos, then a band saying what they show. */
private class ThenNowLayout(val size: IntSize, val then: Rect, val now: Rect, val footer: Rect)

private fun thenNowLayout(ratio: Float): ThenNowLayout {
    val pad = 28f
    val gap = 16f
    val band = 200f
    return if (ratio >= 1f) {
        // Wide pictures: one above the other.
        val w = 1200f
        val ph = (w - 2 * pad) / ratio
        val then = Rect(pad, pad, w - pad, pad + ph)
        val now = Rect(pad, then.bottom + gap, w - pad, then.bottom + gap + ph)
        val h = now.bottom + band
        ThenNowLayout(IntSize(w.roundToInt(), h.roundToInt()), then, now, Rect(pad, now.bottom, w - pad, h))
    } else {
        // Tall ones: side by side.
        val ph = 1100f
        val pw = ph * ratio
        val then = Rect(pad, pad, pad + pw, pad + ph)
        val now = Rect(then.right + gap, pad, then.right + gap + pw, pad + ph)
        val w = now.right + pad
        val h = then.bottom + band
        ThenNowLayout(IntSize(w.roundToInt(), h.roundToInt()), then, now, Rect(pad, then.bottom, w - pad, h))
    }
}

/** The shared picture's size for an old picture [ratio] wide for 1 high. */
fun thenNowSize(ratio: Float): IntSize = thenNowLayout(ratio).size

/** The shared picture: then and now, labelled, with what they show and where the old one comes from. */
fun DrawScope.thenNowPicture(p: CardPainter, past: PastPhoto, old: ImageBitmap, mine: ImageBitmap, zoom: Float, pan: Offset, date: LocalDate) {
    val l = thenNowLayout(past.w.toFloat() / past.h)
    drawRect(NIGHT)
    drawCover(old, l.then)
    drawCover(mine, l.now, zoom, pan)
    fun label(text: String, r: Rect, background: Color) {
        val t = p.text(text, p.fonts.titles, 34f, Color.White, FontWeight.ExtraBold, spacing = 1f)
        val corner = Offset(r.left + 18f, r.top + 18f)
        drawRoundRect(background, corner, Size(t.size.width + 32f, t.size.height + 8f), CornerRadius((t.size.height + 8f) / 2))
        drawText(t, topLeft = Offset(corner.x + 16f, corner.y + 4f))
    }
    label(past.date.of(p.fr).uppercase(), l.then, Color.Black.copy(alpha = .62f))
    label((if (p.fr) "AUJOURD'HUI · " else "TODAY · ") + date.year, l.now, Escale)

    val f = l.footer
    val tag = p.text("LH GO", p.fonts.titles, 52f, Escale, FontWeight.ExtraBold)
    val what = p.text(if (p.fr) "Avant / Maintenant" else "Then & Now", FontFamily.Default, 22f, Color.White.copy(alpha = .6f))
    drawText(tag, topLeft = Offset(f.right - tag.size.width, f.top + 30f))
    drawText(what, topLeft = Offset(f.right - what.size.width, f.top + 30f + tag.size.height))
    val room = f.width - max(tag.size.width, what.size.width) - 32f
    val title = p.text(firstSentence(past.caption.of(p.fr)), FontFamily.Default, 32f, Color.White, FontWeight.Bold,
        maxWidth = room, maxLines = 2)
    drawText(title, topLeft = Offset(f.left, f.top + 28f))
    val credit = p.text((if (p.fr) "Photo d'époque : " else "Old picture: ") + past.credit.of(p.fr) + " · " + licence(past, p.fr),
        FontFamily.Default, 21f, Color.White.copy(alpha = .6f), maxWidth = room, maxLines = 2)
    drawText(credit, topLeft = Offset(f.left, f.top + 28f + title.size.height + 12f))
}

/** What goes with the shared picture: what it shows, and the old picture's credit and source. */
private fun thenNowText(past: PastPhoto, fr: Boolean): String {
    val what = firstSentence(past.caption.of(fr))
    val source = if (past.source.isNotBlank()) " — ${past.source}" else ""
    val credit = past.credit.of(fr) + " (" + licence(past, fr) + ")" + source
    return if (fr) "Le Havre, avant et maintenant : $what\nPhoto d'époque : $credit\nvia LH GO"
    else "Le Havre, then and now: $what\nOld picture: $credit\nvia LH GO"
}
