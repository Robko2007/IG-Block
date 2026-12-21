package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.focuslock.app.R
import com.focuslock.app.core.EventLog
import com.focuslock.app.core.Notifier
import com.focuslock.app.core.Pkg
import com.focuslock.app.lock.LockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BlockerAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: BlockerAccessibilityService? = null
        private const val SCAN_THROTTLE_MS = 120L
        private const val TICK_MS = 30_000L
    }

    private lateinit var lm: LockManager
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Instagram redirects are harmless (tap the DM tab), so no cooldown: you are ALWAYS sent back to DMs.
    private val igGuard = RedirectGuard(minGapMs = 350, maxActions = Int.MAX_VALUE, windowMs = 10_000, cooldownMs = 0)
    // YouTube is only acted on after a user tap (see ytArmedUntil), so redirects can never self-sustain: no cooldown.
    private val ytGuard = RedirectGuard(minGapMs = 700, maxActions = Int.MAX_VALUE, windowMs = 10_000, cooldownMs = 0)
    private val adultGuard = RedirectGuard(minGapMs = 800, maxActions = Int.MAX_VALUE, windowMs = 10_000, cooldownMs = 0)
    private val wdGuard = RedirectGuard(minGapMs = 1500, maxActions = 30, windowMs = 10_000)
    private var lastScan = 0L
    private var lastInfoLog = 0L
    private var lastToast = 0L
    // YouTube "armed" state: Shorts are only blocked right AFTER the user tapped something.
    private var ytArmedUntil = 0L
    private var ytRetries = 0
    private var ytIgnoreUntil = 0L
    private var lastArmLog = 0L
    private var lastIdleLog = 0L
    private var lastArmedMissLog = 0L
    private var rescanPkg: String? = null
    private val appLabel by lazy { getString(R.string.app_name).lowercase() }

    private val rescan = Runnable { rescanPkg?.let { process(it, null) } }
    private val tick = object : Runnable {
        override fun run() {
            lm.refresh()
            scope.launch { lm.syncIfPending() }
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.init(this)
        lm = LockManager.get(this)
    }

    override fun onServiceConnected() {
        instance = this
        EventLog.add("service", "INFO", "Accessibility service connected")
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!isRelevant(pkg)) return
        val now = SystemClock.elapsedRealtime()
        if (pkg in Pkg.YOUTUBE_SET) {
            when (event.eventType) {
                AccessibilityEvent.TYPE_VIEW_CLICKED -> armYoutube(pkg, "click", 5000, event)
                AccessibilityEvent.TYPE_TOUCH_INTERACTION_END -> { armYoutube(pkg, "touch", 3000, event); return }
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                    val c = event.className?.toString().orEmpty()
                    if (c.contains("shorts", true) || c.contains("reel", true)) armYoutube(pkg, "activity", 5000, event)
                }
            }
        }
        val className = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) event.className?.toString() else null
        if ((event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) && now - lastScan < SCAN_THROTTLE_MS) {
            // trailing-edge rescan so the last change in a burst is never missed
            rescanPkg = pkg
            handler.removeCallbacks(rescan)
            handler.postDelayed(rescan, 150)
            return
        }
        lastScan = now
        process(pkg, className)
    }

    private fun isRelevant(pkg: String) =
        (pkg == Pkg.INSTAGRAM && lm.instagramEnabled) ||
            (pkg in Pkg.YOUTUBE_SET && lm.youtubeEnabled) ||
            (pkg in Pkg.BROWSERS && lm.adultEnabled) ||
            pkg in Pkg.SETTINGS_SET

    private fun process(pkg: String, className: String?) {
        val root = rootInActiveWindow ?: return
        try {
            if (root.packageName?.toString() != pkg) return
            if (pkg in Pkg.BROWSERS) {
                handleBrowser(pkg, root)
                return
            }
            val snap = TreeScanner.scan(root)
            when {
                pkg == Pkg.INSTAGRAM -> handleInstagram(snap)
                pkg in Pkg.YOUTUBE_SET -> handleYoutube(pkg, snap, className)
                else -> handleWatchdog(pkg, snap)
            }
        } finally {
            root.recycleCompat()
        }
    }

    // ---- Instagram: DM only --------------------------------------------------------------------
    private fun handleInstagram(snap: TreeSnapshot) {
        val v = InstagramDetector.evaluate(snap) as? Verdict.Block ?: return
        // Never use BACK/HOME here: BACK on a main tab closes Instagram. Alternate tap-DM-tab and DM intent.
        redirect(
            Pkg.INSTAGRAM, igGuard, v, snap, "Instagram: DMs only",
            listOf(
                { clickDmEntry() || openDmIntent() },
                { openDmIntent() || clickDmEntry() },
            ),
            cycle = true,
        )
    }

    private fun clickDmEntry(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val n = TreeScanner.find(root) { it.viewIdResourceName?.endsWith(":id/direct_tab") == true }
                ?: TreeScanner.find(root) {
                    InstagramDetector.isDmEntry(it.viewIdResourceName, it.contentDescription?.toString())
                }
                ?: return false
            TreeScanner.click(n)
        } finally {
            root.recycleCompat()
        }
    }

    private fun openDmIntent(): Boolean = try {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("instagram://direct_inbox"))
                .setPackage(Pkg.INSTAGRAM)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: Exception) {
        false
    }

    // ---- YouTube: no Shorts --------------------------------------------------------------------
    private fun handleYoutube(pkg: String, snap: TreeSnapshot, className: String?) {
        when (val v = YouTubeDetector.evaluate(snap, className)) {
            is Verdict.Block -> {
                val now = SystemClock.elapsedRealtime()
                if (now > ytArmedUntil) {
                    // Home/idle: no tap happened, so whatever matched is not an opened Short.
                    if (now - lastIdleLog > 15_000) {
                        lastIdleLog = now
                        EventLog.add(pkg, "INFO", "Shorts evidence ignored (no tap): ${v.surface} ${v.evidence}")
                    }
                    return
                }
                ytIgnoreUntil = now + 1200 // our own Home tap must not re-arm us
                // Short opened FROM Home: Home is still underneath, so ONE Back returns to it (tapping the already
                // selected Home tab would do nothing). On the Shorts tab Back would close YouTube, so there we tap Home.
                val sel = snap.selectedLabels
                val backSafe = "shorts" !in sel &&
                    (snap.ids.any { it.contains("browse_fragment") } || sel.any { it == "home" || it == "domov" })
                val homeSteps = listOf<() -> Boolean>(
                    { clickYoutubeHome() || openYoutubeHome(pkg) },
                    { openYoutubeHome(pkg) || clickYoutubeHome() },
                )
                val acted = if (backSafe) {
                    redirect(
                        pkg, ytGuard, v.copy(evidence = v.evidence + " [back]"), snap, "Short closed",
                        listOf({ back() }, homeSteps[0]), cycle = false,
                    )
                } else {
                    redirect(
                        pkg, ytGuard, v.copy(evidence = v.evidence + " [home-tab]"), snap, "Shorts blocked, back to Home",
                        homeSteps, cycle = true,
                    )
                }
                if (acted) {
                    ytRetries--
                    ytArmedUntil = if (ytRetries <= 0) 0 else now + 3000
                }
            }
            is Verdict.Info -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastInfoLog > 30_000) {
                    lastInfoLog = now
                    EventLog.add(pkg, "INFO", v.message)
                }
            }
            else -> {
                // Armed (user just tapped) but nothing matched: leave a hint to tune the detector.
                val now = SystemClock.elapsedRealtime()
                if (now <= ytArmedUntil && now - lastArmedMissLog > 4000) {
                    lastArmedMissLog = now
                    val hint = snap.nodes
                        .filter { n -> n.id?.let { it.contains("reel", true) || it.contains("short", true) } == true }
                        .take(8).joinToString(",") { "${it.id}:${it.boundsH}" }
                    EventLog.add(pkg, "INFO", "Tapped, no Shorts match (screenH=${snap.screenH}) ids: $hint")
                }
            }
        }
    }

    private fun clickYoutubeHome(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val n = TreeScanner.find(root) {
                YouTubeDetector.isHomeTab(it.text?.toString(), it.contentDescription?.toString())
            } ?: return false
            TreeScanner.click(n)
        } finally {
            root.recycleCompat()
        }
    }

    private fun armYoutube(pkg: String, src: String, ms: Long, event: AccessibilityEvent) {
        val now = SystemClock.elapsedRealtime()
        if (src != "activity" && now < ytIgnoreUntil) return
        ytArmedUntil = maxOf(ytArmedUntil, now + ms)
        ytRetries = 3
        if (src == "click" && now - lastArmLog > 2000) {
            lastArmLog = now
            val what = (event.contentDescription ?: event.text?.joinToString(" ") ?: "").toString().take(80)
            EventLog.add(pkg, "ARM", "tap on ${event.className?.toString()?.substringAfterLast('.')} $what")
        }
    }

    private fun openYoutubeHome(pkg: String): Boolean = try {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/"))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: Exception) {
        false
    }

    // ---- Adult sites -----------------------------------------------------------------------------
    private fun handleBrowser(pkg: String, root: AccessibilityNodeInfo) {
        var matched: String? = null
        for (id in AdultSiteDetector.URL_BAR_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id") ?: continue
            for (n in nodes) {
                val t = n.text?.toString()
                if (matched == null && !t.isNullOrBlank()) matched = AdultSiteDetector.match(t)
                n.recycleCompat()
            }
            if (matched != null) break
        }
        val m = matched ?: return
        redirect(
            pkg, adultGuard, Verdict.Block("Adult site", m), TreeSnapshot(emptyList()), "Adult site blocked",
            listOf({ openSafePage(pkg) }, { home() }),
        )
    }

    /** Replaces the visible tab with a harmless page in the same browser. */
    private fun openSafePage(pkg: String): Boolean = try {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/"))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: Exception) {
        false
    }

    // ---- shared redirect ------------------------------------------------------------------------
    private fun redirect(
        pkg: String, guard: RedirectGuard, v: Verdict.Block, snap: TreeSnapshot,
        toast: String, steps: List<() -> Boolean>, cycle: Boolean = false,
    ): Boolean {
        when (guard.tryAcquire(SystemClock.elapsedRealtime())) {
            RedirectGuard.Result.DEBOUNCED, RedirectGuard.Result.COOLDOWN -> { EventLog.countDebounce(); return false }
            RedirectGuard.Result.TRIPPED -> {
                EventLog.add(pkg, "LOOP_GUARD", "Too many redirects, pausing 15s. surface=${v.surface}")
                return false
            }
            RedirectGuard.Result.GO -> Unit
        }
        val step = if (cycle) guard.attempt % steps.size else guard.attempt.coerceAtMost(steps.lastIndex)
        val ok = runCatching { steps[step]() }.getOrDefault(false)
        guard.bump()
        EventLog.add(pkg, "REDIRECT", "${v.surface} (${v.evidence}) step=$step ok=$ok | ${snap.sample()}")
        val nowT = SystemClock.elapsedRealtime()
        if (lm.toastEnabled && nowT - lastToast > 3000) {
            lastToast = nowT
            Toast.makeText(applicationContext, toast, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    private fun back() = performGlobalAction(GLOBAL_ACTION_BACK)
    private fun home() = performGlobalAction(GLOBAL_ACTION_HOME)

    // ---- watchdog ---------------------------------------------------------------------------------
    private fun handleWatchdog(pkg: String, snap: TreeSnapshot) {
        if (!lm.refresh().active) return
        if (!WatchdogRules.shouldIntervene(snap, appLabel)) return
        if (wdGuard.tryAcquire(SystemClock.elapsedRealtime()) != RedirectGuard.Result.GO) return
        home()
        EventLog.add(pkg, "WATCHDOG", "Blocked access to Focus Lock settings while the lock is active")
        Notifier.post(this, 2001, "Lock is active", "Settings for Focus Lock are unavailable until the timer ends.")
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        handler.removeCallbacksAndMessages(null)
        runCatching {
            if (LockManager.get(this).refresh().active) {
                EventLog.add("service", "WATCHDOG", "Accessibility service was turned off during a lock")
                Notifier.post(
                    this, 1001, "Re-enable Accessibility",
                    "Focus Lock was turned off while a strict lock is active. Turn it back on."
                )
            }
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Diagnostics: logs ids/labels of the current foreground window (to tune selectors). */
    fun captureTree(): String {
        val root = rootInActiveWindow ?: return "No active window"
        return try {
            val snap = TreeScanner.scan(root, 400)
            val lines = snap.nodes
                .filter { it.id != null || !it.text.isNullOrBlank() || !it.desc.isNullOrBlank() }
                .take(80)
                .joinToString("¶") {
                    "${if (it.selected) "*" else " "} ${it.id ?: "-"} | ${it.cls?.substringAfterLast('.')} | ${it.text.orEmpty()} | ${it.desc.orEmpty()} | h=${it.boundsH}"
                }
            EventLog.add(root.packageName?.toString() ?: "?", "TREE", lines)
            lines
        } finally {
            root.recycleCompat()
        }
    }
}
