package io.github.muhatuf.lhgo.data

import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.util.now
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.random.Random

class Story(
    val id: String,
    val title: String,
    val text: String,
    val imageUrls: List<String>,
    val author: String,
    val timestamp: Long,
)

/**
 * Community stories, over Firebase's REST APIs so the same code runs on
 * Android and iOS.
 *
 * Moderation model (required by Apple's guideline 1.2 for user content):
 *  - new posts are written with isCurated = false and are NOT shown publicly;
 *    the owner approves them by flipping isCurated in the Firebase console;
 *  - every story can be reported (written to `reports`) and hidden locally;
 *  - a reader can hide everything from an author.
 */
object Community {
    val enabled: Boolean get() = FirebaseConfig.enabled

    private val firestore get() =
        "https://firestore.googleapis.com/v1/projects/${FirebaseConfig.PROJECT_ID}/databases/(default)/documents"

    private var idToken: String? = null
    private var tokenAt = 0L

    /** Anonymous sign-in, so security rules can require `request.auth != null`. */
    private suspend fun token(): String? {
        if (idToken != null && now().epochSeconds - tokenAt < 50 * 60) return idToken
        return runCatching {
            val r = Repo.http.post("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${FirebaseConfig.API_KEY}") {
                contentType(ContentType.Application.Json)
                setBody("""{"returnSecureToken":true}""")
            }
            if (!r.status.isSuccess()) return@runCatching null
            Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject["idToken"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.also { idToken = it; tokenAt = now().epochSeconds }
    }

    private fun str(f: JsonObject?, k: String): String =
        f?.get(k)?.jsonObject?.let { it["stringValue"] ?: it["integerValue"] }?.jsonPrimitive?.contentOrNull ?: ""

    suspend fun stories(): List<Story> {
        val body = """{"structuredQuery":{"from":[{"collectionId":"stories"}],
            "where":{"fieldFilter":{"field":{"fieldPath":"isCurated"},"op":"EQUAL","value":{"booleanValue":true}}},
            "limit":100}}"""
        val tok = token()
        val r = Repo.http.post("$firestore:runQuery?key=${FirebaseConfig.API_KEY}") {
            contentType(ContentType.Application.Json)
            if (tok != null) header("Authorization", "Bearer $tok")
            setBody(body)
        }
        check(r.status.isSuccess()) { "stories ${r.status}" }
        val hidden = hiddenIds()
        val blocked = blockedAuthors()
        return Repo.json.parseToJsonElement(r.bodyAsText()).jsonArray.mapNotNull { row ->
            val doc = row.jsonObject["document"]?.jsonObject ?: return@mapNotNull null
            val f = doc["fields"]?.jsonObject
            val id = doc["name"]!!.jsonPrimitive.content.substringAfterLast('/')
            val images = f?.get("imageUrls")?.jsonObject?.get("arrayValue")?.jsonObject?.get("values")
                ?.jsonArray?.mapNotNull { it.jsonObject["stringValue"]?.jsonPrimitive?.contentOrNull }.orEmpty()
            Story(id, str(f, "title"), str(f, "description"), images, str(f, "author"), str(f, "timestamp").toLongOrNull() ?: 0)
        }.filter { it.id !in hidden && it.author !in blocked }.sortedByDescending { it.timestamp }
    }

    private suspend fun uploadImage(jpeg: ByteArray, tok: String?): String {
        val name = "stories/${now().toEpochMilliseconds()}-${Random.nextLong().toULong().toString(16)}.jpg"
        val r = Repo.http.post(
            "https://firebasestorage.googleapis.com/v0/b/${FirebaseConfig.BUCKET}/o?uploadType=media&name=${name.encodeURLParameter()}"
        ) {
            contentType(ContentType.Image.JPEG)
            if (tok != null) header("Authorization", "Firebase $tok")
            setBody(jpeg)
        }
        check(r.status.isSuccess()) { "upload ${r.status}" }
        val token = Repo.json.parseToJsonElement(r.bodyAsText()).jsonObject["downloadTokens"]?.jsonPrimitive?.contentOrNull
        return "https://firebasestorage.googleapis.com/v0/b/${FirebaseConfig.BUCKET}/o/${name.encodeURLParameter()}?alt=media" +
            (token?.let { "&token=$it" } ?: "")
    }

    private fun fsString(v: String) = buildJsonObject { put("stringValue", v) }

    suspend fun submit(title: String, text: String, author: String, jpeg: ByteArray?): Result<Unit> = runCatching {
        val tok = token()
        val images: List<String> = if (jpeg != null) listOf(uploadImage(jpeg, tok)) else emptyList()
        val doc = buildJsonObject {
            put("fields", buildJsonObject {
                put("title", fsString(title.trim().take(120)))
                put("description", fsString(text.trim().take(2000)))
                put("author", fsString(author.trim().ifBlank { "Anonyme" }.take(40)))
                put("timestamp", buildJsonObject { put("integerValue", now().toEpochMilliseconds().toString()) })
                put("isCurated", buildJsonObject { put("booleanValue", false) })
                put("imageUrls", buildJsonObject {
                    put("arrayValue", buildJsonObject {
                        put("values", buildJsonArray { images.forEach { add(fsString(it)) } })
                    })
                })
            })
        }
        val r = Repo.http.post("$firestore/stories?key=${FirebaseConfig.API_KEY}") {
            contentType(ContentType.Application.Json)
            if (tok != null) header("Authorization", "Bearer $tok")
            setBody(doc.toString())
        }
        check(r.status.isSuccess()) { "submit ${r.status}" }
    }

    /** Files a report for moderators and hides the story on this device straight away. */
    suspend fun report(story: Story, reason: String) {
        hide(story.id)
        runCatching {
            val tok = token()
            val doc = buildJsonObject {
                put("fields", buildJsonObject {
                    put("storyId", fsString(story.id))
                    put("reason", fsString(reason))
                    put("timestamp", buildJsonObject { put("integerValue", now().toEpochMilliseconds().toString()) })
                })
            }
            Repo.http.post("$firestore/reports?key=${FirebaseConfig.API_KEY}") {
                contentType(ContentType.Application.Json)
                if (tok != null) header("Authorization", "Bearer $tok")
                setBody(doc.toString())
            }
        }
    }

    private fun readSet(k: String) = LocalStore.read(k)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
    private fun hiddenIds() = readSet("hidden_stories")
    private fun blockedAuthors() = readSet("blocked_authors")
    fun hide(id: String) = LocalStore.write("hidden_stories", (hiddenIds() + id).joinToString("\n"))
    fun block(author: String) = LocalStore.write("blocked_authors", (blockedAuthors() + author).joinToString("\n"))
}
