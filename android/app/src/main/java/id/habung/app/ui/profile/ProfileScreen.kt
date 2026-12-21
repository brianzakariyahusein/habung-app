package id.habung.app.ui.profile

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.habung.app.harness.HarnessActivity
import id.habung.app.ui.components.PlaceholderScreen

/**
 * Profile (M1) — placeholder.
 * TODO: profile & personalization, preferences (timezone/currency),
 * permissions, connected integrations, reminders, security (TDD §8.6).
 */
@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        PlaceholderScreen(
            title = "Profile",
            description = "TODO(M1): profile, personalization, settings, permissions, integrations, and security.",
            modifier = Modifier.weight(1f),
        )
        // Temporary: access to the notification/email test harness (branch testing/harness-extract).
        Button(
            onClick = {
                context.startActivity(Intent(context, HarnessActivity::class.java))
            },
            modifier = Modifier.padding(24.dp),
        ) {
            Text("Open Extraction Harness (Notifications & Email)")
        }
    }
}
