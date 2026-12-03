package io.github.muhatuf.lhgo.data

import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.jsonObject

/**
 * Post and profile photos kept in Firestore itself: one JPEG per document
 * (`photos/{id}`: the owner's uid and the bytes).
 *
 * Cloud Storage is the usual home for photos, but a new Firebase project only
 * gets a Storage bucket on the paid Blaze plan; this keeps LH GO on the free
 * plan. A document holds at most 1 MiB, so photos are capped at
 * [io.github.muhatuf.lhgo.platform.MAX_PHOTO_BYTES] when they are picked.
 *
 * Posts and profiles refer to a photo as "fs:photos/<id>"; the image loader
 * fetches those (ui/stories/StoredPhotos.kt) and caches them on disk.
 */
internal object PhotoStore {
    private const val PREFIX = "fs:photos/"
    private val validId = Regex("[A-Za-z0-9_-]{1,120}")

    fun ref(id: String) = PREFIX + id

    /** The document id behind a reference, or null for anything else (web URLs). */
    fun idOf(url: String): String? = url.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf { validId.matches(it) }

    /** Saves a JPEG as `photos/{id}` and returns its reference. Fails if the id is taken. */
    suspend fun put(id: String, jpeg: ByteArray, uid: String, tok: String): String {
        val body = fsFields(mapOf("uid" to fsString(uid), "data" to fsBytes(jpeg)))
        Repo.http.post("${Fb.documents}/photos?documentId=$id&key=${Fb.key}") {
            contentType(ContentType.Application.Json)
            header("Authorization", "Bearer $tok")
            // Up to ~1.2 MB once encoded: give slow mobile uploads time.
            timeout { requestTimeoutMillis = 120_000 }
            setBody(body.toString())
        }.ensureOk()
        return ref(id)
    }

    /** The JPEG behind `photos/{id}`. Anyone can read photos, like web images. */
    suspend fun get(id: String): ByteArray {
        val r = Repo.http.get("${Fb.documents}/photos/$id?mask.fieldPaths=data&key=${Fb.key}") {
            timeout { requestTimeoutMillis = 60_000 }
        }.ensureOk()
        return Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject.fields().bytes("data")
            ?: throw FirebaseError("NO_PHOTO_DATA", r.status.value)
    }

    /** Deletes one of our photos. A missing one is fine; so is a failure (it only leaves an unseen file). */
    suspend fun delete(url: String, tok: String) {
        val id = idOf(url) ?: return
        runCatching {
            Repo.http.delete("${Fb.documents}/photos/$id?key=${Fb.key}") { header("Authorization", "Bearer $tok") }
        }
    }
}
