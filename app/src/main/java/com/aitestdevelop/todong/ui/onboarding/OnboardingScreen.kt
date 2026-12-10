package com.aitestdevelop.todong.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.aitestdevelop.todong.ui.components.EmojiRow
import com.aitestdevelop.todong.ui.components.GradientButton
import com.aitestdevelop.todong.ui.theme.TextLo
import com.aitestdevelop.todong.ui.theme.VibeGradientWide

@Composable
fun OnboardingScreen(
    cloudAvailable: Boolean,
    onSignIn: () -> Unit,
    onCalendarResult: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    var calDone by remember { mutableStateOf(false) }
    var notifDone by remember { mutableStateOf(false) }
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        calDone = true; onCalendarResult(it)
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifDone = true }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("TODOing", style = MaterialTheme.typography.displaySmall.merge(TextStyle(brush = VibeGradientWide)))
        Text("your day, but make it ✨aesthetic✨", style = MaterialTheme.typography.titleMedium, color = TextLo)
        Spacer(Modifier.height(8.dp))
        EmojiRow("📅", "Google Calendar + birthdays", "events and your friends' bdays show up as tasks")
        EmojiRow("📱", "a tall home screen widget", "check things off without opening the app")
        EmojiRow("🔁", "multi-day tasks", "do something every day from day X to day Y")
        EmojiRow("🔔", "notify me + 🔗 links", "reminders, and links like YouTube tutorials")
        EmojiRow("📊", "stats & streaks", "see how much you actually got done")
        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = { calPerm.launch(Manifest.permission.READ_CALENDAR) },
            enabled = !calDone,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (calDone) "calendar: handled ✅" else "connect Google Calendar 📅") }

        OutlinedButton(
            onClick = { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) },
            enabled = !notifDone,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (notifDone) "notifications: handled ✅" else "allow reminders 🔔") }

        if (cloudAvailable) {
            OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Text("sign in with Google (sync across phones) ☁️")
            }
        }

        Spacer(Modifier.height(8.dp))
        GradientButton("let's gooo 🚀", modifier = Modifier.fillMaxWidth(), onClick = onDone)
    }
}
