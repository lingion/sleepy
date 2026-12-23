package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** JwUndergradSchoolParser：hniu、sustech、uic、cityu、stu、nfu 六校页面。 */
class JwUndergradSchoolParserTest {
    @Test fun everySchoolFormKeepsAllFieldsThroughImport() {
        val cases = listOf(
            Triple("hniu", """<table bordercolordark="#FFFFFF"><tbody><tr><td align="center">时间</td><td valign="top">离散数学<br>王老师 [1-4,6周][3-4节]<br>理科楼201</td></tr></tbody></table>""",
                listOf(
                JwCourse("离散数学", "理科楼201", "王老师", 1, 3, 4, 1, 4),
                JwCourse("离散数学", "理科楼201", "王老师", 1, 3, 4, 6, 6))),
            Triple("sustech", """[{"KCWZSM":null,"RWH":null,"FILEURL":null,"SKSJ":"离散数学[王老师][教学班-01][1-8单周,10-12双周][理科楼201][第3-4节]","XB":null,"SKSJ_EN":null,"KEY":"xq7_jc1"},{"KCWZSM":null,"RWH":null,"FILEURL":null,"SKSJ":"备注","XB":null,"SKSJ_EN":null,"KEY":"bz"}]""",
                listOf(
                JwCourse("离散数学", "理科楼201", "王老师", 7, 3, 4, 1, 8, 1, note = "01"),
                JwCourse("离散数学", "理科楼201", "王老师", 7, 3, 4, 10, 12, 2, note = "01"))),
            Triple("uic", """<table class="tablestyle-2"><tbody><tr><td>1</td><td>x</td><td>离散数学</td><td>王老师</td></tr></tbody></table><table id="mytimetable"><tr><th>星期一</th></tr><tr><td>离散数学<br>理科楼201</td></tr><tr><td>离散数学<br>理科楼201</td></tr></table>""",
                listOf(
                JwCourse("离散数学", "理科楼201", "王老师", 1, 1, 1, 1, 20),
                JwCourse("离散数学", "理科楼201", "王老师", 1, 2, 2, 1, 20))),
            Triple("cityu", """<table class="ctt-matrix"><tr><th>课表</th></tr><tr><td class="ctt-matrix-td-time">08:00</td><td rowspan="2">代码<br>离散数学<br>理科楼201</td><td rowspan="2">代码<br>英语<br>文科楼101</td><td></td></tr><tr><td class="ctt-matrix-td-time">09:00</td><td>代码<br>物理<br>实验楼301</td></tr></table>""",
                listOf(
                JwCourse("离散数学", "理科楼201", "", 1, 1, 2, 1, 20),
                JwCourse("英语", "文科楼101", "", 2, 1, 2, 1, 20),
                JwCourse("物理", "实验楼301", "", 3, 2, 2, 1, 20))),
            Triple("cityu", """<table class="ctt-matrix"><tr><th>课表</th></tr><tr><td class="ctt-matrix-td-time">08:00</td><td rowspan="2">代码<br>离散数学<br>A</td><td></td></tr><tr><td class="ctt-matrix-td-time">09:00</td><td></td></tr><tr><td class="ctt-matrix-td-time">10:00</td><td rowspan="2">代码<br>英语<br>B</td><td></td></tr><tr><td class="ctt-matrix-td-time">11:00</td><td>代码<br>物理<br>C</td></tr></table>""",
                listOf(
                JwCourse("离散数学", "A", "", 1, 1, 2, 1, 20),
                JwCourse("英语", "B", "", 1, 3, 4, 1, 20),
                JwCourse("物理", "C", "", 2, 4, 4, 1, 20))),
            Triple("stu", """<table id="DataGrid1"><tr class="DGHeaderStyle"><td>表头</td></tr><tr><td>1</td><td>[CS101]离散数学</td><td>2.5</td><td>王老师</td><td>理科楼201</td><td>2-16</td><td>AB双</td><td></td><td></td><td></td><td></td><td></td><td></td></tr><tr class="DGFooterStyle"><td>页脚</td></tr></table>""",
                listOf(JwCourse("离散数学", "理科楼201", "王老师", 7, 11, 12, 2, 16, 2, credit = 2.5f))),
            Triple("nfu", """<table><tr class="ui-widget-content"><td><span>离散数学</span><span></span><span></span><span></span><span></span><span></span><span></span><span></span><span></span><span>第1-8周 第3-4节 王老师 理科楼201 单周/第10周 第5节 王老师</span></td></tr></table>""",
                listOf(
                JwCourse("离散数学", "理科楼201", "王老师", 7, 3, 4, 1, 8, 1),
                JwCourse("离散数学", "", "王老师", 7, 5, 5, 10, 10))),
        )
        for ((type, source, expected) in cases) {
            val actual = if (type == "sustech") assertUndergradAJsonImportRoutes(type, source) else assertUndergradBImportRoutes(source, type)
            assertEquals(type, expected, actual)
        }
    }

