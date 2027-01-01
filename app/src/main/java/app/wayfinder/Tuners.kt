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
 */
object Tuners {
    private val KNOWN = linkedMapOf("com.aure.clustertune" to "ClusterTune", "com.kei.pulse" to "Pulse")
    @Volatile private var cached: List<String> = emptyList()
    @Volatile private var at = -1_000_000L

    /** iiSU fork: every tuner installed, enabled and running on this Thor ([KNOWN]'s names, in its order): one paused from
     *  the Performance sheet (its app stopped, [TunerSwitch]) is not counted, so Wayfinder's own choices come back. Cached a
     *  few seconds. */
    fun all(ctx: Context): List<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - at > 5_000) {
            cached = infos(ctx).filter { (_, i) -> i.flags and android.content.pm.ApplicationInfo.FLAG_STOPPED == 0 }.map { it.first }
            at = now
        }
        return cached
    }

    /** iiSU fork: every tuner installed and enabled, paused ones too: the Performance sheet's tiles. */
    fun present(ctx: Context): List<String> = infos(ctx).map { it.first }

    private fun infos(ctx: Context) = KNOWN.mapNotNull { (pkg, name) ->
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()?.takeIf { it.enabled }?.let { name to it }
    }

    /** iiSU fork: read again on the next call (a tuner was just paused or started). */
    fun forget() { at = -1_000_000L }

    /** The tuners installed on this Thor as one name ("ClusterTune", "Pulse", "Pulse + ClusterTune"), or null. */
    fun installed(ctx: Context): String? = TunerRules.label(all(ctx))

    /** iiSU fork: their packages, Pulse first (it manages the most). */
    fun packages(ctx: Context): List<String> = all(ctx).let { on -> KNOWN.filterValues { it in on }.entries.sortedBy { it.value != "Pulse" }.map { it.key } }

    /** 1.5-beta4 (GitHub #156): ClusterTune is installed, Pulse too or not (iiSU fork: either or both, Thomas). */
    fun clusterTune(ctx: Context) = TunerRules.clusterTune(all(ctx))

    /** Pulse also sets the fan mode and the refresh rate: then those stand down too, ClusterTune installed or not. */
    fun ownsFanAndHz(ctx: Context) = TunerRules.pulse(all(ctx))
    /** D-13: the quick panel's Fan / Refresh rate tile pressed with Pulse installed ([what]: "the fan"). */
    fun leftToPulse(what: String) = "Pulse manages $what, so Wayfinder leaves it alone"

    /** One line where performance would be. */
    fun note(name: String) = if (name == "Pulse") "Pulse is installed: it manages the CPU, GPU, fan and refresh rate, so " +
        "Wayfinder's per-game performance, fan and refresh rate are off: the two never fight. Use Pulse for those."
        else if ("Pulse" in name) "$name are installed: they manage the CPU, GPU, fan and refresh rate, so " +
        "Wayfinder's per-game performance, fan and refresh rate are off: they never fight. Use them for those."
        else "$name is installed: it manages the CPU, so Wayfinder's per-game performance is off. The two never fight. " +
        "Use $name's own settings; fan and refresh rate here still work."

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
    fun line(label: String): String = if (" + " in label) "$label manage the CPU" else "$label manages the CPU"
    /** The Performance tile's words for [label] (one tuner or several). */
    fun manages(label: String): String = line(label) + if (" + " in label) ": Wayfinder leaves performance to them"
        else ": Wayfinder leaves performance to it"
}
