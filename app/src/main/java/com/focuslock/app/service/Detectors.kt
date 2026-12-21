package com.focuslock.app.service

sealed interface Verdict {
    data class Block(val surface: String, val evidence: String) : Verdict
    data class Allow(val reason: String) : Verdict
    data class Info(val message: String) : Verdict
    data object Unknown : Verdict
}

/**
 * Heuristics, NOT a stable API: Instagram / YouTube rename view ids between releases.
 * Use the Diagnostics screen ("Capture screen tree") to see the real ids and adjust the lists below.
 */
object InstagramDetector {
    private val DM_MARKERS = listOf(
        "direct_thread", "direct_inbox", "direct_text", "direct_message", "direct_visual",
        "row_thread_composer", "thread_title", "inbox_refreshable_thread_list", "message_composer", "inbox_new_message",
    )
    private val VIEWER_MARKERS = listOf(
        "clips_viewer", "clips_media_component", "clips_video_container", "clips_ufi", "clips_author",
        "reel_viewer", "story_viewer", "reels_viewer",
    )
    private val REELS = setOf("reels")
    private val EXPLORE = setOf("search and explore", "explore", "search", "hľadať a preskúmať", "preskúmať")
    private val HOME = setOf("home", "domov")
    private val DM_DESCS = setOf("messenger", "direct", "messages", "message", "inbox", "správy", "správa")

    private val STRONG_DM = listOf("row_thread_composer", "direct_thread", "message_composer")

    fun evaluate(s: TreeSnapshot): Verdict {
        // 1) an opened conversation is always allowed
        s.firstIdContaining(STRONG_DM)?.let { return Verdict.Allow("dm-thread:$it") }
        // 2) bottom tab bar: the selected tab decides (Instagram marks the child 'tab_icon' as selected)
        val tabs = s.selectedTabs
        if ("direct_tab" in tabs) return Verdict.Allow("direct_tab")
        if ("clips_tab" in tabs) return Verdict.Block("Reels tab", "clips_tab")
        if ("search_tab" in tabs) return Verdict.Block("Explore/Search", "search_tab")
        if ("feed_tab" in tabs) return Verdict.Block("Home feed", "feed_tab")
        // 3) full-screen viewers (tab bar hidden)
        s.firstIdContaining(VIEWER_MARKERS)?.let { return Verdict.Block("Reels/Stories viewer", it) }
        // 4) inbox / other DM screens
        s.firstIdContaining(DM_MARKERS)?.let { return Verdict.Allow("dm:$it") }
        return Verdict.Unknown
    }

    fun isDmEntry(id: String?, desc: String?): Boolean =
        (id != null && (id == "direct_tab" || id.contains("inbox_button") || id.contains("action_bar_inbox"))) ||
            (desc != null && desc.trim().lowercase() in DM_DESCS)
}

object YouTubeDetector {
    private val PLAYER = listOf(
        "reel_player", "reel_watch", "shorts_player", "reel_recycler", "reel_time_bar",
        "reel_progress", "reel_channel_bar", "shorts_container", "shorts_video",
        "reel", "shorts",
    )
    private val SHELF = listOf("reel_shelf", "shorts_shelf", "reel_item_shelf")

