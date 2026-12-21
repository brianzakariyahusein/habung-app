// Barebones test harness UI: watch notifications being parsed in real-time,
// share an email text into the app, or type/preset text manually and Extract.
package id.habung.app.harness

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class HarnessActivity : Activity() {

    private lateinit var sourceInput: EditText
    private lateinit var textInput: EditText
    private lateinit var resultView: TextView
    private lateinit var accessView: TextView
    private lateinit var capturesView: TextView
    private lateinit var gmailView: TextView
    private lateinit var gmailStatusView: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            refreshAccess()
            refreshGmailStatus()
            renderCaptures()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CaptureLog.init(this)

        accessView = TextView(this)
        val accessButton = Button(this).apply {
            text = "Enable notification access"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        val clearLogButton = Button(this).apply {
            text = "Clear log"
            setOnClickListener {
                CaptureLog.clear()
                renderCaptures()
            }
        }
        capturesView = TextView(this).apply { setTextIsSelectable(true) }

        gmailView = TextView(this)
        gmailStatusView = TextView(this).apply { text = "Gmail API: using OAuth (AuthorizationClient), no backend." }
        val connectGmailButton = Button(this).apply {
            text = "Connect Gmail"
            setOnClickListener { connectGmail() }
        }
        val syncGmailButton = Button(this).apply {
            text = "Sync Gmail"
            setOnClickListener { syncGmail() }
        }

        sourceInput = EditText(this).apply {
            hint = "Package / sender (e.g. id.bmri.livin or notifikasi@bca.co.id)"
        }
        textInput = EditText(this).apply {
            hint = "Notification / email text"
            setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
            minLines = 4
            gravity = Gravity.TOP
        }
        resultView = TextView(this).apply {
            text = "Extraction result appears here."
            setTextIsSelectable(true)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        fun label(text: String) = TextView(this).apply {
            this.text = text
            setPadding(0, 24, 0, 4)
        }
        fun matchWrap() = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )

        // --- live notification section ---
        root.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(accessView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(accessButton)
            },
        )
        root.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(gmailView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(connectGmailButton)
            },
        )
        root.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(gmailStatusView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(syncGmailButton)
            },
        )
        root.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(label("Captured in real-time (incoming notifications / shared email)"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(clearLogButton)
            },
        )
        root.addView(capturesView, matchWrap())

        // --- manual tester section ---
        root.addView(label("— Manual test —"))
        root.addView(label("Source (package / sender)"))
        root.addView(sourceInput)
        root.addView(label("Notification / email text"))
        root.addView(textInput)

        val extractButton = Button(this).apply {
            text = "Extract"
            setOnClickListener { runExtract() }
        }
        root.addView(extractButton, matchWrap().apply { topMargin = 16 })

        // Fixtures mirrored from test/ingest.test.ts — tap to fill and extract.
        val presets = listOf(
            Triple("BCA expense", "com.bca", "Pembayaran Rp25.000 di WARUNG PADANG berhasil. Saldo Rp1.275.000"),
            Triple("GoPay", "com.gojek.gopay", "Transaksi berhasil. Rp15.500 ke TOKO SIAP. Saldo Rp340.500"),
            Triple("Livin", "id.bmri.livin", "Pembayaran Rp50.000 di INDOMARET berhasil. Saldo Rp1.200.000"),
            Triple("DANA", "id.dana", "Pembayaran Rp12.000 di KOPI KENANGAN berhasil"),
            Triple("Income", "com.bca", "Gaji masuk Rp5.000.000 dari PT ABADI"),
            Triple("Cash withdrawal", "com.bca", "Penarikan tunai Rp200.000 berhasil di ATM BCA"),
            Triple("No amount", "com.bca", "Transaksi di WARUNG PADANG berhasil"),
            Triple("Email BCA", "notifikasi@bca.co.id", "Pembayaran Rp78.000 di RESTO PADANG pada 17/12/2026 berhasil."),
            Triple("Mandiri email", "noreply@notif.bankmandiri.co.id", "Pembayaran Rp150.000 di TOKO ELEKTRONIK JAYA berhasil pada 17/12/2026."),
            Triple("Promo", "com.bca", "INFO: cek aplikasi myBCA untuk promo terbaru"),
        )
        val presetRow = HorizontalScrollView(this)
        val presetContainer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { (name, source, body) ->
            presetContainer.addView(
                Button(this).apply {
                    text = name
                    setOnClickListener {
                        sourceInput.setText(source)
                        textInput.setText(body)
                        runExtract()
                    }
                },
            )
        }
        presetRow.addView(presetContainer)
        root.addView(presetRow, matchWrap().apply { topMargin = 8 })

        root.addView(resultView, matchWrap().apply { topMargin = 24 })

        setContentView(ScrollView(this).apply { addView(root) })

        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshGmailStatus()
        // Google token lasts ~1 hour: silently refresh when the app opens while consent still exists
        if (GmailSync.isConnected(this) && GmailSync.cachedToken(this) == null) {
            GmailSync.refreshSilently(this) { ok ->
                refreshGmailStatus()
                if (ok) syncGmail()
            }
        }
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    // Email real-time path: share an email from Gmail (Action Send) straight into the app.
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val full = listOf(subject, shared).filter { it.isNotBlank() }.joinToString("\n")
        val result = ingestSharedText(full)
        CaptureLog.add(Capture(System.currentTimeMillis(), SHARE_SOURCE, full, result))
        sourceInput.setText(SHARE_SOURCE)
        textInput.setText(full)
        resultView.text = format(result)
        renderCaptures()
    }

    private fun runExtract() {
        val source = sourceInput.text.toString().trim()
        val body = textInput.text.toString()
        val result = when {
            source.contains('@') -> ingestEmail(source, null, body)
            source == SHARE_SOURCE -> ingestSharedText(body)
            else -> ingestNotification(source, body, Date())
        }
        resultView.text = format(result)
    }

    private fun connectGmail() {
        gmailStatusView.text = "Requesting Google permission…"
        Identity.getAuthorizationClient(this).authorize(GmailSync.buildRequest())
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    try {
                        startIntentSenderForResult(
                            result.pendingIntent!!.intentSender, REQUEST_GMAIL_OAUTH, null, 0, 0, 0,
                        )
                    } catch (e: Exception) {
                        gmailStatusView.text = "Failed to open permission screen: ${e.message}"
                    }
                } else {
                    finishGmailAuth(result)
                }
            }
            .addOnFailureListener { e -> gmailStatusView.text = "OAuth failed: ${e.message}" }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_GMAIL_OAUTH) return
        if (resultCode != RESULT_OK || data == null) {
            gmailStatusView.text = "Gmail permission cancelled"
            return
        }
        try {
            finishGmailAuth(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data))
        } catch (e: Exception) {
            gmailStatusView.text = "OAuth failed: ${e.message}"
        }
    }

    private fun finishGmailAuth(result: AuthorizationResult) {
        if (!GmailSync.handleAuthorizationResult(this, result)) {
            gmailStatusView.text = "Gmail not connected (empty token)"
            refreshGmailStatus()
            return
        }
        refreshGmailStatus()
        syncGmail()
    }

    private fun syncGmail() {
        gmailStatusView.text = "Syncing Gmail…"
        GmailSync.syncInBackground(this) { outcome, error ->
            gmailStatusView.text = when {
                error != null -> "Sync failed: $error"
                outcome == null -> "Sync finished"
                else -> "Sync OK: ${outcome.newMessages} new emails (from ${outcome.totalListed} candidates in the last 7 days)"
            }
            refreshGmailStatus()
            renderCaptures()
        }
    }

    private fun refreshGmailStatus() {
        val active = GmailSync.cachedToken(this) != null
        val label = when {
            active -> "Gmail API: CONNECTED"
            GmailSync.isConnected(this) -> "Gmail API: token expired"
            else -> "Gmail API: NOT connected"
        }
        if (gmailView.text.toString() != label) gmailView.text = label
        gmailView.setTextColor(if (active) Color.rgb(27, 94, 32) else Color.rgb(183, 28, 28))
    }

    private fun refreshAccess() {
        val granted = isNotificationAccessGranted()
        accessView.text = if (granted) "Notification access: ENABLED" else "Notification access: DISABLED"
        accessView.setTextColor(if (granted) Color.rgb(27, 94, 32) else Color.rgb(183, 28, 28))
    }

    private fun isNotificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val component = ComponentName(this, HabungNotificationListener::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    private fun renderCaptures() {
        val list = CaptureLog.all
        val text = if (list.isEmpty()) {
            "(no notifications captured yet — make sure Notification Access is ENABLED, then wait for a notification from an allowed bank/e-wallet app)"
        } else {
            val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
            buildString {
                for (c in list) {
                    append(time.format(Date(c.time))).append("  ").append(c.source).append("  ").append(c.result.status)
                    c.result.reason?.let { append(" (").append(it).append(")") }
                    append('\n')
                    val e = c.result.extraction
                    if (e != null) {
                        append("   ").append(e.amountMinor ?: "-").append(' ').append(e.currency)
                        append(" | ").append(e.direction ?: "-")
                        append(" | ").append(e.merchant ?: "-")
                        append(" | agg ").append(fmt(e.aggregateConfidence))
                        append('\n')
                    }
                    append("   ").append(c.rawText.replace('\n', ' ').take(100)).append('\n')
                }
            }
        }
        if (capturesView.text.toString() != text) capturesView.text = text
    }

    private fun format(result: IngestResult): String {
        val sb = StringBuilder()
        sb.appendLine("STATUS: ${result.status}" + (result.reason?.let { " ($it)" } ?: ""))
        val extraction = result.extraction
        if (extraction == null) {
            sb.appendLine("extraction: -")
            return sb.toString()
        }
        val iso = extraction.occurredAt?.let {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(it)
        } ?: "-"
        val c = extraction.confidence
        sb.appendLine("amount      : ${extraction.amountMinor ?: "-"} ${extraction.currency}")
        sb.appendLine("direction   : ${extraction.direction ?: "-"}")
        sb.appendLine("merchant    : ${extraction.merchant ?: "-"}")
        sb.appendLine("occurredAt  : $iso")
        sb.appendLine(
            "confidence  : amount=${fmt(c.amount)} direction=${fmt(c.direction)} " +
                "date=${fmt(c.occurredAt)} account=${fmt(c.account)} merchant=${fmt(c.merchant)}",
        )
        sb.appendLine("aggregate   : ${fmt(extraction.aggregateConfidence)} (auto-post threshold 0.85)")
        return sb.toString()
    }

    private fun fmt(value: Double) = String.format(Locale.US, "%.2f", value)

    companion object {
        private const val REQUEST_GMAIL_OAUTH = 1001
    }
}