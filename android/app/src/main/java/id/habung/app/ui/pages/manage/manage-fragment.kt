package id.habung.app.ui.pages.manage

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.databinding.FragmentManageBinding
import id.habung.app.ui.common.Ui
import org.json.JSONArray

/** Kelola test page. Layout: res/layout/fragment_manage.xml. */
class ManageFragment : Fragment(R.layout.fragment_manage) {
    private var _binding: FragmentManageBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity
    private val api: ApiClient get() = host.api

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentManageBinding.bind(view)
        val output = binding.manageOutput

        binding.manageLoadAccounts.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/accounts") { result ->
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
        binding.manageAddAccount.setOnClickListener { host.manageActions.showCreateAccountDialog() }

        binding.manageLoadCategories.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/categories") { result ->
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
        binding.manageAddCategory.setOnClickListener { host.manageActions.showCreateCategoryDialog() }

        binding.manageLoadBudgets.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/budgets") { result ->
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
        binding.manageBudgetStatus.setOnClickListener {
            Ui.loadInto(
                output,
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
        binding.manageAddBudget.setOnClickListener { host.manageActions.showCreateBudgetDialog() }

        binding.manageLoadSavings.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/savings-goals") { result ->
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
        binding.manageAddSavingsGoal.setOnClickListener { host.manageActions.showCreateSavingsGoalDialog() }
        binding.manageAddSavingsContribution.setOnClickListener {
            host.manageActions.showAddSavingsContributionDialog()
        }

        binding.manageRoutineSummary.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/payment-routines/summary") { result ->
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
        binding.manageAddRoutine.setOnClickListener { host.manageActions.showCreateRoutineDialog() }

        binding.managePortfolio.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/investments/portfolio") { result ->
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
        binding.manageCatalog.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/instruments") { result ->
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
        binding.manageRecordInvestment.setOnClickListener {
            host.manageActions.showInvestmentTransactionDialog()
        }
        binding.manageRawRequest.setOnClickListener { host.debugActions.showRawRequestDialog() }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
