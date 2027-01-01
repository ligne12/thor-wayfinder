package app.wayfinder

/** iiSU fork: one app in the multitask carousel ([RecentsScreen]), as [RecentsTool]'s list mode reads it. */
data class RecentTask(val taskId: Int, val pkg: String, val display: Int, val lastActive: Long)

/** iiSU fork: the multitask's rules, pure so they are tested off the device. */
object RecentsModel {
    private val PKG = Regex("[A-Za-z0-9_.]+")

    /**
     * [RecentsTool]'s `tasks.txt`: `taskId \t package \t display \t lastActiveTime \t activityType` per line. Kept: the
     * standard tasks (type 1) and those whose type couldn't be read (-1); the home (2) and Recents itself (3) are not cards.
     */
    fun parse(lines: List<String>): List<RecentTask> = lines.mapNotNull { line ->
        val f = line.split('\t')
        if (f.size != 5 || !PKG.matches(f[1])) return@mapNotNull null
        val id = f[0].toIntOrNull(); val d = f[2].toIntOrNull(); val at = f[3].toLongOrNull(); val type = f[4].toIntOrNull()
        if (id == null || d == null || at == null || (type != 1 && type != -1)) null else RecentTask(id, f[1], d, at)
    }

    /** How long Recents' window may take to show its overview after its event (up to ~0.6 s seen on the Thor). */
    const val OPENING_MS = 1500L

    /**
     * Recents' window event comes while the swipe is still on its way; its overview shows a moment later. Still opening: the app
     * window in front ([top], null if unreadable) is the one that hosts Recents ([host]), for less than [OPENING_MS]. Anything
     * else in front: the swipe went home, or back to the app.
     */
    fun opening(top: String?, host: String, waitedMs: Long): Boolean = waitedMs < OPENING_MS && (top == null || top == host)

    /** A D-pad press the other way round ([last]: which way the last one came, and when) within this is the same press. */
    private const val SAME_PRESS_MS = 120L
    fun samePress(last: Pair<Boolean, Long>?, arrow: Boolean, now: Long): Boolean = last != null && last.first != arrow && now - last.second < SAME_PRESS_MS

    /** The carousel's order, Android's: the oldest on the left. */
    fun order(tasks: List<RecentTask>): List<RecentTask> = tasks.sortedWith(compareBy({ it.lastActive }, { it.taskId }))

    /** The card chosen first: the newest of the app left ([origin]), else the newest card; -1 with no card. */
    fun initial(ordered: List<RecentTask>, origin: String?): Int =
        ordered.indexOfLast { it.pkg == origin }.takeIf { it >= 0 } ?: ordered.lastIndex

    /** The card a finger brought to the middle ([centre]) of the row: the one whose own middle is closest. [row]: (task, start, width). */
    fun centred(row: List<Triple<Int, Int, Int>>, centre: Int): Int? =
        row.minByOrNull { (_, start, width) -> kotlin.math.abs(start + width / 2 - centre) }?.first

    /** The memory in use, in GB (10^9 bytes, as the Thor's 16). */
    class Ram(val used: Float, val total: Float) {
        val share: Float get() = if (total > 0) (used / total).coerceIn(0f, 1f) else 0f
        fun text(): String = String.format("%.1f of %.0f GB", used, total)
    }

    /** From /proc/meminfo: what is in use is what Android could not take back at once (MemAvailable), the same here, in the
     *  panel and in Details. Null: unreadable. */
    fun ram(meminfo: String): Ram? {
        fun kb(key: String) = Regex("^$key:\\s+(\\d+) kB", RegexOption.MULTILINE).find(meminfo)?.groupValues?.get(1)?.toLongOrNull()
        val total = kb("MemTotal") ?: return null
        val free = kb("MemAvailable") ?: return null
        return Ram((total - free).coerceAtLeast(0) * 1024 / 1e9f, total * 1024 / 1e9f)
    }

    /** Each app's memory in MB, from [RecentsTool]'s mem mode (`OK pkg=MB …`). */
    fun memory(out: String?): Map<String, Int> = if (out?.startsWith("OK") != true) emptyMap()
        else out.split(' ').drop(1).mapNotNull { f -> f.substringAfter('=', "").toIntOrNull()?.let { f.substringBefore('=') to it } }.toMap()

    fun sizeText(mb: Int): String = if (mb < 1000) "$mb MB" else String.format("%.1f GB", mb / 1000f)

    /** Said once the apps cleared are really gone: "DroidDeck closed · 2.9 GB freed". */
    fun cleared(names: List<String>, freedGb: Float): String =
        (names.singleOrNull() ?: "${names.size} apps") + " closed" +
            if (freedGb < 0.1f) "" else String.format(" · %.1f GB freed", freedGb)

    /** What "Clear all" keeps: the locked apps, every app seen on the other screen, and [always] (the homes, Wayfinder). */
    fun clearKeep(locked: Set<String>, otherScreenApps: Collection<String>, always: Set<String>): Set<String> =
        locked + always + otherScreenApps

    /**
     * Of the apps [seen] on the other screen, those that run there. One whose tasks are all on this screen ([here]) only puts a
     * window there (DroidDeck's panel under its game): kept as "the other screen's app", it could not be cleared. No task listed
     * for it: no proof, it stays.
     */
    fun runsElsewhere(seen: Collection<String>, tasks: List<RecentTask>, here: Int): List<String> =
        seen.filter { p -> tasks.filter { it.pkg == p }.let { own -> own.isEmpty() || own.any { it.display != here } } }

    /** The packages [RecentsTool] lists under [key] in its answer (`OK … | removed:[a b] kept:[c]`); none if it failed. */
    fun listed(out: String?, key: String): Set<String> {
        if (out?.startsWith("OK") != true) return emptySet()
        return Regex("$key:\\[([^\\]]*)]").find(out)?.groupValues?.get(1).orEmpty().split(' ').filter { PKG.matches(it) && '.' in it }.toSet()
    }

    /**
     * The [closed] apps whose leftover processes can go: not opened again ([open]: a task), nothing of theirs still at work
     * ([busy]: music, a download, DroidDeck ending its Steam session — it uploads the saves, ~8 s).
     */
    fun sweepable(closed: Set<String>, open: Set<String>, busy: Set<String>): Set<String> = closed - open - busy
}
