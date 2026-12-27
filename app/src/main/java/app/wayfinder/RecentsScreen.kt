package app.wayfinder

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.BitmapFactory
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.wayfinder.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.wayfinder.ui.CappedFontScale
import app.wayfinder.ui.accentStops
import app.wayfinder.ui.CapsuleShape
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.IisuLook
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.selectedFill
import app.wayfinder.ui.GlassButton
import app.wayfinder.ui.GlassScreen
import app.wayfinder.ui.GlassTokens
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Radii
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.focusIndicator
import app.wayfinder.ui.glassSurface
import kotlinx.coroutines.flow.first

/**
 * iiSU fork: the multitask. Android's Recents (launcher3 Quickstep) can't be restyled, so this covers it as soon as its window
 * shows: the apps in iiSU's look ([RecentsSource]'s list, the oldest on the left), each a picture of it as it is now. The chosen
 * one, in iiSU's selection gradient, says its name, its screen and its memory under it, and can go to the other screen or be kept
 * open ("Clear all" and "Close apps" leave it). Tap a card to open it, drag it up to close it; the memory in use at the bottom,
 * with the controller's keys ([IisuLegend]) or, for a finger, Screenshot and Clear all. A tap beside the cards, or Back, returns
 * to the app left.
 * Android's Recents stays underneath: when it goes (Home, a swipe), this goes too ([ForegroundAppService]). Main thread;
 * root calls on their own threads.
 */
object RecentsScreen {
    private const val FADE_MS = 150L
    /** Leaving for an app or the home: it is in the window list (Recents "gone") a moment before it is drawn. */
    private const val SETTLE_MS = 200L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var view: android.view.View? = null
    private var wm: WindowManager? = null
    private var owner: app.wayfinder.keyboard.ComposeOwner? = null
    private var closing = false
    private var service: AccessibilityService? = null
    private var origin: String? = null
    private var always: Set<String> = emptySet()
    private var otherScreenApps: () -> Collection<String> = { emptyList() }
    /** The screen it shows on; null: not shown. */
    var shownOn: Int? = null
        private set
    private var selectedId by mutableIntStateOf(-1)
    private var removed by mutableStateOf<Set<Int>>(emptySet())   // closed cards, gone at once (before the list is read again)
    private var leaving by mutableStateOf(false)
    private var clearArmed by mutableStateOf(false)   // the controller's first Select: "Clear all" asks for the second   // an app or the home is on its way: the cover waits for Recents to go (see [leaveVia])

    private val cards: List<RecentTask> get() = RecentsModel.order(RecentsSource.tasks.orEmpty()).filter { it.taskId !in removed }
    private var browsed: Pair<Boolean, Long>? = null
    private fun selected(): RecentTask? = cards.firstOrNull { it.taskId == selectedId }
    private fun bg(work: () -> Unit) = Thread(work).apply { isDaemon = true; name = "recents-act" }.start()

