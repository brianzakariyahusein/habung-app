package id.habung.app.ui.pages.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.databinding.FragmentProfileBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Profil & integrasi page inflated from res/layout/fragment_profile.xml. */
class ProfileFragment : Fragment() {
    private var binding: FragmentProfileBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)
        binding = FragmentProfileBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        val api = activity.api
        val session = activity.session

        b.profileSessionLabel.text =
            "Sesi: ${session.userEmail() ?: "-"}\nUser id: ${session.userId() ?: "-"}\nBackend: ${session.baseUrl}"

        b.profileLoadMe.setOnClickListener { Ui.loadInto(b.profileOutput, api, "GET", "/users/me") { it.pretty() } }
        b.profileLoadPreferences.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "GET", "/users/me/preferences") { it.pretty() }
        }
        b.profileLoadReminders.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "GET", "/reminders/preferences") { it.pretty() }
        }
        b.profileLoadNotifications.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "GET", "/notifications") { it.pretty() }
        }
        b.profileReadAll.setOnClickListener {
            Ui.loadInto(
                b.profileOutput,
                api,
                "POST",
                "/notifications/read-all",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }

        b.profileNotificationAccess.setOnClickListener { activity.openNotificationAccessSettings() }
        b.profileSyncAllowlist.setOnClickListener { activity.syncNotificationSources() }
        b.profileTestIngestion.setOnClickListener { activity.showIngestionTestDialog() }
        b.profileGmailConnect.setOnClickListener { activity.triggerGmailConnect() }
        b.profileGmailSync.setOnClickListener {
            Ui.loadInto(
                b.profileOutput,
                api,
                "POST",
                "/integrations/gmail/sync",
                JSONObject(),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            ) { it.pretty() }
        }
        b.profileGmailDisconnect.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "DELETE", "/integrations/gmail") { it.pretty() }
        }
        b.profileIntegrations.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "GET", "/integrations") { it.pretty() }
        }

        b.profileSyncPull.setOnClickListener {
            Ui.loadInto(b.profileOutput, api, "GET", "/sync/pull") { result ->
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
        b.profileRawRequest.setOnClickListener { activity.showRawRequestDialog() }
        b.profileLogout.setOnClickListener { activity.logout() }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
