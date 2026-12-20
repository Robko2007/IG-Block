package com.focuslock.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.app.lock.LockManager
import kotlin.math.roundToInt

private enum class Preset(val label: String, val ms: Long?) {
    H1("1 hour", 3_600_000L), H24("24 hours", 86_400_000L),
    D7("7 days", 7 * 86_400_000L), D30("30 days", 30 * 86_400_000L), CUSTOM("Custom", null)
}

@Composable
fun LockSetupScreen(state: UiState, onStart: (Long) -> Unit, onBack: () -> Unit) {
    var preset by rememberSaveable { mutableStateOf(Preset.H24) }
    var days by rememberSaveable { mutableIntStateOf(3) }
    var hours by rememberSaveable { mutableIntStateOf(0) }
    var ack by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    val duration = (preset.ms ?: (days * 86_400_000L + hours * 3_600_000L)).coerceAtMost(LockManager.MAX_MS)
    val valid = duration >= 3_600_000L
    val ready = state.accessibility && (state.instagram || state.youtube || state.adult) && ack && valid && !state.lock.active

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Strict lock", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            if (state.lock.active) {
                SoftCard {
                    Text("A lock is already running", fontWeight = FontWeight.SemiBold)
                    Text("Remaining: ${formatRemaining(state.lock.remainingMs)}")
                }
            } else {
                SoftCard {
                    Text("Duration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Preset.entries.forEach { p ->
                            FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.label) })
                        }
                    }
                    if (preset == Preset.CUSTOM) {
                        Spacer(Modifier.height(12.dp))
                        Text("Days: $days")
                        Slider(value = days.toFloat(), onValueChange = { days = it.roundToInt() }, valueRange = 0f..30f, steps = 29)
                        Text("Hours: ${if (days == 30) 0 else hours}")
                        Slider(value = hours.toFloat(), onValueChange = { hours = it.roundToInt() }, valueRange = 0f..23f, steps = 22, enabled = days < 30)
                        if (!valid) Text("Minimum is 1 hour.", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Total: ${formatRemaining(duration)}", fontWeight = FontWeight.SemiBold)
                }
            }
            SoftCard {
                Text("What this can and cannot do", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "• Toggles cannot be switched off and the timer cannot be cleared from the app.\n" +
                        "• The timer uses monotonic time and NTP, so changing the system clock does not shorten it.\n" +
                        "• Device admin makes Android refuse a normal uninstall; the watchdog also sends you Home from this app's " +
                        "Accessibility / Device-admin / App-info screens.\n" +
                        "• It cannot stop: ADB (adb uninstall / pm disable), Safe mode on some devices, a factory reset, " +
                        "or OEM settings screens the watchdog does not recognise. Those are Android platform limits.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (!state.accessibility) Text("Enable the Accessibility service first (Setup guide).", color = MaterialTheme.colorScheme.error)
            if (!state.instagram && !state.youtube && !state.adult) Text("Enable at least one blocker first.", color = MaterialTheme.colorScheme.error)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = ack, onCheckedChange = { ack = it })
                Text("I understand I cannot undo this lock.")
            }
            Button(onClick = { confirm = true }, enabled = ready) { Text("Start lock") }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Start strict lock?") },
            text = { Text("Blocking stays on for ${formatRemaining(duration)}. You will not be able to turn it off.") },
            confirmButton = { TextButton(onClick = { confirm = false; onStart(duration) }) { Text("Lock now") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
