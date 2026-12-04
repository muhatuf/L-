package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.PickedPhoto
import io.github.muhatuf.lhgo.util.now
import kotlin.time.Duration.Companion.minutes
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** One photo of a post: the large image, a small one for grids, and its size. */
data class Photo(val url: String, val thumb: String, val w: Int, val h: Int) {
    val aspect: Float get() = if (w > 0 && h > 0) w.toFloat() / h else 1f
}

data class Story(
    val id: String,
    /** The author's account id; empty for posts made before accounts existed. */
    val uid: String,
    val author: String,
    val authorPhoto: String,
    /** Only on older posts, which had a title. */
    val title: String,
    val text: String,
    val place: String,
    val photos: List<Photo>,
    val timestamp: Long,
    val likes: Set<String>,
    /** Who reported it: [HIDE_AFTER_REPORTS] of them take it off the feed. */
    val reporters: Set<String> = emptySet(),
) {
    /** Groups posts by author, for story circles and blocking. */
    val authorKey: String get() = uid.ifEmpty { "name:$author" }
    fun likedBy(id: String?) = id != null && id in likes
    fun withLike(id: String, on: Boolean) = copy(likes = if (on) likes + id else likes - id)
}

/**
 * Community posts over Firebase's REST APIs, so the same code runs on Android
 * and iOS. Reading needs nothing; liking uses the silent anonymous session;
 * posting needs an account ([Auth.hasAccount]).
 *
 * Moderation: posts go live at once (isCurated = true), once their text has
 * passed [WordFilter] (the server checks it too). Readers can report a post: it
 * disappears for them, a note goes to `reports`, and the [HIDE_AFTER_REPORTS]th
 * different reader takes it off everyone's feed (isCurated = false) until the
 * moderator restores or deletes it in the console. Readers can also hide an
 * author, on their phone.
 */
object Community {
    val enabled: Boolean get() = FirebaseConfig.enabled

    /** The last feed loaded, so coming back to it is instant. */
    var lastFeed: List<Story>? = null
        private set

    /** When [lastFeed] came from the server. */
    private var lastFeedAt: Instant? = null

    /** The home screen's own short list of the newest posts, and when it was read. */
    private var newest: Pair<Instant, List<Story>>? = null

    private val profiles = HashMap<String, Profile>()

    /** Outlives the screens, so a report still goes out once its post has left the screen. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // ---- reading ----------------------------------------------------------

    private suspend fun runQuery(query: JsonObject, tok: String?): List<JsonObject> {
        val r = Repo.http.post("${Fb.documents}:runQuery?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            if (tok != null) header("Authorization", "Bearer $tok")
            setBody(buildJsonObject { put("structuredQuery", query) }.toString())
        }.ensureOk()
        return Repo.json.parseToJsonElement(r.bodyAsText()).jsonArray
            .mapNotNull { it.jsonObject["document"]?.jsonObject }
    }

    private fun where(field: String, value: JsonObject) = buildJsonObject {
        put("fieldFilter", buildJsonObject {
            put("field", buildJsonObject { put("fieldPath", field) })
            put("op", "EQUAL")
            put("value", value)
        })
    }

    private fun allOf(vararg filters: JsonObject) = buildJsonObject {
        put("compositeFilter", buildJsonObject { put("op", "AND"); put("filters", JsonArray(filters.toList())) })
    }

    private fun storiesQuery(filter: JsonObject, newestFirst: Boolean, limit: Int) = buildJsonObject {
        put("from", jsonArrayOf(buildJsonObject { put("collectionId", "stories") }))
        put("where", filter)
        if (newestFirst) put("orderBy", jsonArrayOf(buildJsonObject {
            put("field", buildJsonObject { put("fieldPath", "timestamp") })
            put("direction", "DESCENDING")
        }))
        put("limit", limit)
    }

    private fun parse(doc: JsonObject): Story {
        val f = doc.fields()
        val photos = f.maps("photos").map {
            val url = it.str("url")
            Photo(url, it.str("thumb").ifEmpty { url }, it.long("w").toInt(), it.long("h").toInt())
        }.filter { it.url.isNotEmpty() }.ifEmpty { f.strings("imageUrls").map { Photo(it, it, 0, 0) } }
        return Story(
            id = doc.docId(),
            uid = f.str("uid"),
            author = f.str("author").ifBlank { "Anonyme" },
            authorPhoto = f.str("authorPhoto"),
            title = f.str("title"),
            text = f.str("description"),
            place = f.str("place"),
            photos = photos,
            timestamp = f.millis("timestamp"),
            likes = f.strings("likes").toSet(),
            reporters = f.strings("reporters").toSet(),
        )
    }

    /** The newest published posts, with each author's current name and photo. */
    suspend fun stories(): List<Story> {
        val tok = Auth.token(createAnonymous = false)
        val published = where("isCurated", fsBool(true))
        val docs = try {
            runQuery(storiesQuery(published, newestFirst = true, limit = 80), tok)
        } catch (e: FirebaseError) {
            // Until the (isCurated, timestamp) index exists, read without ordering.
            if (e.code == "FAILED_PRECONDITION") runQuery(storiesQuery(published, newestFirst = false, limit = 150), tok)
            else throw e
        }
        val list = withCurrentAuthors(docs.map(::parse).filter(::visible).sortedByDescending { it.timestamp })
        lastFeed = list
        lastFeedAt = now()
        return list
    }

