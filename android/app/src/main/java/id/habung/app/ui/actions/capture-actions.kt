package id.habung.app.ui.actions

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import id.habung.app.MainActivity
import id.habung.app.capture.CaptureApiException
import id.habung.app.capture.GmailSyncScheduler
import id.habung.app.capture.NotificationSourceAllowlist
import id.habung.app.capture.NotificationSourceConfig
import id.habung.app.capture.NotificationSourceSyncScheduler
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Capture/Gmail test actions exposed by the Profile page: notification access,
 * allowlist sync, test ingestion payload, and backend-owned Gmail OAuth.
 */
class CaptureActions(
    private val activity: MainActivity,
    private val api: ApiClient,
) {
    fun showIngestionTestDialog() {
        val fields = listOf(
            FormField("packageName", "Package notifikasi", FormFieldType.TEXT, "com.gojek.gopay"),
            FormField("title", "Judul", FormFieldType.TEXT, "GoPay"),
            FormField(
                "text",
                "Isi notifikasi",
                FormFieldType.TEXT,
                "Transaksi berhasil. Rp15.500 ke TOKO SIAP. Saldo Rp340.500",
            ),
        )
        Ui.form(activity, "Kirim Notifikasi Uji", fields) { values ->
            val body = JSONObject()
                .put("packageName", values["packageName"])
                .put("notificationKeyHash", "test-" + System.currentTimeMillis())
                .put("title", values["title"])
                .put("text", values["text"])
                .put("postTime", Instant.now().toString())
            activity.submitRequest("POST", "/ingestions/notification", body, "Hasil Notifikasi", "profile")
        }
    }

    fun triggerGmailConnect() {
        Ui.background {
            try {
                val info = GmailSyncScheduler.requestAuthorizationUrl()
                Ui.post {
                    AlertDialog.Builder(activity)
                        .setTitle("Hubungkan Gmail")
                        .setMessage(info.authorizationUrl)
                        .setPositiveButton("Buka Browser") { _, _ ->
                            try {
                                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.authorizationUrl)))
                            } catch (_: Exception) {
                                Ui.showMessage(activity, "Gagal membuka browser", "Salin URL dari pesan ini.")
                            }
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
            } catch (error: Exception) {
                Ui.post {
                    val code = (error as? CaptureApiException)?.errorCode
                    Ui.showMessage(
                        activity,
                        "Gagal meminta URL OAuth",
                        "${code ?: "ERROR"}: ${error.message ?: "unknown"}",
                    )
                }
            }
        }
    }

    fun syncNotificationSources() {
        Ui.background {
            val result = api.request("GET", "/notification-sources")
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(activity, "Gagal sync allowlist", result.errorSummary())
                    return@post
                }
                try {
                    val json = result.jsonObject()
                    val packages = Ui.stringSet(json.optJSONArray("packageNames"))
                    val domains = Ui.stringSet(json.optJSONArray("emailDomains"))
                    NotificationSourceAllowlist(activity).save(
                        NotificationSourceConfig(packages, domains, json.optString("parserVersion")),
                    )
                    NotificationSourceSyncScheduler.enqueue(activity)
                    Ui.showMessage(
                        activity,
                        "Allowlist tersimpan",
                        "Paket: ${packages.size}\nDomain email: ${domains.size}\nParser: ${json.optString("parserVersion")}",
                    )
                } catch (error: Exception) {
                    Ui.showMessage(activity, "Gagal menyimpan allowlist", error.message ?: "unknown")
                }
            }
        }
    }

    fun openNotificationAccessSettings() {
        try {
            activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            Ui.showMessage(activity, "Tidak bisa membuka pengaturan", "Buka pengaturan Notification Access manual.")
        }
    }
}
