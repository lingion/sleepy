package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 北大选课页一格内多段安排的拆分：每段各自携带周次、节次和单双周，坏段不得沿用上一段。 */
class JwPekingArrangementTest {
    private fun parse(timing: String, status: String = "已选") = assertUndergradBImportRoutes(
        "<table class='datagrid'><tbody><tr>" + listOf("数学", "", "", "", "王师", "", "", timing, status, "", "").joinToString("") { "<td>$it</td>" } +
            "</tr></tbody></table>", "pku").occurrences()
    private fun math(room: String, weeks: Iterable<Int>, day: Int, nodes: IntRange) = meetings("数学", room, "王师", weeks, day, nodes)

    @Test fun eachBlockUsesOnlyItsOwnCoordinates() {
        assertEquals(expect(math("A", listOf(1, 3, 5), 1, 3..4), math("B", listOf(8), 3, 7..7), math("C", 2..4, 2, 5..6), math("C101", listOf(6), 7, 11..11)),
            parse("1~5周 周一3~4节(单) A<br>8周 没有时间 坏段<br>8周 周三7节 B<br>2~4周 周二5~6节 C<br>6周 周日11节(C101)"))
        assertEquals("来源没有上限", math("A", 400..401, 1, 31..32), parse("400~401周 周一31~32节 A"))
    }

    @Test fun invalidArrangementsAndUnselectedCoursesAreDropped() {
        for (timing in listOf("9~2周 周一1~2节 A", "1~8周 周一0节 A", "0~8周 周一1~2节 A", "1~8周 周一5~3节 A",
            "1~2,bad 周一1~2节 A", "1~2,0 周一1~2节 A", "1~2,9~3 周一1~2节 A", "1~2,2147483648 周一1~2节 A"))
            assertEquals(timing, emptyList<JwOccurrence>(), parse(timing))
        assertEquals(emptyList<JwOccurrence>(), parse("1~5周 周一3~4节 A", "未选"))
    }
}
