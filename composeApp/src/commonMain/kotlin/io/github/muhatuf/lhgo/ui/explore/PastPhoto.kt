package io.github.muhatuf.lhgo.ui.explore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.muhatuf.lhgo.data.PastPhoto
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.DarkSystemBars
import io.github.muhatuf.lhgo.platform.immersiveDialogProperties
import io.github.muhatuf.lhgo.res.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import io.github.muhatuf.lhgo.ui.theme.Escale

/** The last few pictures decoded, so stepping back and forth along a tour doesn't decode them again. */
private val decoded = LinkedHashMap<String, ImageBitmap>()

/** [photo]'s picture, once read and decoded (null until then, or if it can't be). */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun rememberPastImage(photo: PastPhoto?): ImageBitmap? {
    var image by remember(photo) { mutableStateOf(photo?.let { decoded[it.path] }) }
    LaunchedEffect(photo) {
        val p = photo ?: return@LaunchedEffect
        if (image != null) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.Default) {
            runCatching { Res.readBytes(p.path).decodeToImageBitmap() }.getOrNull()
        } ?: return@LaunchedEffect
        decoded[p.path] = bitmap
        while (decoded.size > 4) decoded.remove(decoded.keys.first())
        image = bitmap
    }
    return image
}

/** A small "back then" picture over the tour's map; a tap opens it. */
@Composable
fun PastThumb(photo: PastPhoto, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val fr = LocalFrench.current
    val image = rememberPastImage(photo)
    val label = t("Voir ce lieu autrefois", "See this place in the past")
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(12.dp), shadowElevation = 6.dp,
        modifier = modifier.semantics { contentDescription = label },
    ) {
        Box(Modifier.size(width = 108.dp, height = 80.dp).background(Color(0xFF2B2A28))) {
            if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f))))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(t("Autrefois", "Back then"), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(
                    photo.date.of(fr), color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * [photo] on the whole screen, to pinch closer, with its story and where it
 * comes from; [onRetake], when given, offers to take the same view today.
 */
@Composable
fun PastViewer(photo: PastPhoto, onRetake: (() -> Unit)? = null, onClose: () -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val image = rememberPastImage(photo)
    var scale by remember(photo) { mutableFloatStateOf(1f) }
    var offset by remember(photo) { mutableStateOf(Offset.Zero) }
    var captionShown by remember(photo) { mutableStateOf(true) }
    Dialog(onDismissRequest = onClose, properties = immersiveDialogProperties()) {
        DarkSystemBars()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (image == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            else Image(
                image, photo.caption.of(fr),
                Modifier.fillMaxSize()
                    .pointerInput(photo) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale == 1f) Offset.Zero else offset + pan
                        }
                    }
                    .pointerInput(photo) {
                        detectTapGestures(
                            onTap = { captionShown = !captionShown },
                            onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f },
                        )
                    }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                contentScale = ContentScale.Fit,
            )
            if (captionShown) Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f))))
                    .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(photo.date.of(fr), color = Color(0xFFF2C28B), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(photo.caption.of(fr), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Text(
                    photo.credit.of(fr) + " · " + (if (photo.publicDomain) t("domaine public", "public domain") else photo.licence),
                    color = Color.White.copy(alpha = .65f), style = MaterialTheme.typography.labelSmall,
                )
                Row {
                    if (photo.source.isNotBlank()) TextButton(onClick = { uri.openUri(photo.source) }) {
                        Text(t("Source", "Source"), color = Color(0xFFF2C28B))
                    }
                    photo.licenceUrl?.let { url ->
                        TextButton(onClick = { uri.openUri(url) }) { Text(t("Licence", "Licence"), color = Color(0xFFF2C28B)) }
                    }
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.statusBarsPadding().padding(8.dp)
                    .background(Color.Black.copy(alpha = .45f), RoundedCornerShape(50)),
            ) { Icon(Icons.Rounded.Close, t("Fermer", "Close"), tint = Color.White) }
            if (onRetake != null) Button(
                onClick = onRetake,
                colors = ButtonDefaults.buttonColors(containerColor = Escale, contentColor = Color.White),
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
            ) {
                Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Refaire la photo", "Retake it today"))
            }
        }
    }
}
