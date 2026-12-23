package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** JwSchoolGridParser：gxic、gxnu、jxnu、nnutc 四种页面。 */
class JwSchoolGridParserTest {
    private fun parse(source: String, type: String) = assertUndergradBImportRoutes(source, type)
    private val none = emptyList<JwCourse>()

    private fun gxic(firstDay: String, secondDay: String, node: String, weeks: String) =
        "<table width='98%'><tr><th>节次</th><th>$firstDay</th><th>$secondDay</th></tr><tr><td>$node</td>" +
            "<td><a title='授课教师：王老师\n开课地点：A\n上课周次：$weeks\n'>离散数学<br>备注</a></td>" + "<td></td>".repeat(6) + "</tr></table>"

    @Test fun gxicFollowsHeaderDayOrderAndFillsSchoolClock() {
        assertEquals("周日在前", listOf(
            JwCourse("离散数学", "A", "王老师", 7, 9, 10, 1, 5, 1, "19:40", "21:10"),
            JwCourse("离散数学", "A", "王老师", 7, 9, 10, 8, 8, 0, "19:40", "21:10"),
        ), parse(gxic("星期天", "星期一", "第0910节", "1-5(单),8"), "gxic"))
        assertEquals("周一在前", listOf(JwCourse("离散数学", "A", "王老师", 1, 3, 4, 2, 8, 2, "10:30", "12:00")),
            parse(gxic("星期一", "星期天", "第0304节", "2-8(双)"), "gxic"))
        for ((node, week) in listOf("第1112节" to "1-8", "第0102节" to "8-1", "第0102节" to "0-8", "第0102节" to "1-367"))
            assertEquals("$node $week", none, parse(gxic("星期一", "星期天", node, week), "gxic"))
    }

    private fun gxnu(timing: String, credit: String = "2.5") = "<table id='xkjbgzszGridIdGrid'><tbody><tr>" +
        listOf("rkjs" to "王老师", "sksjdd" to timing, "xf" to credit, "kcmc" to "数学").joinToString("") { (key, value) -> "<td aria-describedby='xkjbgzszGridIdGrid_$key'>$value</td>" } + "</tr></tbody></table>"

    @Test fun gxnuUsesAriaFieldsAndIndependentSemicolonArrangements() {
        assertEquals(listOf(
            JwCourse("数学", "A", "王老师", 7, 3, 3, 1, 5, 1, credit = 2.5f),
            JwCourse("数学", "A", "王老师", 7, 3, 3, 8, 8, credit = 2.5f),
            JwCourse("数学", "A", "王老师", 7, 5, 5, 1, 5, 1, credit = 2.5f),
            JwCourse("数学", "A", "王老师", 7, 5, 5, 8, 8, credit = 2.5f),
            JwCourse("数学", "B", "王老师", 2, 31, 32, 2, 8, 2, credit = 2.5f),
        ), parse(gxnu("第1-5(单),8周 星期日 3,5节【A】;第2-8(双)周 星期二 31-32节【B】"), "gxnu"))
    }

    @Test fun gxnuRejectsMalformedTimingAndNormalizesInvalidCredit() {
        for (credit in listOf("NaN", "Infinity", "-2")) assertEquals(credit, listOf(JwCourse("数学", "A", "王老师", 1, 1, 2, 1, 8)),
            parse(gxnu("第1-8周 星期一 1-2节【A】", credit), "gxnu"))
        for (timing in listOf("第8-1周 星期一 1-2节【A】", "第1-8周 星期八 1-2节【A】", "第1-8周 星期一 0节【A】", "第1-8周 星期一 1-2节", "第1-8周 星期一 未知节【A】"))
            assertEquals(timing, none, parse(gxnu(timing), "gxnu"))
    }

    @Test fun jxnuMapsRowsToPeriodsAndFallsBackToSecondTeacherColumn() {
        val rows = (0..8).joinToString("") { row -> when (row) {
            0 -> "<tr><th>表头</th></tr>"
            1 -> "<tr><td bgcolor='#00ccff'>上午</td><td bgcolor='#cccccc'>1-2节</td><td><div>数学<br>(A)</div></td><td><div>英语<br>(B)</div></td><td><div>物理</div></td><td><div><br></div></td></tr>"
            5 -> "<tr bgcolor='#00ccff'><td><div>午休</div></td></tr>"
            6 -> "<tr bgcolor='#00ccff'><td><div>休息</div></td></tr>"
            8 -> "<tr><td bgcolor='#cccccc'>10节</td><td><div>数学<br>(C)</div></td></tr>"
            else -> "<tr></tr>"
        } }
        val timetable = "<table id='_ctl1_NewKcb'>$rows</table>"
        val teachers = "<table id='_ctl1_dgStudentLesson'><tr><td>序号</td><td>数学</td><td></td><td></td><td>王老师</td></tr><tr><td></td><td>英语</td><td></td><td>李老师</td><td>忽略</td></tr><tr><td>空行</td></tr></table>"
        fun want(math: String, english: String) = listOf(JwCourse("数学", "A", math, 1, 1, 2, 1, 20), JwCourse("英语", "B", english, 2, 1, 2, 1, 20),
            JwCourse("物理", "", "", 3, 1, 2, 1, 20), JwCourse("数学", "C", math, 1, 10, 10, 1, 20))
        assertEquals(want("王老师", "李老师"), parse(teachers + timetable, "jxnu"))
        assertEquals("没有教师表", want("", ""), parse(timetable, "jxnu"))
    }

    private fun nnutc(vararg fields: Pair<String, String>) = "<table><tbody><tr><td>标签</td><td><div class='course'>" +
        fields.joinToString("") { (icon, value) -> "<svg data-icon=\"$icon\"></svg><label>$value</label>" } + "</div></td>" + "<td></td>".repeat(6) + "</tr></tbody></table>"

    @Test fun nnutcScopesTeacherToItsOwnCourseWhateverTheIconOrder() {
        assertEquals(listOf(JwCourse("数学", "A", "王老师", 1, 3, 3, 1, 5, 1), JwCourse("数学", "A", "王老师", 1, 5, 5, 1, 5, 1)),
            parse(nnutc("calculator" to "数学", "environment" to "A[1-5,8单]", "user" to "王老师", "clock" to "第3,5节"), "nnutc"))
        val source = nnutc("calculator" to "数学", "user" to "王老师", "environment" to "A[1-8]", "calculator" to "英语", "environment" to "B[2-6双]", "clock" to "第9-10节")
        val math = JwCourse("数学", "A", "王老师", 1, 9, 10, 1, 8)
        val english = JwCourse("英语", "B", "", 1, 9, 10, 2, 6, 2)
        for ((label, page, want) in listOf(
            Triple("完整", source, listOf(math, english)),
            Triple("教师图标无法识别", source.replace("data-icon=\"user\"", "data-other=\"user\""), listOf(math.copy(teacher = ""), english)),
            Triple("节次非法", source.replace("第9-10节", "第0节"), none),
            Triple("一段周次颠倒", source.replace("A[1-8]", "A[8-1]"), listOf(english)),
            Triple("图标与标签数量不一致", source.replaceFirst("<svg data-icon=\"calculator\"></svg>", ""), none),
        )) assertEquals(label, want, parse(page, "nnutc"))
    }
}
