package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** JwUndergradBGridParser：sicnu、nuist、sit、sysu 四种带跨行单元格的网格。 */
class JwUndergradBGridParserTest {
    private fun parse(html: String, type: String) = assertUndergradBImportRoutes(html, type).occurrences()
    private fun cell(content: String = "", span: Int = 1) = "<td rowspan='$span'>$content</td>"

    private fun sicnu(rows: String) = "<table class='PintTableStyle'>$rows</table>"

    @Test fun sicnuReadsThreeTwoAndOneLineCoursesWithInheritedName() {
        val html = sicnu("<tr><td width='10'>1</td>" + cell("<span>数学**<br>王师<br>A(2-6周);英语*<br>李师[B(1-5周);赵师[C(7周)</span>", 2) + "</tr>")
        assertEquals(expect(
            meetings("数学", "A", "王师", listOf(2, 4, 6), 1, 1..2),
            meetings("英语", "B", "李师", listOf(1, 3, 5), 1, 1..2),
            meetings("英语", "C", "赵师", listOf(7), 1, 1..2),
        ), parse(html, "sicnu"))
    }

    @Test fun sicnuMaintainsColumnsAfterEmptyRowAndNewLongerSpan() {
        val html = sicnu("<tr><td colspan='8'>上午</td></tr>" +
            "<tr><td width='10'>1</td>" + cell("数学<br>王师<br>A(1-2周)", 2) + cell() + "</tr>" +
            "<tr><td width='10'>2</td>" + cell() + "</tr>" +
            "<tr><td width='10'>3</td>" + cell("物理<br>李师<br>B(4周)", 3) + cell() + "</tr>" +
            "<tr><td width='10'>4</td>" + cell("化学<br>赵师<br>C(6周)") + "</tr>")
        assertEquals(expect(
            meetings("数学", "A", "王师", 1..2, 1, 1..2),
            meetings("物理", "B", "李师", listOf(4), 1, 3..5),
            meetings("化学", "C", "赵师", listOf(6), 2, listOf(4)),
        ), parse(html, "sicnu"))
    }

    private fun nuist(content: String, label: String = "1～2", extra: String = "") =
        "<table id='TABLE1'><tr><td>时间</td><td>星期一</td><td>星期二</td></tr><tr><td>$label</td><td>$content</td><td></td></tr>$extra</table>"

    @Test fun nuistDecodesPackedNodesAndPrefersMetadataWeeks() {
        val html = nuist("数学◇王师(2-6)◇}A◇x◇}B◇2-6{1112节}双◆物理◇李师(1-3)◇}C◇x◇}◇1-3{910节}单◆英语◇周师(备注)◇}A◇周次(4-6)◇}◇4-6{节}")
        assertEquals(expect(
            meetings("数学", "B", "王师", listOf(2, 4, 6), 1, 11..12),
            meetings("物理", "C", "李师", listOf(1, 3), 1, 9..10),
            meetings("英语", "A", "周师", 4..6, 1, 1..2),
        ), parse(html, "nuist"))
    }

    /** 没有写明节次时按行推算：行标签带波浪号（半角或全角）表示一行两节，否则一行一节。 */
    @Test fun nuistRowLabelDecidesOneOrTwoPeriodsPerRow() {
        for ((marker, nodes) in listOf("~" to listOf(1..2, 3..4), "～" to listOf(1..2, 3..4), "" to listOf(1..1, 2..2))) {
            val html = nuist("数学◇王师(1-2)◇}A◇()◇}◇1-2{节}", "1${marker}2",
                "<tr><td>3${marker}4</td><td></td><td>物理◇李师()◇}B◇()◇}◇8-10{节}双</td></tr>")
            assertEquals("标记[$marker]", expect(
                meetings("数学", "A", "王师", 1..2, 1, nodes[0]),
                meetings("物理", "B", "李师", listOf(8, 10), 2, nodes[1]),
            ), parse(html, "nuist"))
        }
    }

    private fun sit(rows: String) = "<form><table><tr><th>头</th></tr><tr><th>头二</th></tr>$rows</table></form>"
    private fun sitEntry(name: String, week: String, room: String = "A", teacher: String = "王师") = "<div name='d1'>$name $week $room x $teacher</div>"

    @Test fun sitUsesLastBodyStarParityAndRowspanOccupancy() {
        val earlier = sit("<tr><td>1</td>" + cell(sitEntry("旧数据", "(1周")) + "</tr>")
        val html = sit("<tr><td>1</td>" + cell(sitEntry("数学", "(2-6周**"), 3) + cell(sitEntry("英语", "第1-5周*", "D")) + "</tr>" +
            "<tr><td>2</td>" + cell() + "</tr>" +
            "<tr><td>3</td>" + cell(sitEntry("物理", "(4周", "B", "李师")) + "</tr>" +
            "<tr><td>4</td>" + cell(sitEntry("化学", "(6周", "C", "赵师")) + "</tr>")
        assertEquals(expect(
            meetings("数学", "A", "王师", listOf(2, 4, 6), 1, 1..3),
            meetings("英语", "D", "王师", listOf(1, 3, 5), 2, listOf(1)),
            meetings("物理", "B", "李师", listOf(4), 2, listOf(3)),
            meetings("化学", "C", "赵师", listOf(6), 1, listOf(4)),
        ), parse("$earlier<body>$html", "sit"))
    }

