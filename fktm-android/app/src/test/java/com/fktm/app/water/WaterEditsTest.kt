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
}
