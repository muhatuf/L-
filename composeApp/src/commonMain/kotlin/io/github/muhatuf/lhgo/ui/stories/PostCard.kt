package io.github.muhatuf.lhgo.ui.stories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.data.Community
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.rememberShare
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Gradients for short text-only posts, picked from the author. */
private val TextCardColors = listOf(
    listOf(Color(0xFF0B3C5D), Color(0xFF1F7A8C)),
    listOf(Color(0xFFFF6B35), Color(0xFFE0457B)),
    listOf(Color(0xFF8E3AC1), Color(0xFF0B3C5D)),
    listOf(Color(0xFF2E9E6A), Color(0xFF1F7A8C)),
    listOf(Color(0xFFFFC145), Color(0xFFFF6B35)),
)

fun textCardBrush(seed: String) = Brush.linearGradient(TextCardColors[seed.hashCode().absoluteValue % TextCardColors.size])

/** A short post with no photo is shown big on a colour, Facebook-style. */
fun Story.isTextCard() = photos.isEmpty() && title.isBlank() && text.length <= 180

/**
 * One post, Instagram-style: author, swipeable photos (double-tap to like),
 * actions, likes and caption.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PostCard(
    s: Story,
    onLike: (Story, Boolean) -> Unit,
    onRemove: ((Story) -> Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fr = LocalFrench.current
    val nav = LocalCommunityNav.current
    val share = rememberShare()
    val scope = rememberCoroutineScope()
    val liked = s.likedBy(Auth.uid)
    val mine = s.uid.isNotEmpty() && s.uid == Auth.uid && Auth.hasAccount
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReport by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var burst by remember { mutableIntStateOf(0) }

    Column(modifier.fillMaxWidth()) {
        // Author
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val toProfile = Modifier.clickable(enabled = s.uid.isNotEmpty()) { nav.profile(s.uid) }
            Avatar(s.author, s.authorPhoto, s.authorKey, 38.dp, toProfile)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).then(toProfile)) {
                Text(s.author, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.place.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Place, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(s.place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, t("Options", "Options")) }
                DropdownMenu(menu, { menu = false }) {
                    if (mine) DropdownMenuItem(
                        text = { Text(t("Supprimer", "Delete")) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; confirmDelete = true },
                    ) else {
                        DropdownMenuItem(
                            text = { Text(t("Signaler", "Report")) }, leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                            onClick = { menu = false; confirmReport = true },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Masquer cet auteur", "Hide this author")) }, leadingIcon = { Icon(Icons.Rounded.PersonOff, null) },
                            onClick = { menu = false; Community.block(s.authorKey); onRemove { it.authorKey == s.authorKey } },
                        )
                    }
                }
            }
        }

        // Media
        val likeByDoubleTap = Modifier.pointerInput(s.id) {
            detectTapGestures(onDoubleTap = { burst++; if (!s.likedBy(Auth.uid)) onLike(s, true) })
        }
        when {
            s.photos.isNotEmpty() -> Box(Modifier.fillMaxWidth()) {
                // Instagram's range: from 4:5 portrait to 1.91:1 landscape, set by the first photo.
                val ratio = s.photos.first().aspect.coerceIn(0.8f, 1.91f)
                val pager = rememberPagerState { s.photos.size }
                HorizontalPager(pager, Modifier.fillMaxWidth().aspectRatio(ratio).background(MaterialTheme.colorScheme.surfaceContainer)) { page ->
                    val p = s.photos[page]
                    Box(Modifier.fillMaxSize().then(likeByDoubleTap)) {
                        // The small version shows at once; the large one fades in over it.
                        AsyncImage(p.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        AsyncImage(p.url, s.text.take(80).ifBlank { s.author }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                if (s.photos.size > 1) Text(
                    "${pager.currentPage + 1}/${s.photos.size}",
                    color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .background(Color.Black.copy(alpha = .55f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
                )
                HeartBurst(burst, Modifier.align(Alignment.Center))
                if (s.photos.size > 1) Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(s.photos.size) { i ->
                        Box(Modifier.size(if (i == pager.currentPage) 7.dp else 6.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else .55f)))
                    }
                }
            }
            s.isTextCard() -> Box(
                Modifier.fillMaxWidth().aspectRatio(1.25f).background(textCardBrush(s.authorKey)).then(likeByDoubleTap)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(s.text, color = Color.White, fontSize = if (s.text.length < 70) 26.sp else 20.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = if (s.text.length < 70) 32.sp else 26.sp)
                HeartBurst(burst, Modifier)
            }
        }

        // Actions
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onLike(s, !liked) }) {
                Icon(
                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (liked) t("Je n'aime plus", "Unlike") else t("J'aime", "Like"),
                    tint = if (liked) Color(0xFFE0245E) else MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = {
                // Only web links mean something outside the app (photos kept in Firestore have none).
                val link = s.photos.firstOrNull()?.url?.takeIf { it.startsWith("https://") }?.let { "\n$it" }.orEmpty()
                share((if (fr) "${s.author} sur LH GO : " else "${s.author} on LH GO: ") + s.text.take(300) + link)
            }) { Icon(Icons.Rounded.Share, t("Partager", "Share")) }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (s.likes.isNotEmpty()) Text(
                if (fr) "${s.likes.size} j'aime" else "${s.likes.size} like" + if (s.likes.size > 1) "s" else "",
                style = MaterialTheme.typography.titleSmall,
            )
            if (s.title.isNotBlank()) Text(s.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
            if (s.text.isNotBlank() && !s.isTextCard()) Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s.author) }
                    append("  ")
                    append(s.text)
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp).clickable { expanded = !expanded },
            )
            Text(
                timeAgo(s.timestamp, fr), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

    if (confirmReport) ReportDialog(
        onReport = { confirmReport = false; onRemove { it.id == s.id }; Community.report(s, "user_report") },
        onDismiss = { confirmReport = false },
    )

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(t("Supprimer cette publication ?", "Delete this post?")) },
        text = { Text(t("Elle disparaîtra pour tout le monde, avec ses photos.", "It will disappear for everyone, photos included.")) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch { if (Community.delete(s).isSuccess) onRemove { it.id == s.id } }
            }) { Text(t("Supprimer", "Delete"), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("Annuler", "Cancel")) } },
    )
}

/** The big white heart that pops on a double tap. */
@Composable
fun HeartBurst(trigger: Int, modifier: Modifier) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        scale.snapTo(0f)
        scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 380f))
        delay(380)
        scale.animateTo(0f, tween(160))
    }
    if (scale.value > 0f) Icon(
        Icons.Rounded.Favorite, null, tint = Color.White,
        modifier = modifier.size(108.dp).graphicsLayer {
            scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceIn(0f, 1f)
            shadowElevation = 12f
        },
    )
}

/**
 * Likes with an instant heart: the list updates first, the server after;
 * a failed request puts things back as they were.
 */
@Composable
fun rememberLiker(update: (Story) -> Unit): (Story, Boolean) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(update) {
        { s: Story, on: Boolean ->
            scope.launch {
                if (Auth.token() == null) return@launch
                val uid = Auth.uid ?: return@launch
                update(s.withLike(uid, on))
                if (Community.like(s, on).isFailure) update(s)
            }
            Unit
        }
    }
}
