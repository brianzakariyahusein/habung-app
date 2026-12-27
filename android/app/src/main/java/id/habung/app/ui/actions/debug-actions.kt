package id.habung.app.ui.actions

import id.habung.app.MainActivity
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import org.json.JSONObject

/** Raw HTTP request dialog used to probe any backend endpoint from the device. */
class DebugActions(
    private val activity: MainActivity,
    private val api: ApiClient,
) {
    fun showRawRequestDialog() {
        val methods = listOf("GET" to "GET", "POST" to "POST", "PATCH" to "PATCH", "DELETE" to "DELETE")
        val fields = listOf(
            FormField("method", "Method", FormFieldType.CHOICE, "GET", methods),
            FormField("path", "Path (mulai /)", FormFieldType.TEXT, "/dashboard/home"),
            FormField("body", "JSON body (opsional)", FormFieldType.TEXT, ""),
        )
        Ui.form(activity, "Request Manual", fields, "Kirim") { values ->
            val method = values["method"] ?: "GET"
            val path = values["path"].orEmpty().let { if (it.startsWith("/")) it else "/$it" }
            val rawBody = values["body"].orEmpty().trim()
            val body = if (rawBody.isEmpty()) null else try {
                JSONObject(rawBody)
            } catch (_: Exception) {
                Ui.showMessage(activity, "JSON tidak valid", "Body harus berupa objek JSON.")
                return@form
            }
            Ui.background {
                val result = api.request(
                    method,
                    path,
                    body,
                    idempotencyKey = if (method == "POST") ApiClient.newIdempotencyKey() else null,
                )
                Ui.post {
                    Ui.showPretty(activity, "$method $path (${result.status})", result.pretty())
                }
            }
        }
    }
}
