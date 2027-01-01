package app.wayfinder

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * iiSU fork (Performance sheet, 2026-12-20): who manages among the tuners installed (Pulse, ClusterTune, or both) and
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

    /** The managers to choose from, in [ORDER]: the tuners installed, and Wayfinder (the sheet's tiles). */
    fun choices(present: List<String>) = ORDER.filter { it == WAYFINDER || it in present }

    /** Every state the row and L1 / R1 go through: each tuner alone, both (when both are installed), then Wayfinder. */
    fun states(present: List<String>): List<String> = buildList {
        addAll(ORDER.filter { it in present })
        if (present.size > 1) add(TunerRules.label(present)!!)
        add(WAYFINDER)
    }

    /** The tuners running in [state] (none for Wayfinder). */
    fun members(state: String): List<String> = ORDER.filter { it != WAYFINDER && it in state.split(" + ") }

    /** A tile pressed: a tuner switches alone (the other keeps running or paused); Wayfinder pauses both. */
    fun toggle(active: List<String>, name: String): List<String> =
        if (name == WAYFINDER) emptyList() else ORDER.filter { it != WAYFINDER && (it in active) != (it == name) }

    /** A tap: back to [previous] while it is still a state, else the next one in [states]. */
    fun onTap(current: String, previous: String?, present: List<String>): String {
        val s = states(present)
        if (previous != null && previous != current && previous in s) return previous
        return s[(s.indexOf(current) + 1).mod(s.size)]
    }

    /** L1 / R1 in the sheet: the state before / after. */
    fun step(current: String, present: List<String>, dir: Int): String {
        val s = states(present)
        val i = s.indexOf(current)
        return if (i < 0) (if (dir > 0) s.first() else s.last()) else s[(i + dir).mod(s.size)]
    }

    /** The row's line: what the next tap does. */
    fun tapLine(current: String, previous: String?, present: List<String>): String =
        onTap(current, previous, present).let { t -> if (t == previous) "Tap: back to $t · hold: options" else "Tap: $t · hold: options" }

    fun pill(target: String, paused: List<String>): String {
        val m = members(target)
        val who = if (m.size > 1) m.joinToString(" and ") + " manage" else "$target manages"
        return "$who performance" + if (paused.isEmpty()) "" else " · ${paused.joinToString(" and ")} paused"
    }

    /** A manager tile's line: "Active · <its profile or mode>", "No answer" (ClusterTune's API refused or silent), "Paused". */
    fun tileLine(active: Boolean, answering: Boolean, detail: String?): String = when {
        !active -> "Paused"
        !answering -> "No answer"
        else -> listOfNotNull("Active", detail).joinToString(" · ")
    }

    /** A tile's line while a switch to [going] runs; null for one that stays as it is. */
    fun goingLine(active: List<String>, going: String?, name: String): String? {
        val next = members(going ?: return null)
        val now = if (name == WAYFINDER) active.isEmpty() else name in active
        val then = if (name == WAYFINDER) next.isEmpty() else name in next
        return if (now == then) null else if (then) "Starting…" else "Pausing…"
    }

    /** A top speed in force below the hardware's: a paused tuner left a limit. Unreadable: nothing said. */
    fun capLeft(now: List<Int>?, hw: List<Int>?): Boolean = now != null && hw != null && now.zip(hw).any { (a, b) -> a < b }
    fun capWords(name: String) = "$name left a CPU limit: open $name to clear it"
    fun openedWords(name: String) = "$name opened: it needed its app to start again"
    fun notPausedWords(names: List<String>) = "Couldn't pause ${names.joinToString(" and ")}: Wayfinder's system service didn't answer"
    const val NO_SERVICE = "Couldn't switch: Wayfinder's system service didn't answer"
    /** The new manager applies its own limits (a ClusterTune profile, Pulse's): a limit is a paused tuner's only when
     *  Wayfinder takes over. */
    fun checkLimitsAfter(target: String) = target == WAYFINDER
    /** ClusterTune's profile kept for its return, from the one [read] before its pause: unread keeps [old], Stock clears it. */
    fun keptProfile(old: String?, read: String?, stock: String): String? = when (read) { null -> old; stock -> null; else -> read }
    const val NOTE_ONE = "One at a time: the other pauses."
    const val NOTE_BOTH = "Pulse and ClusterTune switch on their own. Wayfinder manages when both are paused."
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
    /** The state a running switch goes to (3 to 6 s), said by the row and the sheet; null at rest. */
    var going by mutableStateOf<String?>(null)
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
        if (!PServiceBridge.isAvailable()) { pill(ManagerRules.NO_SERVICE); return }
        busy = true
        going = target
        Thread {
            var words: String? = null
            try {
                Tuners.forget()
                val present = Tuners.present(app)
                val running = Tuners.all(app)
                val before = ManagerRules.current(running, present)
                val wanted = ManagerRules.members(target)
                val pause = running.filter { it !in wanted }
                val paused = present.filter { it !in wanted }
                // ClusterTune's limits off first (its Stock), its profile kept for when it manages again
                if ("ClusterTune" in pause) {
                    val kept = ManagerRules.keptProfile(prefs(app).getString(KEY_CT_PROFILE, null), ClusterTune.stockForPause(app), ClusterTuneRules.STOCK_ID)
                    prefs(app).edit().putString(KEY_CT_PROFILE, kept).apply()
                }
                for (t in pause) PServiceBridge.exec(ManagerRules.pauseCommand(t))
                Tuners.forget()   // from now on a paused ClusterTune gets no call ([ClusterTune.call] reads it fresh)
                val stillOn = pause.filter { it in Tuners.all(app) }
                if ("ClusterTune" in stillOn) prefs(app).getString(KEY_CT_PROFILE, null)?.let { ClusterTune.restoreAfterResume(app, it) }
                words = if (stillOn.isNotEmpty()) ManagerRules.notPausedWords(stillOn) else ManagerRules.pill(target, paused)
                if (ManagerRules.checkLimitsAfter(target))
                    pause.firstOrNull { ManagerRules.capLeft(Tuners.cpuLimitsNow(), Tuners.cpuLimitsHardware()) }?.let { words = ManagerRules.capWords(it) }
                for (start in wanted.filter { it !in running }) {
                    ManagerRules.RESUME.getValue(start).forEach { PServiceBridge.exec(it) }
                    val pkg = ManagerRules.PKG.getValue(start)
                    var up = false
                    for (i in 1..START_TRIES) { Thread.sleep(500); if (ManagerRules.serviceRuns(PServiceBridge.exec(ManagerRules.serviceCheck(pkg)))) { up = true; break } }
                    if (!up) {
                        app.packageManager.getLaunchIntentForPackage(pkg)?.let { i ->
                            main.post { MainActivity.startOtherApp(app, i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), screen) }
                        }
                        words = ManagerRules.openedWords(start)
                    }
                    Tuners.forget()
                    if (start == "ClusterTune") prefs(app).getString(KEY_CT_PROFILE, null)?.let {
                        if (ClusterTune.restoreAfterResume(app, it)) prefs(app).edit().remove(KEY_CT_PROFILE).apply()
                    }
                }
                if (before != null && before != target && stillOn.isEmpty()) prefs(app).edit().putString(KEY_PREVIOUS, before).apply()
                Tuners.forget()
                // the game in front gets its own per-game choices again (Wayfinder's, or none under a tuner), as after sleep
                PerfProfiles.forget(); ForegroundAppService.reapplyPolicy()
            } finally {
                busy = false
                main.post { going = null; version++; words?.let(::pill) }
            }
        }.start()
    }

    private fun pill(words: String) { if (QuickPanelWindow.isOpen) Overlays.pill(words, Overlays.panelOrigin()) }
}
