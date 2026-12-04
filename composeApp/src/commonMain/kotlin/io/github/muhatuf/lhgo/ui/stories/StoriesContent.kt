package io.github.muhatuf.lhgo.ui.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.data.Community
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.ui.theme.Escale

/** Where the feed was scrolled, so a trip to a profile and back lands in the same place. */
internal object FeedScroll {
    var index = 0
    var offset = 0
}

@Composable
fun StoriesContent(contentPadding: PaddingValues) {
    val nav = LocalCommunityNav.current
    var stories by remember { mutableStateOf(Community.lastFeed) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var seen by remember { mutableStateOf(Community.seen()) }
    var viewing by remember { mutableStateOf<Pair<List<StoryGroup>, Int>?>(null) }
    val listState = rememberLazyListState(FeedScroll.index, FeedScroll.offset)
    DisposableEffect(Unit) {
        onDispose { FeedScroll.index = listState.firstVisibleItemIndex; FeedScroll.offset = listState.firstVisibleItemScrollOffset }
    }

    LaunchedEffect(attempt) {
        if (!Community.enabled) return@LaunchedEffect
        Auth.syncProfile()
        runCatching { Community.stories() }
            .onSuccess { stories = it; failed = false }
            .onFailure { if (stories == null) failed = true }
    }

    val update: (Story) -> Unit = remember { { s -> stories = stories?.map { if (it.id == s.id) s else it } } }
    val like = rememberLiker(update)
    val remove: ((Story) -> Boolean) -> Unit = { pred -> stories = stories?.filterNot(pred) }
    val list = stories
    val groups = remember(list, seen) { storyGroups(list.orEmpty(), seen) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 96.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("Le Havre en photos, par les Havrais.", "Le Havre in photos, by locals."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (Community.enabled) AccountButton()
                }
            }
            if (!Community.enabled) {
                item {
                    LCard(Modifier.padding(16.dp)) {
                        Text(t("Bientôt disponible.", "Coming soon."), style = MaterialTheme.typography.titleMedium)
                        Text(t("Le partage de photos n'est pas encore configuré sur cette version.",
                               "Photo sharing isn't configured in this build yet."), style = MaterialTheme.typography.bodySmall)
                    }
                }
                return@LazyColumn
            }
            item {
                Circles(groups, onOpen = { viewing = groups to it }, onCompose = nav.compose)
                HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
            when {
                list == null && failed -> item { ErrorState({ attempt++ }, Modifier.padding(16.dp)) }
                list == null -> item { Loading(Modifier.padding(32.dp)) }
                list.isEmpty() -> item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.AddAPhoto, null, Modifier.size(48.dp), tint = Escale)
                        Spacer(Modifier.height(12.dp))
                        Text(t("Partagez la première photo du Havre", "Share the first photo of Le Havre"),
                            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Text(t("Un coucher de soleil, une rue, un moment : montrez votre Havre.",
                               "A sunset, a street, a moment: show your Le Havre."),
                            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = nav.compose) { Text(t("Publier", "Post")) }
                    }
                }
                else -> items(list, key = { it.id }) { s ->
                    PostCard(s, onLike = like, onRemove = remove, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))
                }
            }
        }
        if (Community.enabled) ExtendedFloatingActionButton(
            onClick = nav.compose,
            icon = { Icon(Icons.Rounded.AddAPhoto, t("Publier", "Post")) },
            text = { Text(t("Publier", "Post")) },
            // Shrinks to its icon once the feed scrolls, so it hides less of the posts.
            expanded = listState.firstVisibleItemIndex == 0,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        )
    }

    viewing?.let { (frozen, start) ->
        StoryViewer(
            frozen, start,
            current = { id -> stories?.firstOrNull { it.id == id } },
            onLike = like,
            onSeen = { s -> if (s.id !in seen) { Community.markSeen(listOf(s.id)); seen = seen + s.id } },
            onReport = { s -> viewing = null; remove { it.id == s.id }; Community.report(s, "user_report") },
            onBlock = { s -> viewing = null; Community.block(s.authorKey); remove { it.authorKey == s.authorKey } },
            onClose = { viewing = null },
        )
    }
}

/** The signed-in member's photo (to their profile), or a sign-in button. */
@Composable
private fun AccountButton() {
    val nav = LocalCommunityNav.current
    val me = Auth.me
    val uid = Auth.uid
    if (Auth.hasAccount && me != null && uid != null) {
        Avatar(me.name, me.photo, uid, 36.dp, Modifier.padding(end = 8.dp).clickable { nav.profile(uid) })
    } else {
        TextButton(onClick = nav.account) { Text(t("Se connecter", "Sign in")) }
    }
}

/** Story circles: "you" first (to post), then this week's authors, unseen first. */
@Composable
private fun Circles(groups: List<StoryGroup>, onOpen: (Int) -> Unit, onCompose: () -> Unit) {
    val me = Auth.me
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            CircleItem(t("Vous", "You"), onCompose) {
                Box {
                    Avatar(me?.name.orEmpty(), me?.photo, if (me != null) Auth.uid ?: "me" else "me", 64.dp,
                        ring = SolidColor(MaterialTheme.colorScheme.outlineVariant))
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(24.dp)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .background(Escale, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, t("Publier", "Post"), Modifier.size(16.dp), tint = Color.White) }
                }
            }
        }
        itemsIndexed(groups, key = { _, g -> g.key }) { index, g ->
            CircleItem(g.name.substringBefore(' '), { onOpen(index) }) {
                // No profile photo? Their latest photo makes a livelier circle.
                Avatar(g.name, g.photo.ifBlank { g.slides.last().photo.thumb }, g.key, 64.dp,
                    ring = if (g.seen) SolidColor(MaterialTheme.colorScheme.outlineVariant) else StoryRing)
            }
        }
    }
}

@Composable
private fun CircleItem(label: String, onClick: () -> Unit, avatar: @Composable () -> Unit) {
    Column(Modifier.width(76.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        avatar()
        Spacer(Modifier.height(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A single post on its own page (from a profile grid). */
@Composable
fun PostScreen(story: Story, contentPadding: PaddingValues, onBack: () -> Unit) {
    var s by remember { mutableStateOf(story) }
    val like = rememberLiker { s = it }
    Column(Modifier.fillMaxSize()) {
        io.github.muhatuf.lhgo.ui.explore.BackBar(t("Publication", "Post"), onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            item { PostCard(s, onLike = like, onRemove = { onBack() }, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}
