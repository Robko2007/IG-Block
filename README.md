# Focus Lock

Strict distraction blocker for Android (Kotlin, Jetpack Compose, Material 3, minSdk 26).

* **Instagram → DM-only**: Reels, Stories, Explore/Search and the home feed are redirected to Direct.
* **YouTube → No Shorts** (`com.google.android.youtube`, `...youtube.kids`): Shorts players/tab are exited, escalating Back → Home tab → system Home.
* **Strict lock (15 min – 30 days)**: toggles can't be disabled and the timer can't be cleared from the UI.

## Build
Open in Android Studio (JDK 17), or `gradle wrapper --gradle-version 8.9 && ./gradlew assembleDebug`. CI is in `.github/workflows/build.yml`.

## Architecture
| Piece | Role |
|---|---|
| `service/BlockerAccessibilityService` | Event monitoring, throttled tree scan, redirect, settings watchdog |
| `service/Detectors.kt` | Pure view-id / label heuristics (unit tested) |
| `service/RedirectGuard` | Debounce (1.2 s), max 4 actions / 10 s, 15 s cooldown, escalating attempts |
| `lock/LockManager` | Tamper-resistant timer in `EncryptedSharedPreferences` |
| `lock/SntpClient` | One UDP NTP query used only after reboots |
| `admin/AdminReceiver` | Optional uninstall protection (+ Device Owner `setUninstallBlocked` if provisioned) |
| `receiver/BootReceiver` | Re-syncs the timer after boot, warns if Accessibility is off |
| `ui/*` | Dashboard, Lock setup, Setup guide / onboarding, Diagnostics |

## How the timer resists clock changes
1. Remaining time is a duration, decreased only by `SystemClock.elapsedRealtime()` deltas (unaffected by the wall clock).
2. Each checkpoint stores the boot count (`Settings.Global.BOOT_COUNT`). A different boot count means a reboot, so the timer **freezes** until an NTP reply arrives; downtime = `ntpNow − trustedWall`, where `trustedWall` was advanced by monotonic deltas (seeded by NTP at lock start). If the lock started offline, the first reboot credits **no** downtime (strict by design).
3. Wall-clock vs monotonic drift > 2 min is counted as a tamper event and ignored.
4. All state is encrypted at rest. There is no API that shortens or cancels a lock.

## Platform caveats (be honest with users)
* A **plain Device Admin** makes the normal uninstall flow refuse until the admin is deactivated. It can't block deactivation; the watchdog sends the user Home from Accessibility / Device-admin / App-info screens of this app while locked (matched by label + keywords in EN/SK; OEM screens vary, extend `WatchdogRules`).
* Real `setUninstallBlocked` needs **Device Owner / Profile Owner** (`adb shell dpm set-device-owner com.focuslock.app/.admin.AdminReceiver`, only on a device with no accounts). Supported by `AdminPolicy` when provisioned.
* **Not preventable**: `adb uninstall` / `adb shell pm disable-user`, factory reset, recovery, Safe mode on some OEMs, clearing app data via an OEM screen the watchdog doesn't recognise (this would reset the lock).
* View ids of Instagram/YouTube change between releases. Use **Diagnostics → Capture screen tree** and update the marker lists in `Detectors.kt`.
* A YouTube Shorts *shelf* on Home can't be removed by an accessibility service; only opening it is intercepted (logged as INFO).
* Pressing Back inside DMs returns to the feed, which redirects back to DMs. Leave Instagram with the Home gesture.
* Launching `instagram://direct_inbox` from the background can be restricted by the OS; Back is the fallback.

## Google Play / sideloading
* Play's AccessibilityService policy restricts the API to apps whose **primary purpose** is helping users with disabilities, with narrow exceptions. A distraction blocker that drives other apps will likely be **rejected** or removed. Do not set `isAccessibilityTool`.
* If you still try: Permissions Declaration Form, prominent in-app disclosure + consent before enabling, no data collection (this app has none). `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is also restricted on Play.
* **Recommended distribution**: GitHub Releases (signed APK), F-Droid or IzzyOnDroid.
* Android 13+ sideloaded apps hit **Restricted settings**: App info → ⋮ → *Allow restricted settings*, then enable the service (explained in onboarding).
* `INTERNET` is declared only for the NTP query.

## Privacy
Screen content is inspected locally only for view ids/labels; nothing is stored except the redirect log (kept on device).

MIT licensed.
