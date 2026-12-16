package app.wayfinder

import android.app.ActivityManager
import android.os.IBinder

/**
 * Entry point run in a bare VM via `app_process` as root (uid 0), the same way
 * as [RootMover]. Clears background app tasks the way the Recents "Clear all"
 * button does — removeTask over binder — but keeping a caller-supplied set of
 * packages (the launcher, this app, and whatever is currently on each screen).
 *
 * Invoked by [ForegroundAppService.clearBackgroundApps] as:
 *   ... app_process ... app.wayfinder.RecentsTool "pkgA,pkgB,pkgC"
 * Prints "OK removed=N kept=K" on success, "ERR ..." otherwise.
 */
object RecentsTool {

    private const val MAX = 500

    /** iiSU fork: where Android keeps the tasks' last pictures (user 0). */
    private const val SNAPSHOTS = "/data/system_ce/0/snapshots"

    @JvmStatic
    fun main(args: Array<String>) {
        // iiSU fork: the multitask's list (RecentsSource) and a card's screenshot
        when (args.getOrNull(0)) {
            "list" -> return try { list(java.io.File(args[1])) } catch (t: Throwable) { fail(chain(t)) }
            "shot" -> return try { shot(args[1].toInt(), java.io.File(args[2])) } catch (t: Throwable) { fail(chain(t)) }
            "open" -> return try { open(args[1].toInt(), args[2].toInt()) } catch (t: Throwable) { fail(chain(t)) }
            "cancel" -> return try { cancelGesture() } catch (t: Throwable) { fail(chain(t)) }
            "mem" -> return try { mem(args[1].split(",").filter { it.isNotEmpty() }.toSet()) } catch (t: Throwable) { fail(chain(t)) }
            "sweep" -> return try { sweep(args[1].split(",").filter { it.isNotEmpty() }.toSet()) } catch (t: Throwable) { fail(chain(t)) }
        }
        val keep = (args.getOrNull(0) ?: "")
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
        try {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "activity_task") as? IBinder
                ?: return fail("activity_task unavailable")
            val atm = Class.forName("android.app.IActivityTaskManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)!!

            val getRecents = atm.javaClass.methods.firstOrNull { it.name == "getRecentTasks" }
                ?: return fail("getRecentTasks not found; " + sig(atm, "Recent"))
            // (maxNum int, flags int, userId int) — first int = maxNum, rest 0
            val gArgs = getRecents.parameterTypes.mapIndexed { i, t ->
                when {
                    t == Int::class.javaPrimitiveType && i == 0 -> MAX
                    t == Int::class.javaPrimitiveType -> 0
                    else -> null
                }
            }.toTypedArray()
            val raw = getRecents.invoke(atm, *gArgs)
            // getRecentTasks returns a ParceledListSlice — unwrap via getList()
            val list = when {
                raw is List<*> -> raw
                raw != null -> raw.javaClass.getMethod("getList").invoke(raw) as? List<*> ?: emptyList<Any?>()
                else -> emptyList<Any?>()
            }

            val removeTask = atm.javaClass.methods
                .firstOrNull { it.name == "removeTask" && it.parameterTypes.size == 1 }
                ?: return fail("removeTask not found; " + sig(atm, "remove"))

            var removed = 0
            var kept = 0
            val removedPkgs = StringBuilder()
            val keptPkgs = StringBuilder()
            for (rt in list) {
                val info = rt as? ActivityManager.RecentTaskInfo ?: continue
                val taskId = info.taskId
                if (taskId < 0) continue
                val pkg = info.baseActivity?.packageName
                    ?: info.topActivity?.packageName
                    ?: info.baseIntent?.component?.packageName
                    ?: info.baseIntent?.`package`
                if (pkg != null && pkg in keep) { kept++; keptPkgs.append(pkg).append(' '); continue }
                try { removeTask.invoke(atm, taskId); removed++; removedPkgs.append(pkg ?: "?").append(' ') } catch (_: Throwable) {}
            }
            // iiSU fork: as Recents' own Clear all, the swipe's recents animation ends too ([cancelGesture]) — its app may just
            // have closed, and left running, Recents' picture stays over the home that comes next
            runCatching { cancelRecents(atm) }
            println("OK removed=$removed kept=$kept | removed:[${removedPkgs.trim()}] kept:[${keptPkgs.trim()}]")
            halt(0)
        } catch (t: Throwable) {
            fail(chain(t))
        }
    }

