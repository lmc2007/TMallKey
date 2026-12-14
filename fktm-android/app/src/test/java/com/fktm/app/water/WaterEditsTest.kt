package com.fktm.app.water

import org.junit.Assert.*
import org.junit.Test

class WaterEditsTest {
    private fun device(id: String) = WaterDevices.Saved(id, id, id, "", 0)
    @Test fun applyEditsUsesFreshDeviceDataAndPreservesUnrelatedAdditions() {
        val current = listOf(device("a"), device("b").copy(lastUsedAt = 42), device("new"))
        val edited = WaterDeviceOrder.applyEdits(current, setOf("a", "b"), listOf(device("b"), device("missing")))
        assertEquals(current.drop(1), edited)
        assertEquals(emptyList<WaterDevices.Saved>(), WaterDeviceOrder.applyEdits(current, current.map { it.resNo }.toSet(), emptyList()))
    }

    @Test fun editsChangeOnlyTheAliasAndCanRestoreDefaultName() {
        val device = device("a").copy(lastUsedAt = 42, name = "原名称")
        val named = WaterDeviceOrder.applyEdits(listOf(device), setOf("a"), listOf(device.copy(alias = "  一楼  "))).single()
        assertEquals(device.copy(alias = "一楼"), named)
        assertEquals("一楼", named.displayName)
        assertEquals("原名称", named.copy(alias = "").displayName)
    }
}
