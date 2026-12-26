package id.habung.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

data class ApiResult(val status: Int, val body: String) {
    val ok: Boolean get() = status in 200..299

    fun jsonObject(): JSONObject = if (body.isBlank()) JSONObject() else JSONObject(body)

    fun jsonArray(): JSONArray = JSONArray(body)

    fun pretty(): String {
        if (body.isBlank()) return "(empty)"
        return try {
            val trimmed = body.trim()
            when {
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                else -> trimmed
            }
        } catch (_: Exception) {
            body
        }
    }

    fun errorSummary(): String {
        return try {
            val error = jsonObject().optJSONObject("error")
            if (error != null) {
                val details = error.opt("details")?.toString()
                "${error.optString("code")}: ${error.optString("message")}" +
                    if (!details.isNullOrBlank()) "\n$details" else ""
            } else {
                "HTTP $status: ${body.take(300)}"
            }
        } catch (_: Exception) {
            "HTTP $status: ${body.take(300)}"
        }
    }
}

/**
 * Minimal HTTP client for the test app. It auto-refreshes an expired access token
 * once and always returns status + raw body so the UI can show real backend errors.
 */
class ApiClient(private val session: SessionStore) {
    fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Boolean = true,
        idempotencyKey: String? = null,
        query: Map<String, String> = emptyMap(),
    ): ApiResult {
        val first = execute(method, path, body, auth, idempotencyKey, query)
        if (first.status == HttpURLConnection.HTTP_UNAUTHORIZED && auth && refreshSession()) {
            return execute(method, path, body, auth, idempotencyKey, query)
        }
        return first
    }

    @Synchronized
    fun refreshSession(): Boolean {
        val refreshToken = session.refreshToken() ?: return false
        val result = execute(
            "POST",
            "/auth/refresh",
            JSONObject().put("refreshToken", refreshToken),
            auth = false,
        )
        if (!result.ok) return false
        return try {
            val json = result.jsonObject()
            session.saveAuth(
                json.getString("accessToken"),
                json.getString("refreshToken"),
                session.userId() ?: "",
                session.userEmail(),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun execute(
        method: String,
        path: String,
        body: JSONObject?,
        auth: Boolean,
        idempotencyKey: String? = null,
        query: Map<String, String> = emptyMap(),
    ): ApiResult {
        return try {
            val queryString = if (query.isEmpty()) {
                ""
            } else {
                "?" + query.entries.joinToString("&") { (key, value) ->
                    "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
                }
            }
            val url = "${session.baseUrl}${path}$queryString"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 25_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            if (auth) {
                session.accessToken()?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            }
            if (!idempotencyKey.isNullOrBlank()) {
                connection.setRequestProperty("Idempotency-Key", idempotencyKey)
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { stream ->
                    stream.write(body.toString().toByteArray(StandardCharsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            connection.disconnect()
            ApiResult(status, text)
        } catch (error: Exception) {
            ApiResult(0, "Network error: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    companion object {
        fun newIdempotencyKey(): String = UUID.randomUUID().toString()
    }
}
