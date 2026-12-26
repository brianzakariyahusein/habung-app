package id.habung.app.ui.pages.chat

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.databinding.FragmentChatBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Chat AI page inflated from res/layout/fragment_chat.xml. */
class ChatFragment : Fragment() {
    private var binding: FragmentChatBinding? = null
    private var sessionId: String? = null
    private var draftMessageId: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_chat, container, false)
        binding = FragmentChatBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        val api = activity.api

        b.chatSend.setOnClickListener {
            val content = b.chatInput.text.toString().trim()
            if (content.isBlank()) return@setOnClickListener
            b.chatInput.setText("")
            val body = JSONObject()
                .put("content", content)
                .put("inputMode", "TEXT")
            sessionId?.let { body.put("sessionId", it) }
            appendLog(b.chatLog, "> $content")
            Ui.background {
                val result = api.request(
                    "POST",
                    "/chat/messages",
                    body,
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    if (!result.ok) {
                        appendLog(b.chatLog, "Gagal: ${result.errorSummary()}")
                        return@post
                    }
                    try {
                        val json = result.jsonObject()
                        val id = json.optString("sessionId").takeIf { it.isNotBlank() }
                        if (id != null) sessionId = id
                        appendLog(b.chatLog, "< ${json.optString("reply")}")
                        val draft = json.optJSONObject("draft")
                        if (draft != null) {
                            draftMessageId = json.optString("messageId")
                            appendLog(b.chatLog, "DRAF (belum diposting): $draft")
                        } else {
                            draftMessageId = null
                            if (json.optBoolean("guardrailBlocked")) {
                                appendLog(b.chatLog, "(guardrail aktif, intent=${json.optString("intent")})")
                            }
                        }
                    } catch (_: Exception) {
                        appendLog(b.chatLog, result.pretty())
                    }
                }
            }
        }

        b.chatSessions.setOnClickListener {
            Ui.loadInto(b.chatLog, api, "GET", "/chat/sessions") { it.pretty() }
        }

        b.chatConfirm.setOnClickListener {
            val messageId = draftMessageId
            if (messageId == null) {
                Ui.showMessage(requireContext(), "Tidak ada draf", "Kirim pesan yang menghasilkan draf dulu.")
                return@setOnClickListener
            }
            Ui.background {
                val result = api.request(
                    "POST",
                    "/chat/messages/$messageId/confirm",
                    JSONObject(),
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    if (result.ok) {
                        appendLog(b.chatLog, "< tersimpan: ${result.pretty().take(500)}")
                        draftMessageId = null
                    } else {
                        appendLog(b.chatLog, "Gagal konfirmasi: ${result.errorSummary()}")
                    }
                }
            }
        }

        b.chatDiscard.setOnClickListener {
            val messageId = draftMessageId
            if (messageId == null) {
                Ui.showMessage(requireContext(), "Tidak ada draf", "Kirim pesan yang menghasilkan draf dulu.")
                return@setOnClickListener
            }
            Ui.background {
                val result = api.request("POST", "/chat/messages/$messageId/discard", JSONObject())
                Ui.post {
                    if (result.ok) {
                        appendLog(b.chatLog, "< draf dibuang")
                        draftMessageId = null
                    } else {
                        appendLog(b.chatLog, "Gagal membuang: ${result.errorSummary()}")
                    }
                }
            }
        }
    }

    private fun appendLog(log: TextView, line: String) {
        Ui.post {
            log.text = if (log.text.isNullOrBlank()) line else log.text.toString() + "\n\n" + line
            log.scrollTo(0, log.layout?.height ?: 0)
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
