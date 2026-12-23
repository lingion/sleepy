package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/** 华中科技大学与 AIC 的声明式页面，布局取自 6.6.2 本地解析器，未经登录验证。 */
class JwHustAicParserTest {
    @Test fun `HUST arrangements keep their own teacher room and target`() = verify("hust", hust(
        block("计算机&amp;基础", "一班", detail("1-3周 星期一 1-2节", "张老师", "A101") + detail("6-8周 星期日 9-10节", "李老师", "B202")) +
            block("计算机&amp;基础", "二班", detail("5-5周 星期三 5-6节", "王老师", "C303"))), listOf(
        JwCourse("计算机&基础", "A101", "张老师", 1, 1, 2, 1, 3, note = "开课对象：一班"),
        JwCourse("计算机&基础", "B202", "李老师", 7, 9, 10, 6, 8, note = "开课对象：一班"),
        JwCourse("计算机&基础", "C303", "王老师", 3, 5, 6, 5, 5, note = "开课对象：二班"),
    ))

    @Test fun `HUST invalid or incomplete detail cannot borrow preceding fields`() = verify("hust", hust(block("课程", "一班",
        detail("-1-4周 星期一 1-2节", "T", "A") + detail("4-1周 星期一 1-2节", "T", "A") +
            "<div><span class=text-box>时间:1-4周 星期一 1-2节</span></div>" +
            detail("1-4周 待定 1-2节", "T", "A") + detail("9-9周 星期五 3-3节", "U", "B"))),
        listOf(JwCourse("课程", "B", "U", 5, 3, 3, 9, 9, note = "开课对象：一班")))

    @Test fun `AIC reads the semester table and never the weekly one`() {
        val weekly = table("<tr><td>1</td><td>" + course("周表", "错", "错", "1周") + "</td></tr>")
        val semester = table("<tr><td>1</td><td>" + course("课程甲", "张", "A", "第1-5(单周),第8-10(双周)") +
            course("课程乙", "李", "B", "第12周") + "</td><td></td></tr><tr><td>2</td><td></td><td></td></tr><tr><td>3</td><td></td><td>" +
            course("课程甲", "王", "C", "第6周") + "</td></tr>")
        verify("aic", "$weekly<script>getSchedule.do()</script>$semester<script>getScheduleNew.do()</script>", listOf(
            JwCourse("课程甲", "A", "张", 1, 1, 1, 1, 5, 1), JwCourse("课程甲", "A", "张", 1, 1, 1, 8, 10, 2),
            JwCourse("课程乙", "B", "李", 1, 1, 1, 12, 12), JwCourse("课程甲", "C", "王", 2, 3, 3, 6, 6),
        ))
        val missing = table("<tr><td>1</td><td>" + course("课程", "T", "A", null) + "</td></tr>")
        for (html in listOf(missing, "$missing<script>getScheduleNew.do()</script>")) {
            assertThrows(html, IllegalArgumentException::class.java) { JwAicParser(html).generateCourseList() }
            assertEquals(html, emptyList<JwCourse>(), JwParserRegistry.selectBest(html, "aic").first)
        }
    }

    private fun verify(type: String, html: String, expected: List<JwCourse>) {
        assertImportRoutes(type, html, expected)
        assertFalse(JwParserRegistry.allCandidates(html).any { it.first == type })
    }

    private fun hust(blocks: String) = "<div class=main-page-block>$blocks</div>"

    private fun block(name: String, target: String, details: String) =
        "<section><p>$name</p><p>其他信息</p><p>$target</p><div class=search-details-body>$details</div></section>"

    private fun detail(time: String, teacher: String, room: String) =
        "<div><span class=text-box>时间:$time</span><span class=text-box>教师:$teacher</span><span class=text-box>教室:$room</span></div>"

    private fun course(name: String, teacher: String, room: String, weeks: String?) =
        "<div class=courseInfo><span>$name</span><span class=teacher>$teacher</span><span class=place>$room</span>" +
            weeks?.let { "<span class=weekDetail>$it</span>" }.orEmpty() + "</div>"

    private fun table(content: String) = "<table id=\"table\"><tr><th>节次</th><th>一</th><th>二</th></tr>$content</table>"
}
