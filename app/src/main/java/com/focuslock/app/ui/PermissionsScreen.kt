package com.focuslock.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.app.core.Intents
import com.focuslock.app.core.launchSafely

private class Step(
    val title: String,
    val body: String,
    val ok: Boolean?,
    val actions: List<Pair<String, () -> Unit>> = emptyList(),
)

@Composable
fun PermissionsScreen(state: UiState, finishLabel: String, onBack: (() -> Unit)?, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    var idx by rememberSaveable { mutableIntStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val steps = listOf(
        Step(
            "Welcome",
            "Focus Lock keeps Instagram on Direct Messages and removes YouTube Shorts. It needs a few permissions to do " +
                "that. Everything is processed on your device; nothing is recorded or sent anywhere.",
            null,
        ),
        Step(
            "1. Accessibility service",
            "This is how Focus Lock sees which Instagram / YouTube screen is open and presses Back or taps the DM icon. " +
                "In Accessibility settings, open Focus Lock and switch it on.\n\n" +
                "Sideloaded on Android 13+? If the switch is greyed out, open App info, tap the ⋮ menu and choose " +
                "\"Allow restricted settings\", then try again.",
            state.accessibility,
            listOf("Open Accessibility" to { ctx.launchSafely(Intents.accessibility()) }, "Open App info" to { ctx.launchSafely(Intents.appInfo(ctx)) }),
        ),
        Step(
            "2. Ignore battery optimization",
            "Keeps the blocker alive and the timer synchronised in the background. Recommended on aggressive vendors " +
                "(Xiaomi, Samsung, Huawei, OnePlus).",
            state.battery,
            listOf("Allow" to { ctx.launchSafely(Intents.battery(ctx)) }),
        ),
        Step(
            "3. Device admin (optional)",
            "While Focus Lock is an active device admin, Android refuses a normal uninstall until the admin is removed. " +
                "During a lock, the watchdog sends you Home from the screens that would remove it.\n\n" +
                "Honest limits: ADB (adb uninstall / pm disable) and a factory reset can still remove the app. True " +
                "uninstall blocking needs Device Owner status, which is set up over ADB.",
            state.admin,
            listOf("Activate" to { ctx.launchSafely(Intents.admin(ctx)) }),
        ),
        Step(
            "4. Notifications",
            "Used for reminders, e.g. if Accessibility is switched off while a lock is running.",
            state.notifications,
            listOf("Allow" to { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }),
        ),
        Step("All set", "Open the dashboard, enable the blockers you want, and optionally start a strict lock.", null),
    )
    val step = steps[idx]

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LinearProgressIndicator(progress = { (idx + 1f) / steps.size }, modifier = Modifier.fillMaxWidth())
            Text(step.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            SoftCard {
                Text(step.body, style = MaterialTheme.typography.bodyLarge)
                step.ok?.let {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIcon(it)
                        Text(if (it) "  Granted" else "  Not granted yet")
                    }
                }
                step.actions.forEach { (label, act) ->
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = act) { Text(label) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (idx > 0) TextButton(onClick = { idx-- }) { Text("Back") }
                else if (onBack != null) TextButton(onClick = onBack) { Text("Close") }
                else Spacer(Modifier)
                if (idx < steps.lastIndex) Button(onClick = { idx++ }) { Text("Next") }
                else Button(onClick = onFinish) { Text(finishLabel) }
            }
        }
    }
}
