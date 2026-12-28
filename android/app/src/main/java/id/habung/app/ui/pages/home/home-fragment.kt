package id.habung.app.ui.pages.home

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.databinding.FragmentHomeBinding
import id.habung.app.ui.common.Ui
import org.json.JSONArray
import org.json.JSONObject

/** Beranda test page. Layout: res/layout/fragment_home.xml. */
class HomeFragment : Fragment(R.layout.fragment_home) {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity
    private val api: ApiClient get() = host.api

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)
        val output = binding.homeOutput

        binding.homeDashboard.setOnClickListener {
            loadDashboard(output)
        }
        binding.homeInsights.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/insights") { renderInsights(it) }
        }
        binding.homeRefreshInsights.setOnClickListener {
            Ui.loadInto(
                output,
                api,
                "POST",
                "/insights/refresh",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { renderInsights(it) }
        }
        binding.homeNotifications.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/notifications") { result ->
                val data = result.jsonObject().optJSONArray("data") ?: JSONArray()
                val builder = StringBuilder("Notifikasi (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- [${if (item.optBoolean("read")) "dibaca" else "baru"}] ${item.optString("title")}: ${item.optString("body")}",
                    )
                }
                builder.toString()
            }
        }
        binding.homeUnreadCount.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/notifications/unread-count") { it.pretty() }
        }
        binding.homeReadAll.setOnClickListener {
            Ui.loadInto(
                output,
                api,
                "POST",
                "/notifications/read-all",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }
        loadDashboard(output)
    }

    private fun loadDashboard(output: android.widget.TextView) {
        Ui.loadInto(output, api, "GET", "/dashboard/home") { renderDashboard(it) }
    }

    private fun renderDashboard(result: ApiResult): String {
        val json = result.jsonObject()
        val balances = json.optJSONObject("balances") ?: JSONObject()
        val period = json.optJSONObject("period") ?: JSONObject()
        val savings = json.optJSONObject("savings") ?: JSONObject()
        val investments = json.optJSONObject("investments") ?: JSONObject()
        val bars = json.optJSONArray("budgetBars") ?: JSONArray()
        val latest = json.optJSONArray("latestTransactions") ?: JSONArray()
        return buildString {
            appendLine("Total saldo : ${Ui.idr(balances.optLong("totalBalanceMinor"))}")
            appendLine("Jumlah akun : ${balances.optInt("accountCount")}")
            appendLine("Pemasukan   : ${Ui.idr(period.optLong("incomeMinor"))}")
            appendLine("Pengeluaran : ${Ui.idr(period.optLong("expenseMinor"))}")
            appendLine("Arus kas    : ${Ui.idr(period.optLong("netCashflowMinor"))}")
            appendLine("Anggaran    : ${bars.length()} aktif")
            appendLine(
                "Tabungan    : ${Ui.idr(savings.optLong("totalCollectedMinor"))} / ${Ui.idr(savings.optLong("totalTargetMinor"))}",
            )
            appendLine("Investasi   : ${Ui.idr(investments.optLong("totalMarketValueMinor"))} (tidak masuk saldo)")
            appendLine("Notifikasi  : ${json.optInt("unreadNotificationCount")} belum dibaca")
            appendLine("Transaksi terbaru:")
            for (index in 0 until latest.length()) {
                val item = latest.optJSONObject(index) ?: continue
                appendLine(
                    "  - ${item.optString("type")} ${Ui.idr(item.optLong("amountMinor"))} ${item.optString("description")} [${item.optString("status")}]",
                )
            }
            appendLine()
            appendLine("Raw JSON:")
            append(result.pretty().take(2000))
        }
    }

    private fun renderInsights(result: ApiResult): String {
        val json = result.jsonObject()
        val data = json.optJSONArray("data") ?: JSONArray()
        val builder = StringBuilder("Insights (${data.length()}):\n")
        for (index in 0 until data.length()) {
            val item = data.optJSONObject(index) ?: continue
            builder.appendLine("- [${item.optString("type")}] ${item.optString("title")}")
            builder.appendLine("  ${item.optString("body")}")
        }
        json.optString("disclaimer").takeIf { it.isNotBlank() }?.let { builder.appendLine("\n$it") }
        return builder.toString()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
