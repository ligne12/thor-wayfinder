package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsModelTest {
    /** The app writes numbers the device's way: the same one on every build machine. */
    @org.junit.Before fun numbers() = java.util.Locale.setDefault(java.util.Locale.US)

    @Test fun parse_keepsStandardAndUnknownTasks() {
        val t = RecentsModel.parse(listOf(
            "1201\tcom.android.chrome\t4\t971314107\t1",
            "1174\tcom.iisulauncher\t0\t971314107\t2",      // home
            "1157\tcom.android.launcher3\t0\t1\t3",          // Recents itself
            "13\tapp.x\t0\t5\t-1",                           // type unread: kept
            "garbage", "12\tbad pkg!\t0\t5\t1", "x\tapp.y\t0\t5\t1"))
        assertEquals(listOf(RecentTask(1201, "com.android.chrome", 4, 971314107), RecentTask(13, "app.x", 0, 5)), t)
    }

    private fun t(id: Int, pkg: String, at: Long, d: Int = 0) = RecentTask(id, pkg, d, at)

    @Test fun opening_waitsWhileRecentsHostIsInFront() {
        val host = "com.android.launcher3"
        assertEquals(true, RecentsModel.opening(host, host, 100))                       // its overview not drawn yet
        assertEquals(true, RecentsModel.opening(null, host, 400))                       // unreadable: no proof either way
        assertEquals(false, RecentsModel.opening("com.iisulauncher", host, 100))        // the swipe went home
        assertEquals(false, RecentsModel.opening("com.android.settings", host, 100))    // back to the app
        assertEquals(false, RecentsModel.opening(host, host, RecentsModel.OPENING_MS))  // never came
    }

    @Test fun order_oldestFirst_tieByTaskId() {
        assertEquals(listOf(3, 1, 2), RecentsModel.order(listOf(t(1, "a", 20), t(2, "b", 30), t(3, "c", 10))).map { it.taskId })
        assertEquals(listOf(1, 2), RecentsModel.order(listOf(t(2, "b", 5), t(1, "a", 5))).map { it.taskId })
    }

    @Test fun initial_originElseNewest() {
        val o = listOf(t(1, "a", 1), t(2, "b", 2), t(3, "a", 3), t(4, "c", 4))
        assertEquals(2, RecentsModel.initial(o, "a"))      // the newest task of the app left
        assertEquals(3, RecentsModel.initial(o, null))     // from home: the newest
        assertEquals(3, RecentsModel.initial(o, "zz"))     // not listed: the newest
        assertEquals(-1, RecentsModel.initial(emptyList(), "a"))
    }

    @Test fun centred_isTheCardUnderTheMiddle_whateverItsWidth() {
        val row = listOf(Triple(7, -900, 400), Triple(8, -488, 300), Triple(9, -176, 700))   // (task, start, width)
        assertEquals(9, RecentsModel.centred(row, 0))
        assertEquals(8, RecentsModel.centred(row, -300)); assertEquals(7, RecentsModel.centred(row, -2000))
        assertEquals(null, RecentsModel.centred(emptyList(), 0))
    }

    // the Thor Max: what Android can take back at once is free (the panel said 3 GB where the multitask said 7.6)
    private val meminfo = "MemTotal:       15621188 kB\nMemFree:          763480 kB\nMemAvailable:   11477604 kB\nCached:          6647932 kB"

    @Test fun ram_isWhatAndroidCannotTakeBack() {
        val r = RecentsModel.ram(meminfo)!!
        assertEquals(4.24f, r.used, 0.01f); assertEquals(16.0f, r.total, 0.01f)
        assertEquals("4.2 of 16 GB", r.text()); assertEquals(0.265f, r.share, 0.001f)
        assertEquals(null, RecentsModel.ram("")); assertEquals(null, RecentsModel.ram("MemTotal: 5 kB"))
        assertEquals(0f, RecentsModel.ram("MemTotal: 100 kB\nMemAvailable: 900 kB")!!.used, 0f)   // never negative
    }

    @Test fun memory_readsTheToolsAnswer_andSaysItShort() {
        assertEquals(mapOf("a.b" to 2741, "c.d" to 88), RecentsModel.memory("OK a.b=2741 c.d=88 bad e.f=x"))
        assertEquals(emptyMap<String, Int>(), RecentsModel.memory("ERR no"))
        assertEquals("2.7 GB", RecentsModel.sizeText(2741)); assertEquals("88 MB", RecentsModel.sizeText(88)); assertEquals("1.0 GB", RecentsModel.sizeText(1000))
    }

    @Test fun cleared_saysWhatWasGained() {
        assertEquals("DroidDeck closed · 2.9 GB freed", RecentsModel.cleared(listOf("DroidDeck"), freedGb = 2.94f))
        assertEquals("3 apps closed · 0.4 GB freed", RecentsModel.cleared(listOf("A", "B", "C"), freedGb = 0.41f))
        assertEquals("DroidDeck closed", RecentsModel.cleared(listOf("DroidDeck"), freedGb = 0.04f))   // too little to say
        assertEquals("DroidDeck closed", RecentsModel.cleared(listOf("DroidDeck"), freedGb = -1f))
    }

    @Test fun clearKeep_keepsLockedOtherScreenAndAlways() {
        assertEquals(setOf("lock.a", "other.b", "home.c", "app.wayfinder"),
            RecentsModel.clearKeep(setOf("lock.a"), listOf("other.b"), setOf("home.c", "app.wayfinder")))
        assertEquals(setOf("home.c"), RecentsModel.clearKeep(emptySet(), emptyList(), setOf("home.c")))
    }

    @Test fun clearKeep_keepsEveryAppSeenOnTheOtherScreen() {
        // the app tracked there and the one its window shows (tracking can lag): a game's unsaved run must survive
        assertEquals(setOf("tracked.a", "shown.b", "home.c"),
            RecentsModel.clearKeep(emptySet(), listOf("tracked.a", "shown.b"), setOf("home.c")))
    }

    @Test fun listed_readsTheToolsAnswer() {
        val out = "OK removed=2 kept=1 | removed:[com.droiddeck.launcher com.android.settings] kept:[com.iisulauncher]"
        assertEquals(setOf("com.droiddeck.launcher", "com.android.settings"), RecentsModel.listed(out, "removed"))
        assertEquals(setOf("com.iisulauncher"), RecentsModel.listed(out, "kept"))
        assertEquals(emptySet<String>(), RecentsModel.listed("OK killed:[] left:[]", "left"))
        assertEquals(setOf("app.a"), RecentsModel.listed("OK removed:[? app.a a;reboot]", "removed"))   // only names reach the shell
        assertEquals(emptySet<String>(), RecentsModel.listed("ERR activity_task unavailable", "removed"))
        assertEquals(emptySet<String>(), RecentsModel.listed(null, "removed"))
    }

    @Test fun sweepable_onlyWhatIsClosedAndAtRest() {
        val closed = setOf("steam.deck", "music.app", "game.again", "gone.app")
        // at work (DroidDeck ending its Steam session, music playing): not yet; opened again meanwhile: never
        assertEquals(setOf("gone.app"), RecentsModel.sweepable(closed, open = setOf("game.again"), busy = setOf("steam.deck", "music.app", "other.app")))
        assertEquals(setOf("steam.deck", "gone.app"), RecentsModel.sweepable(closed, open = setOf("game.again"), busy = setOf("music.app")))
        assertEquals(emptySet<String>(), RecentsModel.sweepable(emptySet(), emptySet(), setOf("x.y")))
    }

    @Test fun runsElsewhere_notAnAppThatOnlyShowsItsPanelThere() {
        val tasks = listOf(t(1, "steam.deck", 5, d = 0), t(2, "both.app", 6, d = 0), t(3, "both.app", 7, d = 4), t(4, "game.below", 8, d = 4))
        // DroidDeck's game on the top screen puts its panel on the bottom one: "Clear all" on top kept it
        assertEquals(listOf("both.app", "game.below"), RecentsModel.runsElsewhere(listOf("steam.deck", "both.app", "game.below"), tasks, here = 0))
        // no task listed for it (list not read, or lagging): no proof, kept
        assertEquals(listOf("un.known"), RecentsModel.runsElsewhere(listOf("un.known"), tasks, here = 0))
        assertEquals(listOf("steam.deck"), RecentsModel.runsElsewhere(listOf("steam.deck"), emptyList(), here = 0))
    }

    @Test fun `a D-pad press heard twice moves one card`() {
        assertFalse(RecentsModel.samePress(null, arrow = true, now = 1000))
        assertTrue(RecentsModel.samePress(true to 1000L, arrow = false, now = 1030))      // the window's, then the controller's own
        assertTrue(RecentsModel.samePress(false to 1000L, arrow = true, now = 1030))
        assertFalse(RecentsModel.samePress(true to 1000L, arrow = true, now = 1030))      // two presses of one kind
        assertFalse(RecentsModel.samePress(true to 1000L, arrow = false, now = 1200))     // a new press
    }
}
