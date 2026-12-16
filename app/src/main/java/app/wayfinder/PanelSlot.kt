package app.wayfinder

/*
 * 1.5-beta3 step G, phase 1: Game controls' popups get
 * ONE host. On the top screen it is a slot beside the drawing (the side slot: a button, a stick, the D-pad, the gyro, a
 * controller's motion aim, Changes, Which game?) or over the drawing under the same header (the wide slot: Game settings,
 * Performance, Presets, Chords, and a button's Keyboard tab: a keyboard needs the width). Phase 5 (study W1-B2, G7; mockup
 * 7b): on the bottom screen a part's panel opens beside a mini drawing; the wide ones (review fix) the wide slot. The
 * popups' contents, the `Popup` enum and its state
 * machine, the openers' ids and every stored value stay as they were: only the host changes. Pure rules (app/src/test
 * loads them); the page is RemapScreen.kt's GameControls.
 */

/** Where an open popup shows: over the whole page as before ([MODAL]), beside the drawing ([SIDE]), over the drawing ([WIDE]),
 *  beside the bottom screen's mini drawing ([MINI], phase 5). */
enum class PanelHost { MODAL, SIDE, WIDE, MINI }

object PanelSlotRules {
    /** b3zc W03: between the legend's hints (was 3 spaces a side: "X reset · Y help" was lost on the bottom screen). */
    const val HINT_JOIN = " · "

    /** The page's width (dp) from which the side slot fits beside the drawing: the top screen (about 794 dp inside its
     *  margins) does, the bottom screen (about 500 dp) does not. */
    const val SIDE_MIN_DP = 700f

    fun sideFits(widthDp: Float): Boolean = widthDp >= SIDE_MIN_DP

    /** Phase 5 (study W1-B2): the bottom screen's split while a part's panel is open: the mini drawing 404, the panel 720 (px
     *  of the Thor's 1240 px bottom screen; the panel about as wide as the top screen's side slot). */
    const val MINI_WEIGHT = 404f
    const val MINI_PANEL_WEIGHT = 720f

    /** The page's width (dp) from which a part's panel fits beside a mini drawing: the bottom screen (about 500 dp) does; a
     *  narrower window keeps the popup over the page. */
    const val MINI_MIN_DP = 440f

    fun miniFits(widthDp: Float): Boolean = widthDp >= MINI_MIN_DP

    /** The host of an open popup: [wide] = a page-wide one (its rows of 3 to 7 choices or a keyboard need the width);
     *  [miniFits] = where the side slot doesn't fit, a part's panel goes beside a mini drawing (phase 5). Step G review fix
     *  (study 3.1, W2b, W9, W10): there the wide ones take the wide slot under the header too, as on the top screen (they
     *  were the old dimmed pop-up over the whole page, whose dim closed every level at once); only a window too narrow for
     *  the mini drawing keeps the pop-up. */
    fun host(sideFits: Boolean, wide: Boolean, miniFits: Boolean = false): PanelHost = when {
        !sideFits -> if (!miniFits) PanelHost.MODAL else if (wide) PanelHost.WIDE else PanelHost.MINI
        wide -> PanelHost.WIDE
        else -> PanelHost.SIDE
    }

    /** A D-pad press that leaves the open panel (nothing more that way inside it). */
    enum class Dir { LEFT, RIGHT, UP, DOWN, OTHER }

    /** What leaving the panel does. */
    enum class Exit {
        /** the panel closes and the drawing has the controller again (as B does there) */
        TO_DRAWING,
        /** the controller stays in the panel (today's popup kept it: nothing behind was in reach) */
        STAY,
        /** Compose's own search (not a direction: Enter, Exit) */
        DEFAULT,
    }

    /** Study 5.1 (focus hand-back): the side panel is a focus group beside the drawing — Left out of it goes back to the
     *  drawing, the other directions stay in it. The wide slot has no drawing beside it: every direction stays. Phase 5: the
     *  bottom screen's panel the same (Left: the mini drawing grows back and has the controller). */
    fun exit(host: PanelHost, dir: Dir): Exit = when {
        dir == Dir.OTHER -> Exit.DEFAULT
        (host == PanelHost.SIDE || host == PanelHost.MINI) && dir == Dir.LEFT -> Exit.TO_DRAWING
        else -> Exit.STAY
    }

    /** What a touch on the drawing does. */
    enum class Tap {
        /** nothing: a press is being captured (listening, recording, a new chord, Change a button) */
        IGNORE,
        /** select the part and open its panel (as before) */
        OPEN,
        /** the side panel is open beside it: the touched part's panel takes its place, no close needed */
        SWITCH,
    }

    /** Study 5.1 (captures with the drawing visible): while a press is captured a touch on the drawing never selects a part;
     *  with the side panel open a touched part switches the panel to it (phase 5: a part touched on the mini drawing too).
     *  Under a modal or wide popup the drawing is covered. */
    fun tap(capturing: Boolean, open: Boolean, host: PanelHost): Tap = when {
        capturing -> Tap.IGNORE
        !open -> Tap.OPEN
        host == PanelHost.SIDE || host == PanelHost.MINI -> Tap.SWITCH
        else -> Tap.IGNORE
    }

    /** Left with nothing further left in the side panel: the panel closes on a fresh press only; a held Left's repeat stops
     *  at the panel's left edge (it closed the panel, a level-2 picker too, and walked on over the drawing). */
    fun leftCloses(repeat: Boolean): Boolean = !repeat

}
