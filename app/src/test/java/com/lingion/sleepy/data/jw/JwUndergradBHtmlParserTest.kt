package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** JwUndergradBHtmlParser：huat、seu_2017、shu2024、tju、hqu、changzhou 六种页面。 */
class JwUndergradBHtmlParserTest {
    private fun parse(html: String, type: String) = assertUndergradBImportRoutes(html, type).occurrences()
    private val none = emptyList<JwOccurrence>()

    private fun huat(rows: String) = "<table id='ctl00_ContentPlaceHolder1_CourseTable'>$rows</table>"
    private fun huatCell(course: String) = "<td><table><tbody><tr><td>$course</td></tr></tbody></table></td>"

    @Test fun huatFifthRowHasThreeNodesAndHyphenatedNamesSurvive() {
        val rows = (0..4).joinToString("") { row -> "<tr valign='middle'><td align='center'>标签</td>" +
            (if (row == 4) huatCell("设计-实验 王师 H 1201 1-3周") else "<td></td>") + huatCell("英语 王师 H 1301 2-4周") + "</tr>" }
        assertEquals(expect(
            meetings("设计-实验", "1201", "王师", 1..3, 1, 9..11),
            meetings("英语", "1301", "王师", 2..4, 2, 1..11),
        ), parse(huat(rows), "huat"))
        assertEquals(none, parse(huat("<tr valign='middle'>${huatCell("数学 王师 H 1201 9-2周")}</tr>"), "huat"))
    }

    @Test fun seu2017JoinsTeacherCreditAndRetainsSeparateWeeks() {
        val html = "<table class='tableline'><tr><th>头</th></tr><tr><td>1</td><td>数学</td><td>陈师</td><td>2.5</td></tr></table>" +
            "<table class='tableline'><tr><th>头</th></tr><tr><td>上午</td><td>1-2节</td><td>数学<br>[1-5周]3-4节<br>A(单)<br>英语<br>[8周]5节<br>B</td></tr></table>"
        assertEquals(expect(
            meetings("数学", "A", "陈师", listOf(1, 3, 5), 1, 3..4, 2.5f),
            meetings("英语", "B", "", listOf(8), 1, listOf(5)),
        ), parse(html, "seu_2017"))
        assertEquals(none, parse(html.replace("3-4节", "4-3节").replace("[8周]5节", "[8周]0节"), "seu_2017"))
    }

    private fun shuCard(time: String) = "<div class='arranged-content'><div class='el-card arranged-course-card'>" +
        listOf("#" to "001", "课程名" to "数学", "学分" to "3.5", "上课教师" to "陈师", "上课时间" to time, "上课地点" to "A101").joinToString("") { (key, value) ->
            "<div class='card-item cv-clearfix'><div class='label cv-pull-left'>$key:</div><div class='value cv-pull-left'>$value</div></div>"
        } + "</div></div>"
    private fun shuMeetings(weeks: Iterable<Int>, day: Int, nodes: IntRange) = meetings("数学", "A101", "陈师", weeks, day, nodes, 3.5f)

    @Test fun shuCardsPreserveSparseOddWeeksAndSecondArrangement() {
        assertEquals(expect(shuMeetings(listOf(1, 3, 11), 1, 3..4), shuMeetings(listOf(2, 6), 7, 11..12)),
            parse(shuCard("一3-4单(1-3周,11周) 日11-12(2周,6周)"), "shu2024"))
    }

    @Test fun shuFallsBackToDesktopTableAndTenWeekTerm() {
        val html = "<div class='arranged-content'><table class='el-table__body'><tbody><tr class='el-table__row'>" +
            listOf("1", "物理", "代码", "2", "班级", "周师", "二1-2", "B", "x", "x", "x").joinToString("") { "<td>$it</td>" } + "</tr></tbody></table></div>"
        assertEquals(meetings("物理", "B", "周师", 1..10, 2, 1..2, 2f), parse(html, "shu2024"))
        assertEquals("26-27秋", JwUndergradBHtmlParser("<a class='gologin-btn'><span class='el-link--inner'>2026-2027学年秋季学期</span></a>", "shu2024").tableName())
    }

    @Test fun shuRejectsMalformedWeekOrNodeTokensCompletely() {
        for (timing in listOf("一3-4(abc5)", "一3-4(第2-坏5)", "一3-4(1周,abc5)", "前缀一3-4(2周)", "一3-4后缀(2周)", "一3-4(2周)后缀",
            "一3-4(3-2周)", "一3-4(2147483648周)", "一3-4单(2周)")) assertEquals(timing, none, parse(shuCard(timing), "shu2024"))
    }

    /** 区间按端点合并，不会为了超大周次逐周展开；来源没有上限，解析器也不设上限。 */
    @Test fun hugeWeekRangesStayOneInterval() {
        assertEquals(listOf(JwCourse("数学", "A101", "陈师", 1, 31, 32, 1, Int.MAX_VALUE, 1, credit = 3.5f)),
            assertUndergradBImportRoutes(shuCard("一31-32单(1-2147483647周)"), "shu2024"))
    }