    /** 三十节以后的显式节次保留，超过资源上限的安排只丢弃自身，不影响相邻安排。 */
    @Test fun highNodesSurviveAndOversizedNodesDropOnlyThemselves() {
        fun course(name: String, day: Int, node: Int, end: Int = node, week: Int = 2, room: String = "A", teacher: String = "王老师", note: String = "") =
            JwCourse(name, room, teacher, day, node, end, week, week, note = note)
        val empty = "<tr></tr>"
        val cases = listOf(
            Triple("hniu", hniu("边界课<br>王老师 [2周][31-33节]<br>A<br>边界课<br>王老师 [2周][366节]<br>A<br>坏课<br>李老师 [3周][367节]<br>B<br>正确<br>陈老师 [4周][1节]<br>C"),
                listOf(course("边界课", 1, 31, 33), course("边界课", 1, 366), course("正确", 1, 1, week = 4, room = "C", teacher = "陈老师"))),
            // KEY 里的节次不能覆盖正文写明的节次。
            Triple("sustech", "[" + listOf("边界课[王老师][班-1][2周][A][第30-31节]", "边界课[王老师][班-1][2周][A][第366节]",
                "坏课[李老师][班-2][3周][B][第367节]", "正确[陈老师][班-3][4周][C][第1节]")
                .joinToString(",") { "{\"KEY\":\"xq7_jc1\",\"SKSJ\":\"$it\"}" } + "]",
                listOf(course("边界课", 7, 30, 31, note = "1"), course("边界课", 7, 366, note = "1"),
                    course("正确", 7, 1, week = 4, room = "C", teacher = "陈老师", note = "3"))),
            Triple("uic", uic(empty.repeat(365) + uicRow("离散数学", 2).repeat(2)), listOf(JwCourse("离散数学", "A", "王老师", 2, 366, 366, 1, 20))),
            Triple("cityu", cityu(empty.repeat(365) + "<tr><td>代码<br>边界课<br>A</td></tr><tr><td>代码<br>过界课<br>B</td></tr>"),
                listOf(JwCourse("边界课", "A", "", 1, 366, 366, 1, 20))),
            Triple("nfu", nfu("第2周 第367节 李老师 B/第2周 第31-32节 王老师 A/第3周 第366节 王老师 A"),
                listOf(course("离散数学", 7, 31, 32), course("离散数学", 7, 366, week = 3))),
        )
        for ((type, source, expected) in cases) assertEquals(type, expected, parse(type, source))
    }

    @Test fun cityuOverflowingRowspanStillOccupiesItsColumn() {
        val source = cityu("<tr></tr>".repeat(30) +
            "<tr><td rowspan='2147483647'>代码<br>坏课<br>X</td><td>代码<br>正确<br>C</td></tr>" +
            "<tr><td>代码<br>后续课<br>D</td></tr>")
        assertEquals(listOf(JwCourse("正确", "C", "", 2, 31, 31, 1, 20),
            JwCourse("后续课", "D", "", 2, 32, 32, 1, 20)), parse("cityu", source))
    }

