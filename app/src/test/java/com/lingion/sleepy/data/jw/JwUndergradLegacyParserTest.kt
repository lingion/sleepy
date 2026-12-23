package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 位置式旧页面：JwUndergradLegacyParser（jnu、swust、bjtu 旧版），以及同批接入的 bjtu 新版与 scau 分支。 */
class JwUndergradLegacyParserTest {
    private fun parse(type: String, source: String) = JwParserRegistry.parserFor(type, source).generateCourseList()

    @Test fun jnuUsesSecondDocumentAndMergesOnlyIdenticalAdjacentCells() {
        val course = "课程：离散数学(理论) 从第2至10 双周 理科楼201"
        val ignored = "<html><body><div id=\"oReportCell\"><table class=\"a8\"><tr><td>无效旧页</td></tr></table></div></body></html>"
        val headers = "<tr><td>表头</td></tr>".repeat(3)
        val rows = "<tr><td>星期一</td><td><div>$course</div></td><td><div>$course</div></td><td></td><td><div>$course</div></td></tr>" +
            "<tr><td>星期二</td><td><div>课程：物理(理论) 实验楼301 尾注</div></td></tr>" +
            "<tr><td></td></tr>".repeat(5)
        val source = ignored + "<html><body><div id=\"oReportCell\"><table class=\"a8\">$headers$rows</table></div></body></html>"
        assertEquals(
            listOf(
                JwCourse("离散数学", "理科楼201", "", 1, 1, 2, 2, 10, 2),
                JwCourse("离散数学", "理科楼201", "", 1, 4, 4, 2, 10, 2),
                JwCourse("物理", "实验楼301", "", 2, 1, 1, 1, 18),
            ),
            assertUndergradBImportRoutes(source, "jnu"),
        )
    }

    /** 单个片段或单个完整文档可读；第二份文档没有课表或文档数含糊时，不退回旧文档。 */
    @Test fun jnuReadsSingleDocumentButNeverGuessesBetweenDocuments() {
        val fragment = jnuDocument("课程：离散数学(理论) 从第2至10 双周 A")
        val page = "<html><body>$fragment</body></html>"
        val expected = listOf(JwCourse("离散数学", "A", "", 1, 1, 1, 2, 10, 2))
        for (source in listOf(fragment, page)) assertEquals(expected, assertUndergradBImportRoutes(source, "jnu"))
        for (source in listOf(page + "<html><body>请重新登录</body></html>", page + page + page)) {
            assertEquals(emptyList<JwCourse>(), parse("jnu", source))
        }
    }

    @Test fun jnuRejectsMalformedWeeksAndMetadataCells() {
        assertEquals(listOf(JwCourse("数学", "A101", "", 1, 1, 1, 2, 10)), parse("jnu", jnuDocument("课程：数学(理论) 从第2至10 A101 尾注")))
        for (text in listOf(
            "课程：数学(理论) 从第10至2 A 尾注",
            "课程：数学(理论) 从第0至8 A 尾注",
            "课程：数学(理论) 从第1至367 A 尾注",
            "课程：数学(理论) 从第999999999999999999至8 A 尾注",
            "课程：数学(理论) 从第未知至8 A 尾注",
            "教室开放时间(理论) A 尾注",
        )) assertEquals(text, emptyList<JwCourse>(), parse("jnu", jnuDocument(text)))
        assertEquals(emptyList<JwCourse>(), parse("jnu", "<div id='oReportCell'><table class='a8'><tr><td>课程：数学(理论)</td></tr></table></div>"))
    }

    @Test fun swustUsesLastSevenColumnsAndOneBasedPeriods() {
        val source = """<table class="UICourseTable"><tbody><tr><td>时段</td><td></td><td></td><td></td><td></td><td></td><td></td><td><div class="lecture"><span class="course">离散数学</span><span class="place">理科楼201</span><span class="week">1-8(周)</span></div></td></tr></tbody></table>"""
        assertEquals(
            listOf(JwCourse("离散数学", "理科楼201", "", 7, 1, 1, 1, 8)),
            assertUndergradBImportRoutes(source, "swust"),
        )
    }

    @Test fun swustDoesNotInventTeacherOrAcceptInvalidWeeks() {
        fun source(weeks: String, name: String = "离散数学") = "<table class='UICourseTable'><tbody><tr>" +
            "<td><div class='lecture'><span class='course'>$name</span><span class='place'>A</span><span class='week'>$weeks</span></div></td>" +
            "<td></td>".repeat(6) + "</tr></tbody></table>"
        assertEquals(listOf(JwCourse("离散数学", "A", "", 1, 1, 1, 1, 8)), parse("swust", source("1-8(周)")))
        for (weeks in listOf("8-1(周)", "0-8(周)", "1-367(周)", "未知", "1-3-9(周)", "999999999999999999-8(周)")) {
            assertEquals(weeks, emptyList<JwCourse>(), parse("swust", source(weeks)))
        }
        assertEquals(emptyList<JwCourse>(), parse("swust", source("1-8(周)", "")))
        assertEquals(emptyList<JwCourse>(), parse("swust", "<table class='UICourseTable'><tbody><tr><td>不完整的一列</td></tr></tbody></table>"))
    }

