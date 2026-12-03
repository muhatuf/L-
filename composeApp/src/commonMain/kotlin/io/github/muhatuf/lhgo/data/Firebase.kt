package io.github.muhatuf.lhgo.data

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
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
import kotlin.io.encoding.Base64

/**
 * Firebase REST endpoints. A test build can point them at a local Emulator
 * Suite (FIREBASE_EMULATOR at build time) so nothing touches the real project.
 */
internal object Fb {
    private val emu = FirebaseConfig.EMULATOR.takeIf { it.isNotEmpty() }
    val key get() = FirebaseConfig.API_KEY
    val identity = if (emu != null) "http://$emu:9099/identitytoolkit.googleapis.com/v1" else "https://identitytoolkit.googleapis.com/v1"
    val secureToken = if (emu != null) "http://$emu:9099/securetoken.googleapis.com/v1" else "https://securetoken.googleapis.com/v1"
    private val dbPath = "projects/${FirebaseConfig.PROJECT_ID}/databases/(default)"
    val documents = (if (emu != null) "http://$emu:8080" else "https://firestore.googleapis.com") + "/v1/$dbPath/documents"
    /** A document's full resource name, as commits and transforms want it. */
    fun docName(path: String) = "$dbPath/documents/$path"
    val storage = (if (emu != null) "http://$emu:9199" else "https://firebasestorage.googleapis.com") +
        "/v0/b/${FirebaseConfig.BUCKET}/o"
}

/** A Firebase error, by its code (EMAIL_EXISTS, PERMISSION_DENIED...), for friendly messages. */
class FirebaseError(val code: String, val status: Int) : Exception(code)

/** Throws [FirebaseError] unless the call succeeded. */
internal suspend fun HttpResponse.ensureOk(): HttpResponse {
    if (status.value in 200..299) return this
    val body = runCatching { bodyAsText() }.getOrDefault("")
    val err = runCatching { Repo.json.parseToJsonElement(body).jsonObject["error"]?.jsonObject }.getOrNull()
    // Identity Toolkit puts "CODE : details" in message; Firestore uses status.
    val code = err?.get("message")?.jsonPrimitive?.contentOrNull?.substringBefore(" :")?.trim()
        ?.takeIf { it.isNotEmpty() && it.all { c -> c.isUpperCase() || c == '_' || c.isDigit() } }
        ?: err?.get("status")?.jsonPrimitive?.contentOrNull
        ?: "HTTP_${status.value}"
    throw FirebaseError(code, status.value)
}

// ---- Firestore values ----------------------------------------------------

internal fun fsString(v: String) = buildJsonObject { put("stringValue", v) }
internal fun fsInt(v: Long) = buildJsonObject { put("integerValue", v.toString()) }
internal fun fsBool(v: Boolean) = buildJsonObject { put("booleanValue", v) }
internal fun fsBytes(v: ByteArray) = buildJsonObject { put("bytesValue", Base64.encode(v)) }
internal fun fsArray(values: List<JsonElement>) = buildJsonObject {
    put("arrayValue", buildJsonObject { put("values", JsonArray(values)) })
}
internal fun fsMap(fields: Map<String, JsonElement>) = buildJsonObject {
    put("mapValue", buildJsonObject { put("fields", JsonObject(fields)) })
}
internal fun fsFields(fields: Map<String, JsonElement>) = buildJsonObject { put("fields", JsonObject(fields)) }

/** Reading typed values back out of a Firestore `fields` object. */
internal class FsFields(private val f: JsonObject?) {
    private fun value(k: String) = f?.get(k)?.jsonObject
    fun str(k: String): String = value(k)?.get("stringValue")?.jsonPrimitive?.contentOrNull ?: ""
    fun long(k: String): Long = value(k)?.let { it["integerValue"] ?: it["doubleValue"] }?.jsonPrimitive?.contentOrNull
        ?.toDoubleOrNull()?.toLong() ?: 0L
    fun bool(k: String): Boolean = value(k)?.get("booleanValue")?.jsonPrimitive?.contentOrNull == "true"
    fun bytes(k: String): ByteArray? = value(k)?.get("bytesValue")?.jsonPrimitive?.contentOrNull
        ?.let { Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(it) }
    /** Epoch milliseconds from either a server timestamp or a plain number (older posts). */
    fun millis(k: String): Long = value(k)?.get("timestampValue")?.jsonPrimitive?.contentOrNull
        ?.let { runCatching { kotlin.time.Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: long(k)
    fun list(k: String): List<JsonObject> = value(k)?.get("arrayValue")?.jsonObject?.get("values")
        ?.jsonArray?.map { it.jsonObject }.orEmpty()
    fun strings(k: String): List<String> = list(k).mapNotNull { it["stringValue"]?.jsonPrimitive?.contentOrNull }
    fun maps(k: String): List<FsFields> = list(k).map { FsFields(it["mapValue"]?.jsonObject?.get("fields")?.jsonObject) }
}

internal fun JsonObject.fields() = FsFields(this["fields"]?.jsonObject)
internal fun JsonObject.docId() = this["name"]?.jsonPrimitive?.content?.substringAfterLast('/') ?: ""

/** A random Firestore-style id: 20 letters and digits. */
internal fun newId(): String {
    val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    return (1..20).map { chars[kotlin.random.Random.nextInt(chars.length)] }.joinToString("")
}

internal fun jsonArrayOf(vararg e: JsonElement) = buildJsonArray { e.forEach { add(it) } }
internal fun jsonStr(v: String) = JsonPrimitive(v)
