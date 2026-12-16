package app.wayfinder

/*
 * iiSU fork: what Wayfinder leaves alone while a game runs. Measured on the Thor over a game, panel closed: 0.65 % of a core at rest
 * and 3.1 % with a stick in motion, each report of it read to learn nothing. Pure (CalmTest).
 */

/**
 * The sticks as the app needs them while no input layer runs: [FlickDetector] only acts as a stick passes 60 % of its range or comes
 * back under 40 %, and the idle timer wants a sign of life. A stick is sent when it changes zone, whole (both axes, the longer
 * first: the app never sees a shorter push than the real one), and every [EVERY_MS] while it moves.
 */
class StickFilter(private val send: (code: Int, value: Int) -> Unit) {
    private val axes = intArrayOf(ThorInput.ABS_LX, ThorInput.ABS_LY, ThorInput.ABS_RX, ThorInput.ABS_RY)
    private val at = IntArray(4)
    private val zone = IntArray(2)
    private val sentAt = LongArray(2)

    /** One axis moved; false: not a stick's. */
    fun onAbs(code: Int, value: Int, now: Long): Boolean {
        val i = axes.indexOf(code)
        if (i < 0) return false
        at[i] = value
        val s = i / 2; val x = 2 * s; val y = x + 1
        val long = if (Math.abs(at[y]) > Math.abs(at[x])) y else x
        val z = zoneOf(Math.abs(at[long]))
        if (z == zone[s] && now - sentAt[s] < EVERY_MS) return true
        zone[s] = z; sentAt[s] = now
        send(axes[long], at[long]); send(axes[if (long == x) y else x], at[if (long == x) y else x])
        return true
    }

    private fun zoneOf(push: Int) = when {
        push > ThorInput.STICK_MAX * FlickDetector.PUSHED -> 2
        push < ThorInput.STICK_MAX * FlickDetector.BACK -> 0
        else -> 1
    }

    companion object { const val EVERY_MS = 250L }
}

/**
 * Which app is in front, read again only when it can have changed. The read is dear: the window's root comes from the app's own
 * main thread, the game's, and it was asked twice a second. A window event says when something moved; a read made [SETTLE_MS] or
 * more after the last one stands for [STANDS_MS] (an event can be lost).
 */
class CalmRead<T> {
    private class Read<T>(val value: T, val at: Long)
    private val reads = HashMap<Int, Read<T>>()
    @Volatile private var movedAt = 0L

    /** A window came, went or changed. Any thread. */
    fun moved(now: Long) { movedAt = now }

    fun get(key: Int, now: Long, read: () -> T): T {
        val r = reads[key]
        if (r != null && r.at - movedAt >= SETTLE_MS && now - r.at < STANDS_MS) return r.value
        return read().also { reads[key] = Read(it, now) }
    }

    companion object { const val SETTLE_MS = 1_000L; const val STANDS_MS = 4_000L }
}