    private fun recentTasks(): List<ActivityManager.RecentTaskInfo> {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity_task") as? IBinder ?: error("activity_task unavailable")
        val atm = Class.forName("android.app.IActivityTaskManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val getRecents = atm.javaClass.methods.firstOrNull { it.name == "getRecentTasks" } ?: error("getRecentTasks not found; " + sig(atm, "Recent"))
        val gArgs = getRecents.parameterTypes.mapIndexed { i, t ->
            when { t == Int::class.javaPrimitiveType && i == 0 -> MAX; t == Int::class.javaPrimitiveType -> 0; else -> null }
        }.toTypedArray()
        val raw = getRecents.invoke(atm, *gArgs)
        val list = when { raw is List<*> -> raw; raw != null -> raw.javaClass.getMethod("getList").invoke(raw) as? List<*>; else -> null }
        return list.orEmpty().filterIsInstance<ActivityManager.RecentTaskInfo>()
    }

    // TaskInfo's displayId / lastActiveTime / topActivityType are @hide fields; no hidden-API checks in app_process (root)
    @android.annotation.SuppressLint("BlockedPrivateApi", "DiscouragedPrivateApi")
    private fun hidden(t: Any, name: String): Long = runCatching {
        android.app.TaskInfo::class.java.getDeclaredField(name).apply { isAccessible = true }.get(t).let { (it as Number).toLong() }
    }.getOrDefault(-1L)

    /**
     * `list <dir>`: [dir]/tasks.txt, one task a line (`taskId \t package \t display \t lastActiveTime \t activityType`, read by
     * RecentsModel.parse), and [dir]/<taskId>.jpg, each task's last picture as Android keeps it (the reduced one first).
     * Every file readable by the app (written as root); pictures of tasks no longer listed are deleted.
     */
    private fun list(dir: java.io.File) {
        val tasks = recentTasks().filter { it.taskId >= 0 }
        val lines = tasks.mapNotNull { t ->
            val pkg = t.baseActivity?.packageName ?: t.topActivity?.packageName ?: t.baseIntent?.component?.packageName ?: t.baseIntent?.`package`
            pkg?.let { "${t.taskId}\t$it\t${hidden(t, "displayId")}\t${hidden(t, "lastActiveTime")}\t${hidden(t, "topActivityType")}" }
        }
        val tmp = java.io.File(dir, "tasks.tmp")
        tmp.writeText(lines.joinToString("\n", postfix = "\n"))
        tmp.setReadable(true, false)
        if (!tmp.renameTo(java.io.File(dir, "tasks.txt"))) error("rename tasks.txt")
        val snapDir = java.io.File(SNAPSHOTS)
        var shots = 0
        // the app just left has no picture yet (Android writes it once the app stops showing, which Recents prevents): taken now
        val live = tasks.sortedByDescending { hidden(it, "lastActiveTime") }.take(2).map { it.taskId }.toSet()
        for (t in tasks) {
            if (t.taskId in live && picture(t.taskId, java.io.File(dir, "${t.taskId}.jpg"))) { shots++; continue }
            val src = listOf("${t.taskId}_reduced.jpg", "${t.taskId}.jpg").map { java.io.File(snapDir, it) }.firstOrNull { it.canRead() } ?: continue
            val out = java.io.File(dir, "${t.taskId}.jpg")
            if (runCatching { src.copyTo(out, overwrite = true); out.setReadable(true, false) }.isSuccess) shots++
        }
        val ids = tasks.map { "${it.taskId}.jpg" }.toSet()
        dir.listFiles { f -> f.name.matches(Regex("\\d+\\.jpg")) && f.name !in ids }?.forEach { it.delete() }
        println("OK tasks=${lines.size} shots=$shots snapdir=${if (snapDir.isDirectory) "yes" else "no"}")
        halt(0)
    }

    /** [taskId] as it is on the screen now, into [out]; false: not showing, or this Android has no such call. */
    private fun picture(taskId: Int, out: java.io.File): Boolean = runCatching {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "activity_task") as IBinder
        val atm = Class.forName("android.app.IActivityTaskManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val take = atm.javaClass.methods.firstOrNull { it.name == "takeTaskSnapshot" } ?: return false
        val shot = take.invoke(atm, *take.parameterTypes.map { if (it == Int::class.javaPrimitiveType) taskId else false }.toTypedArray()) ?: return false
        val buffer = shot.javaClass.getMethod("getHardwareBuffer").invoke(shot) as? android.hardware.HardwareBuffer ?: return false
        val space = shot.javaClass.getMethod("getColorSpace").invoke(shot) as? android.graphics.ColorSpace
        val hard = android.graphics.Bitmap.wrapHardwareBuffer(buffer, space) ?: return false
        val soft = hard.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return false
        val small = android.graphics.Bitmap.createScaledBitmap(soft, soft.width / 2, soft.height / 2, true)
        val tmp = java.io.File(out.path + ".tmp")
        tmp.outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
        tmp.setReadable(true, false)
        buffer.close()
        tmp.renameTo(out)
    }.onFailure { System.err.println("picture $taskId: " + chain(it)) }.getOrDefault(false)

    /** `mem <pkgs>`: what each of these apps holds in memory, in MB, its native processes included (DroidDeck's games). */
    private fun mem(pkgs: Set<String>) {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity") as? IBinder ?: return fail("activity unavailable")
        val am = Class.forName("android.app.IActivityManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val uids = (am.javaClass.getMethod("getRunningAppProcesses").invoke(am) as? List<*>).orEmpty()
            .filterIsInstance<ActivityManager.RunningAppProcessInfo>()
            .flatMap { p -> p.pkgList.orEmpty().filter { it in pkgs }.map { it to p.uid } }.toMap()
        val kb = HashMap<Int, Long>()
        for (d in java.io.File("/proc").listFiles().orEmpty()) {
            if (!d.name[0].isDigit()) continue
            runCatching {
                val uid = java.io.File(d, "status").useLines { l -> l.first { it.startsWith("Uid:") } }.split('\t')[1].toInt()
                if (uid in uids.values) kb[uid] = (kb[uid] ?: 0L) +
                    java.io.File(d, "smaps_rollup").useLines { l -> l.first { it.startsWith("Pss:") } }.filter { it.isDigit() }.toLong()
            }   // a process that just ended
        }
        println("OK " + uids.filter { (kb[it.value] ?: 0L) > 0 }.map { "${it.key}=${kb[it.value]!! * 1024 / 1_000_000}" }.joinToString(" "))
        halt(0)
    }

    /**
     * `open <taskId> <display>`: that task as Recents opens it (startActivityFromRecents) — by its id, not its package: two
     * tasks of one app each open their own, and one listed but no longer running is restored. A display < 0: where it was.
     */
    private fun open(taskId: Int, display: Int) {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity_task") as? IBinder ?: return fail("activity_task unavailable")
        val atm = Class.forName("android.app.IActivityTaskManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val fromRecents = atm.javaClass.methods.firstOrNull { it.name == "startActivityFromRecents" && it.parameterTypes.size == 2 }
            ?: return fail("startActivityFromRecents not found; " + sig(atm, "Recents"))
        val opts = if (display >= 0) android.app.ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle() else null
        val res = fromRecents.invoke(atm, taskId, opts) as? Int ?: 0
        // ActivityManager.START_* : below 0 is a failure (no such task, …)
        if (res < 0) return fail("startActivityFromRecents($taskId) = $res")
        println("OK $res"); halt(0)
    }

    /**
     * `cancel`: ends the recents animation a swipe up started, as Android's own ways out of Recents do before going home. Left
     * running (its app closed under it), Recents' picture stays over the home that came to the front. None running: nothing.
     */
    private fun cancelGesture() {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity_task") as? IBinder ?: return fail("activity_task unavailable")
        val atm = Class.forName("android.app.IActivityTaskManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        if (!cancelRecents(atm)) return fail("cancelRecentsAnimation not found; " + sig(atm, "Recents"))
        println("OK"); halt(0)
    }

    /** False: no such call on this Android. */
    private fun cancelRecents(atm: Any): Boolean {
        val cancel = atm.javaClass.methods.firstOrNull { it.name == "cancelRecentsAnimation" && it.parameterTypes.size == 1 } ?: return false
        cancel.invoke(atm, false)   // false: the tasks stay in the order they are in now
        return true
    }

    /** `shot <taskId> <dir>`: the task's full picture (the reduced one if that is all there is) as [dir]/shot.jpg. */
    private fun shot(taskId: Int, dir: java.io.File) {
        val src = listOf("$taskId.jpg", "${taskId}_reduced.jpg").map { java.io.File(SNAPSHOTS, it) }.firstOrNull { it.canRead() }
            ?: return fail("no picture for task $taskId")
        val out = java.io.File(dir, "shot.jpg")
        src.copyTo(out, overwrite = true); out.setReadable(true, false)
        println("OK"); halt(0)
    }

    /**
     * `sweep <pkgs>`: what closing a task leaves behind (its card gone, its processes cached — with the native ones they
     * started: DroidDeck's Steam kept 1.9 GB and 4 threads of shader work). Android's own background kill, never a force-stop:
     * that one also cuts an app's notifications and alarms until it is opened again. Prints those that still had a process:
     * look again later ([RecentsSource.sweepAsync]).
     */
    private fun sweep(closed: Set<String>) {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity") as? IBinder ?: return fail("activity unavailable")
        val am = Class.forName("android.app.IActivityManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val kill = am.javaClass.methods.firstOrNull { it.name == "killBackgroundProcesses" && it.parameterTypes.size == 2 }
            ?: return fail("killBackgroundProcesses not found; " + sig(am, "kill"))
        val running = (am.javaClass.getMethod("getRunningAppProcesses").invoke(am) as? List<*>).orEmpty()
            .filterIsInstance<ActivityManager.RunningAppProcessInfo>()
        val open = recentTasks().mapNotNull { t -> t.baseActivity?.packageName ?: t.topActivity?.packageName ?: t.baseIntent?.component?.packageName }.toSet()
        val busy = running.filter { it.importance < ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE }.flatMap { it.pkgList.orEmpty().toList() }.toSet()
        val alive = running.flatMap { it.pkgList.orEmpty().toList() }.toSet()
        val killed = RecentsModel.sweepable(closed, open, busy) intersect alive
        for (p in killed) kill.invoke(am, p, 0)
        println("OK killed:[${killed.joinToString(" ")}] left:[${((closed - open) intersect alive).joinToString(" ")}]")
        halt(0)
    }

    private fun sig(obj: Any, needle: String): String =
        obj.javaClass.methods.filter { it.name.contains(needle) }.joinToString("; ") { m ->
            "${m.name}(${m.parameterTypes.joinToString(",") { it.simpleName }})"
        }

    private fun chain(t: Throwable): String {
        val sb = StringBuilder(); var c: Throwable? = t
        while (c != null) { sb.append(c.javaClass.name).append(": ").append(c.message).append(" | "); c = c.cause }
        return sb.toString()
    }

    private fun fail(reason: String) { println("ERR $reason"); halt(1) }

    private fun halt(code: Int) {
        System.out.flush(); System.err.flush(); Runtime.getRuntime().halt(code)
    }
}
