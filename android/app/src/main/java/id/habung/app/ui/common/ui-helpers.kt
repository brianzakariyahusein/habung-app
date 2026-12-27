package id.habung.app.ui.common

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.databinding.DialogMessageBinding
import id.habung.app.ui.components.FormDialog
import id.habung.app.ui.components.FormField
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Shared UI helpers for the test console. Visual tokens live in res/values and
 * res/drawable; pages/components only call these helpers for async + formatting.
 */
object Ui {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun background(work: () -> Unit) {
        executor.execute(work)
    }

    fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun runBackground(work: () -> Unit, onMain: () -> Unit) {
        executor.execute {
            try {
                work()
            } catch (_: Exception) {
                // Callers render their own ApiResult; unhandled errors still unlock the UI.
            } finally {
                mainHandler.post(onMain)
            }
        }
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun idr(value: Long): String = "Rp" + "%,d".format(value).replace(',', '.')

    fun form(
        context: Context,
        title: String,
        fields: List<FormField>,
        submitLabel: String = "Kirim",
        onSubmit: (Map<String, String>) -> Unit,
    ) = FormDialog.show(context, title, fields, submitLabel, onSubmit)

    fun showMessage(context: Context, title: String, message: String) {
        showPretty(context, title, message)
    }

    fun showPretty(context: Context, title: String, text: String) {
        val binding = DialogMessageBinding.inflate(LayoutInflater.from(context))
        binding.dialogMessage.text = text
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(binding.root)
            .setPositiveButton("Tutup", null)
            .show()
    }

    fun loadInto(
        output: TextView,
        api: ApiClient,
        method: String,
        path: String,
        body: JSONObject? = null,
        query: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        render: (ApiResult) -> String,
    ) {
        output.text = "Memuat..."
        background {
            val result = api.request(
                method,
                path,
                body,
                idempotencyKey = idempotencyKey,
                query = query,
            )
            post {
                output.text = if (result.ok) {
                    try {
                        render(result)
                    } catch (error: Exception) {
                        "Gagal membaca respons: ${error.message}\n\n${result.pretty()}"
                    }
                } else {
                    result.errorSummary() + "\n\n" + result.pretty()
                }
            }
        }
    }

    fun loadChoiceOptions(
        api: ApiClient,
        path: String,
        query: Map<String, String> = emptyMap(),
        nestedData: Boolean = false,
        label: (JSONObject) -> String,
        onLoaded: (List<Pair<String, String>>) -> Unit,
        onError: (String) -> Unit,
    ) {
        background {
            val result = api.request("GET", path, query = query)
            post {
                if (!result.ok) {
                    onError(result.errorSummary())
                    return@post
                }
                val options = try {
                    val array = if (nestedData) result.jsonObject().optJSONArray("data") else result.jsonArray()
                    val items = array ?: JSONArray()
                    (0 until items.length()).mapNotNull { index ->
                        val item = items.optJSONObject(index) ?: return@mapNotNull null
                        val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        Pair(id, label(item))
                    }
                } catch (_: Exception) {
                    emptyList()
                }
                onLoaded(options)
            }
        }
    }

    fun parseIdNameList(result: ApiResult, field: String): List<Pair<String, String>> {
        if (!result.ok) return emptyList()
        return try {
            val array = result.jsonArray()
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                var label = item.optString(field).ifBlank { id }
                val detail = when {
                    item.has("currentBalanceMinor") -> " (${Ui.idr(item.optLong("currentBalanceMinor"))})"
                    item.has("institutionCode") && item.optString("institutionCode").isNotBlank() ->
                        " [${item.optString("institutionCode")}]"
                    else -> ""
                }
                if (!detail.isBlank() && !label.contains(detail.trim())) label += detail
                Pair(id, label)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun stringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }.toSet()
    }
}
