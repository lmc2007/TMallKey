package com.fktm.app.telemetry

import com.aptabase.Aptabase
import com.fktm.app.FktmApp
import com.fktm.app.water.WaterDeviceSortMode
import java.time.LocalDate

/** The event schema accepts only fixed values, so device and account data stay in app code. */
internal class AppTelemetry(
    private val settings: TelemetryPreferences,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val send: (String, Map<String, String>) -> Unit,
) {
    enum class WaterUnlockResult { SUCCESS, FAILED, UNCONFIRMED }
    enum class AddMethod { QR, MANUAL }
    enum class DoorMode { VOC, MV }
    enum class DoorSource { LIST, SHORTCUT }

    @Synchronized
    fun appStarted() = whenEnabled {
        val date = today().toString()
        if (settings.lastAppStartDate == date) return@whenEnabled
        send("app_started", emptyMap())
        settings.lastAppStartDate = date
    }

    fun waterUnlockResult(result: WaterUnlockResult) = track("water_unlock", "result" to result.name.lowercase())

    fun waterDeviceAdded(method: AddMethod, success: Boolean) = track(
        "water_device_add",
        "method" to method.name.lowercase(),
        "result" to if (success) "success" else "failed",
    )

    fun waterSortChanged(mode: WaterDeviceSortMode) = track(
        "water_sort_mode_changed",
        "mode" to mode.name.lowercase(),
    )

    fun doorUnlockResult(mode: DoorMode, source: DoorSource, success: Boolean) {
        val result = when {
            !success -> "failed"
            mode == DoorMode.MV -> "command_sent"
            else -> "success"
        }
        track("door_unlock", "mode" to mode.name.lowercase(), "source" to source.name.lowercase(), "result" to result)
    }

    private fun track(event: String, vararg properties: Pair<String, String>) = whenEnabled {
        send(event, properties.toMap())
    }

    private inline fun whenEnabled(action: () -> Unit) {
        try {
            if (settings.enabled) action()
        } catch (_: Exception) {
            // A telemetry failure must not interrupt an app action.
        }
    }

    companion object {
        val instance by lazy {
            AppTelemetry(FktmApp.instance.telemetrySettings) { event, properties ->
                Aptabase.instance.trackEvent(event, properties)
            }
        }
    }
}
