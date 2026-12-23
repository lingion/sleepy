package com.lingion.sleepy.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class NavIconMotionTest {
    @Test
    fun `only the newly selected item fires`() {
        val fired = listOf(false to false, true to true, true to false, false to true)
            .filter { (now, before) -> shouldActivate(selectedNow = now, wasSelected = before) }
        assertEquals(listOf(true to false), fired)
    }
}
