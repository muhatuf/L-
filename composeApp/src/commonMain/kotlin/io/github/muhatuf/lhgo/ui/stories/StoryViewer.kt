package io.github.muhatuf.lhgo.ui.stories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.data.Photo
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.DarkSystemBars
import io.github.muhatuf.lhgo.platform.immersiveDialogProperties
import io.github.muhatuf.lhgo.util.now

/** One photo in the viewer, and the post it belongs to. */
class Slide(val story: Story, val photo: Photo)

/** Everything one author shared this week, oldest first, as Instagram plays it. */
class StoryGroup(val key: String, val uid: String, val name: String, val photo: String, val slides: List<Slide>, val latest: Long, val seen: Boolean)

private const val WEEK_MS = 7L * 24 * 3600 * 1000
private const val SLIDE_MS = 5000

fun storyGroups(feed: List<Story>, seen: Set<String>): List<StoryGroup> {
    val since = now().toEpochMilliseconds() - WEEK_MS
    return feed.filter { it.photos.isNotEmpty() && it.timestamp >= since }
        .groupBy { it.authorKey }
        .map { (key, posts) ->
            val first = posts.first()
            StoryGroup(
                key, first.uid, first.author, first.authorPhoto,
                posts.sortedBy { it.timestamp }.flatMap { p -> p.photos.map { Slide(p, it) } },
                posts.maxOf { it.timestamp },
                posts.all { it.id in seen },
            )
        }
        .sortedWith(compareBy<StoryGroup> { it.seen }.thenByDescending { it.latest })
}

/**
 * Full-screen stories: bars at the top fill up over five seconds; tap right for
 * the next photo, left for the previous one, hold to pause, swipe down to close.
 */
@Composable
fun StoryViewer(
    groups: List<StoryGroup>,
    start: Int,
    current: (String) -> Story?,
    onLike: (Story, Boolean) -> Unit,
    onSeen: (Story) -> Unit,
    /** Report a post, or hide its author: both close the viewer. */
    onReport: (Story) -> Unit,
    onBlock: (Story) -> Unit,
    onClose: () -> Unit,
) {
    val fr = LocalFrench.current
    val nav = LocalCommunityNav.current
    var g by remember { mutableIntStateOf(start.coerceIn(0, groups.lastIndex)) }
    var i by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    // Held by a finger, or a menu is open: the photo stays.
    val stopped = paused || menu || reporting
    var restart by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)

    fun next() {
        when {
            i < groups[g].slides.lastIndex -> i++
            g < groups.lastIndex -> { g++; i = 0 }
            else -> close()
        }
    }
    fun previous() {
        when {
            i > 0 -> i--
            g > 0 -> { g--; i = groups[g].slides.lastIndex }
            else -> restart++
        }
    }

    val group = groups[g]
    val slide = group.slides[i.coerceIn(0, group.slides.lastIndex)]
    val story = current(slide.story.id) ?: slide.story
    val progress = remember(g, i, restart) { Animatable(0f) }

    LaunchedEffect(g, i, restart, stopped) {
        onSeen(slide.story)
        if (stopped) return@LaunchedEffect
        val left = ((1f - progress.value) * SLIDE_MS).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(left, easing = LinearEasing))
        next()
    }

    Dialog(onDismissRequest = onClose, properties = immersiveDialogProperties()) {
        DarkSystemBars()
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .pointerInput(g, i) {
                    detectTapGestures(
                        onPress = { paused = true; tryAwaitRelease(); paused = false },
                        onTap = { pos -> if (pos.x < size.width * 0.3f) previous() else next() },
                    )
                }
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = { if (dy > 160f) close() },
                        onVerticalDrag = { change, amount -> dy += amount; change.consume() },
                    )
                },
        ) {
            AsyncImage(slide.photo.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            AsyncImage(slide.photo.url, story.text.take(80).ifBlank { story.author }, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            // Fetch the next photo early so tapping through feels instant.
            val upcoming = group.slides.getOrNull(i + 1) ?: groups.getOrNull(g + 1)?.slides?.firstOrNull()
            if (upcoming != null) AsyncImage(upcoming.photo.url, null, Modifier.size(1.dp).alpha(0f))

            // Top: progress bars and author
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent)))
                    .statusBarsPadding().padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 16.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    group.slides.indices.forEach { j ->
                        val fill = when {
                            j < i -> 1f
                            j == i -> progress.value
                            else -> 0f
                        }
                        Box(Modifier.weight(1f).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .35f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Color.White))
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val toProfile = Modifier.clickable(enabled = group.uid.isNotEmpty()) { close(); nav.profile(group.uid) }
                    Avatar(group.name, group.photo, group.key, 32.dp, toProfile)
                    Spacer(Modifier.width(8.dp))
                    Text(group.name, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = toProfile)
                    Spacer(Modifier.width(8.dp))
                    Text(timeAgo(story.timestamp, fr), color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    val mine = story.uid.isNotEmpty() && story.uid == Auth.uid && Auth.hasAccount
                    if (!mine) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, t("Options", "Options"), tint = Color.White) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(t("Signaler", "Report")) }, leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                                onClick = { menu = false; reporting = true },
                            )
                            DropdownMenuItem(
                                text = { Text(t("Masquer cet auteur", "Hide this author")) }, leadingIcon = { Icon(Icons.Rounded.PersonOff, null) },
                                onClick = { menu = false; onBlock(story) },
                            )
                        }
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, t("Fermer", "Close"), tint = Color.White) }
                }
            }

            // Bottom: place, caption, like
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .7f))))
                    .navigationBarsPadding().padding(start = 16.dp, end = 8.dp, top = 28.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    if (story.place.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Place, null, Modifier.size(15.dp), tint = Color.White)
                        Text(story.place, color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                    if (story.text.isNotBlank()) Text(
                        story.text, color = Color.White, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                val liked = story.likedBy(Auth.uid)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onLike(story, !liked) }) {
                        Icon(
                            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (liked) t("Je n'aime plus", "Unlike") else t("J'aime", "Like"),
                            tint = if (liked) Color(0xFFFF3B6B) else Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    if (story.likes.isNotEmpty()) Text("${story.likes.size}", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (reporting) ReportDialog(onReport = { reporting = false; onReport(story) }, onDismiss = { reporting = false })
    }
}
