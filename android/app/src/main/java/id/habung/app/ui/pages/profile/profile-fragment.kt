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
            ) { it.pretty() }
        }
        binding.profileGmailDisconnect.setOnClickListener {
            Ui.loadInto(output, api, "DELETE", "/integrations/gmail") { it.pretty() }
        }
        binding.profileIntegrations.setOnClickListener {
            Ui.loadInto(output, api, "GET", "/integrations") { it.pretty() }
        }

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
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
