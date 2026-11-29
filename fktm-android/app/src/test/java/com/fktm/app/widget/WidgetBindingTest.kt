package com.fktm.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetBindingTest {
    private val duo = WidgetBinding("AA:BB:CC:DD:EE:01", "899001", "bound-token")

    @Test fun `each action resolves its own saved target`() {
        assertEquals("AA:BB:CC:DD:EE:01", duo.authorizedTarget(WidgetAction.DOOR, "bound-token"))
        assertEquals("899001", duo.authorizedTarget(WidgetAction.WATER, "bound-token"))
    }

    @Test fun `untrusted or outdated clicks never select a target`() {
        assertNull(duo.authorizedTarget(WidgetAction.DOOR, null))
        assertNull(duo.authorizedTarget(WidgetAction.DOOR, "other-widget-token"))
        assertNull(duo.copy(token = "new-binding-token").authorizedTarget(WidgetAction.WATER, "bound-token"))
    }

    @Test fun `a missing binding never falls back to another device`() {
        assertNull(duo.copy(doorAddress = null).authorizedTarget(WidgetAction.DOOR, "bound-token"))
        assertNull(duo.copy(waterResNo = null).authorizedTarget(WidgetAction.WATER, "bound-token"))
    }
}