    /**
     * The newest published posts, for the photo of the day on the home screen.
     * That screen opens far more often than the feed, and Firestore's free tier
     * counts every document read, so: the Havrais feed if it was loaded in the
     * last half hour, else the 20 newest posts, at most once every half hour
     * (two minutes when pulled to refresh). Without the feed's index (see
     * docs/PUBLISHING.md) it reads nothing rather than the whole collection.
     */
    suspend fun newestStories(refresh: Boolean = false): List<Story> {
        val t = now()
        val fresh = if (refresh) 2.minutes else 30.minutes
        val feed = lastFeed
        val feedAt = lastFeedAt
        if (feed != null && feedAt != null && t - feedAt < fresh) return feed.filter(::visible)
        newest?.let { (at, list) -> if (t - at < fresh) return list.filter(::visible) }
        val tok = Auth.token(createAnonymous = false)
        val list = try {
            withCurrentAuthors(runQuery(storiesQuery(where("isCurated", fsBool(true)), newestFirst = true, limit = 20), tok)
                .map(::parse).filter(::visible).sortedByDescending { it.timestamp })
        } catch (e: FirebaseError) {
            if (e.code != "FAILED_PRECONDITION") throw e
            emptyList()
        }
        newest = t to list
        return list
    }

    private fun updateNewest(change: (List<Story>) -> List<Story>) {
        newest = newest?.let { (at, list) -> at to change(list) }
    }

    /** One member's published posts, newest first. */
    suspend fun storiesBy(uid: String): List<Story> {
        val tok = Auth.token(createAnonymous = false)
        val mine = uid == Auth.uid
        // Our own posts include ones a moderator hid, so the author still sees them.
        val filter = if (mine) where("uid", fsString(uid)) else allOf(where("uid", fsString(uid)), where("isCurated", fsBool(true)))
        return withCurrentAuthors(runQuery(storiesQuery(filter, newestFirst = false, limit = 200), tok)
            .map(::parse).filter { mine || it.reporters.size < HIDE_AFTER_REPORTS }.sortedByDescending { it.timestamp })
    }

    private fun visible(s: Story): Boolean {
        val blocked = blockedAuthors()
        return s.id !in hiddenIds() && s.authorKey !in blocked && s.author !in blocked &&
            // Already reported enough, even if the post is still marked published.
            s.reporters.size < HIDE_AFTER_REPORTS
    }

    private suspend fun withCurrentAuthors(list: List<Story>): List<Story> {
        val ids = list.map { it.uid }.filter { it.isNotEmpty() }.toSet()
        val found = runCatching { profiles(ids) }.getOrDefault(emptyMap())
        return list.map { s -> found[s.uid]?.let { s.copy(author = it.name, authorPhoto = it.photo) } ?: s }
    }

