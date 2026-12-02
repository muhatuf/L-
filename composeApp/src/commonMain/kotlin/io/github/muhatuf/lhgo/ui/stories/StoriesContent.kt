package io.github.muhatuf.lhgo.ui.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Community
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.rememberImagePicker
import io.github.muhatuf.lhgo.ui.components.ErrorState
import io.github.muhatuf.lhgo.ui.components.LCard
import io.github.muhatuf.lhgo.ui.components.Loading
import io.github.muhatuf.lhgo.util.PARIS
import kotlinx.coroutines.launch
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

@Composable
fun StoriesContent(contentPadding: PaddingValues, showTitle: Boolean = true) {
    val scope = rememberCoroutineScope()
    var stories by remember { mutableStateOf<List<Story>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var composing by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        if (!Community.enabled) return@LaunchedEffect
        runCatching { Community.stories() }.onSuccess { stories = it; failed = false }.onFailure { failed = true }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    if (showTitle) Text(t("Havrais", "Locals"), style = MaterialTheme.typography.headlineLarge)
                    Text(
                        t("Vos histoires et vos photos du Havre, partagées par les Havrais.",
                          "Your stories and photos of Le Havre, shared by locals."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!Community.enabled) {
                item {
                    LCard {
                        Text(t("Bientôt disponible.", "Coming soon."), style = MaterialTheme.typography.titleMedium)
                        Text(t("Le partage d'histoires n'est pas encore configuré sur cette version.",
                               "Story sharing isn't configured in this build yet."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                return@LazyColumn
            }
            if (composing) item { Composer(onDone = { composing = false }, onPosted = { attempt++ }) }
            val list = stories
            when {
                list != null && list.isEmpty() -> item {
                    LCard {
                        Text(t("Aucune histoire publiée pour l'instant.", "No stories published yet."), style = MaterialTheme.typography.titleMedium)
                        Text(t("Soyez le premier à raconter votre Havre.", "Be the first to tell your Le Havre story."),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                list != null -> items(list, key = { it.id }) { s ->
                    StoryCard(s, onHide = { gone -> stories = stories?.filterNot(gone) })
                }
                failed -> item { ErrorState({ attempt++ }) }
                else -> item { Loading() }
            }
        }
        if (Community.enabled && !composing) {
            ExtendedFloatingActionButton(
                onClick = { composing = true },
                icon = { Icon(Icons.Rounded.Edit, null) },
                text = { Text(t("Raconter", "Share a story")) },
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            )
        }
    }
}

@Composable
private fun StoryCard(s: Story, onHide: ((Story) -> Boolean) -> Unit) {
    val fr = LocalFrench.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LCard(onClick = { expanded = !expanded }) {
        s.imageUrls.firstOrNull()?.let {
            AsyncImage(it, null, Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.small),
                contentScale = ContentScale.Crop)
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                val date = if (s.timestamp > 0) shortDate(Instant.fromEpochMilliseconds(s.timestamp).toLocalDateTime(PARIS).date, fr) else ""
                Text(listOf(s.author, date).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, t("Options", "Options")) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(t("Signaler", "Report")) }, leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                        onClick = { menu = false; onHide { it.id == s.id }; scope.launch { Community.report(s, "user_report") } },
                    )
                    if (s.author.isNotBlank()) DropdownMenuItem(
                        text = { Text(t("Masquer cet auteur", "Hide this author")) }, leadingIcon = { Icon(Icons.Rounded.PersonOff, null) },
                        onClick = { menu = false; Community.block(s.author); onHide { it.author == s.author } },
                    )
                }
            }
        }
        if (s.text.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(s.text, style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Composer(onDone: () -> Unit, onPosted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    val pick = rememberImagePicker { bytes -> if (bytes != null) photo = bytes }

    LCard(color = MaterialTheme.colorScheme.surfaceContainer) {
        if (result == true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Text(t("Merci ! Votre histoire est publiée.", "Thank you! Your story is live."),
                    style = MaterialTheme.typography.titleSmall)
            }
            TextButton(onClick = onDone) { Text(t("Fermer", "Close")) }
            return@LCard
        }
        Text(t("Raconter votre Havre", "Tell your Le Havre story"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text(t("Titre", "Title")) }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(text, { text = it.take(2000) }, Modifier.fillMaxWidth().height(140.dp), label = { Text(t("Votre histoire", "Your story")) })
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(author, { author = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(t("Prénom ou pseudo (facultatif)", "First name or nickname (optional)")) })
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = pick) {
            Icon(if (photo != null) Icons.Rounded.Check else Icons.Rounded.AddAPhoto, null)
            Spacer(Modifier.width(8.dp))
            Text(if (photo != null) t("Photo ajoutée", "Photo added") else t("Ajouter une photo", "Add a photo"))
        }
        Text(
            t("Restez respectueux. Pas de données personnelles ni de visages identifiables sans accord. Tout contenu signalé peut être retiré.",
              "Be respectful. No personal data or identifiable faces without consent. Reported content may be removed."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        if (result == false) Text(t("L'envoi a échoué. Réessayez plus tard.", "Sending failed. Please try again later."),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDone) { Text(t("Annuler", "Cancel")) }
            Spacer(Modifier.weight(1f))
            Button(
                enabled = !sending && title.isNotBlank() && text.length >= 10,
                onClick = {
                    sending = true
                    scope.launch {
                        result = Community.submit(title, text, author, photo).isSuccess
                        sending = false
                        if (result == true) onPosted()
                    }
                },
            ) {
                if (sending) CircularProgressIndicator(Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                else Text(t("Envoyer", "Send"))
            }
        }
    }
}
