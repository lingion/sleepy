package com.lingion.sleepy.widget

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 读屏描述只能是给人听的文字。 */
class WidgetDescriptionContractTest {
    private fun source(name: String): String {
        val path = "src/main/java/com/lingion/sleepy/widget/$name"
        return listOf(File(path), File("app/$path")).first { it.isFile }.readText()
    }

    @Test
    fun `description lists the label and each course once`() {
        assertEquals("今日课程, 高数, 物理", WidgetDescription.compose("今日课程", listOf("高数", "物理", "高数")))
    }

    @Test
    fun `no debug strings are used as content descriptions`() {
        val today = source("TodayWidget.kt")
        val strips = source("ScrollStripService.kt")
        listOf("capsule hidden=", "spacerL w=", "40x28dp w=", "\"static ").forEach {
            assertFalse(it, today.contains(it))
        }
        assertFalse(strips.contains("\"whole "))
    }
}
