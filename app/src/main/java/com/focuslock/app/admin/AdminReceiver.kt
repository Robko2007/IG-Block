package com.focuslock.app.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.focuslock.app.core.EventLog
import com.focuslock.app.core.Notifier
import com.focuslock.app.lock.LockManager

/**
 * Optional uninstall protection. A plain device admin makes Android refuse the normal uninstall flow
 * until the admin is deactivated. It cannot stop deactivation itself; the accessibility watchdog guards that screen.
 */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        EventLog.init(context)
        EventLog.add("admin", "INFO", "Device admin enabled")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        if (LockManager.get(context).refresh().active)
            "A strict lock is active. Removing protection defeats the purpose you set for yourself."
        else
            "Uninstall protection will be turned off."

    override fun onDisabled(context: Context, intent: Intent) {
        EventLog.init(context)
        EventLog.add("admin", "INFO", "Device admin disabled")
        if (LockManager.get(context).refresh().active) {
            Notifier.post(context, 3001, "Uninstall protection removed", "Device admin was turned off while a lock is active.")
        }
    }
}

object AdminPolicy {
    /** Real uninstall blocking exists only for a Device Owner (provisioned via ADB); no-op otherwise. */
    fun setUninstallBlocked(ctx: Context, blocked: Boolean) {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java) ?: return
        if (!dpm.isDeviceOwnerApp(ctx.packageName)) return
        runCatching {
            dpm.setUninstallBlocked(ComponentName(ctx, AdminReceiver::class.java), ctx.packageName, blocked)
        }
    }
}
