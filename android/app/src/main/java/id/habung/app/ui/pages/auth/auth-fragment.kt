package id.habung.app.ui.pages.auth

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiResult
import id.habung.app.databinding.FragmentAuthBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/**
 * Login / register page built from the Figma "Habung App - Auth Page" design.
 * Layout: res/layout/fragment_auth.xml (login + register panels share the fragment).
 * Wiring (API payloads, token storage, shell handoff) matches the previous test console.
 */
class AuthFragment : Fragment(R.layout.fragment_auth) {
    private var _binding: FragmentAuthBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity

    private var registerMode = false
    private var submitting = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAuthBinding.bind(view)
        registerMode = savedInstanceState?.getBoolean(KEY_REGISTER, false) ?: false

        binding.authLoginSubmit.setOnClickListener { login() }
        binding.authRegisterSubmit.setOnClickListener { register() }
        binding.authLoginGoogle.setOnClickListener { showGoogleUnavailable(false) }
        binding.authRegisterGoogle.setOnClickListener { showGoogleUnavailable(true) }
        binding.authLoginToRegister.setOnClickListener { showMode(true) }
        binding.authRegisterToLogin.setOnClickListener { showMode(false) }
        binding.authLoginPasswordToggle.setOnClickListener {
            togglePassword(binding.authLoginPassword, binding.authLoginPasswordToggle)
        }
        binding.authRegisterPasswordToggle.setOnClickListener {
            togglePassword(binding.authRegisterPassword, binding.authRegisterPasswordToggle)
        }
        // Long-press the Habung mark to edit the backend URL (same dialog as the shell URL button).
        binding.authLoginLogo.setOnLongClickListener { host.editBaseUrlDialog(); true }
        binding.authRegisterLogo.setOnLongClickListener { host.editBaseUrlDialog(); true }

        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (registerMode) {
                        showMode(false)
                    } else {
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )

