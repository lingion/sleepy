package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 旧强智四种页面：JLICT 链接标题、CCUT 分组编号、CCSU 固定格编号、BASE 周次节次同行。 */
class JwOldQzParserTest {
    private fun super4(name: String) = jwFixture("old_qz_super/$name.html")
    private fun parse(source: String, type: String = "qz_old") = JwParserRegistry.parserFor(type, source).generateCourseList()
    private fun grid(block: String, header: String = "") =
        "<table id='kbtable'>$header<tr><td>节次</td><td>$block</td>${"<td></td>".repeat(6)}</tr></table>"
    private fun base(time: String, name: String = "课") = "<div>$name<br>T<br>$time<br>R</div>"
    private fun c(day: Int, start: Int, end: Int, first: Int, last: Int, type: Int = 0, name: String = "课") = JwCourse(name, "R", "T", day, start, end, first, last, type)

    @Test fun `采集样本逐门还原，声明的学校协议只认自己的页面`() {
        assertEquals("""
            高等数学|张老师|教一101|1|1-2|1-16|0
            大学英语|王老师|外语楼302|3|3-4|2-16|0
            线性代数|李老师|教二205|4|3-4|3-15|0
            数据结构|赵老师|实验楼303|2|5-6|5-12|0
            大学物理实验|孙老师|物理实验楼201|7|9-10|10-17|0
        """.trimIndent(), jwRows(parse(jwClasspathText("jw_fixtures/qz-old/timetable_kbtable_normal.html"))))
        assertEquals("隐藏块不导入", "高等数学|张老师|教一101|1|1-2|1-16|0", jwRows(parse(jwClasspathText("jw_fixtures/qz-old/timetable_kbtable_hidden.html"))))
        for (empty in listOf("timetable_kbtable_empty", "login_page")) assertEquals(empty, emptyList<JwCourse>(), parse(jwClasspathText("jw_fixtures/qz-old/$empty.html")))
        val all = listOf("jlict", "ccut", "ccsu", "base").joinToString("", transform = ::super4)
        for ((form, rows) in listOf(
            "jlict" to "标题课|示例教师|示例教室|1|1-2|1-8|1",
            "ccut" to "分组课|示例教师|示例教室|1|3-4|1-4|0\n分组课|示例教师|示例教室|1|3-4|9-12|0",
            "ccsu" to "固定格课|示例教师|示例教室|3|3-4|1-8|1",
            "base" to "基础课|示例教师|示例教室|1|1-2|1-4|0\n基础课|示例教师|示例教室|1|1-2|9-12|0",
        )) {
            val courses = parse(super4(form))
            assertEquals(form, rows, jwRows(courses))
            assertJwRoutes("qz_old", super4(form), courses, form)
            assertTrue(form, FrameTraversalTree.findAnchors(super4(form)).isNotEmpty())
            if (form == "base") continue
            assertJwRoutes("${form}_qz_old", all, courses, "$form 与其他布局同页")
            assertEquals(form, emptyList<JwCourse>(), JwParserRegistry.selectBest(super4("base"), "${form}_qz_old").first)
        }
    }

    @Test fun `多种布局同页时只取第一个有课的布局`() {
        val order = listOf("jlict", "ccut", "ccsu", "base")
        for (index in 0..2) assertEquals(order[index], parse(super4(order[index])), parse(order.drop(index).joinToString("", transform = ::super4)))
        assertEquals("靠前布局为空则后退", parse(super4("base")), parse("<div id='kb'><table><tr><th>节次</th></tr></table></div>" + super4("base")))
    }