    private fun tju(columns: Map<String, String>) =
        "<table class='el-table__header'><tr>" + columns.keys.joinToString("") { "<th>$it</th>" } + "</tr></table>" +
            "<table class='el-table__body'><tr>" + columns.values.joinToString("") { "<td>$it</td>" } + "</tr></table>"

    @Test fun tjuReadsColumnsByHeaderAndIndependentWeekFragments() {
        val html = tju(linkedMapOf("备注" to "实验", "上课地点" to "B210", "教师" to "陈师(主讲)王师(助教)", "课程名称" to "数据库", "学分" to "2.5",
            "上课时间" to "星期一 3-4节[1-5单,8],星期三 7节[2-4双]"))
        assertEquals(expect(
            meetings("数据库", "B210", "陈师,王师", listOf(1, 3, 5, 8), 1, 3..4, 2.5f, "实验"),
            meetings("数据库", "B210", "陈师,王师", listOf(2, 4), 3, listOf(7), 2.5f, "实验"),
        ), parse(html, "tju"))
        assertEquals(none, parse(html.replace("3-4节", "4-3节").replace("7节", "0节"), "tju"))
    }

    private fun tjuPlan(plan: String) = tju(linkedMapOf("课程名称" to "物理", "教师" to "李师", "教学安排" to plan))

    @Test fun tjuReadsEmbeddedRoomAndRejectsPartiallyMalformedWeekLists() {
        assertEquals(meetings("物理", "D", "李师", listOf(6), 7, 9..10), parse(tjuPlan("星期日 9-10节[6]D"), "tju"))
        for (weeks in listOf("1-2,bad", "1-2,0", "1-2,9-3", "1-2,2147483648"))
            assertEquals(weeks, none, parse(tjuPlan("星期一 1-2节[$weeks]A"), "tju"))
    }

    @Test fun hquTransposesDayAndNodeAndRoomLengthOverridesLastPair() {
        val plan = "<table id='CoursePlanTable'><tr><td>数学</td><td>短名教师</td><td>1</td></tr><tr><td>高等数学</td><td>李师</td><td>4</td></tr></table>"
        val html = plan + "<table id='ArrangeTable'><tr><th>头</th></tr>" +
            "<tr><td>星期一</td>" + "<td></td>".repeat(5) + "<td><div>代码 高等数学</div><div>C(2节)</div><div>1-5周</div><div>单周</div></td></tr>" +
            "<tr><td>星期二</td></tr><tr><td>星期三</td><td><div>未知课</div><div>A</div><div>4周</div></td></tr></table>"
        fun want(nodes: IntRange) = expect(meetings("高等数学", "C", "李师", listOf(1, 3, 5), 1, nodes, 4f), meetings("未知课", "A", "", listOf(4), 3, 1..2))
        assertEquals("教室写明两节", want(11..12), parse(html, "hqu"))
        assertEquals("晚间默认三节", want(11..13), parse(html.replace("(2节)", ""), "hqu"))
        assertEquals("没有教学计划表", expect(meetings("代码 高等数学", "C", "", listOf(1, 3, 5), 1, 11..12), meetings("未知课", "A", "", listOf(4), 3, 1..2)),
            parse(html.replace("CoursePlanTable", "other"), "hqu"))
    }

    @Test fun changzhouJoinsTeacherAndKeepsSlashNameAndSingleWeeks() {
        val html = "<table id='GVxkall'><tr class='dg1-item'><td>x</td><td>数学</td><td>x</td><td>x</td><td>x</td><td>李师</td></tr></table>" +
            "<table id='GVxkkb'><tr class='dg1-item'><td>第一节</td><td>数学 A 单 1-5,8</td><td>实验/物理 B 全 2,6</td></tr>" +
            "<tr class='dg1-item'><td>第二节</td><td>数学 C 双 2-4/英语 D 全 10-11</td></tr></table>"
        assertEquals(expect(
            meetings("数学", "A", "李师", listOf(1, 3, 5), 1, listOf(1)),
            meetings("实验/物理", "B", "", listOf(2, 6), 2, listOf(1)),
            meetings("数学", "C", "李师", listOf(2, 4), 1, listOf(2)),
            meetings("英语", "D", "", 10..11, 1, listOf(2)),
        ), parse(html, "changzhou"))
        for (weeks in listOf("9-2", "0-8", "1-2147483648", "2147483648")) assertEquals(weeks, none,
            parse("<table id='GVxkkb'><tr class='dg1-item'><td>1</td><td>数学 A 全 $weeks</td></tr></table>", "changzhou"))
    }

    @Test fun unrelatedPageYieldsNoCourses() {
        for (type in listOf("huat", "seu_2017", "shu2024", "tju", "hqu", "changzhou"))
            assertEquals(type, none, parse("<table><tr><td>数学</td></tr></table>", type))
    }
}
