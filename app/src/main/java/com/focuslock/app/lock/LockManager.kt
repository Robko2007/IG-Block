package com.focuslock.app.lock

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import com.focuslock.app.admin.AdminPolicy
import com.focuslock.app.core.EventLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Tamper-resistant lock timer.
 *
 * Design
 *  - The remaining time is a DURATION that is only ever decreased by MONOTONIC time
 *    (SystemClock.elapsedRealtime, which includes deep sleep and ignores the wall clock).
 *  - elapsedRealtime resets on reboot, so a boot counter (Settings.Global.BOOT_COUNT) is stored with
 *    every checkpoint. After a reboot the timer is FROZEN until an NTP query succeeds; the downtime is then
 *    credited as (ntpNow - trustedWallAtLastCheckpoint). Changing the system clock cannot affect this.
 *  - "trustedWall" is advanced by monotonic deltas, never read from the system clock, except at lock start where it
 *    is seeded from NTP (or, if offline, flagged untrusted => no downtime credit after a reboot).
 *  - Everything lives in EncryptedSharedPreferences.
 *  - There is NO public API to stop or shorten a lock. It can only expire.
 */
class LockManager private constructor(private val app: Context) {

    data class LockState(
        val active: Boolean = false,
        val totalMs: Long = 0,
        val remainingMs: Long = 0,
        val awaitingTimeSync: Boolean = false,
        val clockTamperEvents: Int = 0,
    ) {
        val progress: Float
            get() = if (!active || totalMs <= 0) 0f else (1f - remainingMs.toFloat() / totalMs).coerceIn(0f, 1f)
    }

    private val prefs: SharedPreferences = SecureStore.open(app)
    private val lock = Any()
    @Volatile private var lastSyncTry = -1_000_000L

    // ---- toggles -------------------------------------------------------------------------------
    val instagramEnabled: Boolean get() = prefs.getBoolean(K_IG, true)
    val youtubeEnabled: Boolean get() = prefs.getBoolean(K_YT, true)
    val adultEnabled: Boolean get() = prefs.getBoolean(K_ADULT, true)
    val toastEnabled: Boolean get() = prefs.getBoolean(K_TOAST, true)
    var onboarded: Boolean
        get() = prefs.getBoolean(K_ONBOARDED, false)
        set(v) = prefs.edit().putBoolean(K_ONBOARDED, v).apply()

    /** Disabling is refused while a lock is active. Returns false when refused. */
    fun setInstagramEnabled(v: Boolean): Boolean = setToggle(K_IG, v)
    fun setYoutubeEnabled(v: Boolean): Boolean = setToggle(K_YT, v)
    fun setAdultEnabled(v: Boolean): Boolean = setToggle(K_ADULT, v)
    fun setToastEnabled(v: Boolean) = prefs.edit().putBoolean(K_TOAST, v).apply()

    private fun setToggle(key: String, v: Boolean): Boolean = synchronized(lock) {
        if (!v && refresh().active) return@synchronized false
        prefs.edit().putBoolean(key, v).apply()
        true
    }

    // ---- lifecycle -----------------------------------------------------------------------------
    suspend fun start(durationMs: Long): Boolean {
        val dur = durationMs.coerceIn(MIN_MS, MAX_MS)
        val ntp = withContext(Dispatchers.IO) { SntpClient.fetchTimeMillis() }
        val started = synchronized(lock) {
            if (refresh().active) return@synchronized false
            prefs.edit()
                .putBoolean(K_ACTIVE, true)
                .putLong(K_TOTAL, dur)
                .putLong(K_REM, dur)
                .putInt(K_CP_BOOT, bootCount())
                .putLong(K_CP_ELAPSED, SystemClock.elapsedRealtime())
                .putLong(K_CP_SYSWALL, System.currentTimeMillis())
                .putLong(K_TRUSTED, ntp ?: System.currentTimeMillis())
                .putBoolean(K_TRUST_OK, ntp != null)
                .putBoolean(K_PENDING, false)
                .putInt(K_TAMPER, 0)
                .apply()
            true
        }
        if (started) {
            AdminPolicy.setUninstallBlocked(app, true)
            EventLog.add("lock", "INFO", "Lock started for ${dur / 60_000} min (ntp=${ntp != null})")
        }
        return started
    }

