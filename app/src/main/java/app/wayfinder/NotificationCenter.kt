package app.wayfinder

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.text.format.DateUtils
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.wayfinder.ui.ButtonSize
import app.wayfinder.ui.CappedFontScale
import app.wayfinder.ui.GlassButton
import app.wayfinder.ui.GlassTokens
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.IisuToggleTile
import app.wayfinder.ui.Radii
import app.wayfinder.ui.scrollFade
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.focusIndicator
import app.wayfinder.ui.glassSurface
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/**
 * iiSU fork: the notification center, opened by a pull down from the top ([NotificationGesture]) in place of Android's
 * shade. iiSU's notification panel: a sheet on the right (60 % of the top screen) on iiSU's menu card, the game still in
 * view on the left under a light veil — Android's switches as tiles, then the notifications as iiSU draws them (app icon,
 * name and age, title, text, the app's buttons). Tap a card to open it, swipe it aside to clear it; "Clear notifications";
 * a tap on the veil, a pull up on the sheet's top, Back or B close it. Main thread.
 */
object NotificationCenter {
    private const val TAG = "ThorNotifs"
    private val TILES = listOf("wifi", "bt", "dnd", "rotate", "airplane", "location", "dark", "night", "saver")
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var view: android.view.View? = null
    private var wm: WindowManager? = null
    private var owner: QuickPanelWindow.PanelOwner? = null
    private var shown by mutableStateOf(false)   // the sheet in (true) or sliding out (false: the window goes once it is out)
    private var tick by mutableIntStateOf(0)    // the tiles read again (a switch writes through root, a moment later)
    private var clearArmed by mutableStateOf(false)   // the controller's first Select: "Clear notifications" asks for the second
    private var clearAt = 0L

    /** The cards cleared one by one, held back [UNDO_MS] after the last: Undo brings them back; then, or as the sheet goes, Android
     *  clears them. */
    private var held by mutableStateOf(emptyList<String>())
    private const val UNDO_MS = 5_000L
    private val letGo = Runnable { held.forEach(NotificationsListener::dismiss); held = emptyList() }
    private fun hold(key: String) { held = held + key; main.removeCallbacks(letGo); main.postDelayed(letGo, UNDO_MS) }
    private fun undo(ctx: Context) { main.removeCallbacks(letGo); held = emptyList(); app.wayfinder.ui.Haptics.play(ctx, app.wayfinder.ui.Haptics.Feel.MEDIUM) }

    val isOpen: Boolean get() = view != null

