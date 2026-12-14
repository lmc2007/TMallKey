package com.fktm.app.telemetry

import com.fktm.app.water.WaterDeviceSortMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AppTelemetryTest {
    private val settings = object : TelemetryPreferences {
        override var enabled = true
        override var lastAppStartDate: String? = null
    }

    @Test fun launchDateSurvivesTelemetryRecreationAndResetsOnNextLocalDay() {
        var date = LocalDate.of(2026, 12, 31)
        val events = mutableListOf<String>()
        fun newTelemetry() = AppTelemetry(settings, today = { date }) { event, _ -> events += event }

        newTelemetry().appStarted()
        val restarted = newTelemetry()
        restarted.appStarted()
        assertEquals(listOf("app_started"), events)

        date = date.plusDays(1)
        restarted.appStarted()
        restarted.appStarted()
        assertEquals(listOf("app_started", "app_started"), events)
    }

    @Test fun disabledOrFailedLaunchDoesNotConsumeTheDay() {
        var attempts = 0
        val telemetry = AppTelemetry(settings) { _, _ ->
            attempts++
            if (attempts == 1) error("SDK unavailable")
        }

        settings.enabled = false
        telemetry.appStarted()
        assertEquals(0, attempts)
        settings.enabled = true
        telemetry.appStarted()
        telemetry.appStarted()
        telemetry.appStarted()
        assertEquals(2, attempts)
    }

    @Test fun repeatedStartsOnlySendOneLaunchWithoutLimitingOtherEvents() {
        val events = mutableListOf<String>()
        val telemetry = AppTelemetry(settings) { event, _ -> events += event }

        repeat(2) {
            telemetry.appStarted()
            telemetry.waterSortChanged(WaterDeviceSortMode.CUSTOM)
        }

        assertEquals(listOf("app_started", "water_sort_mode_changed", "water_sort_mode_changed"), events)
    }

    @Test fun eventsUseFixedNamesAndProperties() {
        val events = mutableListOf<Pair<String, Map<String, String>>>()
        val telemetry = AppTelemetry(settings) { event, properties -> events += event to properties }

        telemetry.appStarted()
        telemetry.waterUnlockResult(AppTelemetry.WaterUnlockResult.UNCONFIRMED)
        telemetry.waterDeviceAdded(AppTelemetry.AddMethod.QR, success = false)
        telemetry.waterSortChanged(WaterDeviceSortMode.CUSTOM)
        telemetry.doorUnlockResult(AppTelemetry.DoorMode.MV, AppTelemetry.DoorSource.SHORTCUT, success = true)

        assertEquals(
            listOf(
                "app_started" to emptyMap(),
                "water_unlock" to mapOf("result" to "unconfirmed"),
                "water_device_add" to mapOf("method" to "qr", "result" to "failed"),
                "water_sort_mode_changed" to mapOf("mode" to "custom"),
                "door_unlock" to mapOf("mode" to "mv", "source" to "shortcut", "result" to "command_sent"),
            ),
            events,
        )
    }

    @Test fun telemetryFailureDoesNotInterruptAppActions() {
        val telemetry = AppTelemetry(settings) { _, _ -> throw IllegalStateException("SDK unavailable") }
        telemetry.waterUnlockResult(AppTelemetry.WaterUnlockResult.SUCCESS)
    }

    @Test fun disablingTelemetryDropsAllEventsUntilReenabled() {
        val events = mutableListOf<String>()
        val telemetry = AppTelemetry(settings) { event, _ -> events += event }

        telemetry.appStarted()
        settings.enabled = false
        telemetry.appStarted()
        telemetry.waterUnlockResult(AppTelemetry.WaterUnlockResult.FAILED)
        telemetry.waterDeviceAdded(AppTelemetry.AddMethod.MANUAL, success = true)
        telemetry.waterSortChanged(WaterDeviceSortMode.RECENT)
        telemetry.doorUnlockResult(AppTelemetry.DoorMode.VOC, AppTelemetry.DoorSource.LIST, success = false)
        assertEquals(listOf("app_started"), events)

        settings.enabled = true
        telemetry.waterSortChanged(WaterDeviceSortMode.CUSTOM)
        assertEquals(listOf("app_started", "water_sort_mode_changed"), events)
    }
}
