package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.JwSchoolApiCapture
import org.junit.Assert.assertEquals
import org.junit.Test

/** 上海工程技术大学学生课表 JSON，作息随教学楼分组变化。 */
class JwSuesParserTest {
    private fun activity(name: String, room: String, start: Int, end: Int, weeks: String = "[4]", firstTime: String = "8:15", credit: String = "2.5") =
        """{"courseName":"$name","room":"$room","weekday":2,"startUnit":$start,"endUnit":$end,"weekIndexes":$weeks,"teachers":["王师","李师"],"credits":$credit,"lessonCode":"001","lessonRemark":"实验","startTime":"$firstTime","endTime":"9:35"}"""
    private fun parse(activities: String) = assertUndergradBImportRoutes("""{"studentTableVm":{"activities":[$activities]}}""", "sues").occurrences()
    private fun want(name: String, room: String, weeks: Iterable<Int>, nodes: IntRange, start: String, end: String, credit: Float = 2.5f) =
        meetings(name, room, "王师,李师", weeks, 2, nodes, credit, "001实验", start, end)

    @Test fun readsPluralAndSingularTablesAndExplicitSparseWeeks() {
        val html = """{"studentTableVms":[{"activities":[${activity("数学", "A101多", 3, 5, "[1,3,9]")}]}],"studentTableVm":{"activities":[${activity("物理", "D101多", 3, 5, "[2,6]")}]}}"""
        assertEquals(expect(want("数学", "A101多", listOf(1, 3, 9), 3..5, "09:55", "12:00"), want("物理", "D101多", listOf(2, 6), 3..5, "10:15", "12:20")),
            assertUndergradBImportRoutes(html, "sues").occurrences())
    }

    @Test fun roomGroupDecidesTheClockAndSourceTimeIsTheFallback() {
        for ((room, start, end) in listOf(Triple("A101多", "10:40", "11:20"), Triple("J301多", "10:40", "11:20"),
            Triple("J303(中外教室）", "10:55", "11:35"), Triple("普通教室", "10:35", "11:15")))
            assertEquals(room, want("数学", room, listOf(4), 4..4, start, end), parse(activity("数学", room, 4, 4)))
        assertEquals("来源自带时间", want("英语", "A", listOf(6), 1..2, "08:15", "09:35"), parse(activity("英语", "A", 1, 2, "[6]")))
        assertEquals("来源时间非法时留空", want("英语", "A", listOf(6), 1..2, "", ""), parse(activity("英语", "A", 1, 2, "[6]", "25:00")))
        assertEquals("周次与节次没有人为上限", want("英语", "A", 400..401, 31..32, "08:15", "09:35"), parse(activity("英语", "A", 31, 32, "[400,401]")))
    }

    @Test fun invalidWeeksRejectTheActivityAndNegativeCreditIsUnknown() {
        for (weeks in listOf("[]", "[1,0]", "[1,2147483648]", "[1,\"bad\"]"))
            assertEquals(weeks, emptyList<JwOccurrence>(), parse(activity("数学", "A", 1, 2, weeks)))
        assertEquals(meetings("数学", "A", "王师", listOf(1), 1, listOf(1)), parse(
            """{"courseName":"数学","room":"A","weekday":1,"startUnit":1,"endUnit":1,"weekIndexes":[1],"teachers":["王师"],"lessonCode":null,"credits":-2}"""))
    }

    @Test fun captureScriptIsReachableFromImport() {
        assertEquals(JwSuesCaptureScript.script, JwSchoolApiCapture.scriptFor("sues"))
    }
}
