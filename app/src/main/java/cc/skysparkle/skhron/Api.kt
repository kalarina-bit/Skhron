package cc.skysparkle.skhron

import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The server refused. error is a short code, see errorText. */
class ApiException(val code: Int, val error: String) : Exception(error)

@StringRes
fun errorText(error: String) = when (error) {
    "session" -> R.string.err_session
    "forbidden" -> R.string.err_forbidden
    "not_found", "gone" -> R.string.err_gone
    "name_taken" -> R.string.err_name_taken
    "closed" -> R.string.err_closed
    "bad_invite" -> R.string.err_bad_invite
    "bad_login" -> R.string.err_bad_login
    "bad_password" -> R.string.err_bad_password
    "password_short" -> R.string.password_hint
    "too_many" -> R.string.err_too_many
    "limit" -> R.string.err_limit
    "bad_photo" -> R.string.err_photo
    else -> R.string.err_server
}

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

/** Adds https:// to domains and http:// to local addresses. */
fun normalizeServer(input: String): String? {
    val raw = input.trim().trimEnd('/')
    if (raw.isEmpty()) return null
    val local = Regex("""^(localhost|10\.|127\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|[^./:]+(:\d+)?$)""").containsMatchIn(raw)
    val url = if ("://" in raw) raw else if (local) "http://$raw" else "https://$raw"
    return url.toHttpUrlOrNull()?.toString()?.trimEnd('/')
}

class Api {
    @Volatile private var base: HttpUrl? = null
    @Volatile private var token = ""

    fun configure(server: String, token: String) {
        base = server.toHttpUrlOrNull()
        this.token = token
    }

    /** Also loads photos. The token is only sent to the user's own server. */
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val own = base?.let { it.scheme == req.url.scheme && it.host == req.url.host && it.port == req.url.port } == true
            chain.proceed(if (own && token.isNotEmpty()) req.newBuilder().header("Authorization", "Bearer $token").build() else req)
        }.build()

    fun photoUrl(id: String) = "${base.toString().trimEnd('/')}/api/photos/$id"

    private class Reply(val text: String, val etag: String, val unchanged: Boolean)

    private suspend fun call(method: String, path: String, body: RequestBody? = null, server: String? = null): String = send(method, path, body, server).text

    private suspend fun send(method: String, path: String, body: RequestBody? = null, server: String? = null, etag: String = ""): Reply = withContext(Dispatchers.IO) {
        val root = server ?: base?.toString() ?: throw IOException("no server")
        val payload = body ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody()
        val req = Request.Builder().url("${root.trimEnd('/')}/api/$path").method(method, payload)
            .apply { if (etag.isNotEmpty()) header("If-None-Match", etag) }.build()
        http.newCall(req).execute().use { r ->
            val text = r.body.string()
            if (r.code == 304) return@withContext Reply("", etag, true)
            if (!r.isSuccessful) {
                val error = runCatching { (AppJson.decodeFromString<JsonObject>(text)["error"] as JsonPrimitive).content }.getOrNull()
                // Without our {"error"} it was a proxy that answered: a temporary failure, not a refusal.
                if (error == null || r.code >= 500) throw IOException("HTTP ${r.code}")
                throw ApiException(r.code, error)
            }
            Reply(text, r.header("ETag").orEmpty(), false)
        }
    }

    private fun json(build: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        buildJsonObject(build).toString().toRequestBody("application/json".toMediaType())

    suspend fun info(server: String): ServerInfo = AppJson.decodeFromString<ServerInfo>(call("GET", "info", server = server))
        .also { if (it.app != "skhron") throw IOException("not skhron") }

    suspend fun login(name: String, password: String): Session =
        AppJson.decodeFromString(call("POST", "auth/login", json { put("name", name); put("password", password) }))
    suspend fun register(name: String, password: String, invite: String): Session =
        AppJson.decodeFromString(call("POST", "auth/register", json { put("name", name); put("password", password); put("invite", invite) }))
    suspend fun logout() { call("POST", "auth/logout") }
    suspend fun deleteAccount(password: String) { call("DELETE", "me", json { put("password", password) }) }

    @Serializable private data class Places(val places: List<Place>)
    /** null if nothing changed since etag, otherwise the list and its new version. */
    suspend fun places(etag: String): Pair<List<Place>, String>? {
        val r = send("GET", "places", etag = etag)
        return if (r.unchanged) null else withContext(Dispatchers.Default) { AppJson.decodeFromString<Places>(r.text).places } to r.etag
    }
    suspend fun putPlace(p: Place) {
        call("PUT", "places/${p.id}", AppJson.encodeToString(Place.serializer(), p).toRequestBody("application/json".toMediaType()))
    }
    suspend fun deletePlace(id: String) { call("DELETE", "places/$id") }
    suspend fun setFavorite(id: String, on: Boolean) { call(if (on) "PUT" else "DELETE", "places/$id/favorite") }
    suspend fun report(id: String, reason: String) { call("POST", "places/$id/report", json { put("reason", reason) }) }

    suspend fun putPhoto(p: PhotoUpload, file: File) { call("PUT", "photos/${p.id}?place=${p.placeId}", file.asRequestBody("image/jpeg".toMediaType())) }
    suspend fun deletePhoto(id: String) { call("DELETE", "photos/$id") }

    @Serializable private data class Comments(val comments: List<Comment>)
    suspend fun comments(placeId: String): List<Comment> = AppJson.decodeFromString<Comments>(call("GET", "places/$placeId/comments")).comments
    suspend fun putComment(c: CommentUpload) { call("PUT", "comments/${c.id}", json { put("placeId", c.placeId); put("text", c.text) }) }
    suspend fun deleteComment(id: String) { call("DELETE", "comments/$id") }

    @Serializable private data class Reports(val reports: List<Report>)
    suspend fun reports(): List<Report> = AppJson.decodeFromString<Reports>(call("GET", "reports")).reports
    suspend fun closeReport(id: String) { call("DELETE", "reports/$id") }
    @Serializable private data class Invite(val code: String)
    suspend fun invite(): String = AppJson.decodeFromString<Invite>(call("POST", "invites")).code
}
