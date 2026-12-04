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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.data.Community
import io.github.muhatuf.lhgo.data.Repo
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.platform.PickedPhoto
import io.github.muhatuf.lhgo.platform.PlatformBackHandler
import io.github.muhatuf.lhgo.platform.rememberLocationState
import io.github.muhatuf.lhgo.platform.rememberPhotoPicker
import io.github.muhatuf.lhgo.ui.account.AccountForm
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalUriHandler
import io.github.muhatuf.lhgo.ui.account.TERMS_URL
import io.github.muhatuf.lhgo.ui.explore.BackBar
import io.github.muhatuf.lhgo.ui.theme.Escale
import io.github.muhatuf.lhgo.util.distanceM
import kotlinx.coroutines.launch

const val MAX_PHOTOS = 6

/** Famous spots to tag when we don't know where the phone is. */
private val ICONIC = listOf(
    "Plage du Havre", "Église Saint-Joseph", "MuMa", "Le Volcan", "Jardins suspendus",
    "Catène de containers", "Sainte-Adresse", "Port du Havre",
)

/** New post: photos (up to six), caption and place. Needs an account. */
@Composable
fun ComposeScreen(contentPadding: PaddingValues, onBack: () -> Unit, onPosted: () -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    if (!Auth.hasAccount) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            BackBar(t("Nouvelle publication", "New post"), onBack)
            AccountForm(
                intro = t("Créez votre compte pour publier vos photos. C'est gratuit et ça prend 20 secondes.",
                          "Create your account to post photos. It's free and takes 20 seconds."),
                onDone = {},
            )
            Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 24.dp))
        }
        return
    }

    val scope = rememberCoroutineScope()
    var photos by remember { mutableStateOf<List<PickedPhoto>>(emptyList()) }
    var caption by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0 to 0) }
    var error by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf(ICONIC) }
    val loc = rememberLocationState()
    val pick = rememberPhotoPicker(MAX_PHOTOS - photos.size) { got ->
        photos = (photos + got).take(MAX_PHOTOS)
        preparing = false
    }

    // Suggest the sights closest to where the photo is being posted from.
    LaunchedEffect(loc.position) {
        val here = loc.position ?: return@LaunchedEffect
        val nearby = runCatching { Repo.guide().value.places }.getOrNull().orEmpty()
            .filter { it.group == "see" && distanceM(here, it.lat, it.lon) < 3000 }
            .sortedBy { distanceM(here, it.lat, it.lon) }
            .map { it.name }.distinct().take(4)
        // The closest sights first, then the places everyone knows.
        suggestions = (nearby + ICONIC).distinct().take(10)
    }

    // No leaving halfway through an upload.
    PlatformBackHandler(enabled = sending) {}

    val canPost = !sending && !preparing && (photos.isNotEmpty() || caption.trim().length >= 10)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        BackBar(t("Nouvelle publication", "New post"), { if (!sending) onBack() })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (photos.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable(enabled = !preparing) { preparing = true; pick() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (preparing) CircularProgressIndicator()
                    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.AddAPhoto, null, Modifier.size(44.dp), tint = Escale)
                        Spacer(Modifier.height(8.dp))
                        Text(t("Ajouter des photos", "Add photos"), style = MaterialTheme.typography.titleMedium)
                        Text(t("Jusqu'à $MAX_PHOTOS, dans l'ordre de votre choix", "Up to $MAX_PHOTOS, in the order you pick them"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                AsyncImage(
                    photos.first().full, null,
                    Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentScale = ContentScale.Crop,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(photos) { i, p ->
                        Box(Modifier.size(84.dp)) {
                            AsyncImage(p.thumb, null, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                            if (i == 0) Text(
                                t("Couverture", "Cover"), color = Color.White, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                                    .background(Color.Black.copy(alpha = .6f), RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                            if (!sending) Box(
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp)
                                    .background(Color.Black.copy(alpha = .6f), CircleShape)
                                    .clickable { photos = photos.filterIndexed { j, _ -> j != i } },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Close, t("Retirer", "Remove"), Modifier.size(14.dp), tint = Color.White) }
                        }
                    }
                    if (photos.size < MAX_PHOTOS && !sending) item {
                        Box(
                            Modifier.size(84.dp).clip(RoundedCornerShape(12.dp))
                                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                .clickable(enabled = !preparing) { preparing = true; pick() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (preparing) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.Add, t("Ajouter", "Add"))
                        }
                    }
                }
            }

            OutlinedTextField(
                caption, { caption = it.take(2200) }, Modifier.fillMaxWidth(),
                label = { Text(t("Légende", "Caption")) },
                placeholder = { Text(t("Racontez ce moment… #LeHavre", "Tell the moment… #LeHavre")) },
                minLines = 3, maxLines = 8, enabled = !sending,
                supportingText = { if (caption.length > 1800) Text("${caption.length}/2200") },
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    place, { place = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, enabled = !sending,
                    label = { Text(t("Lieu (facultatif)", "Place (optional)")) },
                    leadingIcon = { Icon(Icons.Rounded.Place, null) },
                )
                if (place.isBlank()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(suggestions) { _, name ->
                        SuggestionChip(onClick = { place = name }, label = { Text(name) })
                    }
                }
            }

            Text(
                t("Restez respectueux. Pas de visages reconnaissables sans accord, ni de données personnelles. Votre publication est visible par tous ; tout contenu contraire aux règles est retiré.",
                  "Be respectful. No recognisable faces without consent, no personal data. Your post is public; content that breaks the rules is removed."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { uri.openUri(TERMS_URL) }) { Text(t("Règles de la communauté", "Community rules")) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            if (sending) {
                val (n, total) = done
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else (n.toFloat() / total).coerceIn(0.05f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (total > 0 && n < total) t("Envoi de la photo ${n + 1} sur $total…", "Uploading photo ${n + 1} of $total…")
                    else t("Publication…", "Posting…"),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(
                onClick = {
                    sending = true; error = null
                    scope.launch {
                        Community.post(caption, place, photos) { n, total -> done = n to total }
                            .onSuccess { FeedScroll.index = 0; FeedScroll.offset = 0; onPosted() }
                            .onFailure { error = communityError(it, fr); sending = false }
                    }
                },
                enabled = canPost,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(t("Publier", "Post")) }
            Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 24.dp))
        }
    }
}
