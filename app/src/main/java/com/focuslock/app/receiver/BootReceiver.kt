package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.core.EventLog
import com.focuslock.app.core.Health
import com.focuslock.app.core.Notifier
import com.focuslock.app.lock.LockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                EventLog.init(context)
                val lm = LockManager.get(context)
                lm.refresh()
                lm.syncIfPending()
                if (lm.refresh().active && !Health.accessibilityEnabled(context)) {
                    Notifier.post(
                        context, 1001, "Re-enable Accessibility",
                        "A strict lock is active but the blocker is off. Turn Focus Lock back on in Accessibility settings."
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
