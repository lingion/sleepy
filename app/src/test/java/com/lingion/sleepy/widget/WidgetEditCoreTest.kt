package com.lingion.sleepy.widget

import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for [WidgetEditCore]. Mirrors the [WidgetBindingCoreTest]
 * pattern: shape and behavior are pinned without Android or Robolectric.
 * The Android [WidgetEditViewModel] facade is a thin wrapper that delegates
 * all non-trivial logic to this core.
 */
class WidgetEditCoreTest {

    private fun table(
        id: Long,
        name: String = "T$id",
        isDefault: Boolean = false
    ) = TimeTableEntity(
        id = id,
        name = name,
        startDate = "2026-09-01",
        isDefault = isDefault
    )

    // ---- filterAvailableTables ----

    @Test
    fun `filterAvailableTables returns empty when input is empty`() {
        val result = WidgetEditCore.filterAvailableTables(emptyList()) { 0 }
        assertTrue(result.isEmpty())
    }

    @Test
    fun `filterAvailableTables drops tables with zero courses`() {
        val a = table(1)
        val b = table(2)
        val c = table(3)
        val counts = mapOf(1L to 0, 2L to 5, 3L to 0)
        val result =
            WidgetEditCore.filterAvailableTables(listOf(a, b, c)) { counts[it] ?: 0 }
        assertEquals(listOf(2L), result.map { it.id })
    }

    @Test
    fun `filterAvailableTables keeps all when every table has courses`() {
        val a = table(1)
        val b = table(2)
        val counts = mapOf(1L to 3, 2L to 7)
        val result =
            WidgetEditCore.filterAvailableTables(listOf(a, b)) { counts[it] ?: 0 }
        assertEquals(listOf(1L, 2L), result.map { it.id })
    }

    @Test
    fun `filterAvailableTables preserves input order`() {
        val a = table(1)
        val b = table(2)
        val c = table(3)
        // counts equal so the result must reflect input order, not count order
        val counts = mapOf(1L to 5, 2L to 5, 3L to 5)
        val result =
            WidgetEditCore.filterAvailableTables(listOf(c, a, b)) { counts[it] ?: 0 }
        assertEquals(listOf(3L, 1L, 2L), result.map { it.id })
    }

    @Test
    fun `filterAvailableTables invokes countCourses once per table`() {
        val a = table(1)
        val b = table(2)
        var calls = 0
        WidgetEditCore.filterAvailableTables(listOf(a, b)) {
            calls++
            1
        }
        assertEquals(2, calls)
    }

    @Test
    fun `displayBinding distinguishes explicit IDs from follow-default values`() {
        for (raw in listOf(null, 0L, -3L)) assertNull(WidgetEditCore.displayBinding(raw))
        assertEquals(7L, WidgetEditCore.displayBinding(7L))
    }
}
