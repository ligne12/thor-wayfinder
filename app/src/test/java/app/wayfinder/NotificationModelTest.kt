package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationModelTest {
    @Test fun pullDown_needsADownwardSwipe() {
        assertEquals(true, NotificationModel.pullDown(dy = 120f, dx = 10f, minPx = 90f))
        assertEquals(false, NotificationModel.pullDown(dy = 40f, dx = 0f, minPx = 90f))    // too short: a tap or a nudge
        assertEquals(false, NotificationModel.pullDown(dy = 120f, dx = 200f, minPx = 90f)) // sideways
        assertEquals(false, NotificationModel.pullDown(dy = -150f, dx = 0f, minPx = 90f))  // upward
    }

    private fun n(key: String, at: Long, group: String? = null, summary: Boolean = false, clearable: Boolean = true) =
        NotifItem(key, "app.x", at, "t", "x", clearable, group, summary, emptyList())

    @Test fun visible_hidesASummaryWithItsChildren_newestFirst() {
        val items = listOf(n("a", 10, group = "g", summary = true), n("b", 20, group = "g"), n("c", 30), n("d", 5, group = "h", summary = true))
        assertEquals(listOf("c", "b", "d"), NotificationModel.visible(items).map { it.key })   // "d": a summary alone stays
    }

    @Test fun upsert_replacesByKeyOrAdds_remove_dropsByKey() {
        val items = listOf(n("a", 1), n("b", 2))
        assertEquals(listOf("a", "b", "c"), NotificationModel.upsert(items, n("c", 3)).map { it.key })
        val updated = NotificationModel.upsert(items, n("a", 9))
        assertEquals(listOf("a", "b"), updated.map { it.key })
        assertEquals(9L, updated.first { it.key == "a" }.postTime)                  // the new one, in place
        assertEquals(listOf("b"), NotificationModel.remove(items, "a").map { it.key })
        assertEquals(items, NotificationModel.remove(items, "zz"))                  // not listed: unchanged
    }

    @Test fun visible_aSummaryWithNothingToSay_isNoCard() {
        val bare = n("bg", 3).copy(title = null, text = null, group = "bg", summary = true)
        assertEquals(listOf("said"), NotificationModel.visible(listOf(bare, n("said", 2).copy(group = "x", summary = true))).map { it.key })
    }

    @Test fun split_putsWhatOnlyRunsAfterTheRest() {
        val call = n("call", 1, clearable = false).copy(actions = listOf(NotifAction("Hang up", 0)))   // ongoing, but to act on
        val items = listOf(n("usb", 50, clearable = false), n("mail", 40), call)
        val (news, running) = NotificationModel.split(items, own = "app.wayfinder")
        assertEquals(listOf("mail", "call"), news.map { it.key }); assertEquals(listOf("usb"), running.map { it.key })
    }

    @Test fun split_leavesOutWayfindersOwnRunningNote() {
        val own = n("own", 9, clearable = false).copy(pkg = "app.wayfinder")
        val warning = n("warn", 8).copy(pkg = "app.wayfinder")
        val (news, running) = NotificationModel.split(listOf(own, warning), own = "app.wayfinder")
        assertEquals(listOf("warn"), news.map { it.key }); assertEquals(emptyList<String>(), running.map { it.key })
    }

    @Test fun after_theCardThatTakesItsPlace_elseTheOneBefore() {
        val items = listOf(n("a", 3), n("b", 2), n("c", 1))
        assertEquals("b", NotificationModel.after(items, "a")); assertEquals("b", NotificationModel.after(items, "c"))
        assertEquals(null, NotificationModel.after(listOf(n("a", 1)), "a")); assertEquals(null, NotificationModel.after(items, "gone"))
    }

    @Test fun title_isNotSaidTwice() {
        assertEquals(null, NotificationModel.title("Wayfinder", "Wayfinder")); assertEquals(null, NotificationModel.title("wayfinder ", "Wayfinder"))
        assertEquals("3 new updates", NotificationModel.title("3 new updates", "Play Store")); assertEquals(null, NotificationModel.title(null, "x"))
    }

    @Test fun anyClearable_ignoresOngoing() {
        assertEquals(false, NotificationModel.anyClearable(listOf(n("a", 1, clearable = false))))
        assertEquals(true, NotificationModel.anyClearable(listOf(n("a", 1, clearable = false), n("b", 2))))
    }
}
