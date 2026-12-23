package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JwUndergradHtmlParser：jmucy、nuaajc、qmu、javtc、hitsz 五种页面布局。 */
class JwUndergradHtmlParserTest {
    private fun parse(type: String, html: String) = JwUndergradHtmlParser(html, type).generateCourseList()

    private fun jmucy(name: String) = """
        <table id="layout"><tr><th>课表</th></tr><tr><td>第一二节</td>
        <td>$name A 王老师 第1-4周,6周★英语 李老师 第2-8双周</td></tr></table>
    """.trimIndent()

    private val nuaajc = """
        <table id="print-v2"><tr><th>weekly</th><th>unit</th><th>kcm</th><th>week</th><th>roomid</th><th>lsjs</th><th>jsm</th></tr>
        <tr><td>1-4,6</td><td>9</td><td>离散数学</td><td>7</td><td>A</td><td>3</td><td>王老师</td></tr></table>
    """.trimIndent()

    private fun qmu(name: String) = """
        <table class="grid"><tr><th>课表</th></tr><tr><td valign="top"></td></tr>
        <tr><th>中午</th></tr><tr><td valign="top"></td><td valign="top">$name<br>李老师<br>B<br>2-8.12周 双周 1节</td></tr></table>
    """.trimIndent()

    private val title = "编号\n代码\n课程名称：离散数学\n授课教师：王老师\n班级\n上课周次：1-4,6\n开课地点：A\n备注"

    private fun javtc(tip: String) = """<table class="grid"><tr><th>课表</th></tr><tr><td>第三四节</td>
        <td></td><td><a title="$tip">详情</a></td>""" + "<td></td>".repeat(5) + "</tr></table>"

    private val theory = "离散数学 [王老师] [第1-8单周,10周][A] 第3-4节"
    private val lab = "【实验】物理 [第5-6节][第2-8双周] [实验楼]"
    private fun hitszBody(cards: String) =
        "<tbody class='body-v2'><tr><td>节次</td><td></td><td>$cards</td></tr></tbody>"

    /** 原始容器标识下的整页，经声明类型、自动选择、选帧和草稿往返后逐字段一致。 */
    @Test fun originalContainersKeepEveryFieldThroughImport() {
        fun original(day: Int, node: Int, end: Int) = listOf(
            JwCourse("离散数学", "A", "王老师", day, node, end, 1, 4),
            JwCourse("离散数学", "A", "王老师", day, node, end, 6, 6),
        )
        val cases = mapOf(
            "jmucy" to (jmucyRow(1, "离散数学 A 王老师 第1-4周,6周★英语 李老师 第2-8双周") to
                original(7, 1, 2) + JwCourse("英语", "", "李老师", 7, 1, 2, 2, 8, 2)),
            "nuaajc" to (nuaajcTable(nuaajcRow("离散数学", "9", "3", "1-4,6")) to original(7, 9, 11)),
            "qmu" to (qmuTable("<tr><th>表头</th></tr>" + qmuRow("离散数学<br>王老师<br>A<br>1-4.6周 单周 2节") +
                "<tr><th>中午</th></tr>" + qmuRow("英语<br>李老师<br>B<br>2-8周 双周 1节")) to
                original(1, 1, 2).map { it.copy(type = 1) } + JwCourse("英语", "B", "李老师", 1, 3, 3, 2, 8, 2)),
            "javtc" to ("""<table border="1" width="98%"><tr><th>课表</th></tr><tr><td>第三四节</td><td><a title="$title">课程</a></td>""" +
                "<td></td>".repeat(6) + "</tr></table>" to original(1, 3, 4)),
            "hitsz" to (hitszCards(theory, lab) to listOf(
                JwCourse("离散数学", "A", "王老师", 1, 3, 4, 1, 8, 1),
                JwCourse("离散数学", "A", "王老师", 1, 3, 4, 10, 10),
                JwCourse("【实验】物理", "实验楼", "", 1, 5, 6, 2, 8, 2),
            )),
        )
        for ((type, case) in cases) assertEquals(type, case.second, assertUndergradBImportRoutes(case.first, type))
    }