    /** Shows it on [display] over Android's Recents; false if the window couldn't be added (Android's stays). */
    fun show(service: AccessibilityService, display: Int, origin: String?, always: Set<String>, otherScreenApps: () -> Collection<String>): Boolean {
        view?.let { v ->
            if (shownOn == display) {
                if (closing) { closing = false; v.animate().cancel(); v.animate().alpha(1f).setStartDelay(0).setDuration(FADE_MS).start() }
                return true
            }
            remove()   // one at a time: Recents opened on the other screen
        }
        val d = service.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(display) ?: return false
        val ctx = android.view.ContextThemeWrapper(overlayContext(service, d), R.style.Theme_Wayfinder_Glass)
        val wm = ctx.getSystemService(WindowManager::class.java)
        this.service = service; this.origin = origin; this.always = always; this.otherScreenApps = otherScreenApps
        removed = emptySet(); leaving = false
        cards.let { selectedId = it.getOrNull(RecentsModel.initial(it, origin))?.taskId ?: -1 }
        app.wayfinder.ui.IisuLookSource.refreshAsync(service)   // iiSU's theme, font, colours may have changed
        val owner = app.wayfinder.keyboard.ComposeOwner()
        val root = object : android.widget.FrameLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                when (event.keyCode) {
                    // the D-pad (a HAT made into arrows by this window): left / right browse; up / down would take the focus to
                    // a badge or a button while A still opens the chosen card
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (event.action == KeyEvent.ACTION_DOWN) browse(if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1, arrow = true)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
                }
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) leave()
                return true
            }
        }
        owner.attach(root)
        root.addView(androidx.compose.ui.platform.ComposeView(ctx).apply {
            setContent { ThorGlassTheme(dark = GlassTokens.isDark(ctx)) { CappedFontScale { Screen(ctx, display) } } }
        })
        root.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {}
            override fun onViewDetachedFromWindow(v: android.view.View) { if (view === root) remove() }   // removed by the system
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // focusable: iiSU's ring turns only in a focused window, and Android's Back comes here
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply { title = "WayfinderRecents" }
        root.alpha = 0f
        return try {
            wm.addView(root, lp)
            view = root; this.wm = wm; this.owner = owner; shownOn = display; closing = false
            root.animate().alpha(1f).setDuration(FADE_MS).start()
            true
        } catch (t: Throwable) {
            owner.destroy()
            android.util.Log.w("ThorRecents", "addView: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    /** Fades it out (Recents left, an app opened); [now]: at once (the screen going off — no animation runs then). */
    fun close(now: Boolean = false) {
        if (now) { remove(); return }
        val v = view ?: return
        if (closing) return
        closing = true
        // shortcut: a fixed wait for the destination's first frame (Recents showed through the fade), measured on the Thor
        v.animate().alpha(0f).setStartDelay(if (leaving) SETTLE_MS else 0).setDuration(FADE_MS)
            .withEndAction { if (view === v && closing) remove() }.start()
    }

    private fun remove() {
        val v = view ?: return
        view = null; shownOn = null; closing = false; leaving = false
        v.animate().cancel()
        runCatching { wm?.removeViewImmediate(v) }
        owner?.destroy()
        wm = null; owner = null; service = null
    }

    /**
     * Leaving Recents for what [work] opens (an app, the home), off the main thread: the cover stays until Recents is gone
     * — the service closes it then ([close]) — so Android's own Recents never shows in between. Closed anyway after 2 s.
     */
    private fun leaveVia(work: () -> Unit) {
        leaving = true
        val v = view
        bg(work)
        main.postDelayed({ if (v != null && view === v) close() }, 2000)
    }

    /** A tap beside the cards, or Back: the app left, else this screen's home (where Android's Back on Recents goes). */
    fun leave() {
        if (back()) return
        val s = service ?: return
        val here = shownOn ?: return
        leaveVia { goHome(s, here) }
    }

    /**
     * [display]'s home, off the main thread. A swipe up leaves Android's recents animation running under the cover: with its app
     * closed meanwhile, Recents' picture stayed over the home that came to the front, and the cover waited for a Recents that
     * never went (then showed it, stale). Ended first, as Android's own ways out of Recents do. No opening animation: the cover
     * goes as soon as the home is in front, and Recents showed through it while the home was still sliding in.
     */
    private fun goHome(s: Context, display: Int) {
        PServiceBridge.runEntryPoint(s, "RecentsTool", "cancel")
        PServiceBridge.goHomeOnDisplay(display, animate = false)
    }

    /** Opens the app left (the card Recents was opened from); false: none in the list. */
    fun back(): Boolean {
        val t = cards.lastOrNull { it.pkg == origin } ?: return false
        selectedId = t.taskId
        openSelected()
        return true
    }

    /** The next card [dir] (-1 older, on the left; +1 newer), stopping at the ends. One D-pad press comes twice, as this window's
     *  [arrow] and from the controller itself: it moves one card. */
    fun browse(dir: Int, arrow: Boolean = false) {
        val now = android.os.SystemClock.uptimeMillis()
        if (RecentsModel.samePress(browsed, arrow, now)) return
        browsed = arrow to now
        val c = cards
        if (c.isEmpty()) return
        val i = c.indexOfFirst { it.taskId == selectedId }.let { if (it < 0) c.lastIndex else it }
        selectedId = c[(i + dir).coerceIn(0, c.lastIndex)].taskId
    }

    fun openSelected() {
        val t = selected() ?: return
        val s = service ?: return
        val here = shownOn ?: return
        val left = cards.lastOrNull { it.pkg == origin && it.display == here && it.taskId != t.taskId }
        leaveVia {
            val ok = RecentsSource.open(s, t)
            // an app on the other screen comes forward there; this screen leaves Recents for the app it had (or its home)
            if (ok && t.display != here) { if (left == null || !RecentsSource.open(s, left)) goHome(s, here) }
            // failed (gone, no root): Android's Recents underneath takes over
            if (!ok) main.post { android.util.Log.w("ThorRecents", "open ${t.pkg}: failed"); close() }
        }
    }

    fun closeSelected() {
        val t = selected() ?: return
        val s = service ?: return
        val here = shownOn ?: return
        val i = cards.indexOf(t)
        removed = removed + t.taskId
        val rest = cards
        selectedId = rest.getOrNull(i.coerceAtMost(rest.lastIndex))?.taskId ?: -1
        RecentsSource.forget(t.taskId)
        app.wayfinder.ui.Haptics.play(s, app.wayfinder.ui.Haptics.Feel.HEAVY)
        val remove = { PServiceBridge.exec("am stack remove ${t.taskId}"); RecentsSource.sweepAsync(s, setOf(t.pkg), say = here, quiet = true) }
        if (rest.isEmpty()) leaveVia { remove(); goHome(s, here) }   // the last card: its home, once it is gone
        else bg { remove() }
    }

    /** Keeps the chosen app open when the others are cleared, or no longer. */
    fun keepSelected() {
        val t = selected() ?: return
        service?.let { app.wayfinder.ui.Haptics.play(it, app.wayfinder.ui.Haptics.Feel.MEDIUM) }
        AppSettings.toggleRecentsLock(t.pkg)
    }

    /** The controller's first Select of "close all": the button says the second one closes them, for [ms]. */
    fun armClearAll(ms: Long) {
        clearArmed = true
        main.postDelayed({ clearArmed = false }, ms)
    }

    fun clearAll() {
        val s = service ?: return
        val here = shownOn ?: return
        app.wayfinder.ui.Haptics.play(s, app.wayfinder.ui.Haptics.Feel.HEAVY)
        val elsewhere = RecentsModel.runsElsewhere(otherScreenApps(), RecentsSource.tasks.orEmpty(), here)
        val keep = RecentsModel.clearKeep(AppSettings.recentsLocked, elsewhere, always).joinToString(",")
        leaveVia {
            // the tool ends the swipe's animation itself (one root call less than [goHome]: the home comes sooner)
            val out = PServiceBridge.runEntryPoint(s, "RecentsTool", keep); PServiceBridge.goHomeOnDisplay(here, animate = false)
            RecentsSource.sweepAsync(s, RecentsModel.listed(out, "removed"), say = here)
            main.post { RecentsSource.refreshAsync(s) }   // the next open starts from what is left
        }
    }

    private fun move(t: RecentTask) {
        val s = service ?: return
        val to = ForegroundAppService.otherScreen(t.display) ?: return
        bg { PServiceBridge.moveTaskViaBinder(s, t.pkg, to, t.display); main.post { RecentsSource.refreshAsync(s) } }
    }

    private fun screenshot() {
        val t = selected() ?: return
        val s = service ?: return
        val here = shownOn ?: return
        bg {
            val ok = RecentsSource.saveScreenshot(s, t)
            main.post { Overlays.pill(if (ok) "Screenshot saved" else "No screenshot for this app", CueOrigin.Screen(here)) }
        }
    }

    /** A picture, halved when wider than 960 px (the carousel's cards are smaller than that). */
    private fun decode(f: java.io.File?): ImageBitmap? {
        f ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0) return null
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = if (bounds.outWidth > 960) 2 else 1 })
            ?.asImageBitmap()
    }

    /** A card's shape: its screen's (the picture is of that screen), 16:9 if unknown. */
    private fun aspect(ctx: Context, display: Int): Float =
        ScreenSize.real(ctx, display)?.takeIf { it.y > 0 }?.let { it.x.toFloat() / it.y } ?: (16f / 9f)

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)   // rememberSnapFlingBehavior
    @Composable
    private fun Screen(ctx: Context, display: Int) {
        // on its way out the cards stay as they were: Clear all's list, read again meanwhile, emptied the screen before it went
        val list = cards.let { live -> val frozen = remember(leaving) { live }; if (leaving) frozen else live }
        LaunchedEffect(list) {
            // nothing to show: the empty multitask says so (Android's own empty Recents, with Wayfinder's controller hint over it,
            // fitted neither look — Thomas)
            if (list.isEmpty()) return@LaunchedEffect
            if (list.none { it.taskId == selectedId }) selectedId = list.getOrNull(RecentsModel.initial(list, origin))?.taskId ?: -1
        }
        val ratios = remember { HashMap<Int, Float>() }
        GlassScreen(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { leave() } }) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // as tall as leaves room for the line under it, never so wide that its neighbours don't show
                val tall = maxHeight * 0.55f; val wide = maxWidth * 0.64f
                val half = maxWidth / 2; val full = maxWidth
                fun ratio(t: RecentTask) = ratios.getOrPut(t.display) { aspect(ctx, t.display) }
                fun width(t: RecentTask): Dp = minOf(tall * ratio(t), wide)
                val state = rememberLazyListState()
                val density = LocalDensity.current
                val idx = list.indexOfFirst { it.taskId == selectedId }
                // the chosen card to the centre: the row's padding is half the screen, so its start sits at the centre. A frame
                // later than the card's focus, whose bring-into-view scroll would cancel it; at once the first time
                val first = remember { booleanArrayOf(true) }
                // a finger moves the row: the card it brings to the centre is the chosen one, as with the keys
                var byFinger by remember { mutableStateOf(false) }
                fun centred() = state.layoutInfo.run {
                    RecentsModel.centred(visibleItemsInfo.map { Triple(it.key as Int, it.offset, it.size) }, (viewportStartOffset + viewportEndOffset) / 2)
                }
                LaunchedEffect(state) {
                    state.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) byFinger = true }
                }
                LaunchedEffect(state) { snapshotFlow { if (byFinger) centred() else null }.collect { if (it != null) selectedId = it } }
                // thrown to an end of the row, its fling stops against the edge, the last card beside the centre
                LaunchedEffect(state) {
                    snapshotFlow { state.isScrollInProgress }.collect { moving ->
                        if (moving || !byFinger) return@collect
                        androidx.compose.runtime.withFrameNanos { }   // let go: its fling starts a moment later
                        val at = centred()
                        if (!state.isScrollInProgress) state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == at }?.let { state.animateScrollToItem(it.index, it.size / 2) }
                    }
                }
                LaunchedEffect(selectedId, list.size, list.getOrNull(idx)?.display) {   // its screen sets its width
                    if (idx < 0) return@LaunchedEffect
                    // the finger (or its fling) is moving the row: scrolling here would stop it. Chosen otherwise: the finger's turn is over
                    if (byFinger && selectedId == centred()) { if (state.isScrollInProgress) return@LaunchedEffect } else byFinger = false
                    androidx.compose.runtime.withFrameNanos { }
                    val off = with(density) { (width(list[idx]) / 2 + RING).roundToPx() }
                    if (first[0]) { first[0] = false; state.scrollToItem(idx, off) } else state.animateScrollToItem(idx, off)
                }
                val chosen = list.getOrNull(idx)
                Column(Modifier.fillMaxSize().padding(bottom = 52.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (list.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.GridView, null, tint = LocalGlass.current.textTertiary, modifier = Modifier.size(56.dp))
                        Text("No recent apps", color = LocalGlass.current.textSecondary, style = MaterialTheme.typography.titleMedium)
                    } else {
                        LazyRow(Modifier.fillMaxWidth().height(tall + RING * 2), state = state, contentPadding = PaddingValues(horizontal = half),
                            flingBehavior = rememberSnapFlingBehavior(state),   // let go, it stops with a card at the centre
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            items(list, key = { it.taskId }) { t -> Card(ctx, t, width(t), width(t) / ratio(t), t.taskId == selectedId, state) }
                        }
                        Spacer(Modifier.height(12.dp))
                        // always there, so the cards don't move when the chosen one goes
                        Box(Modifier.width(maxOf(chosen?.let { width(it) } ?: 0.dp, 360.dp).coerceAtMost(full - 32.dp)).height(44.dp)) {
                            if (chosen != null) About(ctx, chosen)
                        }
                    }
                }
                Memory(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp), bar = maxWidth > 600.dp)
                if (list.isNotEmpty()) {
                    IisuLegend(listOfNotNull(ThorButton.A to "Open", ThorButton.Y to "Close", (ThorButton.X to "Keep open").takeIf { maxWidth > 600.dp },
                        ThorButton.SELECT to if (clearArmed) "Again: clear all" else "Clear all"), Modifier.align(Alignment.BottomEnd).padding(bottom = 10.dp))
                    if (app.wayfinder.ui.InputMode.lastWasTouch) Row(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Screenshot", { screenshot() })
                        GlassButton("Clear all", { clearAll() })
                    }
                }
            }
        }
    }

    /** The memory in use, read again every second (closing apps frees it a moment later). */
    @Composable
    private fun Memory(modifier: Modifier, bar: Boolean) {
        val g = LocalGlass.current
        val ram by produceState<RecentsModel.Ram?>(null) {
            while (true) { value = runCatching { RecentsModel.ram(java.io.File("/proc/meminfo").readText()) }.getOrNull(); kotlinx.coroutines.delay(1000) }
        }
        val r = ram ?: return
        val share by animateFloatAsState(r.share, label = "ram")
        Row(modifier.height(40.dp).glassSurface(g, CapsuleShape).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(r.text(), color = g.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (bar) Box(Modifier.width(96.dp).height(8.dp).clip(CapsuleShape).background(g.textPrimary.copy(alpha = 0.14f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(Color(IisuLook.SLIDER), CapsuleShape))
            }
        }
    }

    private fun label(ctx: Context, pkg: String): String =
        runCatching { ctx.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)

    /** The chosen app's line: what it is, where it runs, what it holds; send it to the other screen, keep it open. */
    @Composable
    private fun About(ctx: Context, t: RecentTask) {
        val g = LocalGlass.current
        val name = remember(t.pkg) { label(ctx, t.pkg) }
        val icon = remember(t.pkg) { runCatching { ctx.packageManager.getApplicationIcon(t.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
        val kept = t.pkg in AppSettings.recentsLocked
        val where = if (t.display == 0) "Top screen" else "Bottom screen"
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            icon?.let { Image(it, null, Modifier.size(38.dp)) }
            Column(Modifier.weight(1f)) {
                Text(name, color = g.textPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(where, RecentsSource.memory[t.pkg]?.let { RecentsModel.sizeText(it) }).joinToString(" · "),
                    color = g.textSecondary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            IisuRoundButton(Icons.Rounded.SwapVert, "Move to the other screen", { move(t) }, size = 40.dp)
            Row(Modifier.height(40.dp).then(if (kept) Modifier.selectedFill(g, CapsuleShape) else Modifier.glassSurface(g, CapsuleShape))
                .clip(CapsuleShape).clickable { keepSelected() }.padding(horizontal = 14.dp)
                .semantics { contentDescription = if (kept) "$name is kept open" else "Keep $name open" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val ink = if (kept) g.onAccent else g.textPrimary
                Icon(if (kept) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, tint = ink, modifier = Modifier.size(18.dp))
                Text(if (kept) "Kept open" else "Keep open", color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }

    @Composable
    private fun Card(ctx: Context, t: RecentTask, w: Dp, h: Dp, chosen: Boolean, row: LazyListState) {
        val g = LocalGlass.current
        val shape = RoundedCornerShape(Radii.Card)
        val name = remember(t.pkg) { label(ctx, t.pkg) }
        val icon = remember(t.pkg) { runCatching { ctx.packageManager.getApplicationIcon(t.pkg).toBitmap(192, 192).asImageBitmap() }.getOrNull() }
        // decoded again with each read: the file is the task's latest picture (the app just left gets its new one a moment in)
        val pic by produceState<ImageBitmap?>(null, t.taskId, RecentsSource.reads) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { decode(RecentsSource.shotFile(ctx, t.taskId)) }
        }
        val focus = remember { FocusRequester() }
        // once a finger's scroll is over: the focus's bring-into-view scroll would stop its fling
        LaunchedEffect(chosen) { if (chosen) { snapshotFlow { row.isScrollInProgress }.first { !it }; runCatching { focus.requestFocus() } } }
        var lift by remember { mutableFloatStateOf(0f) }
        val hPx = with(LocalDensity.current) { h.toPx() }
        // iiSU's home: the chosen one in the selection gradient, the others a little back
        val near by animateFloatAsState(if (chosen) 1f else 0f, androidx.compose.animation.core.spring(stiffness = 700f), label = "near")
        Box(Modifier.graphicsLayer {
                translationY = lift; scaleX = 0.86f + 0.14f * near; scaleY = scaleX
                alpha = (0.55f + 0.45f * near) * (1f - (-lift / hPx).coerceIn(0f, 1f))
            }
            .then(if (chosen) Modifier.border(3.dp, Brush.linearGradient(g.accentStops), RoundedCornerShape(Radii.Card + RING)) else Modifier)
            .padding(RING)) {
            Box(Modifier.size(w, h)
                .focusIndicator(shape, tint = false)   // its ring says it
                .onFocusChanged { if (it.isFocused) selectedId = t.taskId }
                .focusRequester(focus)
                .focusable()
                .clip(shape)
                .pointerInput(t.taskId) { detectTapGestures { selectedId = t.taskId; openSelected() } }
                .pointerInput(t.taskId) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (-lift > hPx * 0.25f) { selectedId = t.taskId; closeSelected() }; lift = 0f },
                        onDragCancel = { lift = 0f },
                    ) { change, dy -> change.consume(); lift = (lift + dy).coerceAtMost(0f) }
                }
                .semantics { contentDescription = name },
                contentAlignment = Alignment.Center) {
                val p = pic
                if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().glassSurface(g, shape), contentAlignment = Alignment.Center) {
                    icon?.let { Image(it, null, Modifier.size(96.dp)) }
                }
            }
        }
    }

    /** The chosen card's ring and the gap inside it. */
    private val RING = 6.dp
}
