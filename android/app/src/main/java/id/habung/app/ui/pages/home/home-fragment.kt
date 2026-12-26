package id.habung.app.ui.pages.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.databinding.FragmentHomeBinding
import id.habung.app.ui.common.Ui
import org.json.JSONArray
import org.json.JSONObject

/** Beranda page inflated from res/layout/fragment_home.xml. */
class HomeFragment : Fragment() {
    private var binding: FragmentHomeBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_home, container, false)
        binding = FragmentHomeBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        val api = activity.api

        b.homeLoadDashboard.setOnClickListener {
            Ui.loadInto(b.homeOutput, api, "GET", "/dashboard/home") { renderDashboard(it) }
        }
        b.homeLoadInsights.setOnClickListener {
            Ui.loadInto(b.homeOutput, api, "GET", "/insights") { renderInsights(it) }
        }
        b.homeRefreshInsights.setOnClickListener {
            Ui.loadInto(
                b.homeOutput,
                api,
                "POST",
                "/insights/refresh",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { renderInsights(it) }
        }
        b.homeLoadNotifications.setOnClickListener {
            Ui.loadInto(b.homeOutput, api, "GET", "/notifications") { renderNotifications(it) }
        }
        b.homeUnreadCount.setOnClickListener {
            Ui.loadInto(b.homeOutput, api, "GET", "/notifications/unread-count") { it.pretty() }
        }
        b.homeReadAll.setOnClickListener {
            Ui.loadInto(
                b.homeOutput,
                api,
                "POST",
                "/notifications/read-all",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }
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

    private fun renderNotifications(result: ApiResult): String {
        val json = result.jsonObject()
        val data = json.optJSONArray("data") ?: JSONArray()
        val builder = StringBuilder("Notifikasi (${data.length()}):\n")
        for (index in 0 until data.length()) {
            val item = data.optJSONObject(index) ?: continue
            builder.appendLine(
                "- [${if (item.optBoolean("read")) "dibaca" else "baru"}] ${item.optString("title")}: ${item.optString("body")}",
            )
        }
        return builder.toString()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
