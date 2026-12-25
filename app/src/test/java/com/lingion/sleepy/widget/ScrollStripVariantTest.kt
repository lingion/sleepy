package com.lingion.sleepy.widget

import com.lingion.sleepy.data.entity.CourseEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 强制滚动的条带长图与壳图必须按同一变体选列。 */
class ScrollStripVariantTest {
    private val monday = LocalDate.of(2026, 11, 2)
    private val data = WeekData(
        days = (1..7).map { dow ->
            DayData(
                date = monday.plusDays(dow - 1L),
                dayOfWeek = dow,
                courses = emptyList<CourseEntity>(),
                timeJson = "",
                isGrey = false
            )
        },
        hasTable = true,
        isDark = false,
        themeKey = ""
    )

    private fun columns(variant: WidgetVariant, wDp: Int) =
        ScrollStripService.StripFactory.stripHeightData(data, variant, wDp, emptySet(), 3).days.size

    @Test
    fun `small narrow strip uses the three day window of the shell`() {
        assertEquals(3, columns(WidgetVariant.SMALL, 110))
    }

    @Test
    fun `regular or enlarged strips keep the whole week`() {
        assertEquals(7, columns(WidgetVariant.REGULAR, 110))
        assertEquals(7, columns(WidgetVariant.SMALL, 150))
    }
}
