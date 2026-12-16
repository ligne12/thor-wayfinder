package app.wayfinder

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.GlassTokens
import app.wayfinder.ui.Haptics
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.IisuToggleTile
import app.wayfinder.ui.LevelGauge
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Radii
import app.wayfinder.ui.RowGroups
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.menuCard

/**
 * iiSU fork: the volume bar. The volume keys set the media volume themselves (no FLAG_SHOW_UI: Android's bar stays away)
 * and this one shows instead, on the controller's screen, at the right edge where Android's was: one of the panel's gauges,
 * standing (drag it, or tap above or under its level), and "…" which opens a sound side panel (ringer mode and the volume of both
 * screens, top, bottom). It goes 1.5 s after the last press or touch (4 s when widened), and at once on a touch outside it (the
 * touch still goes to the game). Touch only, as Android's: the controller stays with the game.
 */
object VolumeBar {
    private const val HIDE_MS = 1500L
    private const val HIDE_WIDE_MS = 4000L
    private const val IN_MS = 120L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var view: android.view.View? = null
    private var wm: android.view.WindowManager? = null
    private var owner: app.wayfinder.keyboard.ComposeOwner? = null
    private var shownOn: Int? = null
    private var level by mutableIntStateOf(0)
    private var max by mutableIntStateOf(15)
    private var ringer by mutableIntStateOf(AudioManager.RINGER_MODE_NORMAL)
    /** Headphones or Bluetooth (the level is each one's own); null: the speakers. */
    private var out by androidx.compose.runtime.mutableStateOf<HeadphoneEq.Out?>(null)
    private var wide by androidx.compose.runtime.mutableStateOf(false)
    private val hide = Runnable { fadeOut() }
    private val keys = VolumeRules.Keys()
    private var repeat: Runnable? = null
    // AudioManager.FLAG_SHOW_UI_WARNINGS (hidden): Android's headphone safe-volume prompt, without its bar. With no
    // flag, a raise past the safe level (10 of 15 on the Thor) is refused silently.
    private const val WARNINGS = 1 shl 10

