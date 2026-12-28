package id.habung.app.ui.pages.auth

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R

/**
 * Brand splash from the Figma "Auth Page" design (layout: res/layout/fragment_auth_splash.xml).
 * Shown once per cold start while logged out, then hands over to the login screen.
 */
class SplashFragment : Fragment(R.layout.fragment_auth_splash) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.postDelayed({
            if (!isAdded || view.parent == null) return@postDelayed
            (activity as? MainActivity)?.showAuth()
        }, SPLASH_DURATION_MS)
    }

    companion object {
        private const val SPLASH_DURATION_MS = 1500L
    }
}
