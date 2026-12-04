package io.github.muhatuf.lhgo.ui.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.muhatuf.lhgo.data.FirebaseError
import io.github.muhatuf.lhgo.data.BAD_WORDS
import io.github.muhatuf.lhgo.data.HIDE_AFTER_REPORTS
import io.github.muhatuf.lhgo.i18n.t
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import io.github.muhatuf.lhgo.data.Story
import io.github.muhatuf.lhgo.i18n.shortDate
import io.github.muhatuf.lhgo.util.PARIS
import io.github.muhatuf.lhgo.util.now
import kotlinx.datetime.toLocalDateTime
import kotlin.math.absoluteValue
import kotlin.time.Instant
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon

/** Ways out of the community screens, provided once by App. */
class CommunityNav(
    val compose: () -> Unit,
    val account: () -> Unit,
    val profile: (uid: String) -> Unit,
    val post: (Story) -> Unit,
)

val LocalCommunityNav = staticCompositionLocalOf { CommunityNav({}, {}, {}, {}) }

/** The sunset ring around stories not seen yet. */
val StoryRing = Brush.linearGradient(listOf(Color(0xFFFFC145), Color(0xFFFF6B35), Color(0xFFE0457B), Color(0xFF8E3AC1)))

private val AvatarColors = listOf(
    Color(0xFF0B3C5D), Color(0xFFFF6B35), Color(0xFF2E9E6A), Color(0xFF8E3AC1),
    Color(0xFFE0457B), Color(0xFF1F7A8C), Color(0xFFB5651D), Color(0xFF5B6470),
)

fun initials(name: String): String =
    name.trim().split(' ', '-', '_', '.').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** A member's photo, or their initials on a colour picked from their id. */
@Composable
fun Avatar(name: String, photo: String?, seed: String, size: Dp, modifier: Modifier = Modifier, ring: Brush? = null) {
    val inner = @Composable {
        Box(
            Modifier.size(size).clip(CircleShape).background(AvatarColors[seed.hashCode().absoluteValue % AvatarColors.size]),
            contentAlignment = Alignment.Center,
        ) {
            if (!photo.isNullOrBlank()) {
                AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (name.isBlank()) {
                // Nobody yet (signed out): a plain silhouette.
                Icon(Icons.Rounded.Person, null,
                    Modifier.size(size * 0.6f), tint = Color.White)
            } else {
                Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp)
            }
        }
    }
    if (ring == null) Box(modifier) { inner() }
    else Box(modifier.border(2.5.dp, ring, CircleShape).padding(4.dp)) { inner() }
}

/** "à l'instant", "il y a 3 h", "il y a 2 j", then a date. */
fun timeAgo(epochMs: Long, fr: Boolean): String {
    if (epochMs <= 0) return ""
    val s = (now().toEpochMilliseconds() - epochMs) / 1000
    return when {
        s < 60 -> if (fr) "à l'instant" else "just now"
        s < 3600 -> if (fr) "il y a ${s / 60} min" else "${s / 60} min ago"
        s < 86_400 -> if (fr) "il y a ${s / 3600} h" else "${s / 3600} h ago"
        s < 7 * 86_400 -> if (fr) "il y a ${s / 86_400} j" else "${s / 86_400} d ago"
        else -> shortDate(Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(PARIS).date, fr)
    }
}

/** A clear sentence for whatever went wrong with an account or a post. */
fun communityError(e: Throwable?, fr: Boolean): String = when ((e as? FirebaseError)?.code) {
    null -> if (fr) "Pas de connexion. Réessayez dans un instant." else "No connection. Please try again shortly."
    "EMAIL_EXISTS" -> if (fr) "Cette adresse a déjà un compte : connectez-vous." else "This email already has an account: sign in instead."
    "INVALID_EMAIL", "MISSING_EMAIL" -> if (fr) "Adresse e-mail invalide." else "That email address isn't valid."
    "WEAK_PASSWORD", "MISSING_PASSWORD" ->
        if (fr) "Mot de passe trop court : 8 caractères minimum." else "Password too short: at least 8 characters."
    "INVALID_LOGIN_CREDENTIALS", "INVALID_PASSWORD", "EMAIL_NOT_FOUND" ->
        if (fr) "E-mail ou mot de passe incorrect." else "Wrong email or password."
    "USER_DISABLED" -> if (fr) "Ce compte a été désactivé." else "This account has been disabled."
    "TOO_MANY_ATTEMPTS_TRY_LATER" -> if (fr) "Trop d'essais. Réessayez dans quelques minutes." else "Too many attempts. Try again in a few minutes."
    "OPERATION_NOT_ALLOWED", "ADMIN_ONLY_OPERATION" ->
        if (fr) "Les comptes ne sont pas encore ouverts. Réessayez bientôt." else "Accounts aren't open yet. Please try again soon."
    "NOT_SIGNED_IN", "INVALID_ID_TOKEN", "TOKEN_EXPIRED", "USER_NOT_FOUND" ->
        if (fr) "Session expirée : reconnectez-vous." else "Session expired: please sign in again."
    "PERMISSION_DENIED" -> if (fr) "Action refusée." else "Not allowed."
    BAD_WORDS -> if (fr) "Ce texte contient un mot que LH GO n'accepte pas (insulte, propos haineux ou contenu sexuel). Merci de le reformuler."
        else "This text contains a word LH GO doesn't accept (an insult, hate speech or sexual content). Please rephrase it."
    else -> if (fr) "Une erreur est survenue (${(e as FirebaseError).code})." else "Something went wrong (${(e as FirebaseError).code})."
}

/** Asks before reporting a post, and says what happens next. */
@Composable
fun ReportDialog(onReport: () -> Unit, onDismiss: () -> Unit, profile: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (profile) t("Signaler ce profil ?", "Report this profile?") else t("Signaler cette publication ?", "Report this post?")) },
        text = {
            Text(if (profile) t(
                "Vous ne verrez plus ses publications. Un modérateur vérifiera son profil et pourra supprimer le compte.",
                "You won't see their posts any more. A moderator will check the profile and may delete the account.",
            ) else t(
                "Elle disparaît tout de suite pour vous. Au bout de $HIDE_AFTER_REPORTS signalements, elle est retirée pour tout le monde en attendant d'être vérifiée.",
                "It disappears for you right away. After $HIDE_AFTER_REPORTS reports, it comes down for everyone until it has been checked.",
            ))
        },
        confirmButton = { TextButton(onClick = onReport) { Text(t("Signaler", "Report")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Annuler", "Cancel")) } },
    )
}
