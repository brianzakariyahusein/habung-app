package id.habung.app.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Refreshes the short-lived access token through POST /auth/refresh.
 * Shared by the UI ApiClient and the background capture runtime so capture
 * keeps working after the access token expires while the app is in background.
 */
class SessionTokenRefresher(private val session: SessionStore) {
    @Synchronized
    fun refresh(): Boolean {
        val refreshToken = session.refreshToken() ?: return false
        return try {
            val connection = (URL("${session.baseUrl}/auth/refresh").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                useCaches = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            connection.outputStream.use { stream ->
                stream.write(
                    JSONObject().put("refreshToken", refreshToken).toString().toByteArray(StandardCharsets.UTF_8),
                )
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            connection.disconnect()
            if (status !in 200..299) return false
            val json = JSONObject(body)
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
}
