package io.github.muhatuf.lhgo.ui.account

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import io.github.muhatuf.lhgo.ui.stories.ReportDialog
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.data.Community
import io.github.muhatuf.lhgo.data.Profile
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.monthShort
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.rememberPhotoPicker
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.stories.Avatar
import io.github.muhatuf.lhgo.ui.stories.LocalCommunityNav
import io.github.muhatuf.lhgo.ui.stories.communityError
import io.github.muhatuf.lhgo.ui.stories.isTextCard
import io.github.muhatuf.lhgo.ui.stories.textCardBrush
import io.github.muhatuf.lhgo.util.PARIS
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** "Mon compte": the profile when signed in, otherwise the sign-in form. */
@Composable
fun AccountScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val uid = Auth.uid
    if (Auth.hasAccount && uid != null) {
        ProfileScreen(uid, contentPadding, onBack)
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        BackBar(t("Mon compte", "My account"), onBack)
        AccountForm(
            intro = t("Un compte LH GO pour publier vos photos du Havre, avoir votre profil et retrouver vos publications.",
                      "An LH GO account to post your photos of Le Havre, have a profile and keep your posts together."),
            onDone = {},
        )
        Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 24.dp))
    }
}

/** A member's page: photo, name, bio, counts and their posts in a grid. */
@Composable
fun ProfileScreen(uid: String, contentPadding: PaddingValues, onBack: () -> Unit) {
    val fr = LocalFrench.current
    val nav = LocalCommunityNav.current
    val scope = rememberCoroutineScope()
    val mine = Auth.hasAccount && uid == Auth.uid
    var profile by remember(uid) { mutableStateOf(if (mine) Auth.me else null) }
    var posts by remember(uid) { mutableStateOf<List<Story>?>(null) }
    var failed by remember(uid) { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    LaunchedEffect(uid, attempt) {
        runCatching { Community.profile(uid, fresh = true) }.getOrNull()?.let { profile = it }
        runCatching { Community.storiesBy(uid) }.onSuccess { posts = it; failed = false }.onFailure { failed = true }
    }
    val me = if (mine) Auth.me ?: profile else profile

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            BackBar(me?.name ?: posts?.firstOrNull()?.author ?: t("Profil", "Profile"), onBack) {
                // Someone else's page: report it or hide them (App Store 1.2, Play UGC policy).
                if (!mine) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, t("Plus d'options", "More options")) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Signaler ce profil", "Report this profile")) },
                            leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                            onClick = { menu = false; reporting = true },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Masquer cet auteur", "Hide this author")) },
                            leadingIcon = { Icon(Icons.Rounded.PersonOff, null) },
                            onClick = { menu = false; Community.block(uid); onBack() },
                        )
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (editing && me != null) EditProfile(me, onClose = { editing = false })
            else Header(uid, me, posts, mine, onEdit = { editing = true })
        }
        val list = posts
        when {
            list == null && failed -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState({ attempt++ }, Modifier.padding(16.dp)) }
            list == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("Aucune publication pour l'instant.", "No posts yet."), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mine) TextButton(onClick = nav.compose) { Text(t("Publier ma première photo", "Post my first photo")) }
                }
            }
            else -> items(list, key = { it.id }) { s -> Tile(s) { nav.post(s) } }
        }
        if (mine) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { Auth.signOut(); onBack() }) { Text(t("Se déconnecter", "Sign out")) }
                TextButton(onClick = { deleting = true }) {
                    Text(t("Supprimer mon compte", "Delete my account"), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (deleting) DeleteAccountDialog(onDismiss = { deleting = false }, onDeleted = { deleting = false; onBack() })
    if (reporting) ReportDialog(
        onReport = { reporting = false; Community.reportProfile(uid, "user_report"); onBack() },
        onDismiss = { reporting = false },
        profile = true,
    )
}

@Composable
private fun Header(uid: String, p: Profile?, posts: List<Story>?, mine: Boolean, onEdit: () -> Unit) {
    val fr = LocalFrench.current
    val name = p?.name ?: posts?.firstOrNull()?.author ?: ""
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, p?.photo, uid, 84.dp)
            Spacer(Modifier.width(20.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                Count(posts?.size, t("publications", "posts"))
                Count(posts?.sumOf { it.likes.size }, t("j'aime reçus", "likes"))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(name, style = MaterialTheme.typography.titleMedium)
        if (!p?.bio.isNullOrBlank()) Text(p!!.bio, style = MaterialTheme.typography.bodyMedium)
        // Profiles are only made by the app, but the date is client-written: show sane ones only.
        if ((p?.createdAt ?: 0) > 1_700_000_000_000L) {
            val d = Instant.fromEpochMilliseconds(p!!.createdAt).toLocalDateTime(PARIS).date
            Text(t("Havrais sur LH GO depuis ", "On LH GO since ") + "${monthShort(d.monthNumber, fr)} ${d.year}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (mine) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(t("Modifier le profil", "Edit profile")) }
        }
    }
}

@Composable
private fun Count(n: Int?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n?.toString() ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

/** One square of the grid: the first photo, or the text on its colour. */
@Composable
private fun Tile(s: Story, onClick: () -> Unit) {
    Box(Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick)) {
        val first = s.photos.firstOrNull()
        if (first != null) {
            AsyncImage(first.thumb, s.text.take(60), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (s.photos.size > 1) Icon(Icons.Rounded.Collections, null, Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp), tint = Color.White)
        } else Box(
            Modifier.fillMaxSize().background(if (s.isTextCard()) textCardBrush(s.authorKey) else textCardBrush(s.id)).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(s.title.ifBlank { s.text }, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EditProfile(p: Profile, onClose: () -> Unit) {
    val fr = LocalFrench.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(p.name) }
    var bio by remember { mutableStateOf(p.bio) }
    var photo by remember { mutableStateOf(p.photo) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberPhotoPicker(1) { got ->
        val chosen = got.firstOrNull() ?: run { busy = false; return@rememberPhotoPicker }
        scope.launch {
            Community.uploadAvatar(chosen)
                .onSuccess { url -> photo = url; Auth.updateProfile(p.name, p.bio, url) }
                .onFailure { error = communityError(it, fr) }
            busy = false
        }
    }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(enabled = !busy) { busy = true; pick() }) {
                Avatar(name, photo, p.uid, 84.dp)
                Box(
                    Modifier.align(Alignment.BottomEnd).size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CameraAlt, t("Changer la photo", "Change photo"), Modifier.size(16.dp), tint = Color.White) }
            }
            Spacer(Modifier.width(16.dp))
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else Text(t("Touchez la photo pour la changer.", "Tap the photo to change it."), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(t("Prénom ou pseudo", "First name or nickname")) })
        OutlinedTextField(bio, { bio = it.take(160) }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
            label = { Text(t("Bio", "Bio")) },
            placeholder = { Text(t("Havrais depuis toujours, fan de couchers de soleil…", "Born in Le Havre, sunset chaser…")) },
            supportingText = { Text("${bio.length}/160") })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClose, enabled = !busy) { Text(t("Annuler", "Cancel")) }
            Button(
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        Auth.updateProfile(name, bio, photo).onSuccess { onClose() }.onFailure { error = communityError(it, fr) }
                        busy = false
                    }
                },
                enabled = !busy && name.isNotBlank(),
            ) { Text(t("Enregistrer", "Save")) }
        }
    }
}

@Composable
private fun DeleteAccountDialog(onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val fr = LocalFrench.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(t("Supprimer votre compte ?", "Delete your account?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Votre profil, toutes vos publications, leurs photos et vos « J'aime » seront supprimés définitivement. C'est irréversible.",
                       "Your profile, all your posts, their photos and your likes will be deleted for good. This can't be undone."))
                OutlinedTextField(
                    password, { password = it }, singleLine = true,
                    label = { Text(t("Mot de passe, pour confirmer", "Password, to confirm")) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        Auth.deleteAccount(password).onSuccess { onDeleted() }.onFailure { error = communityError(it, fr) }
                        busy = false
                    }
                },
                enabled = !busy && password.isNotEmpty(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(t("Supprimer définitivement", "Delete for good"), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(t("Annuler", "Cancel")) } },
    )
}
