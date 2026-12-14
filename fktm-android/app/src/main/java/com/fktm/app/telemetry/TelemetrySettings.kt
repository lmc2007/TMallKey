package com.fktm.app.telemetry

import android.content.Context

internal interface TelemetryPreferences {
    val enabled: Boolean
    var lastAppStartDate: String?
}

internal class TelemetrySettings(context: Context) : TelemetryPreferences {
    private val prefs = context.getSharedPreferences("fktm_telemetry", Context.MODE_PRIVATE)

    override var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    override var lastAppStartDate: String?
        get() = prefs.getString("last_app_start_date", null)
        set(value) = prefs.edit().putString("last_app_start_date", value).apply()
}