    @Test fun stuLettersNeverFillGapsAndUnknownCodesOrCreditsAreIgnored() {
        val course = JwCourse("离散数学", "A", "王老师", 7, 31, 33, 2, 16, 2, credit = 2.5f)
        val source = stu(stuRow("离散数学", "UVWZ双", "") + stuRow("物理", "", "U-Z单") +
            listOf("Z-U", "UVa", "0", "U-?", "U单双").joinToString("") { stuRow("坏课", it, "") })
        assertEquals(listOf(course, course.copy(startNode = 36, endNode = 36),
            JwCourse("物理", "A", "王老师", 1, 31, 36, 2, 16, 1, credit = 2.5f)), parse("stu", source))
        val sundayOnly = "<tr><td>1</td><td>离散数学</td><td>2.5</td><td>王老师</td><td>A</td><td>2-16</td><td>UVW双</td></tr>"
        assertEquals("只有周日一列", listOf(course), parse("stu", """<table id="DataGrid1">$sundayOnly</table>"""))
        for (credit in listOf("NaN", "Infinity", "-2.5")) {
            assertEquals(credit, listOf(1, 3, 5).map { JwCourse("离散数学", "A", "王老师", 7, it, it, 2, 16) },
                parse("stu", stu(stuRow("离散数学", "135", "").replace("2.5", credit))))
        }
    }

    @Test fun sustechRejectsInvalidDaysSectionsAndWeeks() {
        val arrangements = listOf(
            "xq0_jc1" to "课名[老师][班-1][1-8周][A][第1-2节]",
            "xq8_jc1" to "课名[老师][班-1][1-8周][A][第1-2节]",
            "xq1_jc1" to "课名[老师][班-1][1-8周][A][第0-2节]",
            "xq1_jc1" to "课名[老师][班-1][1-8周][A][第366-367节]",
            "xq1_jc1" to "课名[老师][班-1][0-8周][A][第1-2节]",
            "xq1_jc1" to "课名[老师][班-1][1-367周][A][第1-2节]",
            "xq1_jc1" to "课名[老师][班-1][8-1周][A][第1-2节]",
        )
        for ((key, text) in arrangements) {
            val source = """[{"KEY":"$key","SKSJ":"$text"}]"""
            assertEquals("$key $text", emptyList<JwCourse>(), assertUndergradAJsonImportRoutes("sustech", source))
        }
    }

    private fun parse(type: String, source: String) = JwUndergradSchoolParser(source, type).generateCourseList()
    private fun hniu(content: String) = "<table bordercolordark='#FFFFFF'><tbody><tr><td align='center'>时段</td><td valign='top'>$content</td></tr></tbody></table>"
    private fun uic(rows: String) = "<table class='tablestyle-2'><tbody><tr><td>1</td><td>x</td><td>离散数学</td><td>王老师</td></tr></tbody></table>" +
        "<table id='mytimetable'><tr><th>课表</th></tr>$rows</table>"
    private fun uicRow(name: String, day: Int) = "<tr>" + "<td></td>".repeat(day - 1) + "<td>$name<br>A</td></tr>"
    private fun cityu(rows: String) = "<table class='ctt-matrix'><tr><th>课表</th></tr>$rows</table>"
    private fun stu(rows: String) = "<table id='DataGrid1'>$rows</table>"
    private fun stuRow(name: String, sunday: String, monday: String) = "<tr><td>1</td><td>[CS101]$name</td><td>2.5</td><td>王老师</td><td>A</td><td>2-16</td><td>$sunday</td><td>$monday</td></tr>"
    private fun nfu(content: String) = "<table><tr class='ui-widget-content'><td><span>离散数学</span>" +
        "<span></span>".repeat(8) + "<span>$content</span></td></tr></table>"
}
