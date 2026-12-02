package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.PickedPhoto
import io.github.muhatuf.lhgo.util.now
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.NonCancellable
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
 * Moderation: posts go live at once (isCurated = true). The owner hides one by
 * setting isCurated to false in the console. Readers can report a post (it goes
 * to `reports` and disappears for them) and hide an author.
 */
object Community {
    val enabled: Boolean get() = FirebaseConfig.enabled

    /** The last feed loaded, so coming back to it is instant. */
    var lastFeed: List<Story>? = null
        private set

    private val profiles = HashMap<String, Profile>()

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
        return list
    }

    /** One member's published posts, newest first. */
    suspend fun storiesBy(uid: String): List<Story> {
        val tok = Auth.token(createAnonymous = false)
        val mine = uid == Auth.uid
        // Our own posts include ones a moderator hid, so the author still sees them.
        val filter = if (mine) where("uid", fsString(uid)) else allOf(where("uid", fsString(uid)), where("isCurated", fsBool(true)))
        return withCurrentAuthors(runQuery(storiesQuery(filter, newestFirst = false, limit = 200), tok)
            .map(::parse).sortedByDescending { it.timestamp })
    }

    private fun visible(s: Story): Boolean {
        val blocked = blockedAuthors()
        return s.id !in hiddenIds() && s.authorKey !in blocked && s.author !in blocked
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

    /** Deletes a file we uploaded, given its download URL. Missing files are fine. */
    private suspend fun deleteFile(url: String, tok: String) {
        if (!url.startsWith(Fb.storage)) return
        val encoded = url.substringAfter("/o/").substringBefore('?')
        runCatching { Repo.http.delete("${Fb.storage}/$encoded") { header("Authorization", "Firebase $tok") } }
    }

    /**
     * Publishes a post: uploads each photo (large + thumbnail), then creates
     * the document with a server timestamp. [onProgress] gets (done, total).
     */
    suspend fun post(caption: String, place: String, photos: List<PickedPhoto>, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result<Story> =
        runCatching {
            val tok = accountToken()
            val uid = Auth.uid!!
            val me = Auth.me
            val id = newId()
            val uploaded = ArrayList<Photo>()
            try {
                photos.forEachIndexed { i, p ->
                    onProgress(i, photos.size)
                    val full = upload("stories/$uid/$id/$i.jpg", p.full, tok)
                    val thumb = upload("stories/$uid/$id/${i}_t.jpg", p.thumb, tok)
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
                val r = Repo.http.post("${Fb.documents}:commit?key=${Fb.key}") {
                    contentType(ContentType.Application.Json)
                    header("Authorization", "Bearer $tok")
                    setBody(buildJsonObject { put("writes", jsonArrayOf(write)) }.toString())
                }.ensureOk()
                val ts = runCatching {
                    Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject["writeResults"]!!.jsonArray[0].jsonObject["transformResults"]!!
                        .jsonArray[0].jsonObject["timestampValue"]!!.jsonPrimitive.content.let { Instant.parse(it).toEpochMilliseconds() }
                }.getOrDefault(now().toEpochMilliseconds())
                val story = Story(id, uid, me?.name ?: "Havrais", me?.photo.orEmpty(), "", caption.trim(), place.trim(), uploaded, ts, emptySet())
                lastFeed = listOf(story) + lastFeed.orEmpty()
                story
            } catch (e: Throwable) {
                // Don't leave orphaned photos behind a failed (or abandoned) post.
                withContext(NonCancellable) {
                    uploaded.forEach { deleteFile(it.url, tok); deleteFile(it.thumb, tok) }
                }
                throw e
            }
        }

    /** Likes or unlikes a post. Uses the anonymous session if there is no account. */
    suspend fun like(s: Story, on: Boolean): Result<Unit> = runCatching {
        val tok = Auth.token() ?: throw FirebaseError("NOT_SIGNED_IN", 0)
        val uid = Auth.uid!!
        setLike(s.id, uid, on, tok)
        lastFeed = lastFeed?.map { if (it.id == s.id) it.withLike(uid, on) else it }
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
        Repo.http.post("${Fb.documents}:commit?key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            header("Authorization", "Bearer $tok")
            setBody(buildJsonObject { put("writes", jsonArrayOf(write)) }.toString())
        }.ensureOk()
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
    }

    private suspend fun deletePost(s: Story, tok: String) {
        s.photos.forEach { deleteFile(it.url, tok); if (it.thumb != it.url) deleteFile(it.thumb, tok) }
        Repo.http.delete("${Fb.documents}/stories/${s.id}?key=${Fb.key}") {
            header("Authorization", "Bearer $tok")
        }.ensureOk()
    }

    /** Creates or replaces a member's public profile. [token] is passed during sign-up, before the session is kept. */
    suspend fun saveProfile(p: Profile, token: String? = null) {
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

    /** Uploads a new profile photo (the old one is deleted) and returns its URL. */
    suspend fun uploadAvatar(photo: PickedPhoto, previous: String): Result<String> = runCatching {
        val tok = accountToken()
        val url = upload("avatars/${Auth.uid}/${now().toEpochMilliseconds()}.jpg", photo.thumb, tok)
        if (previous.isNotEmpty()) deleteFile(previous, tok)
        url
    }

    /** Account deletion: every post, photo, like and the profile go too. */
    internal suspend fun deleteEverythingOf(uid: String, tok: String, avatar: String) {
        runCatching { unlikeEverything(uid, tok) }
        runQuery(storiesQuery(where("uid", fsString(uid)), newestFirst = false, limit = 500), tok)
            .map(::parse).forEach { deletePost(it, tok) }
        if (avatar.isNotEmpty()) deleteFile(avatar, tok)
        Repo.http.delete("${Fb.documents}/users/$uid?key=${Fb.key}") { header("Authorization", "Bearer $tok") }.ensureOk()
        profiles.remove(uid)
        lastFeed = lastFeed?.filterNot { it.uid == uid }
    }

    /** Files a report for moderators and hides the story on this device straight away. */
    suspend fun report(story: Story, reason: String) {
        hide(story.id)
        runCatching {
            val tok = Auth.token()
            val doc = fsFields(mapOf(
                "storyId" to fsString(story.id),
                "reason" to fsString(reason),
                "timestamp" to fsInt(now().toEpochMilliseconds()),
            ))
            Repo.http.post("${Fb.documents}/reports?key=${Fb.key}") {
                contentType(ContentType.Application.Json)
                if (tok != null) header("Authorization", "Bearer $tok")
                setBody(doc.toString())
            }
        }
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
