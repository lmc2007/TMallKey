package com.fktm.app.widget

internal enum class WidgetAction(val intentAction: String) {
    DOOR("com.fktm.app.widget.OPEN_BOUND_DOOR"),
    WATER("com.fktm.app.widget.UNLOCK_BOUND_WATER");

    companion object {
        fun fromIntent(action: String?) = entries.firstOrNull { it.intentAction == action }
    }
}

internal data class WidgetBinding(
    val doorAddress: String?,
    val waterResNo: String?,
    val token: String,
    val doorLabel: String = "",
    val waterLabel: String = "",
) {
    fun authorizedTarget(action: WidgetAction, presentedToken: String?): String? {
        if (presentedToken != token) return null
        return when (action) {
            WidgetAction.DOOR -> doorAddress
            WidgetAction.WATER -> waterResNo
        }
    }
}

/** 仅在主线程使用。旧操作的延时清理不能覆盖下一次点击或新的绑定。 */
internal class WidgetFeedback {
    class Entry(val id: Int, val action: WidgetAction, val token: String, val text: String)
    private val entries = mutableMapOf<Pair<Int, WidgetAction>, Entry>()

    fun show(id: Int, action: WidgetAction, token: String, text: String): Entry =
        Entry(id, action, token, text).also { entries[id to action] = it }

    fun text(id: Int, action: WidgetAction, token: String): String? =
        entries[id to action]?.takeIf { it.token == token }?.text

    fun clear(entry: Entry): Boolean = entries.remove(entry.id to entry.action, entry)
}