        clearMessageOnEdit(false, binding.authLoginIdentifier, binding.authLoginPassword)
        clearMessageOnEdit(
            true,
            binding.authRegisterFullName,
            binding.authRegisterEmail,
            binding.authRegisterPhone,
            binding.authRegisterPassword,
        )
        refreshPasswordToggle(binding.authLoginPassword, binding.authLoginPasswordToggle)
        refreshPasswordToggle(binding.authRegisterPassword, binding.authRegisterPasswordToggle)
        applyMode()
    }

    /** Validation/status messages are stale as soon as the user changes the form. */
    private fun clearMessageOnEdit(register: Boolean, vararg fields: EditText) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (submitting) return
                val b = _binding ?: return
                val panel = if (register) b.authRegisterPanel else b.authLoginPanel
                if (panel.visibility == View.VISIBLE) clearMessage(register)
            }
        }
        fields.forEach { it.addTextChangedListener(watcher) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_REGISTER, registerMode)
    }

    private fun showMode(register: Boolean) {
        if (registerMode == register) return
        registerMode = register
        hideKeyboard()
        clearMessages()
        applyMode()
    }

    private fun applyMode() {
        val b = _binding ?: return
        b.authLoginPanel.visibility = if (registerMode) View.GONE else View.VISIBLE
        b.authRegisterPanel.visibility = if (registerMode) View.VISIBLE else View.GONE
        b.authRoot.scrollTo(0, 0)
    }

    private fun login() {
        if (submitting) return
        val identifier = binding.authLoginIdentifier.text.toString().trim()
        val password = binding.authLoginPassword.text.toString()
        when {
            identifier.isEmpty() -> {
                showMessage(false, getString(R.string.auth_error_identifier_required), true)
                return
            }
            password.isEmpty() -> {
                showMessage(false, getString(R.string.auth_error_password_required), true)
                return
            }
        }
        hideKeyboard()
        clearMessage(false)
        setSubmitting(true)
        showMessage(false, getString(R.string.auth_status_logging_in), false)
        val body = JSONObject()
            .put("identifier", identifier)
            .put("password", password)
            .put("deviceName", DEFAULT_DEVICE_NAME)
            .put("platform", "ANDROID")
        val api = host.api
        Ui.background {
            val result = api.request("POST", "/auth/login", body, auth = false)
            Ui.post {
                if (_binding == null) return@post
                setSubmitting(false)
                if (result.ok) {
                    saveAuth(result)
                    showMessage(false, getString(R.string.auth_status_login_success), false)
                    host.onAuthenticated()
                } else {
                    showMessage(false, result.errorSummary(), true)
                }
            }
        }
    }

    private fun register() {
        if (submitting) return
        val fullName = binding.authRegisterFullName.text.toString().trim()
        val email = binding.authRegisterEmail.text.toString().trim()
        val phone = binding.authRegisterPhone.text.toString().trim()
        val password = binding.authRegisterPassword.text.toString()
        when {
            fullName.isEmpty() -> {
                showMessage(true, getString(R.string.auth_error_full_name_required), true)
                return
            }
            email.isEmpty() -> {
                showMessage(true, getString(R.string.auth_error_email_required), true)
                return
            }
            phone.isEmpty() -> {
                showMessage(true, getString(R.string.auth_error_phone_required), true)
                return
            }
            password.isEmpty() -> {
                showMessage(true, getString(R.string.auth_error_password_required), true)
                return
            }
            password.length < 8 -> {
                showMessage(true, getString(R.string.auth_error_password_short), true)
                return
            }
        }
        hideKeyboard()
        clearMessage(true)
        setSubmitting(true)
        showMessage(true, getString(R.string.auth_status_registering), false)
        val body = JSONObject()
            .put("fullName", fullName)
            .put("email", email)
            .put("phoneNumber", phone)
            .put("password", password)
            .put("deviceName", DEFAULT_DEVICE_NAME)
            .put("platform", "ANDROID")
        val api = host.api
        Ui.background {
            val result = api.request("POST", "/auth/register", body, auth = false)
            Ui.post {
                if (_binding == null) return@post
                setSubmitting(false)
                if (result.ok) {
                    saveAuth(result)
                    showMessage(true, getString(R.string.auth_status_register_success), false)
                    host.onAuthenticated()
                } else {
                    showMessage(true, result.errorSummary(), true)
                }
            }
        }
    }

    private fun showGoogleUnavailable(register: Boolean) {
        // The backend exposes POST /auth/google (Google ID token), but this build has no
        // Google Sign-In client ID configured, so the button explains that instead of failing.
        clearMessage(register)
        val text = getString(
            if (register) R.string.auth_google_unavailable_register else R.string.auth_google_unavailable_login,
        )
        showMessage(register, text, false)
    }

    private fun togglePassword(edit: EditText, toggle: ImageButton) {
        val visible = !isPasswordVisible(edit)
        val typeface = edit.typeface
        val selection = edit.selectionEnd.coerceAtLeast(0)
        edit.inputType = InputType.TYPE_CLASS_TEXT or if (visible) {
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        // setInputType() resets the typeface to monospace; restore Plus Jakarta Sans.
        edit.typeface = typeface
        edit.setSelection(selection.coerceAtMost(edit.text.length))
        refreshPasswordToggle(edit, toggle)
    }

    private fun isPasswordVisible(edit: EditText): Boolean =
        (edit.inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD

    private fun refreshPasswordToggle(edit: EditText, toggle: ImageButton) {
        val visible = isPasswordVisible(edit)
        toggle.setImageResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye)
        toggle.contentDescription = getString(
            if (visible) R.string.auth_password_hide else R.string.auth_password_show,
        )
    }

    private fun showMessage(register: Boolean, text: String, isError: Boolean) {
        val b = _binding ?: return
        val message = if (register) b.authRegisterMessage else b.authLoginMessage
        message.text = text
        message.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (isError) R.color.habung_danger else R.color.habung_auth_muted,
            ),
        )
        message.visibility = View.VISIBLE
    }

    private fun clearMessage(register: Boolean) {
        val b = _binding ?: return
        val message = if (register) b.authRegisterMessage else b.authLoginMessage
        message.text = ""
        message.visibility = View.GONE
    }

    private fun clearMessages() {
        val b = _binding ?: return
        b.authLoginMessage.text = ""
        b.authLoginMessage.visibility = View.GONE
        b.authRegisterMessage.text = ""
        b.authRegisterMessage.visibility = View.GONE
    }

    private fun setSubmitting(busy: Boolean) {
        submitting = busy
        val b = _binding ?: return
        b.authLoginSubmit.isEnabled = !busy
        b.authRegisterSubmit.isEnabled = !busy
        b.authLoginGoogle.isEnabled = !busy
        b.authRegisterGoogle.isEnabled = !busy
        b.authLoginSubmit.alpha = if (busy) 0.7f else 1f
        b.authRegisterSubmit.alpha = if (busy) 0.7f else 1f
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val token = activity?.currentFocus?.windowToken ?: view?.windowToken ?: return
        imm?.hideSoftInputFromWindow(token, 0)
    }

    private fun saveAuth(result: ApiResult) {
        try {
            val json = result.jsonObject()
            val user = json.optJSONObject("user")
            host.session.saveAuth(
                json.getString("accessToken"),
                json.getString("refreshToken"),
                Ui.optString(user, "id") ?: "",
                Ui.optString(user, "email"),
            )
        } catch (_: Exception) {
            // Leave the session unauthenticated; the caller shows the raw response.
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val KEY_REGISTER = "auth_register_mode"
        private const val DEFAULT_DEVICE_NAME = "Habung Test Device"
    }
}
