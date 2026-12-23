package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 青果正选报表（pageRpt 第 11 列、reportArea 第 13 列）与同页的旧式星期网格。kg_zx 与 kingo_zx 共用同一解析器。 */
class JwKingoZxParserTest {
    private fun table(timing: String, name: String = "实验", last: Int = 10, credit: String = "2.5", teacher: String = "张老师[T01]"): String {
        val cells = MutableList(last + 1) { "" }
        cells[1] = "[EX01]$name"; cells[2] = credit; cells[4] = teacher; cells[last] = timing
        return "<table><tr style='height:20px'>${cells.joinToString("") { "<td>$it</td>" }}</tr></table>"
    }
    private fun pageRpt(vararg tables: String) = "<div id='pageRpt'>${tables.joinToString("")}<span>选定</span></div>"
    private fun reportArea(timing: String) = "<div id='reportArea'>${table("<font>$timing</font>", last = 12)}</div>"
    private fun grid(vararg cells: String) = "<table id='mytable'><tr>${cells.joinToString("")}</tr></table>"
    private fun cell(content: String) = "<td class='td'><div>$content</div></td>"
    private fun c(room: String, day: Int, start: Int, end: Int, first: Int, last: Int, type: Int = 0, name: String = "实验", teacher: String = "张老师", credit: Float = 2.5f) =
        JwCourse(name, room, teacher, day, start, end, first, last, type, credit = credit)
    private fun expect(label: String, source: String, vararg expected: JwCourse) {
        for (type in listOf("kingo_zx", "kg_zx")) assertJwRoutes(type, source, expected.toList(), "$type $label")
        assertDeclaredHtmlFrame("kingo_zx", source, expected.toList())
    }

    @Test fun `采集样本自动识别并保留全部字段`() {
        val source = jwResource("kingo-zx/kingo_zx_sample.html")
        val expected = arrayOf(c("XB309", 1, 5, 6, 1, 16, name = "线性代数", teacher = "赵老师", credit = 0f),
            c("主楼", 3, 1, 2, 2, 8, name = "线性代数", teacher = "赵老师", credit = 0f))
        expect("样本", source, *expected)
        assertEquals(expected.toList(), JwParserRegistry.selectBest(source).first)
        assertEquals(90, JwKingoZxParser(source).confidence())
        assertTrue("pageRpt" in FrameTraversalTree.findAnchors(source))
        assertTrue("mytable" in FrameTraversalTree.findAnchors("<table id='mytable'></table>"))
    }

    @Test fun `报表时间的每种写法都解析为同一含义`() {
        expect("不连续周次", pageRpt(table("[1-3,7-9周]星期一[1-2节]/A")), c("A", 1, 1, 2, 1, 3), c("A", 1, 1, 2, 7, 9))
        expect("唯一的单双标记管住全部片段", pageRpt(table("[1-5单周,8-12周]星期三[3-4节]/A")),
            c("A", 3, 3, 4, 1, 5, 1), c("A", 3, 3, 4, 9, 11, 1))
        expect("星期节次在前时单独写出的周不受单双标记影响", pageRpt(table("二 3-4节 单 [2,4-8周]/B")),
            c("B", 2, 3, 4, 2, 2), c("B", 2, 3, 4, 5, 7, 1))
        expect("标记写在周次开头", pageRpt(table("[双2-8周]星期二[1-2节]/B")), c("B", 2, 1, 2, 2, 8, 2))
        expect("星期节次周次顺序且一格两行", pageRpt(table("星期四 3-4节 1-16周/A<br>周日 5-6节 2-14周 双/B")),
            c("A", 4, 3, 4, 1, 16), c("B", 7, 5, 6, 2, 14, 2))
        expect("reportArea 用半角宽空格分教室并保留断开的节次", reportArea("[1-7周单]周日[5-6节]\u2002A<br>[1周]周五[1,3节]\u2002B"),
            c("A", 7, 5, 6, 1, 7, 1), c("B", 5, 1, 1, 1, 1), c("B", 5, 3, 3, 1, 1))
        expect("网课后缀补在线地点", pageRpt(table("[1-8周]星期一[1-2节]/", name = "网课m")), c("在线", 1, 1, 2, 1, 8, name = "网课m"))
        expect("长周次不截断", pageRpt(table("[31,61周]星期一[1-2节]/A")), c("A", 1, 1, 2, 31, 31), c("A", 1, 1, 2, 61, 61))
        expect("高节次不截断", pageRpt(table("[1-3周]星期五[31-32节]/C")), c("C", 5, 31, 32, 1, 3))
        assertEquals("各自带标记时互不影响", setOf(1, 3, 5, 8, 10, 12),
            jwLessonSlots(JwKingoZxParser(pageRpt(table("[1-5单周,8-12双周]星期三[3-4节]/A"))).generateCourseList()).map { it.week }.toSet())
        for ((index, day) in "一二三四五六日".withIndex())
            assertEquals("周$day", index + 1, JwKingoZxParser(pageRpt(table("1-16周 周$day 5-6节/A"))).generateCourseList().single().day)
    }