    @Test fun `BASE 周次节次的每种写法`() {
        for ((time, expected) in listOf(
            "1-4,9-12双周[1节]" to listOf(c(1, 1, 1, 1, 4), c(1, 1, 1, 9, 12, 2)),
            "1-4单,9-12周[0304节]" to listOf(c(1, 3, 4, 1, 4, 1), c(1, 3, 4, 9, 12)),
            "1-2周[3132节]" to listOf(c(1, 31, 32, 1, 2)),
            "65周[100-101节]" to listOf(c(1, 100, 101, 65, 65)),
        )) assertEquals(time, expected, parse(grid(base(time))))
        assertEquals("教师与教室留空", listOf(JwCourse("课", "", "", 1, 3, 3, 3, 3)), parse(grid("<div>课<br><br>3周[3节]<br></div>")))
        assertEquals("嵌套容器内两门课", listOf(c(1, 1, 1, 1, 1, name = "A"), c(1, 2, 2, 2, 2, name = "B")),
            parse(grid("<div><div>A<br>T<br>1周[1节]<br>R<br>B<br>T<br>2周[2节]<br>R</div></div>")))
        assertEquals("同一门课第二次安排沿用课名", listOf(JwCourse("A", "R1", "T1", 1, 1, 1, 1, 1), JwCourse("A", "R2", "T2", 1, 3, 3, 2, 2)),
            parse(grid("<div>A<br>T1<br>1周[1节]<br>R1<br>T2<br>2周[3节]<br>R2</div>")))
    }

    @Test fun `坏记录整条拒绝且不影响后面的课`() {
        for (time in listOf("4-2周[1节]", "0周[1节]", "367周[1节]", "99999999999周[1-2节]", "周[1节]", "1周[4-2节]", "1周[0-2节]", "1周[367-368节]", "1周[2147483648节]"))
            assertEquals(time, listOf(c(1, 3, 3, 2, 2, name = "好")), parse(grid(base(time, "坏") + base("2周[3节]", "好"))))
        assertTrue("隐藏的上级容器", parse(grid("<div style='display: none !important'>${base("1周[1节]")}</div>")).isEmpty())
        assertTrue("合并列无法确定星期", parse(grid(base("1周[1节]")).replace("<td><div>", "<td colspan='2'><div>")).isEmpty())
        assertTrue("缺少节次列", parse("<table id='kbtable'><tr><td>${base("1周[1节]")}</td></tr></table>").isEmpty())
    }

    @Test fun `星期由表头或列位置决定，末尾缺列不影响已有列`() {
        val header = "<tr><th>节</th>${"日一二三四五六".map { "<th>星期$it</th>" }.joinToString("")}</tr>"
        assertEquals(listOf(c(7, 1, 1, 1, 1)), parse(grid(base("1周[1节]"), header)))
        val short = grid(base("1周[1节]")).replace("<td></td>".repeat(6), "")
        assertEquals(listOf(c(1, 1, 1, 1, 1)), parse(short))
    }

    @Test fun `编号与行号布局保留高节次并拒绝越界或矛盾编号`() {
        fun numbered(id: String, weeks: String = "1-2") = "<div id='$id'>课<br>占位<br>T<br>${weeks}周<br>R</div>"
        assertEquals("CCUT 第十六组", listOf(c(1, 31, 32, 1, 2)), parse(grid(numbered("16-1")), "ccut_qz_old"))
        for (id in listOf("0-1", "184-1", "999999999999999999-1", "2-3")) assertTrue("CCUT $id", parse(grid(numbered(id)), "ccut_qz_old").isEmpty())
        assertEquals("CCSU 单独一格即可", listOf(c(3, 1, 2, 100, 101)), parse(numbered("1-3-2", "100-101"), "ccsu_qz_old"))
        assertTrue("CCSU 只有五组", parse(numbered("6-1-2"), "ccsu_qz_old").isEmpty())
        assertTrue("CCUT 缺教室行", parse(grid("<div id='1-1'>T<br>1周<br>R</div>"), "ccut_qz_old").isEmpty())
        fun title(weeks: String) = "编号：0&#10;类别：0&#10;名称：课&#10;教师：T&#10;备注：0&#10;周次：${weeks}&#10;教室：R"
        for ((weeks, expected) in listOf("1-7,11-15单" to listOf(c(1, 31, 32, 1, 7, 1), c(1, 31, 32, 11, 15, 1)), "1-4单,9-12" to listOf(c(1, 31, 32, 1, 4, 1), c(1, 31, 32, 9, 12)))) {
            val page = "<div id='kb'><table><tr><th>节次</th></tr>${"<tr><td></td></tr>".repeat(15)}<tr><td>节次</td><td><a title='${title(weeks)}'>课程</a></td></tr></table></div>"
            assertEquals("JLICT 第十六行，只有末尾单双才管住全部周段：$weeks", expected, parse(page, "jlict_qz_old"))
            assertTrue("网页采集能认出单引号写法", FrameTraversalTree.findAnchors(page).isNotEmpty())
        }
    }
}
