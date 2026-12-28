package id.habung.app.ui.pages.profile

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.databinding.FragmentProfileBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Profile & capture integration test page. Layout: res/layout/fragment_profile.xml. */
class ProfileFragment : Fragment(R.layout.fragment_profile) {
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity
    private val api: ApiClient get() = host.api

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentProfileBinding.bind(view)
        val output = binding.profileOutput
        binding.profileSummary.text =
            "Sesi: ${host.session.userEmail() ?: "-"}\nUser id: ${host.session.userId() ?: "-"}\nBackend: ${host.session.baseUrl}"

        binding.profileLoad.setOnClickListener { Ui.loadInto(output, api, "GET", "/users/me") { it.pretty() } }
        binding.profilePreferences.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/users/me/preferences") { it.pretty() }
        }
        binding.profileReminders.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/reminders/preferences") { it.pretty() }
        }
        binding.profileNotifications.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/notifications") { it.pretty() }
        }
        binding.profileReadAll.setOnClickListener {
            Ui.loadInto(
                output,
                api,
                "POST",
                "/notifications/read-all",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }

        binding.profileNotificationAccess.setOnClickListener { host.captureActions.openNotificationAccessSettings() }
        binding.profileSyncSources.setOnClickListener { host.captureActions.syncNotificationSources() }
        binding.profileIngestionTest.setOnClickListener { host.captureActions.showIngestionTestDialog() }
        binding.profileGmailConnect.setOnClickListener { host.captureActions.triggerGmailConnect() }
        binding.profileGmailSync.setOnClickListener {
            Ui.loadInto(
                output,
                api,
                "POST",
                "/integrations/gmail/sync",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { result ->
                val json = result.jsonObject()
                buildString {
                    appendLine("Gmail sync: ${json.optString("status", "-")}")
                    appendLine("Email dipindai: ${json.optInt("scannedMessages")}")
                    appendLine("Transaksi baru: ${json.optInt("ingested")}")
                    appendLine("Duplikat/merged: ${json.optInt("mergedOrDuplicate")}")
                    appendLine("Ditolak (bukan transaksi): ${json.optInt("rejected")}")
                    appendLine("Terakhir sync: ${json.optString("lastSyncAt", "-")}")
                    if (json.optInt("scannedMessages") == 0) {
                        appendLine()
                        appendLine("Belum ada email dari domain bank/e-wallet yang didukung dalam 30 hari terakhir.")
                    }
                }
            }
        }
        binding.profileGmailDisconnect.setOnClickListener {
            Ui.loadInto(output, api, "DELETE", "/integrations/gmail") { it.pretty() }
        }
        binding.profileIntegrations.setOnClickListener { loadIntegrations(output) }

        binding.profileSyncPull.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/sync/pull") { result ->
                val json = result.jsonObject()
                val entities = json.optJSONObject("entities") ?: JSONObject()
                buildString {
                    appendLine("cursor=${json.optString("cursor")}")
                    appendLine("previousCursor=${json.opt("previousCursor")}")
                    val keys = entities.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        appendLine("- $key: ${entities.optJSONArray(key)?.length() ?: 0}")
                    }
                }
            }
        }
        binding.profileRawRequest.setOnClickListener { host.debugActions.showRawRequestDialog() }
        binding.profileLogout.setOnClickListener { host.logout() }
        // Show current Gmail connection status as soon as Profile opens.
        loadIntegrations(output)
    }

    private fun loadIntegrations(output: android.widget.TextView) {
        Ui.loadInto(output, api, "GET", "/integrations") { result ->
            val data = result.jsonObject().optJSONArray("data")
            if (data == null || data.length() == 0) {
                "Belum ada integrasi Gmail yang terhubung."
            } else {
                buildString {
                    for (index in 0 until data.length()) {
                        val item = data.optJSONObject(index) ?: continue
                        appendLine("Provider: ${item.optString("provider")}")
                        appendLine("Akun: ${item.optString("externalAccountRef", "-")}")
                        appendLine("Status: ${item.optString("status")}")
                        appendLine("Terakhir sync: ${item.optString("lastSyncAt", "-")}")
                        appendLine()
                    }
                }.trimEnd()
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