    @Test fun bjtuKeepsTeachersInBothGroupingAndPartIdentity() {
        val header = "<tr><th>节次</th>" + listOf("一", "二", "三", "四", "五", "六", "日").joinToString("") { "<th>星期$it</th>" } + "</tr>"
        val first = "<tr><td>第1节</td><td><div><span>离散数学</span><div>第1-8周 <i>王老师</i></div><div>第1-8周 <i>李老师</i></div><span class=\"text-muted\">A</span></div></td>" + "<td></td>".repeat(6) + "</tr>"
        val second = "<tr><td>第2节</td><td><div><span>离散数学</span><div>第1-8周 <i>陈老师</i></div><span class=\"text-muted\">A</span></div></td>" + "<td></td>".repeat(6) + "</tr>"
        assertEquals(
            listOf(
                JwCourse("离散数学", "A", "王老师", 1, 1, 1, 1, 8),
                JwCourse("离散数学", "A", "李老师", 1, 1, 1, 1, 8),
                JwCourse("离散数学", "A", "陈老师", 1, 2, 2, 1, 8),
            ),
            parse("bjtu", "<table>$header$first$second</table>"),
        )
    }

    @Test fun bjtuReadsPinnedLegacyTextWithoutRequiringModernDayHeaders() {
        val source = """<table class="table table-bordered"><tr><th>课表</th></tr><tr><td>第一节</td><td>ABCDEFG [01] 离散数学 [1] 第01-08周 王老师 AB123</td><td></td><td></td><td></td><td></td><td></td><td></td></tr></table>"""
        assertEquals(
            listOf(JwCourse("离散数学", "AB123", "王老师", 1, 1, 1, 1, 8)),
            assertUndergradBImportRoutes(source, "bjtu"),
        )
    }

    /** 空行和空格仍占据自己的节次与星期；超过资源上限的行丢弃，之前的正确行保留。 */
    @Test fun blankCellsKeepCoordinatesUpToTheResourceLimit() {
        val cases = listOf(
            Triple("jnu", jnu(jnuCell("低节课", "L") + "<td></td>".repeat(364) + jnuCell("边界课", "A").repeat(2)),
                listOf(JwCourse("低节课", "L", "", 1, 1, 1, 2, 10, 2), JwCourse("边界课", "A", "", 1, 366, 366, 2, 10, 2))),
            Triple("jnu", jnu("<td></td>".repeat(30) + jnuCell("离散数学", "A").repeat(2) + jnuCell("离散数学", "B")),
                listOf(JwCourse("离散数学", "A", "", 1, 31, 32, 2, 10, 2), JwCourse("离散数学", "B", "", 1, 33, 33, 2, 10, 2))),
            Triple("swust", swust(swustRow().repeat(365) + swustRow(2, "边界课", "A").repeat(2)),
                listOf(JwCourse("边界课", "A", "", 2, 366, 366, 1, 8))),
            Triple("bjtu", bjtu(bjtuRow(1, "正确") + bjtuRow().repeat(364) + bjtuRow(7, "边界课") + bjtuRow(1, "过界")),
                listOf(JwCourse("正确", "AB123", "王老师", 1, 1, 1, 1, 8), JwCourse("边界课", "AB123", "王老师", 7, 366, 366, 1, 8))),
        )
        for ((type, source, expected) in cases) assertEquals(type, expected, JwUndergradLegacyParser(source, type).generateCourseList())
    }

    /** 节次连写（910节、1112节）按各单元格自己的文字读取，不沿用前一格。 */
    @Test fun scauReadsPackedSectionsFromEachCellOnly() {
        val source = """<table border="1"><tr><th>课表</th></tr><tr><td valign="top">离散数学<br>(910节)(双)<br>王老师<br>理科楼201<br>2-10周</td><td valign="top">英语<br>(1112节)<br>李老师<br>B<br>2-10周</td><td valign="top">物理<br>(12节)<br>陈老师<br>C<br>1-8周</td></tr></table>"""
        assertEquals(listOf(
            JwCourse("离散数学", "理科楼201", "王老师", 1, 9, 10, 2, 10, 2),
            JwCourse("英语", "B", "李老师", 2, 11, 12, 2, 10),
            JwCourse("物理", "C", "陈老师", 3, 1, 2, 1, 8),
        ), assertUndergradBImportRoutes(source, "scau"))
    }

    private fun jnuDocument(text: String): String = "<div id='oReportCell'><table class='a8'>" +
        "<tr><td>表头</td></tr>".repeat(3) + "<tr><td>星期一</td><td><div>$text</div></td></tr>" +
        "<tr><td></td></tr>".repeat(6) + "</table></div>"

    private fun jnu(cells: String) = "<div id='oReportCell'><table class='a8'>" +
        "<tr><td>表头</td></tr>".repeat(3) + "<tr><td>星期一</td>$cells</tr>" +
        "<tr><td></td></tr>".repeat(6) + "</table></div>"

    private fun jnuCell(name: String, room: String) = "<td><div>课程：$name(理论) 从第2至10 双周 $room</div></td>"
    private fun swust(rows: String) = "<table class='UICourseTable'><tbody>$rows</tbody></table>"
    private fun swustRow(day: Int = 0, name: String = "", room: String = "") =
        (1..7).joinToString("", "<tr><td>时段</td>", "</tr>") { column ->
            if (day == column) "<td><div class='lecture'><span class='course'>$name</span>" +
                "<span class='place'>$room</span><span class='week'>1-8(周)</span></div></td>" else "<td></td>"
        }

    private fun bjtu(rows: String) = "<table class='table table-bordered'><tr><th>课表</th></tr>$rows</table>"
    private fun bjtuRow(day: Int = 0, name: String = "") = (1..7).joinToString("", "<tr><td>节次</td>", "</tr>") {
        if (it == day) "<td>ABCDEFG [01] $name [1] 第01-08周 王老师 AB123</td>" else "<td></td>"
    }
}
