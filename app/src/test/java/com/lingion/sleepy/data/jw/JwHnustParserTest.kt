package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 湖南科技大学 kbtable：每格的 div id 前段是大节号，课程按 br 分字段。 */
class JwHnustParserTest {
    private fun page(vararg cells: String) =
        "<table id='kbtable'><tr><td>节次</td>${cells.joinToString("") { "<td>$it</td>" }}</tr></table>"
    private fun block(id: String, text: String, style: String = "") = "<div id='$id' style='$style'>$text</div>"
    private fun expect(source: String, vararg expected: JwCourse) = assertJwRoutes("hnust", source, expected.toList())

    @Test fun `隐藏课程样本保留全部字段与拆开的周次`() {
        val source = jwClasspathText("jw_fixtures/hnust-urp/hnust_kbtable_hidden_div.html")
        assertEquals(
            """
            高等数学|张老师|主楼A101|1|1-2|1-16|0
            大学英语|李老师|文科楼B202|2|3-4|2-15|0
            大学英语|李老师|文科楼B202|2|3-4|17-17|0
            线性代数|王老师|理科楼C303|3|5-6|3-12|0
            大学物理|赵老师|实验楼D404|4|7-8|1-16|0
            计算机基础|陈老师|信息楼E505|5|9-10|5-12|0
            """.trimIndent(),
            jwRows(JwHnustParser(source, 0).generateCourseList()),
        )
    }

    @Test fun `现代页面可见与隐藏副本只算一次而旧模式按显隐取其一`() {
        val content = "课程甲<br>张<br>1-2周<br>A"
        val lesson = JwCourse("课程甲", "A", "张", 1, 1, 2, 1, 2)
        val visible = page(block("1-1", content))
        val hidden = page(block("1-1", content, "display: none;"))
        for (source in listOf(visible, hidden, page(block("1-1", content) + block("1-2", content, "display:none;"))))
            expect(source, lesson)
        for ((mode, source, count) in listOf(Triple(0, visible, 0), Triple(0, hidden, 1), Triple(1, visible, 1), Triple(1, hidden, 0)))
            assertEquals("oldQzType=$mode $source", count, JwHnustParser(source, mode).generateCourseList().size)
    }

    @Test fun `同一格内每门课的班级备注教师教室与单双周互不串用`() {
        expect(page("", block("5-2", "课程甲<br/>一班<br/>张<br/>1-5单周,8-10双周<br/>A<br/>课程乙<br/>李<br/>7周,12周<br/>B")),
            JwCourse("课程甲", "A", "张", 2, 9, 10, 1, 5, 1, note = "一班"),
            JwCourse("课程甲", "A", "张", 2, 9, 10, 8, 10, 2, note = "一班"),
            JwCourse("课程乙", "B", "李", 2, 9, 10, 7, 7),
            JwCourse("课程乙", "B", "李", 2, 9, 10, 12, 12))
    }

    @Test fun `非法周次节次与越界列不产生课程且不影响后一门`() {
        fun one(id: String) = block(id, "坏节<br>张<br>1周<br>A")
        expect(page(block("1-1", "负周<br>张<br>-1-4周<br>A<br>坏周<br>李<br>1.5周<br>B<br>有效课<br>王<br>7周<br>C") +
            one("0-1") + one("x2-1") + one("2147483647-1")), JwCourse("有效课", "C", "王", 1, 1, 2, 7, 7))
        val outside = one("1-1")
        expect("<table id='kbtable'><tr><td>$outside</td>${"<td></td>".repeat(7)}<td>$outside</td></tr></table>")
        for (name in listOf("hnust_empty_kbtable", "hnust_login_page")) expect(jwClasspathText("jw_fixtures/hnust-urp/$name.html"))
    }
}
