package com.focuslock.app.core

object Pkg {
    const val INSTAGRAM = "com.instagram.android"
    const val YOUTUBE = "com.google.android.youtube"
    const val YOUTUBE_KIDS = "com.google.android.apps.youtube.kids"
    val YOUTUBE_SET = setOf(YOUTUBE, YOUTUBE_KIDS)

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
