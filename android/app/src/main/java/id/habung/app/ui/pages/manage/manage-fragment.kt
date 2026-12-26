package id.habung.app.ui.pages.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.databinding.FragmentManageBinding
import id.habung.app.ui.common.Ui
import org.json.JSONArray

/** Kelola page inflated from res/layout/fragment_manage.xml. */
class ManageFragment : Fragment() {
    private var binding: FragmentManageBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_manage, container, false)
        binding = FragmentManageBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        val api = activity.api

        b.manageLoadAccounts.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/accounts") { result ->
                val data = result.jsonArray()
                val builder = StringBuilder("Akun (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- ${item.optString("name")} [${item.optString("type")}/${item.optString("institutionCode")}] saldo ${Ui.idr(item.optLong("currentBalanceMinor"))} status=${item.optString("status")} version=${item.optInt("version")} nomor=${item.optString("accountNumber")}",
                    )
                    builder.appendLine("  id=${item.optString("id")}")
                }
                builder.toString()
            }
        }
        b.manageAddAccount.setOnClickListener { activity.showCreateAccountDialog() }

        b.manageLoadCategories.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/categories") { result ->
                val data = result.jsonArray()
                val builder = StringBuilder("Kategori (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- [${item.optString("type")}] ${item.optString("name")} ${if (item.optBoolean("isCustom")) "(khusus)" else "(sistem)"} status=${item.optString("status")}",
                    )
                    builder.appendLine("  id=${item.optString("id")}")
                }
                builder.toString()
            }
        }
        b.manageAddCategory.setOnClickListener { activity.showCreateCategoryDialog() }

        b.manageLoadBudgets.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/budgets") { result ->
                val data = result.jsonArray()
                val builder = StringBuilder("Anggaran (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val category = item.optJSONObject("category")?.optString("name") ?: "-"
                    builder.appendLine(
                        "- $category ${item.optString("periodType")} ${Ui.idr(item.optLong("amountMinor"))} status=${item.optString("status")} id=${item.optString("id")}",
                    )
                }
                builder.toString()
            }
        }
        b.manageBudgetStatus.setOnClickListener {
            Ui.loadInto(
                b.manageOutput,
                api,
                "GET",
                "/budgets/status",
                query = mapOf("period" to "MONTHLY"),
            ) { result ->
                val json = result.jsonObject()
                val summary = json.optJSONObject("summary")
                val items = json.optJSONArray("items") ?: JSONArray()
                val builder = StringBuilder("Status ${json.optString("period")}:\n")
                if (summary != null) {
                    builder.appendLine(
                        "Total ${Ui.idr(summary.optLong("totalLimitMinor"))}, terpakai ${Ui.idr(summary.optLong("totalUsedMinor"))}, sisa ${Ui.idr(summary.optLong("remainingMinor"))}, status=${summary.optString("status")}",
                    )
                }
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val category = item.optJSONObject("category")?.optString("name") ?: "-"
                    builder.appendLine(
                        "- $category: ${Ui.idr(item.optLong("usedMinor"))}/${Ui.idr(item.optLong("amountMinor"))} (${item.optDouble("utilizationPercent")}%) ${item.optString("status")}",
                    )
                }
                builder.toString()
            }
        }
        b.manageAddBudget.setOnClickListener { activity.showCreateBudgetDialog() }

        b.manageLoadSavings.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/savings-goals") { result ->
                val data = result.jsonArray()
                val builder = StringBuilder("Target tabungan (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val progress = item.optJSONObject("progress")
                    builder.appendLine(
                        "- ${item.optString("name")} ${Ui.idr(progress?.optLong("totalConfirmedMinor") ?: 0)}/${Ui.idr(item.optLong("targetAmountMinor"))} (${progress?.optDouble("percentage") ?: 0.0}%) status=${item.optString("status")}",
                    )
                    builder.appendLine(
                        "  id=${item.optString("id")} estimasi=${progress?.optString("estimatedCompletionDate")} rata2/bulan=${progress?.optLong("averageMonthlyRateMinor")}",
                    )
                }
                builder.toString()
            }
        }
        b.manageAddSavingsGoal.setOnClickListener { activity.showCreateSavingsGoalDialog() }
        b.manageAddContribution.setOnClickListener { activity.showAddSavingsContributionDialog() }

        b.manageRoutineSummary.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/payment-routines/summary") { result ->
                val json = result.jsonObject()
                val bills = json.optJSONArray("nextBills") ?: JSONArray()
                val builder = StringBuilder(
                    "Aktif: ${json.optInt("activeCount")}, estimasi/bulan ${Ui.idr(json.optLong("monthlyEstimateMinor"))}, enabled=${json.optBoolean("enabled")}\n",
                )
                for (index in 0 until bills.length()) {
                    val item = bills.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- ${item.optString("name")} ${Ui.idr(item.optLong("amountMinor"))} ${item.optString("periodType")} jatuh tempo ${item.optString("nextDueDate")} id=${item.optString("id")}",
                    )
                }
                builder.toString()
            }
        }
        b.manageAddRoutine.setOnClickListener { activity.showCreateRoutineDialog() }

        b.managePortfolio.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/investments/portfolio") { result ->
                val json = result.jsonObject()
                val holdings = json.optJSONArray("holdings") ?: JSONArray()
                val builder = StringBuilder(
                    "Portofolio: nilai ${Ui.idr(json.optLong("totalMarketValueMinor"))}, modal ${Ui.idr(json.optLong("totalCostBasisMinor"))}, PnL ${Ui.idr(json.optLong("totalUnrealizedPnlMinor"))}\n",
                )
                for (index in 0 until holdings.length()) {
                    val item = holdings.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- ${item.optString("symbol")} qty=${item.optDouble("quantity")} harga=${item.optDouble("currentPrice")} nilai=${Ui.idr(item.optLong("marketValueMinor"))}",
                    )
                }
                builder.appendLine("\n${json.optString("disclaimer")}")
                builder.toString()
            }
        }
        b.manageInstruments.setOnClickListener {
            Ui.loadInto(b.manageOutput, api, "GET", "/instruments") { result ->
                val data = result.jsonObject().optJSONArray("data") ?: JSONArray()
                val builder = StringBuilder("Instrumen (${data.length()}):\n")
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    builder.appendLine(
                        "- ${item.optString("symbol")} ${item.optString("assetType")} harga=${item.optDouble("price")} tradable=${item.optBoolean("isTradable")} id=${item.optString("id")}",
                    )
                }
                builder.toString()
            }
        }
        b.manageAddInvestment.setOnClickListener { activity.showInvestmentTransactionDialog() }
        b.manageRawRequest.setOnClickListener { activity.showRawRequestDialog() }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