    /** Several profiles in one request (Firestore batchGet). */
    suspend fun profiles(uids: Collection<String>): Map<String, Profile> {
        val missing = uids.filter { it !in profiles }
        if (missing.isNotEmpty()) {
            val body = buildJsonObject {
                put("documents", JsonArray(missing.map { jsonStr(Fb.docName("users/$it")) }))
            }
            val r = Repo.http.post("${Fb.documents}:batchGet?key=${Fb.key}") {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }.ensureOk()
            Repo.json.parseToJsonElement(r.bodyAsText()).jsonArray.forEach { row ->
                row.jsonObject["found"]?.jsonObject?.let { doc -> parseProfile(doc).let { profiles[it.uid] = it } }
            }
        }
        return uids.mapNotNull { id -> profiles[id]?.let { id to it } }.toMap()
    }

    private fun parseProfile(doc: JsonObject): Profile {
        val f = doc.fields()
        return Profile(doc.docId(), f.str("name").ifBlank { "Havrais" }, f.str("bio"), f.str("photo"), f.long("createdAt"))
    }

    /** A member's public profile, or null if there is none. */
    suspend fun profile(uid: String, fresh: Boolean = false): Profile? {
        if (!fresh) profiles[uid]?.let { return it }
        val r = Repo.http.get("${Fb.documents}/users/$uid?key=${Fb.key}")
        if (r.status.value == 404) return null
        r.ensureOk()
        return parseProfile(Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject).also { profiles[uid] = it }
    }

    // ---- writing ----------------------------------------------------------

    private suspend fun accountToken(): String =
        Auth.token(createAnonymous = false)?.takeIf { Auth.hasAccount } ?: throw FirebaseError("NOT_SIGNED_IN", 0)

    private suspend fun commit(writes: List<JsonObject>, tok: String): HttpResponse =
        Repo.http.post("${Fb.documents}:commit?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            header("Authorization", "Bearer $tok")
            setBody(buildJsonObject { put("writes", JsonArray(writes)) }.toString())
        }.ensureOk()

    // ---- photos -------------------------------------------------------------

    /**
     * Where photos go. Cloud Storage is their natural home, but a new Firebase
     * project only gets a Storage bucket on the paid Blaze plan, so for now
     * they live in Firestore ([PhotoStore]). After upgrading, set this to true
     * and publish firebase/storage.rules. Either kind of photo keeps loading.
     */
    private const val PHOTOS_IN_STORAGE = false

    /** Saves one JPEG and returns the reference that posts and profiles keep. */
    private suspend fun savePhoto(jpeg: ByteArray, docId: String, storagePath: String, uid: String, tok: String): String =
        if (PHOTOS_IN_STORAGE) upload(storagePath, jpeg, tok) else PhotoStore.put(docId, jpeg, uid, tok)

    /** Deletes a photo we saved, wherever it lives. Missing ones are fine. */
    private suspend fun deletePhoto(url: String, tok: String) {
        if (PhotoStore.idOf(url) != null) PhotoStore.delete(url, tok) else deleteFile(url, tok)
    }

    /** Deletes every photo a member kept in Firestore, a few hundred per request (account deletion). */
    private suspend fun deleteStoredPhotosOf(uid: String, tok: String) {
        val mine = buildJsonObject {
            put("from", jsonArrayOf(buildJsonObject { put("collectionId", "photos") }))
            put("where", where("uid", fsString(uid)))
            // Names only: each photo weighs up to a megabyte.
            put("select", buildJsonObject { put("fields", jsonArrayOf(buildJsonObject { put("fieldPath", "uid") })) })
            put("limit", 300)
        }
        repeat(50) {
            val names = runQuery(mine, tok).mapNotNull { it["name"]?.jsonPrimitive?.contentOrNull }
            if (names.isEmpty()) return
            commit(names.map { n -> buildJsonObject { put("delete", n) } }, tok)
        }
    }

    private suspend fun upload(name: String, jpeg: ByteArray, tok: String): String {
        val encoded = name.encodeURLParameter()
        val r = Repo.http.post("${Fb.storage}?uploadType=media&name=$encoded") {
            contentType(ContentType.Image.JPEG)
            header("Authorization", "Firebase $tok")
            setBody(jpeg)
        }.ensureOk()
        val token = Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject["downloadTokens"]
            ?.jsonPrimitive?.contentOrNull?.substringBefore(',')
        return "${Fb.storage}/$encoded?alt=media" + (token?.let { "&token=$it" } ?: "")
    }

