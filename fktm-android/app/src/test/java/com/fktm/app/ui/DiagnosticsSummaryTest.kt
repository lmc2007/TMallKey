package com.fktm.app.ui

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsSummaryTest {
    @Test fun includesOnlyCoarseFeaturesAndExcludesIdentifiersAndSecrets() {
        val report = diagnosticsSummary("2.1.14", 36, true, false, true)
        assertTrue(report.contains("2.1.14"))
        assertTrue(report.contains("Android API：36"))
        assertTrue(report.contains("相机权限：已授予"))
        assertTrue(report.contains("通知权限：未授予"))
        listOf("AA:BB:CC", "activationKey", "accountId", "cookie", "899001", "水机地址").forEach {
            assertFalse(report.contains(it, ignoreCase = true))
        }
    }
}
