package com.focuslock.app.core

object Pkg {
    const val INSTAGRAM = "com.instagram.android"
    const val YOUTUBE = "com.google.android.youtube"
    const val YOUTUBE_KIDS = "com.google.android.apps.youtube.kids"
    val YOUTUBE_SET = setOf(YOUTUBE, YOUTUBE_KIDS)

    /** Browsers whose address bar is watched by the adult-site blocker. */
    val BROWSERS = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "com.sec.android.app.sbrowser", "org.mozilla.firefox", "org.mozilla.fenix", "org.mozilla.firefox_beta",
        "org.mozilla.focus", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
        "com.opera.mini.native", "com.duckduckgo.mobile.android", "com.vivaldi.browser",
        "com.kiwibrowser.browser", "com.mi.globalbrowser", "com.android.browser",
    )

    /** System UIs where the watchdog looks for screens that could disable / remove the blocker. */
    val SETTINGS_SET = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.samsung.android.packageinstaller",
    )
}