    /** Deletes a file we uploaded to Cloud Storage, given its download URL. Missing files are fine. */
    private suspend fun deleteFile(url: String, tok: String) {
        if (!url.startsWith(Fb.storage)) return
        val encoded = url.substringAfter("/o/").substringBefore('?')
        runCatching { Repo.http.delete("${Fb.storage}/$encoded") { header("Authorization", "Firebase $tok") } }
    }

    /**
     * Publishes a post: saves each photo (large + thumbnail), then creates
     * the document with a server timestamp. [onProgress] gets (done, total).
     */
    suspend fun post(caption: String, place: String, photos: List<PickedPhoto>, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result<Story> =
        runCatching {
            if (WordFilter.flagged(caption) || WordFilter.flagged(place)) throw FirebaseError(BAD_WORDS, 0)
            val tok = accountToken()
            val uid = Auth.uid!!
            val me = Auth.me
            val id = newId()
            val saved = ArrayList<String>() // every photo saved so far, to clean up if the post fails
            val uploaded = ArrayList<Photo>()
            try {
                photos.forEachIndexed { i, p ->
                    onProgress(i, photos.size)
                    val full = savePhoto(p.full, "$id-$i", "stories/$uid/$id/$i.jpg", uid, tok).also { saved += it }
                    val thumb = savePhoto(p.thumb, "$id-${i}t", "stories/$uid/$id/${i}_t.jpg", uid, tok).also { saved += it }
                    uploaded += Photo(full, thumb, p.width, p.height)
                }
                onProgress(photos.size, photos.size)
                val fields = mapOf(
                    "uid" to fsString(uid),
                    "author" to fsString((me?.name ?: "Havrais").take(40)),
                    "authorPhoto" to fsString(me?.photo.orEmpty()),
                    "description" to fsString(caption.trim().take(2200)),
                    "place" to fsString(place.trim().take(80)),
                    "photos" to fsArray(uploaded.map {
                        fsMap(mapOf("url" to fsString(it.url), "thumb" to fsString(it.thumb),
                            "w" to fsInt(it.w.toLong()), "h" to fsInt(it.h.toLong())))
                    }),
                    "isCurated" to fsBool(true),
                    "likes" to fsArray(emptyList()),
                )
                val write = buildJsonObject {
                    put("update", buildJsonObject {
                        put("name", Fb.docName("stories/$id"))
                        put("fields", JsonObject(fields))
                    })
                    put("updateTransforms", jsonArrayOf(buildJsonObject {
                        put("fieldPath", "timestamp"); put("setToServerValue", "REQUEST_TIME")
                    }))
                    put("currentDocument", buildJsonObject { put("exists", false) })
                }
                val r = commit(listOf(write), tok)
                val ts = runCatching {
                    Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject["writeResults"]!!.jsonArray[0].jsonObject["transformResults"]!!
                        .jsonArray[0].jsonObject["timestampValue"]!!.jsonPrimitive.content.let { Instant.parse(it).toEpochMilliseconds() }
                }.getOrDefault(now().toEpochMilliseconds())
                val story = Story(id, uid, me?.name ?: "Havrais", me?.photo.orEmpty(), "", caption.trim(), place.trim(), uploaded, ts, emptySet())
                lastFeed = listOf(story) + lastFeed.orEmpty()
                updateNewest { listOf(story) + it }
                story
            } catch (e: Throwable) {
                // Don't leave orphaned photos behind a failed (or abandoned) post.
                withContext(NonCancellable) { saved.forEach { deletePhoto(it, tok) } }
                throw e
            }
        }

    /** Likes or unlikes a post. Uses the anonymous session if there is no account. */
    suspend fun like(s: Story, on: Boolean): Result<Unit> = runCatching {
        val tok = Auth.token() ?: throw FirebaseError("NOT_SIGNED_IN", 0)
        val uid = Auth.uid!!
        setLike(s.id, uid, on, tok)
        lastFeed = lastFeed?.map { if (it.id == s.id) it.withLike(uid, on) else it }
        updateNewest { l -> l.map { if (it.id == s.id) it.withLike(uid, on) else it } }
    }

    private suspend fun setLike(storyId: String, uid: String, on: Boolean, tok: String) {
        val write = buildJsonObject {
            put("transform", buildJsonObject {
                put("document", Fb.docName("stories/$storyId"))
                put("fieldTransforms", jsonArrayOf(buildJsonObject {
                    put("fieldPath", "likes")
                    put(if (on) "appendMissingElements" else "removeAllFromArray",
                        buildJsonObject { put("values", jsonArrayOf(fsString(uid))) })
                }))
            })
            put("currentDocument", buildJsonObject { put("exists", true) })
        }
        commit(listOf(write), tok)
    }

    /** Takes a member's likes off everyone else's posts (account deletion). */
    private suspend fun unlikeEverything(uid: String, tok: String) {
        val published = where("isCurated", fsBool(true))
        val likedByMe = buildJsonObject {
            put("fieldFilter", buildJsonObject {
                put("field", buildJsonObject { put("fieldPath", "likes") })
                put("op", "ARRAY_CONTAINS")
                put("value", fsString(uid))
            })
        }
        val docs = try {
            runQuery(storiesQuery(allOf(published, likedByMe), newestFirst = false, limit = 500), tok)
        } catch (e: FirebaseError) {
            if (e.code != "FAILED_PRECONDITION") throw e
            runQuery(storiesQuery(published, newestFirst = false, limit = 500), tok)
        }
        docs.map(::parse).filter { uid in it.likes && it.uid != uid }
            .forEach { runCatching { setLike(it.id, uid, on = false, tok) } }
    }

    /** Deletes one of our own posts and its photos. */
    suspend fun delete(s: Story): Result<Unit> = runCatching {
        val tok = accountToken()
        deletePost(s, tok)
        lastFeed = lastFeed?.filterNot { it.id == s.id }
        updateNewest { l -> l.filterNot { it.id == s.id } }
    }

    /** The post first, then its photos: a failure can only leave unseen files, never a post with missing photos. */
    private suspend fun deletePost(s: Story, tok: String, storedPhotosToo: Boolean = true) {
        Repo.http.delete("${Fb.documents}/stories/${s.id}?key=${Fb.key}") {
            header("Authorization", "Bearer $tok")
        }.ensureOk()
        s.photos.flatMap { listOf(it.url, it.thumb) }.distinct()
            .filter { storedPhotosToo || PhotoStore.idOf(it) == null }
            .forEach { deletePhoto(it, tok) }
    }

    /** Creates or replaces a member's public profile. [token] is passed during sign-up, before the session is kept. */
    suspend fun saveProfile(p: Profile, token: String? = null) {
        if (WordFilter.flagged(p.name) || WordFilter.flagged(p.bio)) throw FirebaseError(BAD_WORDS, 0)
        val tok = token ?: accountToken()
        val fields = mapOf(
            "name" to fsString(p.name), "bio" to fsString(p.bio),
            "photo" to fsString(p.photo), "createdAt" to fsInt(p.createdAt),
        )
        Repo.http.patch("${Fb.documents}/users/${p.uid}?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            header("Authorization", "Bearer $tok")
            setBody(fsFields(fields).toString())
        }.ensureOk()
        profiles[p.uid] = p
    }

    /**
     * Saves a new profile photo and returns its reference. The profile keeps
     * the old one until [Auth.updateProfile] saves the new one (and drops the old).
     */
    suspend fun uploadAvatar(photo: PickedPhoto): Result<String> = runCatching {
        val tok = accountToken()
        val uid = Auth.uid!!
        val ms = now().toEpochMilliseconds()
        savePhoto(photo.thumb, "$uid-$ms", "avatars/$uid/$ms.jpg", uid, tok)
    }

    /** Deletes a profile photo nobody points to any more. */
    internal suspend fun dropPhoto(url: String) {
        runCatching { deletePhoto(url, accountToken()) }
    }

    /** Account deletion: every post, photo, like and the profile go too. */
    internal suspend fun deleteEverythingOf(uid: String, tok: String, avatar: String) {
        runCatching { unlikeEverything(uid, tok) }
        // Posts first; their photos in Firestore go with the sweep below, many per request.
        runQuery(storiesQuery(where("uid", fsString(uid)), newestFirst = false, limit = 500), tok)
            .map(::parse).forEach { deletePost(it, tok, storedPhotosToo = false) }
        if (avatar.isNotEmpty()) deletePhoto(avatar, tok)
        // Every photo they kept, old profile photos and leftovers of failed posts included.
        deleteStoredPhotosOf(uid, tok)
        Repo.http.delete("${Fb.documents}/users/$uid?key=${Fb.key}") { header("Authorization", "Bearer $tok") }.ensureOk()
        profiles.remove(uid)
        lastFeed = lastFeed?.filterNot { it.uid == uid }
        updateNewest { l -> l.filterNot { it.uid == uid } }
    }

    /**
     * Reports a post: it disappears on this phone straight away, a note goes to
     * `reports` for the moderator, and this reader is counted on the post. The
     * [HIDE_AFTER_REPORTS]th different reader also unpublishes it, which the
     * rules only allow at that count.
     */
    fun report(story: Story, reason: String) {
        hide(story.id)
        background.launch { sendReport(story, reason) }
    }

    private suspend fun sendReport(story: Story, reason: String) {
        val tok = runCatching { Auth.token() }.getOrNull() ?: return
        val uid = Auth.uid ?: return
        noteForModerators(tok, "storyId" to story.id, reason)
        if (uid == story.uid || uid in story.reporters) return
        val unpublish = story.reporters.size + 1 >= HIDE_AFTER_REPORTS
        val counted = runCatching { commit(listOf(reportWrite(story.id, uid, unpublish)), tok) }
        // Our copy of the post was out of date: count this report on its own.
        if (counted.isFailure && unpublish) runCatching { commit(listOf(reportWrite(story.id, uid, unpublish = false)), tok) }
    }

    /**
     * Reports a member's profile (name, bio or photo): their posts disappear on
     * this phone and a note goes to `reports` for the moderator.
     */
    fun reportProfile(uid: String, reason: String) {
        block(uid)
        background.launch {
            val tok = runCatching { Auth.token() }.getOrNull() ?: return@launch
            noteForModerators(tok, "userId" to uid, reason)
        }
    }

    /** A note in `reports` about a post (storyId) or a member (userId); only the console reads them. */
    private suspend fun noteForModerators(tok: String, about: Pair<String, String>, reason: String) = runCatching {
        val doc = fsFields(mapOf(
            about.first to fsString(about.second),
            "reason" to fsString(reason),
            "timestamp" to fsInt(now().toEpochMilliseconds()),
        ))
        Repo.http.post("${Fb.documents}/reports?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            header("Authorization", "Bearer $tok")
            setBody(doc.toString())
        }
    }

    private fun reportWrite(storyId: String, uid: String, unpublish: Boolean) = buildJsonObject {
        val addMe = buildJsonObject {
            put("fieldPath", "reporters")
            put("appendMissingElements", buildJsonObject { put("values", jsonArrayOf(fsString(uid))) })
        }
        if (unpublish) {
            put("update", buildJsonObject {
                put("name", Fb.docName("stories/$storyId"))
                put("fields", JsonObject(mapOf("isCurated" to fsBool(false))))
            })
            put("updateMask", buildJsonObject { put("fieldPaths", jsonArrayOf(jsonStr("isCurated"))) })
            put("updateTransforms", jsonArrayOf(addMe))
        } else {
            put("transform", buildJsonObject {
                put("document", Fb.docName("stories/$storyId"))
                put("fieldTransforms", jsonArrayOf(addMe))
            })
        }
        put("currentDocument", buildJsonObject { put("exists", true) })
    }

    // ---- on this phone only --------------------------------------------------

    private fun readSet(k: String) = LocalStore.read(k)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
    private fun hiddenIds() = readSet("hidden_stories")
    private fun blockedAuthors() = readSet("blocked_authors")
    fun hide(id: String) {
        LocalStore.write("hidden_stories", (hiddenIds() + id).joinToString("\n"))
        lastFeed = lastFeed?.filterNot { it.id == id }
    }
    fun block(authorKey: String) {
        LocalStore.write("blocked_authors", (blockedAuthors() + authorKey).joinToString("\n"))
        lastFeed = lastFeed?.filterNot { it.authorKey == authorKey }
    }

    /** Posts already watched in the story viewer (their circle turns grey). */
    fun seen(): Set<String> = readSet("seen_stories")
    fun markSeen(ids: Collection<String>) {
        val all = (LocalStore.read("seen_stories").orEmpty().split('\n').filter { it.isNotBlank() } + ids).distinct().takeLast(600)
        LocalStore.write("seen_stories", all.joinToString("\n"))
    }
}
