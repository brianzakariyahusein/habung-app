package id.habung.app.ui.pages.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.databinding.FragmentAuthBinding
import id.habung.app.ui.common.Ui
import org.json.JSONObject

/** Login/register page. All views are inflated from res/layout/fragment_auth.xml. */
class AuthFragment : Fragment() {
    private var binding: FragmentAuthBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_auth, container, false)
        binding = FragmentAuthBinding.bind(view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding ?: return
        val activity = requireActivity() as MainActivity
        b.authBackendLabel.text =
            "Backend: ${activity.session.baseUrl}\nUbah lewat tombol URL di kanan atas (10.0.2.2 untuk emulator; untuk HP gunakan URL HTTPS tunnel/server)."
        b.authEmail.setText("test" + System.currentTimeMillis().toString().takeLast(6) + "@habung.test")
        b.authPhone.setText("0812" + System.currentTimeMillis().toString().takeLast(8))

        b.authRegister.setOnClickListener {
            val body = JSONObject()
                .put("fullName", b.authFullName.text.toString().trim())
                .put("email", b.authEmail.text.toString().trim())
                .put("phoneNumber", b.authPhone.text.toString().trim())
                .put("password", b.authPassword.text.toString())
                .put("deviceName", b.authDeviceName.text.toString().trim().ifBlank { "Habung Test Device" })
                .put("platform", "ANDROID")
            b.authOutput.text = "Mendaftarkan..."
            Ui.background {
                val result = activity.api.request("POST", "/auth/register", body, auth = false)
                Ui.post {
                    if (result.ok && activity.saveAuth(result)) {
                        b.authOutput.text = "Terdaftar. Selamat datang."
                        activity.enterShell()
                    } else {
                        b.authOutput.text = result.errorSummary() + "\n\n" + result.pretty()
                    }
                }
            }
        }

        b.authLogin.setOnClickListener {
            val identifier = b.authEmail.text.toString().trim().ifBlank {
                b.authPhone.text.toString().trim()
            }
            val body = JSONObject()
                .put("identifier", identifier)
                .put("password", b.authPassword.text.toString())
                .put("deviceName", b.authDeviceName.text.toString().trim().ifBlank { "Habung Test Device" })
                .put("platform", "ANDROID")
            b.authOutput.text = "Masuk..."
            Ui.background {
                val result = activity.api.request("POST", "/auth/login", body, auth = false)
                Ui.post {
                    if (result.ok && activity.saveAuth(result)) {
                        b.authOutput.text = "Berhasil masuk."
                        activity.enterShell()
                    } else {
                        b.authOutput.text = result.errorSummary() + "\n\n" + result.pretty()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