    /** 容器改名后仍按列定位星期；同页下学期片段不混入。 */
    @Test fun renamedContainersKeepWeekdayAndFirstSemester() {
        val math = JwCourse("离散数学", "A", "王老师", 1, 1, 2, 1, 4)
        val english = JwCourse("英语", "B", "李老师", 2, 3, 3, 2, 8, 2)
        val print = listOf(math.copy(day = 7, startNode = 9, endNode = 11), math.copy(day = 7, startNode = 9, endNode = 11, startWeek = 6, endWeek = 6))
        val cases = listOf(
            Triple("jmucy", jmucy("离散数学") + "<head></head>" + jmucy("下学期"),
                listOf(math, math.copy(startWeek = 6, endWeek = 6), JwCourse("英语", "", "李老师", 1, 1, 2, 2, 8, 2))),
            Triple("nuaajc", nuaajc, print),
            Triple("nuaajc", nuaajc.replace("<th>lsjs</th>", "").replace("<td>3</td>", ""), print.map { it.copy(endNode = 9) }),
            Triple("qmu", qmu("英语") + "<head></head>" + qmu("下学期"), listOf(english, english.copy(startWeek = 12, endWeek = 12))),
            Triple("javtc", javtc(title), listOf(JwCourse("离散数学", "A", "王老师", 2, 3, 4, 1, 4), JwCourse("离散数学", "A", "王老师", 2, 3, 4, 6, 6))),
            Triple("javtc", javtc(title).replace("第三四节", "第七八节"), listOf(JwCourse("离散数学", "A", "王老师", 2, 7, 8, 1, 4), JwCourse("离散数学", "A", "王老师", 2, 7, 8, 6, 6))),
            Triple("hitsz", "<table>" + hitszBody("<div><div class='entry'>$theory</div><div class='entry'>$lab</div></div>") + "</table>", listOf(
                JwCourse("离散数学", "A", "王老师", 2, 3, 4, 1, 8, 1), JwCourse("离散数学", "A", "王老师", 2, 3, 4, 10, 10),
                JwCourse("【实验】物理", "实验楼", "", 2, 5, 6, 2, 8, 2))),
        )
        for ((type, html, expected) in cases) assertEquals(type, expected, parse(type, html))
    }

    /** 三十节以后的显式节次保留；超过资源上限或长度非法的安排只丢弃自身。 */
    @Test fun highNodesSurviveAndInvalidNodesDropOnlyThemselves() {
        fun boundary(day: Int, start: Int, end: Int = 366) = JwCourse("边界课", "A", "王老师", day, start, end, 2, 2)
        val badRows = listOf("0" to "1", "367" to "1", "366" to "2", "31" to "0", "31" to "-1", "31" to "2147483647",
            "-2147483648" to "-2147483648").joinToString("") { (node, length) -> nuaajcRow("坏课", node, length) }
        val cases = listOf(
            Triple("jmucy", jmucyRow(16, "边界课 A 王老师 第2周"), listOf(boundary(7, 31, 32))),
            Triple("jmucy", jmucyRow(183, "边界课 A 王老师 第2周", "越界课 B 李老师 第3周"), listOf(boundary(7, 365))),
            Triple("nuaajc", nuaajcTable(badRows + nuaajcRow("边界课", "365", "2") + nuaajcRow("边界课", "366", "1")),
                listOf(boundary(7, 365), boundary(7, 366))),
            Triple("qmu", qmuTable(qmuRow("坏课<br>王老师<br>A<br>2周 全周 0节") + qmuRow().repeat(181) +
                qmuRow("边界课<br>王老师<br>A<br>2周 全周 2节") + qmuRow("越界课<br>李老师<br>B<br>3周 全周 2节")), listOf(boundary(1, 365))),
            Triple("javtc", javtc(title).let { page ->
                val row = page.substringAfter("</tr>").substringBefore("</table>")
                page.replace(row, row.replace("第三四节", "第三十一三十二节") + row)
            }, listOf(JwCourse("离散数学", "A", "王老师", 2, 3, 4, 1, 4), JwCourse("离散数学", "A", "王老师", 2, 3, 4, 6, 6))),
            Triple("hitsz", hitszCards("边界课 [王老师] [第2周][A] 第31,366节", "坏课 [李老师] [第3周][B] 第367节",
                "溢出课 [李老师] [第3周][B] 第2147483647节", "正确 [陈老师] [第4周][C] 第1节"),
                listOf(boundary(1, 31, 31), boundary(1, 366), JwCourse("正确", "C", "陈老师", 1, 1, 1, 4, 4))),
        )
        for ((type, html, expected) in cases) assertEquals(type, expected, parse(type, html))
    }

    @Test fun differentFallbackTablesRejectAndEquivalentCopiesKeepOneLayout() {
        val pages = mapOf("jmucy" to jmucy("离散数学"), "nuaajc" to nuaajc, "qmu" to qmu("离散数学"),
            "javtc" to javtc(title), "hitsz" to "<table>" + hitszBody("<div>$theory</div>") + "</table>")
        for ((type, page) in pages) {
            val one = parse(type, page)
            assertTrue(type, one.isNotEmpty())
            assertEquals(type, one, parse(type, page + page))
            val conflict = page + page.replace("离散数学", "另一学期")
            assertEquals(type, emptyList<JwCourse>(), parse(type, conflict))
            assertEquals(type, emptyList<JwCourse>(), parse(type, conflict + "<head></head>" + page))
        }
    }

