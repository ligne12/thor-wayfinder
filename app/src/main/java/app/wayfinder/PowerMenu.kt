package app.wayfinder

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.IBinder
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.PowerMenuRules.Act
import app.wayfinder.ui.GlassTokens
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.IisuToggleTile
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Radii
import app.wayfinder.ui.Text
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.menuSheet

/**
 * iiSU fork: the power button held: Sleep, Restart, Shut down on a sheet over the game, on the controller's screen, in place of
 * Android's menu (kept away by [AndroidPowerMenu]). Sleep has the focus: a press too many loses nothing. With a game open the
 * other two ask for a second press. The veil, Back, B, Home or the screen going off close it. Main thread.
 */
object PowerMenu {
    private const val FADE_MS = 120L
    private var view: android.view.View? = null
    private var gone: (() -> Unit)? = null   // takes the window away

    val isOpen: Boolean get() = view != null

    /** Opens it on [display], [game] = the name of the one open there (null: none); false if the window couldn't be added. */
    fun show(service: AccessibilityService, display: Int, game: String?): Boolean {
        if (view != null) return true
        val d = service.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(display) ?: return false
        val ctx = android.view.ContextThemeWrapper(overlayContext(service, d), R.style.Theme_Wayfinder_Glass)
        val wm = ctx.getSystemService(WindowManager::class.java)
        app.wayfinder.ui.IisuLookSource.refreshAsync(service)
        val owner = QuickPanelWindow.PanelOwner()
        val root = object : android.widget.FrameLayout(ctx) {
            // as the notification center's root: the stick / D-pad move the focus, R3 / L3 / Start never "click"
            private val nav = app.wayfinder.ui.PadNav({ getChildAt(0) }, { dispatchKeyEvent(it) })
            private val padFallback = app.wayfinder.ui.PadFallbackFilter()
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (view !== this) return true   // fading out: no press acts any more
                if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) close()
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE || padFallback.shouldDrop(event)) return true
                return super.dispatchKeyEvent(event)
            }
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean = view !== this || super.dispatchTouchEvent(ev)
            override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean = nav.onMotion(ev) || super.dispatchGenericMotionEvent(ev)
            override fun onWindowFocusChanged(hasWindowFocus: Boolean) { super.onWindowFocusChanged(hasWindowFocus); if (!hasWindowFocus) nav.stop() }
            override fun onDetachedFromWindow() { nav.stop(); super.onDetachedFromWindow() }
        }
        owner.base.attach(root)
        root.setViewTreeOnBackPressedDispatcherOwner(owner)
        root.addView(androidx.compose.ui.platform.ComposeView(ctx).apply {
            setContent {
                androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides owner) {
                    app.wayfinder.ui.IisuLookSource.Follow(ctx)
                    ThorGlassTheme(dark = GlassTokens.isDark(ctx)) { app.wayfinder.ui.CappedFontScale { app.wayfinder.ui.WindowRoot { Menu(ctx, game) } } }
                }
            }
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // focusable: Android's Back and the controller come here
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "WayfinderPowerMenu"
        }
        return try {
            wm.addView(root, lp)
            view = root
            gone = { runCatching { wm.removeViewImmediate(root) }; owner.base.destroy() }
            root.alpha = 0f; root.animate().alpha(1f).setDuration(FADE_MS).start()
            true
        } catch (t: Throwable) {
            owner.base.destroy()
            android.util.Log.w("ThorPowerMenu", "addView: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    /** [now]: without its fade (the screen goes off: nothing animates then, and it would be there at the wake). */
    fun close(now: Boolean = false) {
        val v = view ?: return
        val end = gone
        view = null; gone = null
        if (now) end?.invoke() else v.animate().alpha(0f).setDuration(FADE_MS).withEndAction { end?.invoke() }.start()
    }

    private fun run(act: Act) {
        close(now = act == Act.SLEEP)
        val (first, then) = when (act) {
            Act.SLEEP -> { ForegroundAppService.perform(ThorAction.SLEEP); return }
            Act.RESTART -> WifiScanRules.RESTART to WifiScanRules.REBOOT
            Act.SHUT_DOWN -> PowerMenuRules.SHUT_DOWN to PowerMenuRules.POWER_OFF
        }
        Thread {
            PServiceBridge.exec(first)
            Thread.sleep(WifiScanRules.RESTART_FALLBACK_MS)
            PServiceBridge.exec(then)   // only if no shutdown began
        }.apply { isDaemon = true; name = "power-menu" }.start()
    }

    @Composable
    private fun Menu(ctx: Context, game: String?) {
        val g = LocalGlass.current
        var asked by remember { mutableStateOf<Act?>(null) }
        LaunchedEffect(asked) { if (asked != null) { kotlinx.coroutines.delay(app.wayfinder.ui.CONFIRM_WINDOW_MS); asked = null } }
        val press = { act: Act -> if (PowerMenuRules.acts(act, asked, game)) run(act) else asked = act }
        val sleep = remember { FocusRequester() }
        app.wayfinder.ui.rememberEntryFocus(sleep)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).pointerInput(Unit) { detectTapGestures { close() } })
            Column(Modifier.align(Alignment.Center).padding(16.dp).widthIn(max = 452.dp).fillMaxWidth()
                .glassSurface(g, RoundedCornerShape(Radii.Modal), well = menuSheet(g))
                .pointerInput(Unit) { detectTapGestures { } }   // a tap on the sheet itself stays there
                .animateContentSize().padding(17.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Power", Modifier.weight(1f), color = g.textPrimary, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp))
                    Battery(ctx)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Tile(Icons.Rounded.Bedtime, "Sleep", Modifier.weight(1f), focus = sleep) { press(Act.SLEEP) }
                    Tile(Icons.Rounded.RestartAlt, if (asked == Act.RESTART) "Press again" else "Restart", Modifier.weight(1f)) { press(Act.RESTART) }
                    Tile(Icons.Rounded.PowerSettingsNew, if (asked == Act.SHUT_DOWN) "Press again" else "Shut down", Modifier.weight(1f), danger = true) { press(Act.SHUT_DOWN) }
                }
                if (asked != null) Text("$game is open: what isn't saved is lost.", Modifier.fillMaxWidth().padding(top = 12.dp),
                    color = g.textSecondary, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            IisuLegend(listOf(ThorButton.A to "Select", ThorButton.B to "Close"), Modifier.align(Alignment.BottomEnd).padding(bottom = 12.dp))
        }
    }

    @Composable
    private fun Tile(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, modifier: Modifier, danger: Boolean = false,
                     focus: FocusRequester? = null, onClick: () -> Unit) =
        IisuToggleTile(null, name, false, modifier, height = 104.dp, danger = danger, focusRequester = focus,
            iconContent = { ink -> Icon(icon, null, tint = ink, modifier = Modifier.padding(bottom = 7.dp).size(32.dp)) }, onClick = onClick)

    @Composable
    private fun Battery(ctx: Context) {
        val g = LocalGlass.current
        val b = remember { ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) } ?: return
        val level = b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0) * 100 / b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        val plugged = b.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
        Icon(if (plugged) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd, null, tint = g.textSecondary, modifier = Modifier.padding(end = 4.dp).size(18.dp))
        Text("$level %", color = g.textSecondary, style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * iiSU fork, in the root helper: Android's own power menu kept away while Wayfinder's shows ([PowerMenu]). Android still takes
 * the press (it doesn't turn the screen off at the release) and opens nothing. The flag hangs on [token]: Android drops it by
 * itself when this process dies, so its menu is back whenever Wayfinder isn't there. Command thread only.
 */
internal object AndroidPowerMenu {
    private const val DISABLE2_GLOBAL_ACTIONS = 1 shl 3   // StatusBarManager's (hidden)
    private val token = android.os.Binder()

    /** Tells the app what holds now ("PM 1": Android's is away, [InputMonitor.powerMenuOurs]). */
    fun block(on: Boolean) {
        val ok = runCatching {
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "statusbar") as IBinder
            val bar = Class.forName("com.android.internal.statusbar.IStatusBarService\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            bar.javaClass.getMethod("disable2", Int::class.java, IBinder::class.java, String::class.java)
                .invoke(bar, if (on) DISABLE2_GLOBAL_ACTIONS else 0, token, "android")
        }.onFailure { android.util.Log.w("ThorPowerMenu", "disable2: ${it.cause ?: it}") }.isSuccess
        FpsSampler.send?.invoke("PM ${if (on && ok) 1 else 0}\n")
    }
}