    /**
     * The Shorts SHELF on Home reuses "reel_*" ids, so ids alone are not enough. A marker counts as the player only
     * when its view covers most of the screen (>= 60 % of the height). Small markers on Home are ignored.
     */
    fun evaluate(s: TreeSnapshot, className: String?): Verdict {
        val sel = s.selectedLabels
        if ("shorts" in sel) return Verdict.Block("Shorts tab", "selected:shorts")
        if (className != null && (className.contains("shorts", true) || className.contains("reel", true)))
            return Verdict.Block("Shorts activity", className)
        val isBig = { n: NodeInfo -> n.boundsH < 0 || s.screenH <= 0 || n.boundsH >= s.screenH * 0.6 }
        // A large view whose CLASS NAME mentions Reel/Shorts (custom pager views) is also the player.
        s.nodes.firstOrNull { n ->
            isBig(n) && n.cls?.let { it.contains("Reel", true) || it.contains("Shorts", true) } == true
        }?.let { return Verdict.Block("Shorts view class", "${it.cls?.substringAfterLast('.')} h=${it.boundsH}/${s.screenH}") }
        val hits = s.idHits(PLAYER)
        if (hits.isNotEmpty()) {
            val big = hits.firstOrNull(isBig)
            if (big != null) return Verdict.Block("Shorts player", "${big.id} h=${big.boundsH}/${s.screenH}")
            val distinct = hits.mapNotNull { it.id }.toSet()
            val homeSelected = sel.any { it == "home" || it == "domov" }
            if (!homeSelected && distinct.size >= 3) return Verdict.Block("Shorts player (multi)", distinct.joinToString(","))
            return Verdict.Info("Small Shorts markers (${distinct.first()}) ignored: this is the shelf, not the player")
        }
        s.firstIdContaining(SHELF)?.let { return Verdict.Info("Shorts shelf visible ($it); only opening it is intercepted") }
        return Verdict.Unknown
    }

    fun isHomeTab(text: String?, desc: String?): Boolean {
        val t = text?.trim()?.lowercase()
        val d = desc?.trim()?.lowercase()
        return t == "home" || d == "home" || t == "domov" || d == "domov"
    }
}

/** Decides whether a system-settings screen would let the user disable / remove the blocker. */
object WatchdogRules {
    private val EXACT = setOf(
        "stop", "turn off", "deactivate", "deactivate this device admin app", "uninstall", "force stop",
        "clear data", "clear storage", "vypnúť", "zastaviť", "deaktivovať", "odinštalovať",
        "vynútiť zastavenie", "vymazať údaje", "vymazať úložisko",
    )
    private val ADMIN_PHRASES = listOf("device admin", "device administrator", "správca zariadenia", "správcovia zariadenia")

    fun shouldIntervene(s: TreeSnapshot, appLabelLower: String): Boolean {
        val texts = s.texts
        if (texts.none { it.contains(appLabelLower) }) return false
        if (texts.any { it.contains("use $appLabelLower") || it.contains("použiť $appLabelLower") }) return true
        if (texts.any { it in EXACT }) return true
        return ADMIN_PHRASES.any { p -> texts.any { it.contains(p) } }
    }
}

/** Matches adult domains / keywords in a browser address bar (also catches text typed into it). */
object AdultSiteDetector {
    /** Known address-bar view ids; queried as "<browser package>:id/<id>". */
    val URL_BAR_IDS = listOf(
        "url_bar", "location_bar_edit_text", "mozac_browser_toolbar_url_view",
        "url_field", "omnibarTextInput", "url_edit_text", "urlbar",
    )

    private val SUBSTRINGS = listOf(
        "porn", "hentai", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "spankbang", "chaturbate",
        "stripchat", "livejasmin", "brazzers", "onlyfans", "rule34", "camsoda", "bongacams", "fapello",
        "sexvid", "sexcam", "nhentai", "xxxvideo", "nsfw", "camgirl",
    )
    private val HOSTS = listOf(
        "sex.com", "beeg.com", "tube8.com", "motherless.com", "erome.com", "e621.net",
        "eporner.com", "txxx.com", "tnaflix.com",
    )
    private val TLDS = listOf(".xxx", ".porn", ".sex", ".adult")

    /** Returns the matched rule (never the full URL, for privacy) or null. */
    fun match(raw: String): String? {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return null
        SUBSTRINGS.firstOrNull { t.contains(it) }?.let { return it }
        val host = t.substringAfter("://").substringBefore('/').substringBefore('?')
            .substringBefore('#').substringBefore(':')
        HOSTS.firstOrNull { host == it || host.endsWith(".$it") }?.let { return it }
        TLDS.firstOrNull { host.endsWith(it) }?.let { return it }
        return null
    }
}
