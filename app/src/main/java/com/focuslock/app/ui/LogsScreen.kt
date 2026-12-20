package com.focuslock.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.core.EventLog
import com.focuslock.app.core.LogEntry
import com.focuslock.app.service.BlockerAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(locked: Boolean, onBack: () -> Unit) {
    val entries by EventLog.entries.collectAsStateWithLifecycle()
    val debounced by EventLog.debounced.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text("Diagnostics", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
            item {
                SoftCard {
                    Text("Redirects: ${entries.count { it.kind == "REDIRECT" }}")
                    Text("Debounced events (this session): $debounced")
                    Text("Loop-guard trips: ${entries.count { it.kind == "LOOP_GUARD" }}")
                    Text("Watchdog interventions: ${entries.count { it.kind == "WATCHDOG" }}")
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        Toast.makeText(ctx, "Switch to the target app now (6 s)", Toast.LENGTH_LONG).show()
                        scope.launch {
                            delay(6000)
                            val s = BlockerAccessibilityService.instance
                            if (s == null) EventLog.add("diag", "INFO", "Accessibility service is not running")
                            else s.captureTree()
                        }
                    }) { Text("Capture screen tree") }
                    OutlinedButton(onClick = { EventLog.clear() }, enabled = !locked) { Text("Clear") }
                }
            }
            items(entries) { LogRow(it) }
        }
    }
}

@Composable
private fun LogRow(e: LogEntry) {
    var open by remember { mutableStateOf(false) }
    val time = remember(e.time) { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(e.time)) }
    SoftCard(Modifier.clickable { open = !open }) {
        Text("$time  ${e.kind}  ${e.pkg}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        val full = e.detail.replace('¶', '\n')
        Text(
            if (open) full else full.lineSequence().first().take(140),
            fontFamily = FontFamily.Monospace, fontSize = 12.sp,
        )
    }
}
