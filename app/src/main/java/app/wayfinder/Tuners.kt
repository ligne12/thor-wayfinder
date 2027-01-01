package app.wayfinder

import android.content.Context
import android.os.SystemClock

/**
 * 1.4 — another CPU / GPU tuner on the Thor. ClusterTune and Pulse set the clocks themselves (through AYN's system
 * service too) and have their own per-app profiles. When one is installed, compatibility comes first: Wayfinder writes
 * nothing that touches the CPU — no per-game AYN performance mode, and the quick panel's Performance tile steps aside
 * (AYN's Medium / High raise the minimum speeds above the tuner's limits: the clusters would sit pinned at them, hot).
 * Wayfinder never writes clocks or the GPU itself. With Pulse (it also sets the fan and the refresh rate), the per-game
 * fan and refresh rate stand down too. Nothing is deleted: the choices come back if the tuner is uninstalled.
 *
 * 1.5.1 (GitHub #170): the same for ANY app that holds the CPU limits, by what it does rather than by its name: a CPU
 * policy's `scaling_max_freq` with no write bit for anyone ([CpuHoldRules]). ClusterTune and Pulse chmod it 0444 so AYN's
 * service can't put the stock maxima back; Thor Guard counts a node without a write bit as "another app holds the clocks".
 * Stock modes are 0660 (policy0) and 0664 (policy3, policy7); Wayfinder never chmods them, so it never trips this itself.
 * Then [installed] says [OTHER] and every place that steps aside for a tuner does so (fan and refresh rate still work).
 */
object Tuners {
    private val KNOWN = linkedMapOf("com.aure.clustertune" to "ClusterTune", "com.kei.pulse" to "Pulse")
    /** 1.5.1 (GitHub #170): no known tuner installed, but another app holds the CPU limits ([CpuHoldRules.held]). */
    const val OTHER = "Another app"
    @Volatile private var cached: List<String> = emptyList()
    @Volatile private var held = false
    @Volatile private var at = -1_000_000L

