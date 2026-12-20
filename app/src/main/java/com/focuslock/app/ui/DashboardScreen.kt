package com.focuslock.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.app.core.Intents
import com.focuslock.app.core.launchSafely

@Composable
fun DashboardScreen(
    state: UiState,
    onIg: (Boolean) -> Unit,
    onYt: (Boolean) -> Unit,
    onAdult: (Boolean) -> Unit,
    onToast: (Boolean) -> Unit,
    onLock: () -> Unit,
    onGuide: () -> Unit,
    onLogs: () -> Unit,
) {
    val ctx = LocalContext.current
    val lock = state.lock
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text("Focus Lock", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Instagram for messages. YouTube without Shorts.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                SoftCard {
                    if (lock.active) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary)
                            Text("  Strict lock active", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(formatRemaining(lock.remainingMs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { lock.progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("Toggles are frozen until the timer ends.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (lock.awaitingTimeSync)
                            Text("Timer paused: waiting for network time after a reboot.", color = MaterialTheme.colorScheme.error)
                        if (lock.clockTamperEvents > 0)
                            Text("System clock changes detected and ignored: ${lock.clockTamperEvents}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("No active lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Start a timer of up to 30 days. It cannot be cancelled.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onLock) { Text("Set lock timer") }
                    }
                }
            }
            item { ToggleCard("Instagram: DM-only", "Reels, Stories, Explore and the home feed send you back to Direct.", state.instagram, lock.active, onIg) }
            item { ToggleCard("YouTube: No Shorts", "Shorts players are closed and you are returned to Home.", state.youtube, lock.active, onYt) }
            item { ToggleCard("Adult sites blocker", "Adult domains and keywords in browser address bars are replaced with a safe page.", state.adult, lock.active, onAdult) }
            item {
                SoftCard {
                    Text("Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    HealthRow("Accessibility service", state.accessibility) { ctx.launchSafely(Intents.accessibility()) }
                    HealthRow("Battery optimization ignored", state.battery) { ctx.launchSafely(Intents.battery(ctx)) }
                    HealthRow("Device admin (uninstall protection)", state.admin) { ctx.launchSafely(Intents.admin(ctx)) }
                }
            }
            item {
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Show a toast when redirecting", Modifier.weight(1f))
                        Switch(checked = state.toast, onCheckedChange = onToast)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onGuide) { Icon(Icons.Filled.Info, null); Text("  Setup guide") }
                    OutlinedButton(onClick = onLogs) { Icon(Icons.AutoMirrored.Filled.List, null); Text("  Diagnostics") }
                }
            }
        }
    }
}

@Composable
private fun ToggleCard(title: String, subtitle: String, checked: Boolean, locked: Boolean, onChange: (Boolean) -> Unit) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (locked && checked) Icon(Icons.Filled.Lock, "Locked", Modifier.padding(end = 8.dp))
            Switch(checked = checked, onCheckedChange = onChange, enabled = !(locked && checked))
        }
    }
}

@Composable
private fun HealthRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(ok)
        Text("  $label", Modifier.weight(1f))
        if (!ok) TextButton(onClick = onFix) { Text("Fix") }
    }
}
