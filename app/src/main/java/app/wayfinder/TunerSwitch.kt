package app.wayfinder

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * iiSU fork (Performance sheet, 2026-12-20): one manager at a time among the tuners installed (Pulse, ClusterTune) and
 * Wayfinder (AYN's modes). The pure rules; the switch itself is [TunerSwitch]. Pausing a tuner = its app stopped (Android keeps
 * it stopped, through a reboot too, until it is started again); Wayfinder never writes clocks itself (see [Tuners]).
 */
object ManagerRules {
    const val WAYFINDER = "Wayfinder"
    val ORDER = listOf("Pulse", "ClusterTune", WAYFINDER)
    val PKG = mapOf("Pulse" to "com.kei.pulse", "ClusterTune" to "com.aure.clustertune")
    private const val BOOT = "am broadcast -a android.intent.action.BOOT_COMPLETED -f 32 -n"
    /** What starts a stopped tuner again, seen on the Thor (2026-12-20): Pulse's boot receiver starts its service; ClusterTune's
     *  starts its process only, its app detection service is started too. Internal names: [TunerSwitch] checks a service runs. */
    val RESUME = mapOf(
        "Pulse" to listOf("$BOOT com.kei.pulse/.boot.BootCompletedReceiver"),
        "ClusterTune" to listOf("$BOOT com.aure.clustertune/.boot.BootCompletedReceiver",
            "am start-foreground-service -n com.aure.clustertune/.apps.AppDetectionService"),
    )

    fun pauseCommand(name: String) = "am force-stop ${PKG.getValue(name)}"
    /** pservice hands back only the FIRST line of a command's output ([PServiceBridge]): the count is that line. */
    fun serviceCheck(pkg: String) = "dumpsys activity services $pkg | grep -c ServiceRecord"
    fun serviceRuns(out: String?) = (out?.trim()?.lineSequence()?.firstOrNull()?.toIntOrNull() ?: 0) > 0

    /** Who manages: null with no tuner installed (no row); Wayfinder when every tuner is paused; "Pulse + ClusterTune" when both run. */
    fun current(active: List<String>, present: List<String>): String? = when {
        present.isEmpty() -> null
        active.isEmpty() -> WAYFINDER
        else -> TunerRules.label(active)
    }

    fun mixed(current: String?) = current != null && " + " in current

    /** The managers to choose from, in [ORDER]: the tuners installed, and Wayfinder. */
    fun choices(present: List<String>) = ORDER.filter { it == WAYFINDER || it in present }

    /** A tap: back to [previous] while it is still a choice, else the next in [ORDER]. Null when both run: the sheet decides. */
    fun onTap(current: String, previous: String?, present: List<String>): String? {
        if (mixed(current)) return null
        val c = choices(present)
        if (previous != null && previous != current && previous in c) return previous
        return c[(c.indexOf(current) + 1).mod(c.size)]
    }

    /** L1 / R1 in the sheet: the choice before / after. From a mixed state, the first / last choice. */
    fun step(current: String, present: List<String>, dir: Int): String {
        val c = choices(present)
        val i = c.indexOf(current)
        return if (i < 0) (if (dir > 0) c.first() else c.last()) else c[(i + dir).mod(c.size)]
    }

    /** The row's line: what the next tap does. */
    fun tapLine(current: String, previous: String?, present: List<String>): String =
        onTap(current, previous, present)?.let { t -> if (t == previous) "Tap: back to $t · hold: options" else "Tap: $t · hold: options" }
            ?: "Both run · tap to choose one"

    /** The tuners paused when [target] manages. */
    fun toPause(target: String, present: List<String>) = present.filter { it != target }

    fun pill(target: String, paused: List<String>) =
        "$target manages performance" + if (paused.isEmpty()) "" else " · ${paused.joinToString(" and ")} paused"

    /** A manager tile's line: "Active · <its profile or mode>", "No answer" (ClusterTune's API refused or silent), "Paused". */
    fun tileLine(active: Boolean, answering: Boolean, detail: String?): String = when {
        !active -> "Paused"
        !answering -> "No answer"
        else -> listOfNotNull("Active", detail).joinToString(" · ")
    }

    /** A top speed in force below the hardware's: a paused tuner left a limit. Unreadable: nothing said. */
    fun capLeft(now: List<Int>?, hw: List<Int>?): Boolean = now != null && hw != null && now.zip(hw).any { (a, b) -> a < b }
    fun capWords(name: String) = "$name left a CPU limit: open $name to clear it"
    fun openedWords(name: String) = "$name opened: it needed its app to start again"
    fun notPausedWords(names: List<String>) = "Couldn't pause ${names.joinToString(" and ")}: Wayfinder's system service didn't answer"
    /** The new manager applies its own limits (a ClusterTune profile, Pulse's): a limit is a paused tuner's only when
     *  Wayfinder takes over. */
    fun checkLimitsAfter(target: String) = target == WAYFINDER
    /** ClusterTune's profile kept for its return, from the one [read] before its pause: unread keeps [old], Stock clears it. */
    fun keptProfile(old: String?, read: String?, stock: String): String? = when (read) { null -> old; stock -> null; else -> read }
    const val NOTE_ONE = "One at a time: the other pauses."
    const val NOTE_TWO = "One at a time: the other two pause."
}