    /** The accessibility service's key filter: true = consumed. An up goes where its down went ([VolumeRules.Keys]). */
    fun onVolumeKey(service: AccessibilityService, event: KeyEvent, display: Int): Boolean {
        val dir = VolumeRules.direction(event.keyCode)
        if (dir == 0) return false
        if (event.action == KeyEvent.ACTION_UP) { stopRepeat(); return keys.up(event.keyCode) }
        val audio = service.getSystemService(AudioManager::class.java)
        // screen off, a call: Android's own handling (in-call volume, its bar)
        val ours = service.getSystemService(android.os.PowerManager::class.java).isInteractive && audio.mode == AudioManager.MODE_NORMAL
        return when (keys.down(event.keyCode, event.repeatCount, android.os.SystemClock.uptimeMillis() - event.eventTime, ours)) {
            VolumeRules.Down.PASS -> false
            VolumeRules.Down.SWALLOW -> true
            VolumeRules.Down.STEP -> {
                val step = if (dir > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                adjust(service, step, display)
                // held: Android makes no repeats for a key the filter took, so the bar steps on as Android's would
                stopRepeat()
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                var steps = 0
                repeat = object : Runnable { override fun run() {
                    adjust(service, step, display)
                    // at an end, or past the whole range (a lost up): stop. Not "the level didn't move": on the Thor it is
                    // read back before the step lands, which stopped the repeat after one step
                    val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if ((if (dir > 0) v < max else v > 0) && ++steps < 2 * max)
                        main.postDelayed(this, android.view.ViewConfiguration.getKeyRepeatDelay().toLong())
                } }.also { main.postDelayed(it, android.view.ViewConfiguration.getKeyRepeatTimeout().toLong()) }
                true
            }
        }
    }

    private fun stopRepeat() { repeat?.let { main.removeCallbacks(it) }; repeat = null }

    /** Media volume one step [direction] (ADJUST_RAISE / ADJUST_LOWER), then the bar on [display] (Android's if it can't show). */
    fun adjust(ctx: Context, direction: Int, display: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        // already at its end: the press is felt, there is nothing more to see
        val at = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (at == (if (direction > 0) audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) else 0)) Haptics.play(ctx, Haptics.Feel.HEAVY)
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, WARNINGS)
        // posted: the key filter answers at once (Android waits 500 ms for it at most, then applies the key itself)
        main.post {
            val service = ctx as? AccessibilityService ?: ForegroundAppService.accessibility()
            if (service == null || !show(service, display))
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }
    }

    fun close() { stopRepeat(); removeBar() }

    /** The window only: a held key's repeat goes on (a first press shows the bar after its repeat is set). */
    private fun removeBar() {
        main.removeCallbacks(hide)
        val v = view ?: return
        runCatching { wm?.removeViewImmediate(v) }
        owner?.destroy()
        view = null; wm = null; owner = null; shownOn = null; wide = false
    }

    private fun read(ctx: Context) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        level = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        ringer = audio.ringerMode
        out = HeadphoneEq.now(ctx)
    }

    private fun bump() {
        main.removeCallbacks(hide)
        view?.let { if (it.alpha < 1f || it.translationX != 0f) it.animate().alpha(1f).translationX(0f).setDuration(IN_MS).withEndAction(null).start() }
        main.postDelayed(hide, if (wide) HIDE_WIDE_MS else HIDE_MS)
    }

    private fun fadeOut() { view?.animate()?.alpha(0f)?.setDuration(150)?.withEndAction { close() }?.start() }

    /** Shows or updates the bar on [display]; false if the window couldn't be added. */
    private fun show(service: AccessibilityService, display: Int): Boolean {
        read(service)
        if (view != null && shownOn == display) { bump(); return true }
        app.wayfinder.ui.IisuLookSource.refreshAsync(service)   // iiSU's theme, font, glass colour may have changed
        removeBar()   // one bar at a time: the controller moved to the other screen
        val d = service.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(display) ?: return false
        val ctx = android.view.ContextThemeWrapper(overlayContext(service, d), R.style.Theme_Wayfinder_Glass)
        val wm = ctx.getSystemService(android.view.WindowManager::class.java)
        LinkedVolume.init(ctx)   // the wide form's per-screen sliders
        val owner = app.wayfinder.keyboard.ComposeOwner()
        val root = object : android.widget.FrameLayout(ctx) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                // a touch beside the bar (FLAG_WATCH_OUTSIDE_TOUCH, this screen only): it fades out, the game keeps the touch
                if (ev.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) { fadeOut(); return false }
                bump(); return super.dispatchTouchEvent(ev)
            }
        }
        owner.attach(root)
        root.addView(androidx.compose.ui.platform.ComposeView(ctx).apply {
            setContent {
                ThorGlassTheme(dark = GlassTokens.isDark(ctx)) { app.wayfinder.ui.CappedFontScale {
                    Bar(
                        onLevel = { v ->
                            ctx.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, v, WARNINGS)
                            read(ctx)
                        },
                        onRingerMode = { m -> setRinger(ctx, m) },
                        onMore = { wide = true; bump() },
                    )
                } }
            }
        })
        val lp = android.view.WindowManager.LayoutParams(
            android.view.WindowManager.LayoutParams.WRAP_CONTENT, android.view.WindowManager.LayoutParams.WRAP_CONTENT,
            android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL
            x = (16 * ctx.resources.displayMetrics.density).toInt()
            title = "WayfinderVolumeBar"
        }
        return try {
            wm.addView(root, lp)
            view = root; this.wm = wm; this.owner = owner; shownOn = display
            // it comes from its edge; at once when iiSU's own slides are off
            if (app.wayfinder.ui.IisuLookSource.current.pageSlides != false) { root.alpha = 0f; root.translationX = lp.x.toFloat() }
            bump()
            true
        } catch (t: Throwable) {
            owner.destroy()
            android.util.Log.w("ThorVolumeBar", "addView: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    /**
     * Ringer [mode]. Into or out of Silent, Android asks for Do Not Disturb access: granted once, on the first such
     * touch, through AYN's root service (the panel's Do Not Disturb switch already goes through it).
     */
    private fun setRinger(ctx: Context, mode: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        val set = {
            runCatching { audio.ringerMode = mode }.onFailure { android.util.Log.w("ThorVolumeBar", "ringer: ${it.javaClass.simpleName}") }
            read(ctx)
        }
        if (!VolumeRules.needsDndAccess(audio.ringerMode, mode) ||
            ctx.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted) { set(); return }
        Thread { PServiceBridge.exec("cmd notification allow_dnd ${ctx.packageName}"); main.post { set() } }
            .apply { isDaemon = true; name = "dnd-access" }.start()
    }

    /** The bar: one gauge standing at the screen's edge, as the panel's: its number at the head, where the sound goes at the foot;
     *  "…" under it opens the side panel. */
    @Composable
    private fun Bar(onLevel: (Int) -> Unit, onRingerMode: (Int) -> Unit, onMore: () -> Unit) {
        val g = LocalGlass.current
        if (wide) { Wide(onRingerMode); return }
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val pct = VolumeRules.percent(level, max)
            LevelGauge(if (max > 0) level / max.toFloat() else null, "Volume $pct %", Modifier.size(BAR_W.dp, BAR_H.dp), 1f / max.coerceAtLeast(1),
                radius = (BAR_W / 2).dp, vertical = true, onChange = { onLevel(Math.round(it * max)) }) { ink ->
                Text("$pct", Modifier.align(Alignment.TopCenter).padding(top = 14.dp), color = ink, style = MaterialTheme.typography.titleMedium)
                Icon(outIcon(), null, tint = ink, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(22.dp))
            }
            IisuRoundButton(Icons.Rounded.MoreHoriz, "More sound", onMore, size = 44.dp)
        }
    }

    private fun outIcon() = when {
        level <= 0 -> Icons.AutoMirrored.Rounded.VolumeOff
        out == HeadphoneEq.Out.BT -> Icons.Rounded.Bluetooth
        out != null -> Icons.Rounded.Headphones
        VolumeRules.speaker(level, max) == VolumeRules.Speaker.LOW -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }

    /** "…": the sound side panel at the same edge: the ringer, one choice of three in one card, then each level's gauge. */
    @Composable
    private fun Wide(onRingerMode: (Int) -> Unit) {
        val g = LocalGlass.current
        Column(Modifier.padding(8.dp).width(360.dp).glassSurface(g, RoundedCornerShape(Radii.Modal), well = menuCard(g)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sound", Modifier.weight(1f).padding(start = 4.dp), color = g.textPrimary, style = MaterialTheme.typography.titleMedium)
                IisuRoundButton(Icons.Rounded.Close, "Close", { fadeOut() })
            }
            val modes = listOf(AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT)
            Row(Modifier.fillMaxWidth().glassSurface(g, RoundedCornerShape(22.dp))) {
                modes.forEachIndexed { i, m ->
                    IisuToggleTile(ringerIcon(m), ringerLabel(m), ringer == m, Modifier.weight(1f), height = 44.dp, description = "Ringer: ${ringerName(m)}",
                        radius = 22.dp, place = RowGroups.Place(first = i == 0, last = i == modes.lastIndex)) { onRingerMode(m) }
                }
            }
            val levels = volumeLevels()
            GaugeLine(levels.both, 52.dp)
            for (l in levels.each) GaugeLine(l, 44.dp)
        }
    }

    /** The standing gauge (dp): a finger wide, and no more of the game behind it than that. */
    private const val BAR_W = 56
    private const val BAR_H = 192

    private fun ringerLabel(mode: Int) = when (mode) {
        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; AudioManager.RINGER_MODE_SILENT -> "Silent"; else -> "Ring"
    }

    private fun ringerIcon(mode: Int) = when (mode) {
        AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration
        AudioManager.RINGER_MODE_SILENT -> Icons.Rounded.NotificationsOff
        else -> Icons.Rounded.NotificationsActive
    }

    private fun ringerName(mode: Int) = when (mode) {
        AudioManager.RINGER_MODE_VIBRATE -> "vibrate"; AudioManager.RINGER_MODE_SILENT -> "silent"; else -> "ring"
    }
}
