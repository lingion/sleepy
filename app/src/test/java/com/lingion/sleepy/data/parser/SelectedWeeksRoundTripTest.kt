package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** 类型 3 显式周集合: 原生格式 / JSON 往返与 inWeek 语义; 无集合时沿用区间。 */
class SelectedWeeksRoundTripTest {

    private fun course(startWeek: Int, endWeek: Int, selected: String) = CourseEntity(
        id = 0, groupId = "g", tableId = 1, courseName = "高数", day = 2,
        startNode = 1, step = 2, startWeek = startWeek, endWeek = endWeek,
        type = 3, color = "#FF6750A4", selectedWeeks = selected,
    )

    @Test fun parse_explicitSet_token() {
        assertEquals(
            SleepyNativeFormat.WeekSpec(3, 9, 3, setOf(3, 5, 7, 8, 9)),
            SleepyNativeFormat.parseWeekSpec("3,5,7-9定")
        )
    }

    @Test fun token_writesRunsWithDing() {
        assertEquals("3,5,7-9定", SleepyNativeFormat.weekSpecToToken(3, 9, 3, setOf(3, 5, 7, 8, 9)))
    }

    @Test fun token_preservesExplicitConsecutiveWeeks() {
        val token = SleepyNativeFormat.weekSpecToToken(3, 5, 3, setOf(3, 4, 5))

        assertEquals("3,4,5定", token)
        assertEquals(setOf(3, 4, 5), SleepyNativeFormat.parseWeekSpec(token)?.selected)
    }

    @Test fun token_usesSelectedSingleWeekInsteadOfStaleBounds() {
        assertEquals("5定", SleepyNativeFormat.weekSpecToToken(1, 16, 3, setOf(5)))
    }

    @Test fun legacyRange_withoutSet_unchanged() {
        assertEquals("3-4定", SleepyNativeFormat.weekSpecToToken(3, 4, 3, null))
        assertEquals(SleepyNativeFormat.WeekSpec(3, 4, 3, null), SleepyNativeFormat.parseWeekSpec("3-4定"))
    }

    @Test fun inWeek_honorsExplicitSet() {
        assertEquals(listOf(3, 5, 7, 8, 9), (3..9).filter(course(3, 9, "3,5,7,8,9")::inWeek))
    }

    @Test fun inWeek_emptySet_fallsBackToRange() {
        assertEquals((3..9).toList(), (3..9).filter(course(3, 9, "")::inWeek))
    }

    @Test fun inWeek_emptyEffectiveSet_fallsBackToRange() {
        assertEquals((3..9).toList(), (3..9).filter(course(3, 9, "1,2")::inWeek))
    }

    @Test fun nativeRoundTrip_preservesSet() {
        val text = SleepyNativeExporter.exportFile("T", "2026-03-02", 20, 12, "", listOf(course(3, 9, "3,5,7,8,9")))
        assertEquals(true, text.contains("3,5,7-9定"))
        val back = ScheduleParser.parse(text, 1L).getOrThrow().courses.single()
        assertEquals("3,5,7,8,9", back.selectedWeeks)
        assertEquals(listOf(3, 5, 7, 8, 9), (3..9).filter(back::inWeek))
    }

    @Test fun jsonRoundTrip_preservesSet() {
        val table = TimeTableEntity(
            id = 1, name = "T", startDate = "2026-03-02", maxWeek = 20,
            timeJson = "", color = "#FF6750A4", createdAt = 0L
        )
        val json = ScheduleExporter.exportWakeUpJson(table, listOf(course(3, 9, "3,5,7,8,9")))
        val back = ScheduleParser.parse(json, 1L).getOrThrow().courses.single()
        assertEquals("3,5,7,8,9", back.selectedWeeks)
    }
}