    /** Recomputes the remaining time. Cheap; safe to call every second. */
    fun refresh(): LockState = synchronized(lock) {
        if (!prefs.getBoolean(K_ACTIVE, false)) return@synchronized LockState()
        val total = prefs.getLong(K_TOTAL, 0L)
        var rem = prefs.getLong(K_REM, 0L)
        var tamper = prefs.getInt(K_TAMPER, 0)
        val pending = prefs.getBoolean(K_PENDING, false)
        if (pending) return@synchronized LockState(true, total, rem, true, tamper)

        val now = SystemClock.elapsedRealtime()
        val cpElapsed = prefs.getLong(K_CP_ELAPSED, 0L)
        val sameBoot = bootCount() == prefs.getInt(K_CP_BOOT, -1) && now >= cpElapsed
        if (!sameBoot) {
            prefs.edit().putBoolean(K_PENDING, true).apply()
            EventLog.add("lock", "INFO", "Reboot detected; timer paused until NTP sync")
            return@synchronized LockState(true, total, rem, true, tamper)
        }

        val delta = now - cpElapsed
        rem = (rem - delta).coerceAtLeast(0)
        if (rem == 0L) {
            clearLock()
            return@synchronized LockState()
        }
        if (delta >= WRITE_INTERVAL_MS) {
            val wallNow = System.currentTimeMillis()
            val wallDelta = wallNow - prefs.getLong(K_CP_SYSWALL, wallNow)
            if (abs(wallDelta - delta) > SKEW_TOLERANCE_MS) {
                tamper++
                EventLog.add("lock", "TAMPER", "System clock jumped by ${(wallDelta - delta) / 1000}s - ignored")
            }
            prefs.edit()
                .putLong(K_REM, rem)
                .putLong(K_CP_ELAPSED, now)
                .putLong(K_CP_SYSWALL, wallNow)
                .putLong(K_TRUSTED, prefs.getLong(K_TRUSTED, wallNow) + delta)
                .putInt(K_TAMPER, tamper)
                .apply()
        }
        LockState(true, total, rem, false, tamper)
    }

    /** After a reboot: query NTP and credit the downtime. Returns true if a sync happened. */
    suspend fun syncIfPending(): Boolean {
        val needs = synchronized(lock) { prefs.getBoolean(K_ACTIVE, false) && prefs.getBoolean(K_PENDING, false) }
        if (!needs) return false
        val t = SystemClock.elapsedRealtime()
        if (t - lastSyncTry < SYNC_RETRY_MS) return false
        lastSyncTry = t
        val ntp = withContext(Dispatchers.IO) { SntpClient.fetchTimeMillis() } ?: return false
        synchronized(lock) {
            val trusted = prefs.getLong(K_TRUSTED, ntp)
            val trustOk = prefs.getBoolean(K_TRUST_OK, false)
            val credit = if (trustOk) (ntp - trusted).coerceAtLeast(0) else 0L
            val rem = (prefs.getLong(K_REM, 0L) - credit).coerceAtLeast(0)
            if (rem == 0L) {
                clearLock()
            } else {
                prefs.edit()
                    .putLong(K_REM, rem)
                    .putLong(K_TRUSTED, ntp)
                    .putBoolean(K_TRUST_OK, true)
                    .putInt(K_CP_BOOT, bootCount())
                    .putLong(K_CP_ELAPSED, SystemClock.elapsedRealtime())
                    .putLong(K_CP_SYSWALL, System.currentTimeMillis())
                    .putBoolean(K_PENDING, false)
                    .apply()
            }
            EventLog.add("lock", "INFO", "NTP sync done, credited ${credit / 1000}s of downtime")
        }
        return true
    }

    private fun clearLock() {
        prefs.edit()
            .putBoolean(K_ACTIVE, false).remove(K_REM).remove(K_TOTAL).remove(K_PENDING)
            .remove(K_CP_BOOT).remove(K_CP_ELAPSED).remove(K_CP_SYSWALL).remove(K_TRUSTED).remove(K_TRUST_OK)
            .apply()
        AdminPolicy.setUninstallBlocked(app, false)
        EventLog.add("lock", "INFO", "Lock expired")
    }

    private fun bootCount(): Int = try {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
    } catch (_: Exception) {
        -1
    }

    companion object {
        const val MIN_MS = 15L * 60_000
        const val MAX_MS = 30L * 24 * 3_600_000
        private const val WRITE_INTERVAL_MS = 15_000L
        private const val SKEW_TOLERANCE_MS = 120_000L
        private const val SYNC_RETRY_MS = 15_000L

        private const val K_ACTIVE = "active"
        private const val K_TOTAL = "total_ms"
        private const val K_REM = "remaining_ms"
        private const val K_CP_BOOT = "cp_boot"
        private const val K_CP_ELAPSED = "cp_elapsed"
        private const val K_CP_SYSWALL = "cp_syswall"
        private const val K_TRUSTED = "trusted_wall"
        private const val K_TRUST_OK = "trust_ok"
        private const val K_PENDING = "pending_sync"
        private const val K_TAMPER = "tamper"
        private const val K_IG = "ig_enabled"
        private const val K_YT = "yt_enabled"
        private const val K_ADULT = "adult_enabled"
        private const val K_TOAST = "toast_enabled"
        private const val K_ONBOARDED = "onboarded"

        @Volatile private var instance: LockManager? = null
        fun get(ctx: Context): LockManager =
            instance ?: synchronized(this) {
                instance ?: LockManager(ctx.applicationContext).also { instance = it }
            }
    }
}