/** The switch: pause the others, start [target] again if it is a paused tuner, then one pill. Root commands through Wayfinder's
 *  system service, never on the main thread; one switch at a time. */
object TunerSwitch {
    private const val PREFS = "thor_managers"
    private const val KEY_PREVIOUS = "previous"
    private const val KEY_CT_PROFILE = "clustertune_profile"
    /** A started tuner's service is looked for this many times, half a second apart, before its app is opened instead. */
    private const val START_TRIES = 12
    private val main = Handler(Looper.getMainLooper())
    @Volatile var busy = false
        private set
    /** Bumped (main thread) when a switch ends: the row and the sheet read who manages again, whichever started it. */
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun previous(ctx: Context): String? = prefs(ctx).getString(KEY_PREVIOUS, null)

    /** One switch; its pill only while the panel is open (never over the game). */
    fun switchTo(ctx: Context, target: String, screen: Int) {
        if (busy) return
        val app = ctx.applicationContext
        if (!PServiceBridge.isAvailable()) { pill(ManagerRules.notPausedWords(Tuners.all(app).filter { it != target }.ifEmpty { listOf(target) })); return }
        busy = true
        Thread {
            var words: String? = null
            try {
                Tuners.forget()
                val present = Tuners.present(app)
                val running = Tuners.all(app)
                val before = ManagerRules.current(running, present)
                val pause = ManagerRules.toPause(target, present).filter { it in running }
                // ClusterTune's limits off first (its Stock), its profile kept for when it manages again
                if ("ClusterTune" in pause) {
                    val kept = ManagerRules.keptProfile(prefs(app).getString(KEY_CT_PROFILE, null), ClusterTune.stockForPause(app), ClusterTuneRules.STOCK_ID)
                    prefs(app).edit().putString(KEY_CT_PROFILE, kept).apply()
                }
                for (t in pause) PServiceBridge.exec(ManagerRules.pauseCommand(t))
                Tuners.forget()   // from now on a paused ClusterTune gets no call ([ClusterTune.call] reads it fresh)
                val stillOn = pause.filter { it in Tuners.all(app) }
                if ("ClusterTune" in stillOn) prefs(app).getString(KEY_CT_PROFILE, null)?.let { ClusterTune.restoreAfterResume(app, it) }
                words = if (stillOn.isNotEmpty()) ManagerRules.notPausedWords(stillOn) else ManagerRules.pill(target, ManagerRules.toPause(target, present))
                if (ManagerRules.checkLimitsAfter(target))
                    pause.firstOrNull { ManagerRules.capLeft(Tuners.cpuLimitsNow(), Tuners.cpuLimitsHardware()) }?.let { words = ManagerRules.capWords(it) }
                if (target != ManagerRules.WAYFINDER && target !in running) {
                    ManagerRules.RESUME.getValue(target).forEach { PServiceBridge.exec(it) }
                    val pkg = ManagerRules.PKG.getValue(target)
                    var up = false
                    for (i in 1..START_TRIES) { Thread.sleep(500); if (ManagerRules.serviceRuns(PServiceBridge.exec(ManagerRules.serviceCheck(pkg)))) { up = true; break } }
                    if (!up) {
                        app.packageManager.getLaunchIntentForPackage(pkg)?.let { i ->
                            main.post { MainActivity.startOtherApp(app, i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), screen) }
                        }
                        words = ManagerRules.openedWords(target)
                    }
                    Tuners.forget()
                    if (target == "ClusterTune") prefs(app).getString(KEY_CT_PROFILE, null)?.let {
                        if (ClusterTune.restoreAfterResume(app, it)) prefs(app).edit().remove(KEY_CT_PROFILE).apply()
                    }
                }
                if (before != null && !ManagerRules.mixed(before) && before != target && stillOn.isEmpty()) prefs(app).edit().putString(KEY_PREVIOUS, before).apply()
                Tuners.forget()
                // the game in front gets its own per-game choices again (Wayfinder's, or none under a tuner), as after sleep
                PerfProfiles.forget(); ForegroundAppService.reapplyPolicy()
            } finally {
                busy = false
                main.post { version++; words?.let(::pill) }
            }
        }.start()
    }

    private fun pill(words: String) { if (QuickPanelWindow.isOpen) Overlays.pill(words, Overlays.panelOrigin()) }
}
