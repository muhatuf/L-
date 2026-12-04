package io.github.muhatuf.lhgo.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.util.now
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Parameters
import io.ktor.http.contentType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The Firebase session kept on the phone. No email = the anonymous session used for likes. */
@Serializable
data class AuthSession(
    val uid: String,
    val idToken: String,
    val refreshToken: String,
    /** Epoch seconds when [idToken] stops being valid. */
    val expiresAt: Long,
    val email: String? = null,
)

/** A member's public profile (Firestore `users/{uid}`), shown next to their posts. */
@Serializable
data class Profile(
    val uid: String,
    val name: String,
    val bio: String = "",
    val photo: String = "",
    val createdAt: Long = 0,
)

/**
 * Accounts over Firebase Authentication's REST API, so it works the same on
 * Android and iOS: email + password accounts, plus a silent anonymous session
 * for likes. Creating an account upgrades that anonymous session in place
 * (same id), so nothing done before signing up is lost.
 */
object Auth {
    private const val FILE = "auth.json"
    private const val PROFILE = "profile.json"
    /** Set when the profile could not be saved at sign-up (offline): [syncProfile] retries. */
    private const val PENDING = "profile_pending"
    private val lock = Mutex()

    var session by mutableStateOf(load())
        private set

    /** The signed-in member's public profile; null when signed out or anonymous. */
    var me by mutableStateOf(loadProfile())
        private set

    val uid: String? get() = session?.uid
    val email: String? get() = session?.email

    /** True for a real account (email + password), false for nobody or anonymous. */
    val hasAccount: Boolean get() = session?.email != null

    private fun load(): AuthSession? = LocalStore.read(FILE)?.takeIf { it.isNotBlank() }?.let {
        runCatching { Repo.json.decodeFromString(AuthSession.serializer(), it) }.getOrNull()
    }

    private fun loadProfile(): Profile? = LocalStore.read(PROFILE)?.takeIf { it.isNotBlank() }?.let {
        runCatching { Repo.json.decodeFromString(Profile.serializer(), it) }.getOrNull()
    }

    private fun store(s: AuthSession?) {
        session = s
        LocalStore.write(FILE, s?.let { Repo.json.encodeToString(AuthSession.serializer(), it) } ?: "")
    }

    internal fun setMe(p: Profile?) {
        me = p
        LocalStore.write(PROFILE, p?.let { Repo.json.encodeToString(Profile.serializer(), it) } ?: "")
    }

    /**
     * A valid ID token, refreshed when needed. With [createAnonymous], someone
     * with no session gets a silent anonymous one (enough to like a post).
     */
    suspend fun token(createAnonymous: Boolean = true): String? = lock.withLock {
        val s = session
        val nowS = now().epochSeconds
        if (s != null && s.expiresAt - nowS > 120) return@withLock s.idToken
        if (s != null) {
            refresh(s)?.let { return@withLock it }
            // Still signed in means we are just offline; otherwise the session was dropped.
            if (session != null) return@withLock null
        }
        if (!createAnonymous) return@withLock null
        runCatching {
            adopt(identity("accounts:signUp", buildJsonObject { put("returnSecureToken", true) }), null)
        }.getOrNull()?.idToken
    }

    private suspend fun refresh(s: AuthSession): String? {
        val r = runCatching {
            Repo.http.post("${Fb.secureToken}/token?key=${Fb.key}") {
                setBody(FormDataContent(Parameters.build {
                    append("grant_type", "refresh_token")
                    append("refresh_token", s.refreshToken)
                }))
            }
        }.getOrNull() ?: return null // offline: keep the session and try again later
        if (r.status.value !in 200..299) {
            // Revoked, disabled or deleted: this session is over.
            if (r.status.value in 400..499) { store(null); setMe(null) }
            return null
        }
        val o = Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject
        val fresh = s.copy(
            idToken = o.str("id_token"),
            refreshToken = o.str("refresh_token").ifEmpty { s.refreshToken },
            expiresAt = now().epochSeconds + (o.str("expires_in").toLongOrNull() ?: 3600),
        )
        store(fresh)
        return fresh.idToken
    }

    private suspend fun identity(method: String, body: JsonObject, locale: String? = null): JsonObject {
        val r = Repo.http.post("${Fb.identity}/$method?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            // Language of the emails Firebase sends (password reset).
            if (locale != null) header("X-Firebase-Locale", locale)
            setBody(body.toString())
        }.ensureOk()
        return Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject
    }

    private fun sessionFrom(o: JsonObject, email: String?) = AuthSession(
        uid = o.str("localId"),
        idToken = o.str("idToken"),
        refreshToken = o.str("refreshToken"),
        expiresAt = now().epochSeconds + (o.str("expiresIn").toLongOrNull() ?: 3600),
        email = email,
    )

    private fun adopt(o: JsonObject, email: String?): AuthSession = sessionFrom(o, email).also(::store)