    private fun sysu(first: String, second: String, rows: String) =
        "<table class='com-table class-schedule-table2'><tr><th class='th2'>节次</th><th colspan='2'>$first</th><th colspan='3'>$second</th></tr></table>" +
            "<table class='com-table class-schedule-table2'><tbody>$rows</tbody></table>"
    private fun sysuCell(name: String, colspan: Int, rowspan: Int = 1, weeks: String = "1-2每周") =
        "<td colspan='$colspan' rowspan='$rowspan'><span>$weeks</span><span>(001)$name</span><span>王/师</span><span>A/B</span></td>"
    private fun sysuMeetings(name: String, day: Int, nodes: IntRange, weeks: Iterable<Int> = 1..2) = meetings(name, "AB", "王师", weeks, day, nodes)

    @Test fun sysuColumnOrderFollowsTheHeader() {
        val row = "<tr><td class='td2-1'>1</td><td class='11111' colspan='1'></td>" + sysuCell("数学", 1, 2, "1-5单周") + sysuCell("英语", 3, 1, "2-8双周") + "</tr>"
        for ((first, second, days) in listOf(Triple("星期日", "星期一", 7 to 1), Triple("星期一", "星期日", 1 to 2))) {
            assertEquals(first, expect(sysuMeetings("数学", days.first, 1..2, listOf(1, 3, 5)), sysuMeetings("英语", days.second, 1..1, listOf(2, 4, 6, 8))),
                parse(sysu(first, second, row), "sysu"))
        }
    }

    @Test fun sysuSpansOccupyPhysicalColumnsAcrossRows() {
        val courses = sysu("星期一", "星期二", "<tr>" + sysuCell("数学", 2, 3) + sysuCell("物理", 1, 2) + sysuCell("英语", 2) + "</tr>" +
            "<tr>" + sysuCell("化学", 2) + "</tr>" +
            "<tr>" + sysuCell("地理", 1, 2) + sysuCell("历史", 2) + "</tr>" +
            "<tr>" + sysuCell("艺术", 2) + sysuCell("体育", 2) + "</tr>")
        assertEquals(expect(sysuMeetings("数学", 1, 1..3), sysuMeetings("物理", 2, 1..2), sysuMeetings("英语", 2, 1..1),
            sysuMeetings("化学", 2, 2..2), sysuMeetings("地理", 2, 3..4), sysuMeetings("历史", 2, 3..3),
            sysuMeetings("艺术", 1, 4..4), sysuMeetings("体育", 2, 4..4)), parse(courses, "sysu"))
        val emptySpan = sysu("星期一", "星期二", "<tr><td class='11111' colspan='2' rowspan='2'></td>" + sysuCell("英语", 3) + "</tr>" +
            "<tr>" + sysuCell("物理", 3) + "</tr>")
        assertEquals(expect(sysuMeetings("英语", 2, 1..1), sysuMeetings("物理", 2, 2..2)), parse(emptySpan, "sysu"))
    }

    @Test fun malformedArrangementsNeverBecomeCourses() {
        for ((type, html) in listOf(
            "sicnu" to sicnu("<tr>" + cell("王师[A(1-8周);数学<br>李师<br>B(9-2周)") + "</tr>"),
            "nuist" to nuist("数学◇王师(8-2)◇}A◇x◇}◇8-2{12节}", "1"),
            "sit" to sit("<tr><td>1</td>" + cell(sitEntry("数学", "(8-2周")) + "</tr>"),
            "sit" to "<form><input name='password'></form>",
            "sit" to sit("<tr><td>2147483647</td>" + cell(sitEntry("物理", "第1周"), 2) + "</tr>"),
            "sysu" to sysu("星期一", "星期日", "<tr>" + sysuCell("数学", 3) + "</tr>"),
        )) assertEquals("$type $html", emptyList<JwOccurrence>(), parse(html, type))
    }

    /** 来源没有给出周次或节次上限，解析器不自行截断。 */
    @Test fun positiveWeeksAndNodesHaveNoArtificialLimit() {
        val html = sit("<tr><td>31</td>" + cell(sitEntry("物理", "第400-401周"), 2) + "</tr>")
        assertEquals(meetings("物理", "A", "王师", 400..401, 1, 31..32), parse(html, "sit"))
        val last = sit("<tr><td>2147483647</td>" + cell(sitEntry("物理", "第1周")) + "</tr>")
        assertEquals(meetings("物理", "A", "王师", 1..1, 1, listOf(Int.MAX_VALUE)), parse(last, "sit"))
    }
}
