package com.fktm.app.widget

import org.junit.Assert.*
import org.junit.Test

class WidgetFeedbackTest {
    @Test fun olderResultCannotClearNewerStatusOrCrossBindings() {
        val ui = WidgetFeedback()
        val old = ui.show(1, WidgetAction.WATER, "a", "完成")
        val current = ui.show(1, WidgetAction.WATER, "a", "处理中")
        ui.show(1, WidgetAction.DOOR, "a", "成功")
        assertFalse(ui.clear(old))
        assertEquals("处理中", ui.text(1, WidgetAction.WATER, "a"))
        assertNull(ui.text(1, WidgetAction.WATER, "b"))
        assertNull(ui.text(2, WidgetAction.WATER, "a"))
        assertTrue(ui.clear(current))
        assertEquals("成功", ui.text(1, WidgetAction.DOOR, "a"))
    }
}
