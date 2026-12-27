package id.habung.app.ui.pages.auth

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiResult
import id.habung.app.databinding.FragmentAuthBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Login/register page. Layout: res/layout/fragment_auth.xml. */
class AuthFragment : Fragment(R.layout.fragment_auth) {
    private var _binding: FragmentAuthBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as MainActivity

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAuthBinding.bind(view)
        binding.authBackendLabel.text = "Backend: ${host.session.baseUrl}\n" + getString(R.string.screen_auth_hint)
        val stamp = System.currentTimeMillis().toString()
        binding.authFullName.setText("Test User")
        binding.authEmail.setText("test${stamp.takeLast(6)}@habung.test")
        binding.authPhone.setText("0812${stamp.takeLast(8)}")
        binding.authPassword.setText("Habung!12345")
        binding.authDeviceName.setText("Habung Test Device")
        binding.authRegister.setOnClickListener { register() }
        binding.authLogin.setOnClickListener { login() }
    }

    private fun register() {
        val body = JSONObject()
            .put("fullName", binding.authFullName.text.toString().trim())
            .put("email", binding.authEmail.text.toString().trim())
            .put("phoneNumber", binding.authPhone.text.toString().trim())
            .put("password", binding.authPassword.text.toString())
            .put("deviceName", binding.authDeviceName.text.toString().trim().ifBlank { "Habung Test Device" })
            .put("platform", "ANDROID")
        binding.authOutput.text = "Mendaftarkan..."
        Ui.background {
            val result = host.api.request("POST", "/auth/register", body, auth = false)
            Ui.post {
                val viewBinding = _binding ?: return@post
                if (result.ok) {
                    saveAuth(result)
                    viewBinding.authOutput.text = "Terdaftar. Selamat datang."
                    host.onAuthenticated()
                } else {
                    viewBinding.authOutput.text = result.errorSummary() + "\n\n" + result.pretty()
                }
            }
        }
    }

    private fun login() {
        val identifier = binding.authEmail.text.toString().trim().ifBlank { binding.authPhone.text.toString().trim() }
        val body = JSONObject()
            .put("identifier", identifier)
            .put("password", binding.authPassword.text.toString())
            .put("deviceName", binding.authDeviceName.text.toString().trim().ifBlank { "Habung Test Device" })
            .put("platform", "ANDROID")
        binding.authOutput.text = "Masuk..."
        Ui.background {
            val result = host.api.request("POST", "/auth/login", body, auth = false)
            Ui.post {
                val viewBinding = _binding ?: return@post
                if (result.ok) {
                    saveAuth(result)
                    viewBinding.authOutput.text = "Berhasil masuk."
                    host.onAuthenticated()
                } else {
                    viewBinding.authOutput.text = result.errorSummary() + "\n\n" + result.pretty()
                }
            }
        }
    }

    private fun saveAuth(result: ApiResult) {
        try {
            val json = result.jsonObject()
            val user = json.optJSONObject("user")
            host.session.saveAuth(
                json.getString("accessToken"),
                json.getString("refreshToken"),
                user?.optString("id") ?: "",
                user?.optString("email"),
            )
        } catch (_: Exception) {
            // Leave the session unauthenticated; the caller shows the raw response.
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
