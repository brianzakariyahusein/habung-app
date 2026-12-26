package id.habung.app.ui.common

import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.ui.components.FormDialog
import id.habung.app.ui.components.FormField
import java.util.concurrent.Executors

object Ui {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun background(work: () -> Unit) {
        executor.execute(work)
    }

    fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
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
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Tutup", null)
            .show()
    }

    fun showPretty(context: Context, title: String, text: String) {
        val view = TextView(context).apply {
            this.text = text
            textSize = 12f
            setTextIsSelectable(true)
            setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8))
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(view)
            .setPositiveButton("Tutup", null)
            .show()
    }

    fun loadInto(
        output: TextView,
        api: ApiClient,
        method: String,
        path: String,
        body: org.json.JSONObject? = null,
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

    @Suppress("unused")
    fun dividerView(context: Context): View = View(context)
}
