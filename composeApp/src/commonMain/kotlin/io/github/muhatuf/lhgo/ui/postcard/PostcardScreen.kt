package io.github.muhatuf.lhgo.ui.postcard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.PickedPhoto
import io.github.muhatuf.lhgo.platform.encodeJpeg
import io.github.muhatuf.lhgo.platform.rememberCamera
import io.github.muhatuf.lhgo.platform.rememberPhotoPicker
import io.github.muhatuf.lhgo.platform.rememberShareJpegs
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.util.now
import io.github.muhatuf.lhgo.util.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The longest message and name a card takes. */
private const val MESSAGE_MAX = 240
private const val TO_MAX = 40

/** A photo, decoded for drawing (null if it can't be). */
internal suspend fun PickedPhoto.decoded(): ImageBitmap? =
    withContext(Dispatchers.Default) { runCatching { full.decodeToImageBitmap() }.getOrNull() }

/**
 * The postcard maker: choose or take a photo, pick a look, write on the back,
 * send. Before a photo is chosen, the card shows a drawn harbour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostcardScreen(bottomPadding: PaddingValues, onBack: () -> Unit) {
    val fr = LocalFrench.current
    val fonts = rememberCardFonts()
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val painter = remember(fonts, measurer, fr) { CardPainter(fonts, measurer, fr) }
    val scope = rememberCoroutineScope()

    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(CardStyle.Classic) }
    var message by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var showBack by remember { mutableStateOf(false) }
    var facts by remember { mutableStateOf(CardFacts(today())) }
    LaunchedEffect(Unit) {
        runCatching { Repo.pulse() }.getOrNull()?.let { facts = cardFacts(it.value, today(), now()) }
    }

    fun use(picked: PickedPhoto?) {
        if (picked == null) return
        loading = true
        scope.launch {
            picked.decoded()?.let { photo = it; showBack = false }
            loading = false
        }
    }
    val pick = rememberPhotoPicker(1) { use(it.firstOrNull()) }
    val camera = rememberCamera { use(it) }
    val share = rememberShareJpegs()

    fun send() {
        val image = photo ?: return
        sending = true
        scope.launch {
            val size = cardSize(portrait = image.height >= image.width)
            val front = paintPicture(size) { cardFront(painter, image, style, facts) }
            val back = paintPicture(size) { cardBack(painter, message, to, facts, hints = false) }
            val jpegs = withContext(Dispatchers.Default) { runCatching { listOf(front, back).map { it.encodeJpeg(90) } }.getOrNull() }
            sending = false
            if (jpegs != null && jpegs.all { it.isNotEmpty() }) share(
                jpegs,
                if (fr) "Bons baisers du Havre ! 📮\nCarte postale faite avec LH GO" else "Greetings from Le Havre! 📮\nPostcard made with LH GO",
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(t("Carte postale", "Postcard"), onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val image = photo
            Box(contentAlignment = Alignment.Center) {
                FlipCard(
                    portrait = image == null || image.height >= image.width,
                    showBack = showBack,
                    onFlip = { showBack = !showBack },
                    front = { cardFront(painter, image, style, facts) },
                    back = { cardBack(painter, message, to, facts, hints = true) },
                )
                if (loading) CircularProgressIndicator(color = Color.White)
            }
            if (image == null) {
                Text(
                    t("Votre photo devient une vraie carte postale : « Bons baisers du Havre » devant, votre mot au dos, et sur le cachet la météo et la marée du jour.",
                      "Your photo becomes a real postcard: \"Greetings from Le Havre\" on the front, your words on the back, and the day's weather and tide on the postmark."),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PhotoButtons(camera, pick, first = true)
                Text(
                    t("Tout se fait sur votre téléphone : rien n'est envoyé tant que vous ne partagez pas la carte.",
                      "It's all done on your phone: nothing is sent until you share the card."),
                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TextButton(onClick = { showBack = !showBack }) {
                    Icon(if (showBack) Icons.Rounded.FlipToFront else Icons.Rounded.FlipToBack, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showBack) t("Voir le recto", "See the front") else t("Retourner la carte", "Turn the card over"))
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val styles = listOf(CardStyle.Classic to t("Classique", "Classic"), CardStyle.Retro to t("Rétro", "Retro"), CardStyle.Pop to "Pop")
                    styles.forEachIndexed { i, (s, label) ->
                        SegmentedButton(
                            selected = style == s, onClick = { style = s; showBack = false },
                            shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                        ) { Text(label) }
                    }
                }
                OutlinedTextField(
                    message, { message = it.take(MESSAGE_MAX); showBack = true },
                    label = { Text(t("Votre message", "Your message")) },
                    supportingText = { Text("${message.length} / $MESSAGE_MAX") },
                    minLines = 3, maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    to, { to = it.take(TO_MAX); showBack = true },
                    label = { Text(t("Pour (facultatif)", "To (optional)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = ::send, enabled = !sending,
                    colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    if (sending) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Rounded.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Envoyer la carte", "Send the card"))
                }
                Text(
                    t("Les deux faces partent en photos : par WhatsApp, SMS, e-mail, Instagram…",
                      "Both sides go as pictures: by WhatsApp, text, e-mail, Instagram…"),
                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PhotoButtons(camera, pick, first = false)
            }
        }
    }
}

/** "Take a photo" (when there is a camera) and "Choose a photo". */
@Composable
private fun PhotoButtons(camera: (() -> Unit)?, pick: () -> Unit, first: Boolean) {
    if (first) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (camera != null) Button(
                onClick = camera, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(t("Prendre une photo", "Take a photo"))
            }
            FilledTonalButton(onClick = pick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text(t("Choisir une photo", "Choose a photo"))
            }
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (camera != null) TextButton(onClick = camera) {
            Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Autre photo", "New photo"))
        }
        TextButton(onClick = pick) {
            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Changer de photo", "Change photo"))
        }
    }
}

/** The card, turning over in 3D on a tap; [front] and [back] draw its two sides. */
@Composable
private fun FlipCard(portrait: Boolean, showBack: Boolean, onFlip: () -> Unit, front: DrawScope.() -> Unit, back: DrawScope.() -> Unit) {
    val angle by animateFloatAsState(if (showBack) 180f else 0f, tween(600, easing = FastOutSlowInEasing), label = "flip")
    val side = if (showBack) t("Carte postale, verso", "Postcard, back") else t("Carte postale, recto", "Postcard, front")
    val turn = t("Retourner", "Turn over")
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.heightIn(max = 470.dp).aspectRatio(if (portrait) 2f / 3f else 3f / 2f)
            .graphicsLayer { rotationY = angle; cameraDistance = 16f * density }
            .shadow(10.dp, shape).clip(shape)
            .clickable(onClickLabel = turn, onClick = onFlip)
            .semantics { contentDescription = side },
    ) {
        if (angle <= 90f) Canvas(Modifier.fillMaxSize()) { front() }
        else Canvas(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { back() }
    }
}
