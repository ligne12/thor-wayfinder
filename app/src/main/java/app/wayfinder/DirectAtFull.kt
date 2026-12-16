package app.wayfinder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log

/**
 * iiSU fork (Thomas: Direct power once the battery is full on the charger). Pure (DirectAtFullTest): full on the charger
 * turns Direct power on, unplugged turns it off again (the next plug charges), down to [RECHARGE_AT] on the charger
 * charges back to full, Direct power switched off by hand stays off until unplugged, and one switched on by hand is left
 * alone. [ours] = this rule turned it on (kept across service restarts, else it would never be turned off).
 */
class DirectAtFull(var ours: Boolean = false, private var armed: Boolean = true) {
    enum class Act { NONE, ON, OFF }

    /** [settling] = this rule's own switch is still being applied (AYN's setting lags it). */
    fun update(plugged: Boolean, level: Int?, direct: Boolean, settling: Boolean): Act {
        if (settling) return Act.NONE
        if (!plugged) {
            armed = true
            if (!ours) return Act.NONE
            ours = false
            return if (direct) Act.OFF else Act.NONE
        }
        if (ours && !direct) { ours = false; armed = false; return Act.NONE }
        if (level == null) return Act.NONE
        if (ours && level <= RECHARGE_AT) { ours = false; return Act.OFF }
        if (!ours && !direct && armed && level >= FULL) { ours = true; return Act.ON }
        return Act.NONE
    }

    companion object {
        const val FULL = 100
        const val RECHARGE_AT = 90
    }
}

/** [DirectAtFull]'s service side, while Wayfinder runs: the battery broadcast in, AYN's switch out ([Charging.set]). */
object DirectAtFullWatch {
    private const val PREFS = "thor_charge"
    private const val OURS = "direct_ours"
    private const val SETTLE_MS = 5_000L
    private var receiver: BroadcastReceiver? = null
    private var setAt = 0L

    fun start(ctx: Context) {
        if (receiver != null) return
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rule = DirectAtFull(ours = prefs.getBoolean(OURS, false))
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val level = if (raw >= 0 && scale > 0) raw * 100 / scale else null
                val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val was = rule.ours
                val act = rule.update(plugged, level, Charging.directOn(app), SystemClock.elapsedRealtime() - setAt < SETTLE_MS)
                if (act != DirectAtFull.Act.NONE) {
                    setAt = SystemClock.elapsedRealtime()
                    Charging.set(app, direct = act == DirectAtFull.Act.ON)
                    Log.i("ThorCharge", "Direct power ${if (act == DirectAtFull.Act.ON) "on: full on the charger" else "off"} ($level %)")
                }
                if (rule.ours != was) prefs.edit().putBoolean(OURS, rule.ours).apply()
            }
        }
        receiver = r
        runCatching { app.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED) }
            .onFailure { receiver = null }
    }

    fun stop(ctx: Context) {
        receiver?.let { r -> runCatching { ctx.applicationContext.unregisterReceiver(r) } }
        receiver = null
    }
}
