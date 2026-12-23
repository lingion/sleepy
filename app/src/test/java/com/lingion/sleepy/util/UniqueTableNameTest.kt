package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniqueTableNameTest {
    private val tables = listOf("春季课表", "考试周", "作息表2")
    private val periods = listOf("默认作息", "作息表")

    @Test fun nameIsUniqueAcrossBothKindsExceptForTheEditedRow() {
        for ((name, taken) in mapOf("春季课表" to true, "默认作息" to true, "全新名字" to false, "" to false))
            assertEquals(name, taken, TimeTableUtils.isTableNameTaken(name, tables, periods))
        fun editing(courseNames: List<String>, id: Long) = TimeTableUtils.isTableNameTaken("春季课表", courseNames, periods,
            excludeCourseTableId = id, courseTableNamesById = mapOf(7L to "春季课表", 99L to "别的表"))
        assertFalse(editing(tables, 7))
        assertTrue("只排除自己，不排除同名的另一行", editing(tables + "春季课表", 7))
        assertTrue(editing(tables, 99))
        fun editingPeriod(id: Long) = TimeTableUtils.isTableNameTaken("作息表", tables, periods,
            excludePeriodTableId = id, periodTableNamesById = mapOf(3L to "作息表", 4L to "默认作息"))
        assertFalse(editingPeriod(3))
        assertTrue(editingPeriod(4))
    }

    @Test fun suggestionUsesTheFirstFreeNumber() {
        fun suggest(base: String, names: List<String> = tables, fallback: String = "") =
            TimeTableUtils.suggestUniqueName(base, names, periods, fallback)
        assertEquals("新表", suggest("新表"))
        assertEquals("默认作息2", suggest("默认作息"))
        assertEquals("作息表3", suggest("作息表"))
        assertEquals("带括号的旧编号也算占用", "作息表3", suggest("作息表", listOf("作息表(2)")))
        assertEquals("空名用默认名", "作息表2", suggest("", emptyList(), "作息表"))
    }
}