    @Test fun misleadingRowsAndSplitFieldsCannotProveACourse() {
        val decoys = listOf(
            "jmucy" to jmucy("设置").replace("第一二节", "统计").replace("第1-4周,6周", "12"),
            "jmucy" to jmucy("设置").replace("第1-4周,6周★英语 李老师 第2-8双周", "12"),
            "nuaajc" to nuaajc.replace("<th>week</th>", "<th>unit</th>"),
            "nuaajc" to nuaajc.replace("<th>week</th>", "</tr><tr><th>week</th>"),
            "nuaajc" to nuaajc.replace("<th>roomid</th>", "<th>kcm</th>"),
            "qmu" to qmu("英语").replace("B<br>2-8", "B</td><td valign='top'>2-8"),
            "javtc" to javtc(title.replace("课程名称：", "").replace("上课周次：", "")),
            "javtc" to javtc(title).replace("第三四节", "第三十一三十二节"),
            "hitsz" to "<table>" + hitszBody("<div>离散数学 [王老师]</div><div>[第2周][A] 第1节</div>") + "</table>",
            "hitsz" to "<table>" + hitszBody("<div>$theory</div>") + hitszBody("<div>$lab</div>") + "</table>",
        )
        for ((type, html) in decoys) assertEquals(type, emptyList<JwCourse>(), parse(type, html))
    }

    @Test fun outerLayoutDoesNotOwnNestedCoursesOrShiftInnerCoordinates() {
        for ((type, page) in mapOf("jmucy" to jmucy("离散数学"), "nuaajc" to nuaajc, "qmu" to qmu("英语"),
            "javtc" to javtc(title), "hitsz" to "<table>" + hitszBody("<div>$theory</div>") + "</table>")) {
            val nested = "<table><tr><th>外围</th></tr><tr><td>第一二节</td><td>$page</td></tr></table>"
            assertEquals(type, parse(type, page), parse(type, nested))
        }
        val foreignCells = "<table><tr><td>1-4</td><td>9</td><td>离散数学</td><td>7</td></tr></table>"
        val headers = "<tr><th>weekly</th><th>unit</th><th>kcm</th><th>week</th></tr>"
        assertEquals(emptyList<JwCourse>(), parse("nuaajc", "<table>$headers<tr><td>$foreignCells</td></tr></table>"))
    }

    @Test fun otherSchoolsArchivedTimetablesAreRejected() {
        for (path in listOf("/jw_fixtures/xju-postgraduate-real-gwork.html", "/jw/fixtures/ucas/person-schedule.real-0908.html")) {
            val html = requireNotNull(javaClass.getResource(path)).readText()
            for (type in listOf("jmucy", "nuaajc", "qmu", "javtc", "hitsz")) {
                assertEquals("$type $path", emptyList<JwCourse>(), parse(type, html))
            }
        }
    }

    private fun jmucyRow(group: Int, course: String, nextCourse: String = "") =
        "<table id='ctl00_ContentPlaceHolder3_ScheduleTable'><tr><th>课表</th></tr>" +
            "<tr><td></td></tr>".repeat(group - 1) + "<tr><td>节次</td>" + "<td></td>".repeat(6) +
            "<td>$course</td></tr>" + (if (nextCourse.isEmpty()) "" else "<tr><td>节次</td>" + "<td></td>".repeat(6) + "<td>$nextCourse</td></tr>") + "</table>"
    private fun nuaajcTable(rows: String) = "<table id='GrwCourseTablePrint'><tr>" +
        listOf("weekly", "unit", "kcm", "week", "roomid", "lsjs", "jsm").joinToString("") { "<th>$it</th>" } + "</tr>$rows</table>"
    private fun nuaajcRow(name: String, node: String, length: String, weeks: String = "2") =
        "<tr><td>$weeks</td><td>$node</td><td>$name</td><td>7</td><td>A</td><td>$length</td><td>王老师</td></tr>"
    private fun qmuTable(rows: String) = "<table frame='box'>$rows</table>"
    private fun qmuRow(course: String = "") = "<tr><td valign='top'>$course</td></tr>"
    private fun hitszCards(vararg cards: String) = "<table><tbody class='ivu-table-tbody'><tr><td>节次</td><td>" +
        cards.joinToString("") { "<div class='ivu-card-body'>$it</div>" } + "</td></tr></tbody></table>"
}
