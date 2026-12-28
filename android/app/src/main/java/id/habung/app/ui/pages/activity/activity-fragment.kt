package id.habung.app.ui.pages.activity

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.databinding.FragmentActivityBinding
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import org.json.JSONArray
import org.json.JSONObject

/** Aktivitas test page. Layout: res/layout/fragment_activity.xml. */
class ActivityFragment : Fragment(R.layout.fragment_activity) {
    private var _binding: FragmentActivityBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity
    private val api: ApiClient get() = host.api

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentActivityBinding.bind(view)
        val output = binding.activityOutput

        binding.activityLoadTransactions.setOnClickListener { loadTransactions(output) }
        binding.activityVoid.setOnClickListener { showVoidDialog(output) }
        binding.activityHistorical.setOnClickListener {
            Ui.loadInto(
                output,
                api,
                "GET",
                "/historical-transactions",
                query = mapOf("limit" to "20"),
            ) { result ->
                val data = result.jsonObject().optJSONArray("data") ?: JSONArray()
                val builder = StringBuilder("Historis (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- ${item.optString("occurredAt").take(10)} ${item.optString("type")} ${Ui.idr(item.optLong("amountMinor"))} ${item.optString("description")}",
                    )
                }
                builder.appendLine("\nCatatan: data historis tidak memengaruhi saldo operasional.")
                builder.toString()
            }
        }
        binding.activityExportCsv.setOnClickListener {
            val body = JSONObject()
                .put("source", "ACTIVITY")
                .put("format", "CSV")
            Ui.loadInto(
                output,
                api,
                "POST",
                "/exports",
                body,
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { result ->
                val json = result.jsonObject()
                "Export dibuat: id=${json.optString("id")} status=${json.optString("status")} rows=${json.optLong("rowCount")}"
            }
        }
        binding.activityExportUrl.setOnClickListener { showExportUrlDialog(output) }
        // Refresh immediately on open so newly captured notifications show up without an extra tap.
        loadTransactions(output)
    }

    private fun loadTransactions(output: android.widget.TextView) {
        Ui.loadInto(output, api, "GET", "/transactions", query = mapOf("limit" to "30")) {
            renderTransactions(it)
        }
    }

    private fun renderTransactions(result: ApiResult): String {
        val data = result.jsonObject().optJSONArray("data") ?: JSONArray()
        val builder = StringBuilder("Transaksi (${data.length()}):\n")
        for (index in 0 until data.length()) {
            val item = data.optJSONObject(index) ?: continue
            val category = item.optJSONObject("category")?.optString("name") ?: "(tanpa kategori)"
            val account = item.optJSONObject("account")?.optString("name") ?: item.optString("accountId")
            builder.appendLine(
                "${item.optString("occurredAt").take(10)} | ${item.optString("type")} | ${Ui.idr(item.optLong("amountMinor"))} | $category | ${item.optString("status")} | $account",
            )
            builder.appendLine("  ${item.optString("description")}")
            builder.appendLine("  id=${item.optString("id")} source=${item.optString("source")} uncategorized=${item.optBoolean("uncategorized")}")
        }
        return builder.toString()
    }

    private fun showVoidDialog(output: android.widget.TextView) {
        Ui.form(host, "Void Transaksi", listOf(FormField("id", "Transaction id"))) { values ->
            val id = values["id"].orEmpty().trim()
            if (id.isBlank()) return@form
            Ui.loadInto(output, api, "DELETE", "/transactions/$id") { it.pretty() }
        }
    }

    private fun showExportUrlDialog(output: android.widget.TextView) {
        Ui.form(host, "Ambil URL Export", listOf(FormField("id", "Export job id"))) { values ->
            val id = values["id"].orEmpty().trim()
            if (id.isBlank()) return@form
            Ui.loadInto(
                output,
                api,
                "POST",
                "/exports/$id/download-url",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
