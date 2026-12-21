package com.focuslock.app

import com.focuslock.app.service.AdultSiteDetector
import com.focuslock.app.service.InstagramDetector
import com.focuslock.app.service.NodeInfo
import com.focuslock.app.service.RedirectGuard
import com.focuslock.app.service.TreeSnapshot
import com.focuslock.app.service.Verdict
import com.focuslock.app.service.WatchdogRules
import com.focuslock.app.service.YouTubeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorsTest {
    private fun n(id: String? = null, text: String? = null, desc: String? = null, sel: Boolean = false) =
        NodeInfo(id, null, text, desc, sel)

    @Test fun instagramReelsViewerIsBlocked() {
        val v = InstagramDetector.evaluate(TreeSnapshot(listOf(n("clips_viewer_view_pager"), n("feed_tab", sel = true))))
        assertTrue(v is Verdict.Block)
    }

    @Test fun instagramDmWinsOverSelectedFeedTab() {
        val v = InstagramDetector.evaluate(TreeSnapshot(listOf(n("row_thread_composer_edittext"), n("feed_tab", sel = true))))
        assertTrue(v is Verdict.Allow)
    }

    @Test fun instagramHomeTabBlocked() {
        val v = InstagramDetector.evaluate(TreeSnapshot(listOf(n("feed_tab", sel = true))))
        assertTrue(v is Verdict.Block)
    }

    @Test fun instagramChildSelectedMeansTabSelected() {
        val home = TreeSnapshot(listOf(n("feed_tab", desc = "Domov"), NodeInfo("tab_icon", null, null, null, true, "feed_tab")))
        assertTrue(InstagramDetector.evaluate(home) is Verdict.Block)
        val reels = TreeSnapshot(listOf(n("clips_tab", sel = true), n("direct_inbox_action_bar")))
        assertTrue(InstagramDetector.evaluate(reels) is Verdict.Block)
        val dm = TreeSnapshot(listOf(n("direct_tab"), NodeInfo("tab_icon", null, null, null, true, "direct_tab")))
        assertTrue(InstagramDetector.evaluate(dm) is Verdict.Allow)
    }

    @Test fun youtubeShortsPlayerBlocked() {
        val v = YouTubeDetector.evaluate(TreeSnapshot(listOf(n("reel_player_page_container"))), null)
        assertTrue(v is Verdict.Block)
    }

    @Test fun youtubeShelfOnHomeIsNotBlocked() {
        val shelf = NodeInfo("reel_recycler_view", null, null, null, false, null, null, 520)
        val v = YouTubeDetector.evaluate(TreeSnapshot(listOf(shelf), screenH = 2340), null)
        assertTrue(v is Verdict.Info)
    }

    @Test fun youtubeFullScreenPlayerIsBlocked() {
        val player = NodeInfo("reel_player_page_container", null, null, null, false, null, null, 2200)
        val v = YouTubeDetector.evaluate(TreeSnapshot(listOf(player), screenH = 2340), null)
        assertTrue(v is Verdict.Block)
    }

    @Test fun youtubeBigReelClassIsPlayer() {
        val pager = NodeInfo("pager", "com.google.android.apps.youtube.ReelWatchPager", null, null, false, null, null, 2000)
        val v = YouTubeDetector.evaluate(TreeSnapshot(listOf(pager), screenH = 2340), null)
        assertTrue(v is Verdict.Block)
    }

    @Test fun youtubeNormalScreenUnknown() {
        val v = YouTubeDetector.evaluate(TreeSnapshot(listOf(n("watch_list"), n(text = "Home"))), null)
        assertEquals(Verdict.Unknown, v)
    }

    @Test fun watchdogCatchesAppInfoPage() {
        val s = TreeSnapshot(listOf(n(text = "Focus Lock"), n(text = "Force stop"), n(text = "Uninstall")))
        assertTrue(WatchdogRules.shouldIntervene(s, "focus lock"))
    }

    @Test fun watchdogIgnoresOtherApps() {
        val s = TreeSnapshot(listOf(n(text = "Some App"), n(text = "Uninstall")))
        assertEquals(false, WatchdogRules.shouldIntervene(s, "focus lock"))
    }

    @Test fun adultDetectorMatchesAndSparesLegitSites() {
        assertEquals("porn", AdultSiteDetector.match("https://www.pornhub.com/video"))
        assertEquals(".xxx", AdultSiteDetector.match("https://example.xxx/page"))
        assertEquals("sex.com", AdultSiteDetector.match("sex.com"))
        assertEquals(null, AdultSiteDetector.match("xxxlutz.sk"))
        assertEquals(null, AdultSiteDetector.match("essex.com"))
        assertEquals(null, AdultSiteDetector.match("wikipedia.org"))
    }

    @Test fun guardDebouncesAndTrips() {
        val g = RedirectGuard()
        assertEquals(RedirectGuard.Result.GO, g.tryAcquire(10_000))
        assertEquals(RedirectGuard.Result.DEBOUNCED, g.tryAcquire(10_500))
        assertEquals(RedirectGuard.Result.GO, g.tryAcquire(11_300))
        assertEquals(RedirectGuard.Result.GO, g.tryAcquire(12_600))
        assertEquals(RedirectGuard.Result.GO, g.tryAcquire(13_900))
        assertEquals(RedirectGuard.Result.TRIPPED, g.tryAcquire(15_200))
        assertEquals(RedirectGuard.Result.COOLDOWN, g.tryAcquire(16_000))
        assertEquals(RedirectGuard.Result.GO, g.tryAcquire(31_000))
    }
}
