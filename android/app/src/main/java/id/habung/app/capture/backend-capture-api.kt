package id.habung.app.capture

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class CaptureApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String,
) : Exception(message)

data class NotificationSourceConfig(
    val packageNames: Set<String>,
    val emailDomains: Set<String>,
    val parserVersion: String,
)

data class NotificationIngestAck(
    val status: String,
    val eventId: String?,
    val message: String?,
)

data class GmailConnectInfo(
    val authorizationUrl: String,
    val state: String?,
    val expiresAt: String?,
    val scopes: List<String>,
    val note: String?,
)

data class GmailSyncSummary(
    val integrationId: String,
    val status: String,
    val scannedMessages: Int,
    val ingested: Int,
    val mergedOrDuplicate: Int,
    val rejected: Int,
    val lastSyncAt: String?,
)

data class GmailDisconnectResult(
    val success: Boolean,
    val disconnectedCount: Int,
    val tokensDeleted: Boolean,
)

private data class CaptureHttpResponse(
    val status: Int,
    val json: JSONObject?,
    val errorCode: String,
    val message: String,
)

/**
 * Minimal blocking client for the capture-related backend endpoints.
 * Gmail OAuth, tokens, and Gmail API calls live on the backend (TDD 6.4.2/8.8);
 * this client only exchanges backend session access tokens and refreshes an
 * expired access token once through the shared SessionTokenRefresher.
 */
class BackendCaptureApi(
    baseUrl: String,
    private val accessTokenProvider: AccessTokenProvider,
    private val tokenRefresher: (() -> Boolean)? = null,
) {
    private val baseUrl = baseUrl.trim().trimEnd('/')

    fun fetchNotificationSources(): NotificationSourceConfig {
        val json = request("GET", "/notification-sources")
        return NotificationSourceConfig(
            packageNames = strings(json.optJSONArray("packageNames")).toSet(),
            emailDomains = strings(json.optJSONArray("emailDomains")).toSet(),
            parserVersion = json.optString("parserVersion"),
        )
    }

    fun ingestNotification(candidate: NotificationCandidate): NotificationIngestAck {
        val json = request("POST", "/ingestions/notification", candidate.toBackendJson())
        return NotificationIngestAck(
            status = json.optString("status"),
            eventId = json.optString("eventId").takeIf { it.isNotBlank() },
            message = json.optString("message").takeIf { it.isNotBlank() },
        )
    }

    fun requestGmailConnect(): GmailConnectInfo {
        val json = request("POST", "/integrations/gmail/connect", JSONObject())
        return GmailConnectInfo(
            authorizationUrl = json.optString("authorizationUrl"),
            state = json.optString("state").takeIf { it.isNotBlank() },
            expiresAt = json.optString("expiresAt").takeIf { it.isNotBlank() },
            scopes = strings(json.optJSONArray("scopes")),
            note = json.optString("note").takeIf { it.isNotBlank() },
        )
    }

    fun triggerGmailSync(): GmailSyncSummary {
        val json = request("POST", "/integrations/gmail/sync", JSONObject())
        return GmailSyncSummary(
            integrationId = json.optString("integrationId"),
            status = json.optString("status"),
            scannedMessages = json.optInt("scannedMessages"),
            ingested = json.optInt("ingested"),
            mergedOrDuplicate = json.optInt("mergedOrDuplicate"),
            rejected = json.optInt("rejected"),
            lastSyncAt = json.optString("lastSyncAt").takeIf { it.isNotBlank() },
        )
    }

    fun disconnectGmail(): GmailDisconnectResult {
        val json = request("DELETE", "/integrations/gmail")
        return GmailDisconnectResult(
            success = json.optBoolean("success"),
            disconnectedCount = json.optInt("disconnectedCount"),
            tokensDeleted = json.optBoolean("tokensDeleted"),
        )
    }

    private fun request(method: String, path: String, body: JSONObject? = null): JSONObject {
        var refreshed = false
        while (true) {
            var token = accessTokenProvider.accessToken()
            if (token.isNullOrBlank() && !refreshed && tokenRefresher?.invoke() == true) {
                refreshed = true
                token = accessTokenProvider.accessToken()
            }
            if (token.isNullOrBlank()) {
                throw CaptureApiException(
                    HttpURLConnection.HTTP_UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "No active session",
                )
            }
            val response = executeRequest(method, path, body, token)
            if (response.status in 200..299) {
                return response.json ?: throw CaptureApiException(
                    response.status,
                    "INVALID_RESPONSE",
                    "Capture API returned an empty response",
                )
            }
            if (response.status == HttpURLConnection.HTTP_UNAUTHORIZED && !refreshed && tokenRefresher?.invoke() == true) {
                refreshed = true
                continue
            }
            throw CaptureApiException(response.status, response.errorCode, response.message)
        }
    }

    private fun executeRequest(
        method: String,
        path: String,
        body: JSONObject?,
        token: String,
    ): CaptureHttpResponse {
        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { stream ->
                    stream.write(body.toString().toByteArray(StandardCharsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = parseObject(raw)
            val error = json?.optJSONObject("error")
            return CaptureHttpResponse(
                status = status,
                json = json,
                errorCode = error?.optString("code")?.takeIf { it.isNotBlank() } ?: "HTTP_$status",
                message = error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: "Capture API request failed",
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseObject(raw: String): JSONObject? {
        if (raw.isBlank()) return null
        return try {
            JSONObject(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