    @Test fun `同一容器的多张报表各保留教师链接与学分`() {
        expect("两张表", pageRpt(table("[1周]星期一[1-2节]/A"), table("[2周]星期五[3-4节]/B", "英语", credit = "1", teacher = "<a>李师[T2]</a><a>王师[T3]</a>")),
            c("A", 1, 1, 2, 1, 1), c("B", 5, 3, 4, 2, 2, name = "英语", teacher = "李师 & 王师", credit = 1f))
        for (credit in listOf("invalid", "NaN", "Infinity", "-1"))
            expect("学分 $credit", pageRpt(table("[1-8周]星期三[3-4节]/A", credit = credit)), c("A", 3, 3, 4, 1, 8, credit = 0f))
    }

    @Test fun `旧网格保留稀疏周次、空白列与傍晚节次`() {
        val sparse = grid("<td>节次</td>", cell("数据结构<br>钱<br>5,7,9,13-16,1-18 单[5-6]<br>A"), "<td></td>", cell("体育<br><br>李<br>1-8[傍晚]<br>操场"))
        assertEquals((1..17 step 2).flatMap { week -> listOf(5, 6).map { JwLessonSlot("数据结构", "钱", "A", 1, week, it) } }.toSet() +
            (1..8).map { JwLessonSlot("体育", "李", "操场", 3, it, 9) }, jwLessonSlots(JwKingoZxParser(sparse).generateCourseList()))
        expect("紧凑标记不影响下一格", grid("<td class='td'><div class='div1'><span class='xkinfo'>&nbsp;</span></div><div>数据结构&nbsp;王 1-3周[1-2]&nbsp;A</div></td>",
            cell("英语<br>李<br>2-6双周[3-4]<br>B")),
            c("A", 1, 1, 2, 1, 3, name = "数据结构", teacher = "王", credit = 0f), c("B", 2, 3, 4, 2, 6, 2, name = "英语", teacher = "李", credit = 0f))
        fun xkinfo(vararg cells: String) = "<div id='xkinfo'><table><tr>${cells.joinToString("")}</tr></table></div>"
        expect("xkinfo 周次开头的单双标记，空行忽略，缺行的格子跳过", xkinfo(cell("物理<br><br>陈<br>单1-7周[1-2]<br>C"), cell("化学<br>陈<br>双2-8周[1-2]<br>C"), cell("残缺<br>陈<br>1-8周[1-2]")),
            c("C", 1, 1, 2, 1, 7, 1, name = "物理", teacher = "陈", credit = 0f), c("C", 2, 1, 2, 2, 8, 2, name = "化学", teacher = "陈", credit = 0f))
        assertEquals("xkinfo 片段内的单周标记只管本段", setOf(1, 3, 5, 8, 9, 10, 11, 12),
            jwLessonSlots(JwKingoZxParser(xkinfo(cell("实验<br>张老师<br>1-5单周,8-12周[3-4节]<br>A"), "<td></td>")).generateCourseList()).map { it.week }.toSet())
        expect("xkinfo 高节次、节次列与傍晚", xkinfo("<td>节次</td>", cell("夜校<br>赵<br>2-4[31-32]<br>D"), "<td></td>", cell("体育<br>李<br>1-8[傍晚]<br>操场"), cell("溢出<br>李<br>1-2[1-2147483648]<br>A")),
            c("D", 1, 31, 32, 2, 4, name = "夜校", teacher = "赵", credit = 0f), c("操场", 3, 9, 9, 1, 8, name = "体育", teacher = "李", credit = 0f))
    }

    @Test fun `坏周次整条拒绝且不挡住独立网格，未知页面返回空`() {
        for (weeks in listOf("1-2,bad", "1-2,0", "1-2,9-3", "1-2,2147483648")) expect(weeks, pageRpt(table("[$weeks 周]星期一[1-2节]/A")))
        expect("网格坏周次", grid(cell("数学<br>王<br>1-2,bad周[1-2]<br>A")))
        expect("报表坏时用网格", pageRpt(table("[bad周]星期一[1-2节]/A")) + grid(cell("保留课<br>王<br>1-2周[1-2]<br>B")),
            c("B", 1, 1, 2, 1, 2, name = "保留课", teacher = "王", credit = 0f))
        expect("列数不足", "<div id='pageRpt'><table><tr><td>高等数学</td><td>张三</td><td>1-8周</td><td>六教</td></tr></table></div>")
        val expired = "<html><form action='/login'><input type='password'/></form></html>"
        expect("登录页", expired)
        assertEquals(0, JwKingoZxParser(expired).confidence())
    }
}