    /**
     * Shows the account to the app in one step, session and profile together.
     * Screens switch on [hasAccount]; switching earlier would cancel the
     * sign-up halfway (the form that started it leaves the screen).
     */
    private fun begin(s: AuthSession, p: Profile, saved: Boolean) {
        LocalStore.write(PENDING, if (saved) "" else "1")
        store(s)
        setMe(p)
    }

    /**
     * Keeps the profile on the phone and on the server in step: saves it if
     * sign-up could not (we were offline), fetches it if the phone lost it.
     * Cheap when there is nothing to do.
     */
    suspend fun syncProfile() {
        if (!hasAccount) return
        val p = me
        if (p == null) {
            val id = uid ?: return
            runCatching { Community.profile(id, fresh = true) }.getOrNull()?.let(::setMe)
            return
        }
        if (LocalStore.read(PENDING) != "1") return
        runCatching { Community.saveProfile(p) }.onSuccess { LocalStore.write(PENDING, "") }
    }

    /** Creates an account and its public profile. */
    suspend fun signUp(name: String, email: String, password: String): Result<Profile> = runCatching {
        // Before the account exists, so a refused name doesn't leave one behind.
        if (WordFilter.flagged(name)) throw FirebaseError(BAD_WORDS, 0)
        val mail = email.trim()
        val anon = session?.takeIf { it.email == null }
        val linked = anon?.let {
            // Upgrade the anonymous session: same id, so its likes stay.
            runCatching {
                val tok = token(createAnonymous = false) ?: error("no token")
                identity("accounts:update", buildJsonObject {
                    put("idToken", tok); put("email", mail); put("password", password); put("returnSecureToken", true)
                })
            }.getOrElse { e -> if (e is FirebaseError && e.code == "EMAIL_EXISTS") throw e else null }
        }
        val o = linked ?: identity("accounts:signUp", buildJsonObject {
            put("email", mail); put("password", password); put("returnSecureToken", true)
        })
        val s = sessionFrom(o, mail)
        val p = Profile(s.uid, name.trim().take(40), createdAt = now().toEpochMilliseconds())
        val saved = runCatching { Community.saveProfile(p, s.idToken) }.isSuccess
        begin(s, p, saved)
        p
    }

    suspend fun signIn(email: String, password: String): Result<Profile> = runCatching {
        val mail = email.trim()
        val s = sessionFrom(identity("accounts:signInWithPassword", buildJsonObject {
            put("email", mail); put("password", password); put("returnSecureToken", true)
        }), mail)
        // A failed read throws (we must not overwrite a profile we couldn't see); null means none yet.
        val found = Community.profile(s.uid, fresh = true)
        val p = found ?: Profile(s.uid, mail.substringBefore('@').take(40), createdAt = now().toEpochMilliseconds())
        val saved = found != null || runCatching { Community.saveProfile(p, s.idToken) }.isSuccess
        begin(s, p, saved)
        p
    }

    /** Emails a link to choose a new password, in the app's language. */
    suspend fun resetPassword(email: String, french: Boolean): Result<Unit> = runCatching {
        identity("accounts:sendOobCode", buildJsonObject {
            put("requestType", "PASSWORD_RESET"); put("email", email.trim())
        }, locale = if (french) "fr" else "en")
        Unit
    }

    fun signOut() {
        LocalStore.write(PENDING, "")
        store(null)
        setMe(null)
    }

    /**
     * Deletes the account and everything it published (posts, photos,
     * profile). Asks for the password again: deletion needs a fresh sign-in.
     */
    suspend fun deleteAccount(password: String): Result<Unit> = runCatching {
        val mail = email ?: throw FirebaseError("NOT_SIGNED_IN", 0)
        val s = adopt(identity("accounts:signInWithPassword", buildJsonObject {
            put("email", mail); put("password", password); put("returnSecureToken", true)
        }), mail)
        Community.deleteEverythingOf(s.uid, s.idToken, me?.photo.orEmpty())
        identity("accounts:delete", buildJsonObject { put("idToken", s.idToken) })
        signOut()
    }

    /** Saves a new name, bio and (optionally) photo, already uploaded by [Community.uploadAvatar]. */
    suspend fun updateProfile(name: String, bio: String, photo: String): Result<Profile> = runCatching {
        val cur = me ?: throw FirebaseError("NOT_SIGNED_IN", 0)
        val p = cur.copy(name = name.trim().take(40), bio = bio.trim().take(160), photo = photo)
        Community.saveProfile(p)
        setMe(p)
        // Only once saved, so the profile never points to a deleted photo.
        if (cur.photo.isNotEmpty() && cur.photo != p.photo) Community.dropPhoto(cur.photo)
        p
    }
}

internal fun JsonObject.str(k: String): String = this[k]?.jsonPrimitive?.contentOrNull ?: ""
