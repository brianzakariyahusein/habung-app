package id.habung.app.ui.pages.chat

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.databinding.FragmentChatBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Chat AI draft test page. Layout: res/layout/fragment_chat.xml. */
class ChatFragment : Fragment(R.layout.fragment_chat) {
    private var _binding: FragmentChatBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity
    private val api: ApiClient get() = host.api

    private var sessionId: String? = null
    private var draftMessageId: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentChatBinding.bind(view)
        val input = binding.chatInput

        binding.chatSend.setOnClickListener {
            val content = input.text.toString().trim()
            if (content.isBlank()) return@setOnClickListener
            input.setText("")
            val body = JSONObject()
                .put("content", content)
                .put("inputMode", "TEXT")
            sessionId?.let { body.put("sessionId", it) }
            appendLog("> $content")
            Ui.background {
                val result = api.request(
                    "POST",
                    "/chat/messages",
                    body,
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    val viewBinding = _binding ?: return@post
                    if (!result.ok) {
                        appendLog("Gagal: ${result.errorSummary()}")
                        return@post
                    }
                    try {
                        val json = result.jsonObject()
                        val id = json.optString("sessionId").takeIf { it.isNotBlank() }
                        if (id != null) sessionId = id
                        appendLog("< ${json.optString("reply")}")
                        val draft = json.optJSONObject("draft")
                        if (draft != null) {
                            draftMessageId = json.optString("messageId")
                            appendLog("DRAF (belum diposting): $draft")
                        } else {
                            draftMessageId = null
                            if (json.optBoolean("guardrailBlocked")) {
                                appendLog("(guardrail aktif, intent=${json.optString("intent")})")
                            }
                        }
                    } catch (_: Exception) {
                        viewBinding.chatLog.text = result.pretty()
                    }
                }
            }
        }
        binding.chatSessions.setOnClickListener {
            Ui.loadInto(binding.chatLog, api, "GET", "/chat/sessions") { it.pretty() }
        }

        binding.chatConfirmDraft.setOnClickListener {
            val messageId = draftMessageId
            if (messageId == null) {
                Ui.showMessage(host, "Tidak ada draf", "Kirim pesan yang menghasilkan draf dulu.")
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
                    if (_binding == null) return@post
                    if (result.ok) {
                        appendLog("< tersimpan: ${result.pretty().take(500)}")
                        draftMessageId = null
                    } else {
                        appendLog("Gagal konfirmasi: ${result.errorSummary()}")
                    }
                }
            }
        }
        binding.chatDiscardDraft.setOnClickListener {
            val messageId = draftMessageId
            if (messageId == null) {
                Ui.showMessage(host, "Tidak ada draf", "Kirim pesan yang menghasilkan draf dulu.")
                return@setOnClickListener
            }
            Ui.background {
                val result = api.request("POST", "/chat/messages/$messageId/discard", JSONObject())
                Ui.post {
                    if (_binding == null) return@post
                    if (result.ok) {
                        appendLog("< draf dibuang")
                        draftMessageId = null
                    } else {
                        appendLog("Gagal membuang: ${result.errorSummary()}")
                    }
                }
            }
        }
    }

    private fun appendLog(line: String) {
        Ui.post {
            val viewBinding = _binding ?: return@post
            val current = viewBinding.chatLog.text?.toString().orEmpty()
            viewBinding.chatLog.text = if (current.isBlank()) line else "$current\n\n$line"
            viewBinding.chatLogScroll.post { viewBinding.chatLogScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
