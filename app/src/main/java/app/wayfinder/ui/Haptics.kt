package app.wayfinder.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * iiSU fork: what a finger feels, at iiSU's own level (Settings › Audio › Enable haptics: off, weak, strong) and with its own
 * recipe, read in its code: Android's tick and clicks, one notch up on "strong". One setting for both apps, as the theme.
 */
object Haptics {
    enum class Feel {
        /** The focus moves, a gauge takes a step, a page slides. */
        LIGHT,
        /** Something is pressed: a tile, a switch, a button. */
        MEDIUM,
        /** Something opens under a long press, closes, or reaches its end. */
        HEAVY,
        /** A combo's confirmation, felt over a game's own rumble: the strongest click at any level but off. */
        CONFIRM,
    }

    /** The Android effect for [feel] at iiSU's [level] (null, not read: iiSU's default, weak); null: none. Pure. */
    fun effect(level: String?, feel: Feel): Int? = when {
        level == "off" -> null
        feel == Feel.CONFIRM -> VibrationEffect.EFFECT_HEAVY_CLICK
        level == "strong" -> if (feel == Feel.LIGHT) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_HEAVY_CLICK
        else -> if (feel == Feel.LIGHT) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK
    }

    /** Two feels this close are one gesture (a tile's press, then what it does): the first is enough. */
    private const val SAME_GESTURE_MS = 60L
    /** A focus that moves this long after the last controller key wasn't moved by it (a page opening). */
    private const val KEY_MOVES_MS = 350L
    @Volatile private var lastAt = 0L

    fun play(ctx: Context, feel: Feel) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < SAME_GESTURE_MS) return
        val id = effect(IisuLookSource.current.haptics, feel) ?: return
        lastAt = now
        runCatching {
            val v = ctx.getSystemService(Vibrator::class.java) ?: return
            val e = VibrationEffect.createPredefined(id)
            // iiSU's usage too: felt whatever Android's own touch-feedback switch says, silent when its vibration is off
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_PHYSICAL_EMULATION))
            else v.vibrate(e)
        }
    }

    /** The controller moved the focus here (a finger's tap has its own feel; a page opening has none). */
    fun focusMoved(ctx: Context) {
        if (!InputMode.lastWasTouch && SystemClock.uptimeMillis() - InputMode.lastPadKeyAt < KEY_MOVES_MS) play(ctx, Feel.LIGHT)
    }
}