    private fun refresh(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - at > 5_000) {
            val here = infos(ctx)
            cached = here.filter { (_, i) -> i.flags and android.content.pm.ApplicationInfo.FLAG_STOPPED == 0 }.map { it.first }
            held = here.isEmpty() && limitsHeld()   // a tuner paused from the Performance sheet may leave its limits behind: still its
            at = now
        }
    }

    /** iiSU fork: every tuner installed, enabled and running on this Thor ([KNOWN]'s names, in its order): one paused from
     *  the Performance sheet (its app stopped, [TunerSwitch]) is not counted, so Wayfinder's own choices come back. Cached a
     *  few seconds. */
    fun all(ctx: Context): List<String> { refresh(ctx); return cached }

    /** iiSU fork: every tuner installed and enabled, paused ones too: the Performance sheet's tiles. */
    fun present(ctx: Context): List<String> = infos(ctx).map { it.first }

    /** Only known tuners, never [OTHER]: for what is about that app itself. */
    fun known(ctx: Context): String? = TunerRules.label(all(ctx))

    /** 1.5.1 (GitHub #170): a policy's top-speed node has no write bit (a missing or unreadable one counts as not held). */
    private fun limitsHeld(): Boolean = CpuHoldRules.held(POLICIES.map { p ->
        runCatching { android.system.Os.stat("/sys/devices/system/cpu/cpufreq/policy$p/scaling_max_freq").st_mode }.getOrNull()
    })

    private fun infos(ctx: Context) = KNOWN.mapNotNull { (pkg, name) ->
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()?.takeIf { it.enabled }?.let { name to it }
    }

    /** iiSU fork: read again on the next call (a tuner was just paused or started). */
    fun forget() { at = -1_000_000L }

    /** Who has the CPU: the tuners installed on this Thor as one name ("ClusterTune", "Pulse", "Pulse + ClusterTune"), else
     *  [OTHER] when another app holds the CPU limits, or null. Every step-aside path reads this. */
    fun installed(ctx: Context): String? = known(ctx) ?: OTHER.takeIf { held }

    /** iiSU fork: their packages, Pulse first (it manages the most). */
    fun packages(ctx: Context): List<String> = all(ctx).let { on -> KNOWN.filterValues { it in on }.entries.sortedBy { it.value != "Pulse" }.map { it.key } }

    /** 1.5-beta4 (GitHub #156): ClusterTune is installed, Pulse too or not (iiSU fork: either or both, Thomas). */
    fun clusterTune(ctx: Context) = TunerRules.clusterTune(all(ctx))

    /** Pulse also sets the fan mode and the refresh rate: then those stand down too, ClusterTune installed or not. */
    fun ownsFanAndHz(ctx: Context) = TunerRules.pulse(all(ctx))
    /** D-13: the quick panel's Fan / Refresh rate tile pressed with Pulse installed ([what]: "the fan"). */
    fun leftToPulse(what: String) = "Pulse manages $what, so Wayfinder leaves it alone"

    /** One line where performance would be. */
    fun note(name: String) = if (name == OTHER) OTHER_NOTE else if (name == "Pulse") "Pulse is installed: it manages the CPU, GPU, fan and refresh rate, so " +
        "Wayfinder's per-game performance, fan and refresh rate are off: the two never fight. Use Pulse for those."
        else if ("Pulse" in name) "$name are installed: they manage the CPU, GPU, fan and refresh rate, so " +
        "Wayfinder's per-game performance, fan and refresh rate are off: they never fight. Use them for those."
        else "$name is installed: it manages the CPU, so Wayfinder's per-game performance is off. The two never fight. " +
        "Use $name's own settings; fan and refresh rate here still work."

    /** 1.5.1 (GitHub #170): [note] when another app holds the CPU limits. */
    const val OTHER_NOTE = "Another app limits the CPU, so Wayfinder's per-game performance is off: the two never fight. " +
        "Fan and refresh rate here still work."

    private val POLICIES = intArrayOf(0, 3, 7)
    /** iiSU fork: the hardware's top speeds (kHz, same order as [cpuLimitsNow]); null when unreadable. */
    fun cpuLimitsHardware(): List<Int>? = read("cpuinfo_max_freq")

    /** The CPU's top speeds in force now (kHz, small · middle · big), whoever set them; null when unreadable. */
    fun cpuLimitsNow(): List<Int>? = read("scaling_max_freq")

    private fun read(node: String): List<Int>? = POLICIES.map {
        val f = "/sys/devices/system/cpu/cpufreq/policy$it/$node"
        runCatching { java.io.File(f).readText().trim().toInt() }.getOrNull()
            // after a boot policy0's node can be 0660 (unreadable for apps): ask the system service
            ?: PServiceBridge.exec("cat $f")?.trim()?.toIntOrNull() ?: return null
    }

    /** The CPU's own top speeds (kHz), to tell "usual" from "limited". */
    fun cpuMaxima(): List<Int>? = POLICIES.map {
        runCatching { java.io.File("/sys/devices/system/cpu/cpufreq/policy$it/cpuinfo_max_freq").readText().trim().toInt() }
            .getOrNull() ?: return null
    }
}

/** iiSU fork: the tuners as the panel and the pages name them, from [Tuners.all]'s list (pure). */
object TunerRules {
    /** One name for the tuners installed: Pulse first (it manages the most), null when none. */
    fun label(names: List<String>): String? = names.sortedBy { if (it == "Pulse") 0 else 1 }.joinToString(" + ").ifEmpty { null }
    /** Pulse is installed: the fan and the refresh rate are its. */
    fun pulse(names: List<String>) = "Pulse" in names
    /** ClusterTune is installed: its tile and its profiles work. */
    fun clusterTune(names: List<String>) = "ClusterTune" in names
    /** The Performance widget's line for [label] (one tuner or several). */
    fun line(label: String): String = if (label == Tuners.OTHER) "Another app limits the CPU" else if (" + " in label) "$label manage the CPU" else "$label manages the CPU"
    /** The Performance tile's words for [label] (one tuner or several). */
    fun manages(label: String): String = line(label) + if (" + " in label) ": Wayfinder leaves performance to them"
        else ": Wayfinder leaves performance to it"
}

/**
 * 1.5.1 (GitHub #170): "the CPU limits are held by another app". A tuner that caps the clocks chmods the policy's
 * `scaling_max_freq` 0444 (no write bit for anyone) so AYN's service can't rewrite it; the stock node always has one
 * (0660 policy0, 0664 policy3 / policy7). Pure.
 */
object CpuHoldRules {
    /** The write bits of owner, group and others (0222). */
    const val WRITE_BITS = 0b010_010_010
    /** [modes]: each policy node's st_mode, null when missing or unreadable (never counts). */
    fun held(modes: List<Int?>): Boolean = modes.any { it != null && (it and WRITE_BITS) == 0 }
}
