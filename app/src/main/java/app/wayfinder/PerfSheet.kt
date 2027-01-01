package app.wayfinder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.wayfinder.ClusterTuneRules.Gate
import app.wayfinder.ui.GlassSheet
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.IisuSectionTitle
import app.wayfinder.ui.IisuToggleTile
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.ModalHeader
import app.wayfinder.ui.RowsColumn
import app.wayfinder.ui.menuSheet

/**
 * iiSU fork (2026-12-20, DESIGN.md "Performance sheet", mockups t5, t6 A): the "Managed by" row held. Who manages (each tuner
 * switched on its own, Wayfinder when both pause: [ManagerRules], [TunerSwitch]) and what the one managing offers here: Pulse only its app, ClusterTune its profiles (its API,
 * [ClusterTune]), Wayfinder AYN's performance and fan. L1 / R1 change the manager while it shows.
 */
@Composable
internal fun PerfSheet(env: WidgetEnv, close: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    var tick by remember { mutableIntStateOf(0) }
    val present = remember { Tuners.present(ctx) }
    val active = remember(tick, TunerSwitch.version) { Tuners.all(ctx) }
    val current = ManagerRules.current(active, present)
    if (current == null) { LaunchedEffect(Unit) { close() }; return }
    fun pill(s: String) = Overlays.pill(s, Overlays.panelOrigin())
    val switch: (String) -> Unit = { t -> if (t != current && !TunerSwitch.busy) TunerSwitch.switchTo(ctx, t, QuickPanelWindow.displayId ?: 0) }
    val nowCurrent by rememberUpdatedState(current)
    val nowSwitch by rememberUpdatedState(switch)
    // L1 / R1 change the manager while the sheet shows (the panel's pages wait behind it)
    DisposableEffect(Unit) {
        val pages = PanelKeys.shoulder
        PanelKeys.shoulder = { dir -> nowSwitch(ManagerRules.step(nowCurrent, present, dir)); true }
        onDispose { PanelKeys.shoulder = pages }
    }
    // its profiles show whenever it runs, alone or beside Pulse
    LaunchedEffect("ClusterTune" in active) { if ("ClusterTune" in active) ClusterTune.loadForSheet(ctx) }
    // ClusterTune's own list (its first answer opens it) stays shut under this sheet: its profiles are here
    LaunchedEffect(ClusterTune.listOpen) { if (ClusterTune.listOpen) { ClusterTune.listOpen = false; ClusterTune.loadForSheet(ctx) } }
    val ctAnswers = ClusterTune.gate !in setOf(Gate.DENIED, Gate.NOT_SET_UP, Gate.OLD, Gate.ABSENT)
    val cr = ctx.contentResolver
    val perf = remember(tick) { runCatching { android.provider.Settings.System.getInt(cr, "performance_mode", 0) }.getOrDefault(0) }
    val fan = remember(tick) { runCatching { android.provider.Settings.System.getInt(cr, "fan_mode", FanMode.SMART.value) }.getOrDefault(FanMode.SMART.value) }
    val choices = ManagerRules.choices(present)
    val temp = LocalPanelStats.current?.snap?.cpuTemp

    GlassSheet(onDismiss = close, modifier = Modifier.padding(vertical = 12.dp).widthIn(max = 452.dp).fillMaxWidth(0.94f), well = menuSheet(g)) {
        ModalHeader("Performance", onClose = close, trailing = {
            if (temp != null) Text("CPU %.0f°".format(temp), color = g.textSecondary, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(end = 10.dp))
        })
        // both tuners shown are higher than the bottom screen: the middle scrolls, the legend stays
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IisuSectionTitle("Managed by", above = 6.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (name in choices) {
                    val on = name in active || (name == ManagerRules.WAYFINDER && active.isEmpty())
                    val detail = when (name) {
                        "ClusterTune" -> ClusterTune.state?.profileName
                        ManagerRules.WAYFINDER -> PerfMode.ofAyn(perf)?.label
                        else -> null
                    }
                    IisuToggleTile(null, name, on, Modifier.weight(1f), height = 64.dp,
                        value = ManagerRules.goingLine(active, TunerSwitch.going, name) ?: ManagerRules.tileLine(on, name != "ClusterTune" || ctAnswers, detail)) {
                        // a tuner's tile switches it alone, Wayfinder's pauses both ([ManagerRules.toggle])
                        ManagerRules.current(ManagerRules.toggle(active, name), present)?.let(switch)
                    }
                }
            }
            Text(if (choices.size > 2) ManagerRules.NOTE_BOTH else ManagerRules.NOTE_ONE, color = g.textSecondary,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
            if (active.isNotEmpty()) IisuSectionTitle("Profiles", above = 12.dp)
            if ("ClusterTune" in active) {
                val ps = ClusterTune.profiles?.list
                when {
                    !ctAnswers -> RowsColumn { PerfRow(Icons.Rounded.ErrorOutline, "ClusterTune doesn't answer", "", 56.dp, opens = true,
                        line = "Open it and allow Wayfinder to switch its profiles") { openApp(ctx, "ClusterTune"); close() } }
                    !ClusterTune.asked(ctx) -> RowsColumn { PerfRow(Icons.Rounded.Speed, "Show profiles", "", 56.dp, opens = true,
                        line = "ClusterTune asks once to allow Wayfinder") { ClusterTune.press(ctx, ::pill) } }
                    ps == null || ClusterTune.gate != Gate.READY -> Text("Reading ClusterTune's profiles…", color = g.textSecondary,
                        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                    else -> {
                        val applied = ClusterTuneRules.applied(ps, ClusterTune.state)
                        for (pair in ps.chunked(2)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (p in pair) IisuToggleTile(null, p.name, p.id == applied, Modifier.weight(1f), height = 56.dp) { ClusterTune.apply(ctx, p.id, ::pill) }
                            if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (active.isNotEmpty()) RowsColumn(Modifier.padding(top = 4.dp)) {
                if ("ClusterTune" in active) PerfRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open ClusterTune", "", 52.dp, opens = true) { openApp(ctx, "ClusterTune"); close() }
                if ("Pulse" in active) PerfRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open Pulse", "", 56.dp, opens = true,
                    line = "Profiles, AutoTDP and the fan are set there") { openApp(ctx, "Pulse"); close() }
            } else {
                IisuSectionTitle("AYN modes", above = 12.dp)
                val levels = PerfMode.ayn
                RowsColumn {
                    PerfRow(Icons.Rounded.Speed, "Performance", PerfMode.ofAyn(perf)?.label ?: "…", 52.dp) {
                        QuickSettings.setPerformance(ctx, levels[(levels.indexOfFirst { it.value == perf } + 1) % levels.size].value)
                        env.refresh(PerfWords.REREAD_MS); ForegroundAppService.later(PerfWords.FAN_REREAD_MS) { tick++ }
                    }
                    PerfRow(Icons.Rounded.Air, "Fan", FanMode.values().firstOrNull { it.value == fan }?.label ?: FanMode.CUSTOM.label, 52.dp) {
                        QuickSettings.setFan(ctx, PerfWidgetRules.nextFan(fan)); ForegroundAppService.later(PerfWords.REREAD_MS) { tick++ }
                    }
                }
            }
        }
        IisuLegend(listOf(ThorButton.L1 to "", ThorButton.R1 to "Manager", ThorButton.A to "Select", ThorButton.B to "Close"),
            Modifier.align(Alignment.End).padding(top = 10.dp), flush = false)
    }
}

/** A tuner's own app, on the panel's screen. */
internal fun openApp(ctx: android.content.Context, name: String) {
    val pkg = ManagerRules.PKG[name] ?: return
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
    MainActivity.startOtherApp(ctx, i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), QuickPanelWindow.displayId ?: 0)
}
