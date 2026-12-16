package app.wayfinder

import android.content.Context
import android.util.Log

/**
 * iiSU fork: Wayfinder compiled right after it is installed. Android compiles an app put in by hand only at night, on the charger,
 * and interprets it until then: on the Thor the open quick panel took 7.0 % of a core interpreted, 5.5 % compiled. Two seconds,
 * once an install, through AYN's root. What already runs stays interpreted, so the process starts again
 * (Android binds its service back by itself), only when nothing of Wayfinder's shows.
 */
object OwnCode {
    private const val TAG = "ThorOwnCode"
    private const val PREFS = "thor_code"
    private const val DONE = "compiled"
    private const val AFTER_MS = 4_000L     // the service's own start first

    fun compileOnce(ctx: Context, showing: () -> Boolean) {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val installed = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime }.getOrNull() ?: return
        if (prefs.getLong(DONE, 0L) == installed) return
        Thread {
            Thread.sleep(AFTER_MS)
            if (!PServiceBridge.isAvailable()) return@Thread          // no root yet: at the next start
            val out = PServiceBridge.exec("cmd package compile -m speed ${app.packageName}")
            Log.i(TAG, "compiled: ${out?.trim()}")
            // written before the restart, and only once it worked: never a second restart for one install
            if (out?.contains("Success") != true || !prefs.edit().putLong(DONE, installed).commit()) return@Thread
            android.os.Handler(android.os.Looper.getMainLooper()).post { if (!showing()) android.os.Process.killProcess(android.os.Process.myPid()) }
        }.apply { isDaemon = true; name = "own-code" }.start()
    }
}
