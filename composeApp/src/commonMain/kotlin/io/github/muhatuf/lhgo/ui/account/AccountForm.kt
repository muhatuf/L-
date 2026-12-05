package io.github.muhatuf.lhgo.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.data.Auth
import io.github.muhatuf.lhgo.i18n.LocalFrench
import io.github.muhatuf.lhgo.i18n.t
import io.github.muhatuf.lhgo.ui.stories.communityError
import kotlinx.coroutines.launch

const val PRIVACY_URL = "https://muhatuf.github.io/L-/privacy.html"
/** The terms of use and community rules everyone accepts when creating an account (App Store guideline 1.2). */
const val TERMS_URL = "https://muhatuf.github.io/L-/terms.html"
/** The legal notice: who publishes LH GO and who hosts it. */
const val LEGAL_URL = "https://muhatuf.github.io/L-/legal.html"
/** Where anyone can reach us: questions, problems, a post to take down, data requests. */
const val CONTACT_EMAIL = "contact@zolamir.com"
/** A new e-mail to [CONTACT_EMAIL]. Opening it fails on a phone without a mail app: show the address too. */
const val SUPPORT_URL = "mailto:$CONTACT_EMAIL?subject=LH%20GO"

/** Create an account or sign in, with email and password. */
@Composable
fun AccountForm(intro: String?, onDone: () -> Unit) {
    val fr = LocalFrench.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var accepted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    val emailOk = email.trim().let { it.contains('@') && it.substringAfter('@').contains('.') && !it.contains(' ') }
    val ready = !busy && emailOk && if (creating) name.isNotBlank() && password.length >= 8 && accepted else password.isNotEmpty()

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        intro?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(creating, { creating = true; error = null; info = null }, SegmentedButtonDefaults.itemShape(0, 2)) {
                Text(t("Créer un compte", "Create account"))
            }
            SegmentedButton(!creating, { creating = false; error = null; info = null }, SegmentedButtonDefaults.itemShape(1, 2)) {
                Text(t("Se connecter", "Sign in"))
            }
        }
        if (creating) OutlinedTextField(
            name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(t("Prénom ou pseudo", "First name or nickname")) },
            supportingText = { Text(t("Affiché sur vos publications.", "Shown on your posts.")) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            email, { email = it.trim().take(120) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(t("Adresse e-mail", "Email address")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            password, { password = it.take(128) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(t("Mot de passe", "Password")) },
            supportingText = { if (creating) Text(t("8 caractères minimum.", "At least 8 characters.")) },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        if (showPassword) t("Masquer", "Hide") else t("Afficher", "Show"))
                }
            },
        )
        if (creating) Column {
            // The whole sentence ticks the box, not just the box.
            Row(
                Modifier.fillMaxWidth().toggleable(accepted, enabled = !busy, role = Role.Checkbox) { accepted = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(accepted, onCheckedChange = null, Modifier.padding(12.dp), enabled = !busy)
                Text(
                    t("J'ai 15 ans ou plus et j'accepte les conditions d'utilisation et les règles de la communauté : aucun contenu injurieux, haineux, violent ou sexuel n'est toléré, et les comptes qui ne les respectent pas sont supprimés.",
                      "I am 15 or older and accept the terms of use and community rules: no abusive, hateful, violent or sexual content is tolerated, and accounts that break them are deleted."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = { uri.openUri(TERMS_URL) }) { Text(t("Lire les conditions", "Read the terms")) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
        Button(
            onClick = {
                busy = true; error = null; info = null
                scope.launch {
                    val result = if (creating) Auth.signUp(name, email, password) else Auth.signIn(email, password)
                    busy = false
                    result.onSuccess { password = ""; onDone() }.onFailure { error = communityError(it, fr) }
                }
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.height(22.dp), strokeWidth = 2.dp)
            else Text(if (creating) t("Créer mon compte", "Create my account") else t("Me connecter", "Sign in"))
        }
        if (!creating) TextButton(
            onClick = {
                busy = true; error = null
                scope.launch {
                    Auth.resetPassword(email, fr)
                        .onSuccess {
                            info = t2(fr, "Si un compte existe pour cette adresse, un e-mail pour choisir un nouveau mot de passe vient de partir.",
                                "If an account exists for this address, an email to choose a new password is on its way.")
                        }
                        .onFailure { error = communityError(it, fr) }
                    busy = false
                }
            },
            enabled = emailOk && !busy,
        ) { Text(t("Mot de passe oublié ?", "Forgot password?")) }
        Text(
            t("Votre e-mail sert à vous connecter, et à vous écrire seulement si la modération concerne votre compte : il n'est jamais affiché. Votre prénom, votre photo de profil et vos publications sont publics. Vous pouvez supprimer votre compte à tout moment.",
              "Your email is used to sign in, and to write to you only if moderation concerns your account: it is never shown. Your name, profile photo and posts are public. You can delete your account at any time."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { uri.openUri(PRIVACY_URL) }) { Text(t("Politique de confidentialité", "Privacy policy")) }
    }
}

private fun t2(fr: Boolean, a: String, b: String) = if (fr) a else b