    // each app's name and icon, read once (a card read them again each time it scrolled into view)
    private val apps = HashMap<String, Pair<String, androidx.compose.ui.graphics.ImageBitmap?>>()
    private fun appOf(ctx: Context, pkg: String) = apps.getOrPut(pkg) {
        val pm = ctx.packageManager
        (runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)) to
            runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }

    /** Opens it on the top screen; false if the window couldn't be added (Android's shade is given back then). */
    fun show(service: AccessibilityService): Boolean {
        if (view != null) { shown = true; return true }
        val d = service.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0) ?: return false
        val ctx = android.view.ContextThemeWrapper(overlayContext(service, d), R.style.Theme_Wayfinder_Glass)
        val wm = ctx.getSystemService(WindowManager::class.java)
        NotificationsListener.reconnectIfNeeded(service)
        app.wayfinder.ui.IisuLookSource.refreshAsync(service)
        // iiSU fork: the quick panel's owner — a Back dispatcher, so B closes a tile's options window before the center
        val owner = QuickPanelWindow.PanelOwner()
        val root = object : android.widget.FrameLayout(ctx) {
            // as the quick panel's root: the stick / D-pad move the focus, R3 / L3 / Start never "click"
            private val nav = app.wayfinder.ui.PadNav({ getChildAt(0) }, { dispatchKeyEvent(it) })
            private val padFallback = app.wayfinder.ui.PadFallbackFilter()
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                        if (owner.onBackPressedDispatcher.hasEnabledCallbacks()) owner.onBackPressedDispatcher.onBackPressed() else close()
                    }
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) return true
                // Select twice within 2.5 s: clear them all (the first says so on the button)
                if (event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) selectPressed()
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y && held.isNotEmpty()) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) undo(ctx)
                    return true
                }
                if (padFallback.shouldDrop(event)) return true
                return super.dispatchKeyEvent(event)
            }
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
                    // iiSU fork: WindowRoot — the options window's sheet host and Back layer, as in the quick panel
                    ThorGlassTheme(dark = GlassTokens.isDark(ctx)) { CappedFontScale { app.wayfinder.ui.WindowRoot { Center(ctx) } } }
                }
            }
        })
        root.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {}
            override fun onViewDetachedFromWindow(v: android.view.View) { if (view === root) remove() }   // removed by the system
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // focusable: Android's Back and the controller come here
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "WayfinderNotifications"
        }
        return try {
            wm.addView(root, lp)
            view = root; this.wm = wm; this.owner = owner
            main.post { shown = true }   // slides in from its first frame
            true
        } catch (t: Throwable) {
            owner.base.destroy()
            android.util.Log.w(TAG, "addView: ${t.javaClass.simpleName}: ${t.message}")
            NotificationGesture.stop()   // no center: Android's shade back
            false
        }
    }

    private fun selectPressed() {
        val now = android.os.SystemClock.uptimeMillis()
        if (clearArmed && now - clearAt <= 2500) { clearArmed = false; NotificationsListener.clearAll(); return }
        clearArmed = true; clearAt = now
        main.postDelayed({ if (android.os.SystemClock.uptimeMillis() - clearAt >= 2500) clearArmed = false }, 2500)
    }

    /** Slides the sheet out; the window goes once it is out. */
    fun close() { if (view != null) shown = false }

    private fun remove() {
        val v = view ?: return
        view = null; cardFocus.clear()
        main.removeCallbacks(letGo); letGo.run()
        runCatching { wm?.removeViewImmediate(v) }
        owner?.base?.destroy()
        wm = null; owner = null; shown = false; clearArmed = false
        ForegroundAppService.notificationCenterClosed()   // the controller back where it was
    }

    @Composable
    private fun Center(ctx: Context) {
        val g = LocalGlass.current
        // 0: in; 1: out above the screen. Out again after a close: the window goes
        val out by animateFloatAsState(if (shown) 0f else 1f, tween(200), label = "sheet",
            finishedListener = { if (it >= 1f && !shown) remove() })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // the veil: the game stays in view; a tap closes
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - out }
                .background(Color.Black.copy(alpha = 0.25f)).pointerInput(Unit) { detectTapGestures { close() } })
            // iiSU fork: the sheet comes down from the top, full width, as tall as its content up to 85 % of the screen
            Box(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.92f).graphicsLayer { translationY = -out * size.height }
                .background(app.wayfinder.ui.menuPage(g), RoundedCornerShape(bottomStart = Radii.Modal, bottomEnd = Radii.Modal))
                .pointerInput(Unit) { detectTapGestures { } }   // a tap on the sheet itself stays there (the veil under it closes)
                .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 12.dp)) {
                Sheet(ctx)
            }
        }
    }

    @Composable
    private fun Sheet(ctx: Context) {
        val g = LocalGlass.current
        val density = LocalDensity.current
        val t = tick
        val tiles = remember(t) {
            PanelShortcuts.tiles(ctx, close = { close() }, after = { ms, act -> close(); main.postDelayed(act, ms) },
                refresh = { ms -> main.postDelayed({ tick++ }, ms) })
        }
        val items = NotificationModel.visible(NotificationsListener.items).filterNot { it.key in held }
        val (news, running) = NotificationModel.split(items, ctx.packageName)
        var unfolded by remember { mutableStateOf(false) }
        val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        var pull by remember { mutableFloatStateOf(0f) }
        // iiSU fork: the tile whose options window is open (a long press) — out here: the grid's items come and go
        var optionsFor by remember { mutableStateOf<String?>(null) }
        // a pull up on the tiles or the title closes the sheet (the cards below scroll); the tiles alone sit too near the
        // top for 80 dp of travel
        val pullUp = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (pull < -with(density) { 80.dp.toPx() }) close(); pull = 0f },
                onDragCancel = { pull = 0f }) { _, dy -> pull += dy }
        }
        // iiSU fork: the cards in two columns, filled row by row (the newest top left); the handle under them says up closes
        Column {
            Status(ctx, Modifier.fillMaxWidth().then(pullUp).padding(bottom = 12.dp))
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f, fill = false)
                    .scrollFade(top = grid.canScrollBackward, bottom = grid.canScrollForward, size = 28.dp), grid,
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val shown = TILES.mapNotNull { id -> tiles[id]?.let { id to it } }
                    Row(Modifier.fillMaxWidth().then(pullUp), horizontalArrangement = Arrangement.spacedBy(PanelDims.GAP_DP.dp)) {
                        for ((id, tile) in shown) IisuToggleTile(tile.icon, tile.label, tile.on, Modifier.weight(1f), height = 64.dp, description = "${tile.label}: ${tile.value ?: ""}",
                            onLongClick = tileLongPress(tile) { optionsFor = id }, longClickLabel = tile.longPressLabel) { tile.action() }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().then(pullUp).padding(top = 6.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Notifications", color = g.textPrimary, style = MaterialTheme.typography.titleMedium)
                        if (news.isNotEmpty()) Text("${news.size}", color = g.textSecondary, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp))
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        if (held.isNotEmpty()) GlassButton("Undo", { undo(ctx) }, if (NotificationModel.anyClearable(items)) Modifier.padding(end = 8.dp) else Modifier, icon = Icons.AutoMirrored.Rounded.Undo)
                        if (NotificationModel.anyClearable(items)) GlassButton(if (clearArmed) "Select again: clear all" else "Clear notifications", { app.wayfinder.ui.Haptics.play(ctx, app.wayfinder.ui.Haptics.Feel.HEAVY); NotificationsListener.clearAll() },
                            icon = Icons.Rounded.DeleteSweep,
                            kind = if (clearArmed) app.wayfinder.ui.ButtonKind.DANGER else app.wayfinder.ui.ButtonKind.NORMAL)
                    }
                }
                if (news.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(g.textTertiary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Notifications, null, tint = g.textPrimary, modifier = Modifier.size(28.dp))
                        }
                        Text("No notifications", color = g.textPrimary, style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(news, key = { it.key }) { n -> Card(ctx, n, NotificationModel.after(news, n.key)) }
                if (running.isNotEmpty()) item(key = "running", span = { GridItemSpan(maxLineSpan) }) {
                    Running(ctx, running, unfolded) { unfolded = !unfolded }
                }
                if (unfolded) items(running, key = { it.key }) { n -> Card(ctx, n) }
            }
            // the handle says up closes, to a finger; a controller gets its keys
            Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(40.dp)) {
                if (app.wayfinder.ui.InputMode.lastWasTouch) Box(Modifier.align(Alignment.Center).size(40.dp, 5.dp).clip(CircleShape).background(g.textTertiary.copy(alpha = 0.5f)))
                IisuLegend(listOfNotNull(ThorButton.A to "Open", (ThorButton.X to "Clear").takeIf { NotificationModel.anyClearable(news) },
                    (ThorButton.SELECT to if (clearArmed) "Again: clear all" else "Clear all").takeIf { NotificationModel.anyClearable(news) },
                    (ThorButton.Y to "Undo").takeIf { held.isNotEmpty() },
                    ThorButton.B to "Close"), Modifier.align(Alignment.CenterEnd), flush = false)
            }
        }
        optionsFor?.let { tiles[it] }?.takeIf { it.options != null }?.let { TileOptionsSheet(it) { optionsFor = null } }
    }

    /** Each card's focus, by its key (forgotten with the sheet). */
    private val cardFocus = HashMap<String, androidx.compose.ui.focus.FocusRequester>()

    /** The time, the day and the battery: what the sheet covers of the screen under it (iiSU's own corner, Android's bar). */
    @Composable
    private fun Status(ctx: Context, modifier: Modifier) {
        val g = LocalGlass.current
        val now by androidx.compose.runtime.produceState(Triple("", "", "")) {
            while (true) {
                val t = System.currentTimeMillis()
                val b = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
                val level = b?.let { it.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) }
                val charging = (b?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                value = Triple(DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_TIME),
                    DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR),
                    listOfNotNull(level?.let { "$it %" }, "charging".takeIf { charging }).joinToString(" · "))
                kotlinx.coroutines.delay(5_000)
            }
        }
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(now.first, color = g.textPrimary, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(now.second, color = g.textSecondary, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
            Text(now.third, color = g.textPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }

    /** The apps that only say they run, in one line; a press shows or hides their cards. */
    @Composable
    private fun Running(ctx: Context, items: List<NotifItem>, open: Boolean, toggle: () -> Unit) {
        val g = LocalGlass.current
        app.wayfinder.ui.FocusableGlass(onClick = toggle, radius = Radii.Card, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (pkg in items.map { it.pkg }.distinct().take(4)) appOf(ctx, pkg).second?.let { Image(it, null, Modifier.size(24.dp).clip(CircleShape)) }
                Text(if (items.size == 1) items[0].title ?: "${appOf(ctx, items[0].pkg).first} is running" else "${items.size} running in the background", color = g.textSecondary,
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Hide them" else "Show them", tint = g.textSecondary, modifier = Modifier.size(22.dp))
            }
        }
    }

    private fun nowWord(): String = android.content.res.Resources.getSystem().let { r ->
        r.getIdentifier("now_string_shortest", "string", "android").takeIf { it != 0 }?.let { runCatching { r.getString(it) }.getOrNull() }
    } ?: "now"

    @Composable
    private fun Card(ctx: Context, n: NotifItem, next: String? = null) {
        val g = LocalGlass.current
        val (appName, icon) = remember(n.pkg) { appOf(ctx, n.pkg) }
        val now = System.currentTimeMillis()
        // under a minute: Android's own "now" (its shade's word, in the system's language), not "0 minutes ago"
        val age = if (now - n.postTime < DateUtils.MINUTE_IN_MILLIS) nowWord()
            else DateUtils.getRelativeTimeSpanString(n.postTime, now, DateUtils.MINUTE_IN_MILLIS).toString()
        var slide by remember { mutableFloatStateOf(0f) }
        val shape = RoundedCornerShape(Radii.Card)
        val gate = remember { app.wayfinder.ui.ReleaseGate() }
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        val feel = { f: app.wayfinder.ui.Haptics.Feel -> app.wayfinder.ui.Haptics.play(ctx, f) }
        val open = { feel(app.wayfinder.ui.Haptics.Feel.MEDIUM); NotificationsListener.open(n.key); close() }
        val dismiss = { feel(app.wayfinder.ui.Haptics.Feel.HEAVY); hold(n.key) }
        Column(Modifier.fillMaxWidth()
            .graphicsLayer { translationX = slide; alpha = 1f - (kotlin.math.abs(slide) / size.width).coerceIn(0f, 1f) }
            .focusRequester(cardFocus.getOrPut(n.key) { androidx.compose.ui.focus.FocusRequester() })
            .focusIndicator(shape)
            // the controller: A opens (on its release), X clears it (an ongoing one stays)
            .onKeyEvent { e ->
                if (e.key == androidx.compose.ui.input.key.Key.ButtonX) {
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && n.clearable) {
                        // the card that takes its place has the focus first (the one below skipped one; none: it restarted at the first tile)
                        if (cardFocus[next]?.let { f -> runCatching { f.requestFocus() }.isSuccess } != true && !focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)) focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                        dismiss()
                    }
                    true
                } else gate.onKey(e, open)
            }
            .glassSurface(g, shape)
            .clickable { open() }
            .then(if (!n.clearable) Modifier else Modifier.pointerInput(n.key) {
                // swiped aside past 30 % of its width: cleared (an ongoing one doesn't move)
                detectHorizontalDragGestures(onDragEnd = { if (kotlin.math.abs(slide) > size.width * 0.3f) dismiss(); slide = 0f },
                    onDragCancel = { slide = 0f }) { change, dx -> change.consume(); slide += dx }
            })
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (icon != null) Image(icon, null, Modifier.size(48.dp).clip(CircleShape))
                else Box(Modifier.size(48.dp).clip(CircleShape).background(g.textTertiary.copy(alpha = 0.15f)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(appName, color = g.textPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(age, color = g.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    NotificationModel.title(n.title, appName)?.let { Text(it, color = g.textPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    n.text?.let { Text(it, color = g.textSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                }
            }
            if (n.actions.isNotEmpty()) Row(Modifier.padding(start = 62.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (a in n.actions) GlassButton(a.title, { NotificationsListener.act(n.key, a.index); close() }, size = ButtonSize.COMPACT)
            }
        }
    }
}
