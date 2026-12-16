package app.wayfinder

/** iiSU fork: a notification's button the center shows — one without a written reply; [index] in its `notification.actions`. */
data class NotifAction(val title: String, val index: Int)

/** iiSU fork: a notification as the center shows it ([NotificationsListener] reads it from Android). */
data class NotifItem(val key: String, val pkg: String, val postTime: Long, val title: String?, val text: String?, val clearable: Boolean,
                     val group: String?, val summary: Boolean, val actions: List<NotifAction>)

/** iiSU fork: the notification center's rules, pure so they are tested off the device. */
object NotificationModel {
    /** A finger that went down in the top strip: a pull opens the center — down at least [minPx], more down than sideways. */
    fun pullDown(dy: Float, dx: Float, minPx: Float): Boolean = dy >= minPx && dy > kotlin.math.abs(dx)

    /** The cards: a group's summary only when none of its notifications is there (as Android's shade) and it says something, the
     *  newest first. */
    fun visible(items: List<NotifItem>): List<NotifItem> {
        val withChildren = items.filter { !it.summary && it.group != null }.mapNotNull { it.group }.toSet()
        return items.filterNot { it.summary && (it.group in withChildren || it.title == null && it.text == null && it.actions.isEmpty()) }.sortedByDescending { it.postTime }
    }

    /** What says something, then what only says that an app runs (ongoing, nothing to press on it: shown folded, after the rest).
     *  Wayfinder's own such note ([own]) is left out: its center is open. */
    fun split(items: List<NotifItem>, own: String): Pair<List<NotifItem>, List<NotifItem>> {
        val (running, news) = items.partition { !it.clearable && it.actions.isEmpty() }
        return news to running.filterNot { it.pkg == own }
    }

    /** The card the controller goes to as [key]'s is cleared: the one that takes its place, else the one before. */
    fun after(items: List<NotifItem>, key: String): String? {
        val i = items.indexOfFirst { it.key == key }
        return if (i < 0) null else (items.getOrNull(i + 1) ?: items.getOrNull(i - 1))?.key
    }

    /** The card's title; null when it is only the app's name again. */
    fun title(title: String?, app: String): String? = title?.takeUnless { it.trim().equals(app.trim(), ignoreCase = true) }

    /** A notification posted (or updated): it replaces the one with its key in place, else it is added. */
    fun upsert(items: List<NotifItem>, item: NotifItem): List<NotifItem> =
        if (items.any { it.key == item.key }) items.map { if (it.key == item.key) item else it } else items + item

    /** A notification removed: the list without it. */
    fun remove(items: List<NotifItem>, key: String): List<NotifItem> =
        if (items.none { it.key == key }) items else items.filterNot { it.key == key }

    /** "Clear notifications" has something to clear (ongoing ones stay). */
    fun anyClearable(items: List<NotifItem>): Boolean = items.any { it.clearable }
}
