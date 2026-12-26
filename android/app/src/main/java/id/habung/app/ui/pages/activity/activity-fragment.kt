package id.habung.app.ui.pages.activity

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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

/** Aktivitas page inflated from res/layout/fragment_activity.xml. */
class ActivityFragment : Fragment() {
    private var binding: FragmentActivityBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_activity, container, false)
        binding = FragmentActivityBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        val api = activity.api

        b.activityLoadTransactions.setOnClickListener {
            Ui.loadInto(
                b.activityOutput,
                api,
                "GET",
                "/transactions",
                query = mapOf("limit" to "30"),
            ) { renderTransactions(it) }
        }
        b.activityVoidTransaction.setOnClickListener {
            Ui.form(requireContext(), "Void Transaksi", listOf(FormField("id", "Transaction id"))) { values ->
                val id = values["id"].orEmpty().trim()
                if (id.isBlank()) return@form
                Ui.loadInto(b.activityOutput, api, "DELETE", "/transactions/$id") { it.pretty() }
            }
        }
        b.activityLoadHistorical.setOnClickListener {
            Ui.loadInto(
                b.activityOutput,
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
        b.activityCreateExport.setOnClickListener {
            val body = JSONObject()
                .put("source", "ACTIVITY")
                .put("format", "CSV")
            Ui.loadInto(
                b.activityOutput,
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
        b.activityExportUrl.setOnClickListener {
            Ui.form(requireContext(), "Ambil URL Export", listOf(FormField("id", "Export job id"))) { values ->
                val id = values["id"].orEmpty().trim()
                if (id.isBlank()) return@form
                Ui.loadInto(
                    b.activityOutput,
                    api,
                    "POST",
                    "/exports/$id/download-url",
                    JSONObject(),
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                ) { it.pretty() }
            }
        }
    }

    private fun renderTransactions(result: ApiResult): String {
        val json = result.jsonObject()
        val data = json.optJSONArray("data") ?: JSONArray()
        val builder = StringBuilder("Transaksi (${data.length()}):\n")
        for (index in 0 until data.length()) {
            val item = data.optJSONObject(index) ?: continue
            val category = item.optJSONObject("category")?.optString("name") ?: "(tanpa kategori)"
            val account = item.optJSONObject("account")?.optString("name") ?: item.optString("accountId")
            builder.appendLine(
                "${item.optString("occurredAt").take(10)} | ${item.optString("type")} | ${Ui.idr(item.optLong("amountMinor"))} | $category | ${item.optString("status")} | $account",
            )
            builder.appendLine("  ${item.optString("description")}")
            builder.appendLine(
                "  id=${item.optString("id")} source=${item.optString("source")} uncategorized=${item.optBoolean("uncategorized")}" +
                    " duplicateOf=${item.optString("duplicateOfTransactionId")}",
            )
        }
        return builder.toString()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
