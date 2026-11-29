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
) {
    fun authorizedTarget(action: WidgetAction, presentedToken: String?): String? {
        if (presentedToken != token) return null
        return when (action) {
            WidgetAction.DOOR -> doorAddress
            WidgetAction.WATER -> waterResNo
        }
    }
}
