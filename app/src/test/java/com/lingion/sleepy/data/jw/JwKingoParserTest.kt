package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新青果三种页面（mytable 网格、表头式列表、kbDiv）按顺序降级，最后退回经典 EAMS TaskActivity。 */
class JwKingoParserTest {
    private val week = "一二三四五六日".map { "星期$it" }
    private fun expect(label: String, source: String, vararg expected: JwCourse) {
        assertJwRoutes(JwProtocol.TYPE_KINGO_NEW, source, expected.toList(), label)
        assertEquals("$label 自动识别", expected.toList(), JwParserRegistry.selectBest(source).first)
    }
    private fun div(vararg lines: String) = "<div>${lines.joinToString("<br>")}</div>"
    private fun mytable(cells: String) = "<table id='mytable'><tr>$cells</tr></table>"
    private fun kbDiv(rows: String) = "<table id='kbDiv'><tbody>$rows</tbody></table>"

    @Test fun `带时段列与跨行单元格的七天网格逐门还原`() {
        val source = """<table id="mytable">
            <tr class="H"><th>时段</th><th>节次</th>${week.joinToString("") { "<th>$it</th>" }}</tr>
            <tr><td rowspan="2">上午</td><td>第1-2节</td>
                <td>${div("复变函数与积分变换", "李秋缘", "1-2周[1-2节]", "1A18-523")}</td>
                <td></td><td></td><td></td><td></td><td></td><td>${div("中华民族共同体概论", "卢悦", "1-4周[1-2节]")}</td></tr>
            <tr><td>第3-4节</td><td>${div("大学英语卓越3", "麻艳梅", "2-4周(双)[3-4节]", "语音实验室（4）")}</td>
                <td>${div("公共体育3", "刘阳", "1-5周[3-4节]")}</td><td></td><td></td><td></td><td></td><td></td></tr>
            <tr><td rowspan="2">下午</td><td>第5-6节</td><td></td><td></td><td></td><td></td>
                <td>${div("大学物理实验（下）", "刘景林", "2-5周[5-6节]")}</td>
                <td>${div("理论力学", "赵月明", "8-8周[5-6节]", "1A01-308（北侧）")}</td><td></td></tr>
            <tr><td>第7-8节</td><td></td><td>${div("电工与电子技术A实验（上）", "张良(信息)", "3-4周[7-8节]", "实训楼A303")}</td>
                <td>${div("三维建模技术", "颜兵兵", "11-11周[7-8节]")}</td><td></td><td></td><td></td>
                <td>${div("形势与政策", "张宏伟", "8-8周[7-8节]")}</td></tr>
            <tr><td>晚上</td><td>第9-10节</td><td></td><td>${div("电工与电子技术A（上）", "李丽敏", "3-6周[9-10节]", "1A18-601")}</td>
                <td></td><td></td><td></td><td></td><td></td></tr></table>"""
        assertEquals("""
            复变函数与积分变换|李秋缘|1A18-523|1|1-2|1-2|0
            中华民族共同体概论|卢悦||7|1-2|1-4|0
            大学英语卓越3|麻艳梅|语音实验室（4）|1|3-4|2-4|2
            公共体育3|刘阳||2|3-4|1-5|0
            大学物理实验（下）|刘景林||5|5-6|2-5|0
            理论力学|赵月明|1A01-308（北侧）|6|5-6|8-8|0
            电工与电子技术A实验（上）|张良(信息)|实训楼A303|2|7-8|3-4|0
            三维建模技术|颜兵兵||3|7-8|11-11|0
            形势与政策|张宏伟||7|7-8|8-8|0
            电工与电子技术A（上）|李丽敏|1A18-601|2|9-10|3-6|0
        """.trimIndent(), jwRows(JwKingoParser(source).generateCourseList()))
    }

    @Test fun `星期由表头与占位列决定，td 样式类不改变归属`() {
        val blank = "<td class='td'></td>"
        expect("跨行课程占住周一列", """<table id="mytable"><tr class="H"><th>时段</th><th>节次</th>${week.joinToString("") { "<th>$it</th>" }}</tr>
            <tr><td rowspan="2">上午</td><td rowspan="2">1-4节</td><td class="td" rowspan="2">${div("周一实验", "教师甲", "1-8周[1-4节]", "实验室甲")}</td>${blank.repeat(6)}</tr>
            <tr><td class="td">${div("周二实验", "教师乙", "2-10双[3-4节]", "实验室乙")}</td>${blank.repeat(5)}</tr></table>""",
            JwCourse("周一实验", "实验室甲", "教师甲", 1, 1, 4, 1, 8), JwCourse("周二实验", "实验室乙", "教师乙", 2, 3, 4, 2, 10, 2))
        expect("周日在最左列且有课程没有教室", """<table id="mytable"><tr class="H"><th colspan="2">时段</th>${(listOf("星期日") + week.dropLast(1)).joinToString("") { "<th>$it</th>" }}</tr>
            <tr><td>下午</td><td>第5节</td><td class="td">${div("周日实验", "教师甲", "3-9周[5节]", "实验室甲")}</td>
            <td class="td">${div("周一实验", "教师乙", "2-8周[5节]")}</td>${blank.repeat(5)}</tr></table>""",
            JwCourse("周日实验", "实验室甲", "教师甲", 7, 5, 5, 3, 9), JwCourse("周一实验", "", "教师乙", 1, 5, 5, 2, 8))
    }

    @Test fun `xkinfo 紧凑块只影响所在单元格`() {
        val mark = "<div class='div1'><span class='xkinfo'>&nbsp;</span></div>"
        expect("空格分隔的单行", mytable("<td class='td'>$mark<div>离散数学&nbsp;张老师 1-8周[3-4节]&nbsp;&nbsp;教学楼201</div></td>"),
            JwCourse("离散数学", "教学楼201", "张老师", 1, 3, 4, 1, 8))
        expect("换行分隔，下一格为普通块", mytable("<td>$mark${div("大学物理", "李四&nbsp;1-8周[5-6节]", "实验楼201")}</td><td>${div("普通课", "李老师", "1-7周 (单)[3-4节]", "B202")}</td>"),
            JwCourse("大学物理", "实验楼201", "李四", 1, 5, 6, 1, 8), JwCourse("普通课", "B202", "李老师", 2, 3, 4, 1, 7, 1))
    }

    @Test fun `坏节次与坏周次只丢弃自己，合法上限与傍晚节次保留`() {
        fun block(name: String, weeks: String, nodes: String) = div(name, "李老师", "$weeks[$nodes]", "B202")
        val bad = listOf("0节", "-1节", "5-3节", "367节", "2147483648节", "31-2147483648节", "1,3,5节").map { block("坏节次 $it", "1-7周", it) } +
            listOf("-1-8周", "1-2-3周", "999999999999999999周", "无周次").map { block("坏周次 $it", it, "1-2节") }
        fun ok(start: Int, end: Int, first: Int, last: Int, type: Int = 0) = JwCourse("有效", "B202", "李老师", 1, start, end, first, last, type)
        expect("混排", mytable("<td>${bad.joinToString("")}${block("有效", "1-8周(单),10-12周(双)", "3-4节")}${block("有效", "1-15周（单）", "傍晚")}${block("有效", "1-7周", "365-366节")}</td>"),
            ok(3, 4, 1, 8, 1), ok(3, 4, 10, 12, 2), ok(9, 9, 1, 15, 1), ok(365, 366, 1, 7))
        for (block in bad) assertTrue(block, WakeUpCompat.parseKingoSuperHtml(mytable("<td>$block</td>")).isEmpty())
    }

    @Test fun `旧青果稀疏网格按新旧任一协议解析结果相同`() {
        val source = mytable("<td>节次</td><td class='td'>${div("数据结构", "钱老师", "5,7,9,13-16,1-18 单[5-6]", "教2-301")}</td><td class='td'>${div("大学英语", "孙老师", "2-8 双[1-2]", "教1-102")}</td>")
        val old = JwKingoZxParser(source).generateCourseList()
        assertEquals((1..17 step 2).toSet(), jwLessonSlots(old).filter { it.name == "数据结构" }.map { it.week }.toSet())
        expect("稀疏网格", source, *old.toTypedArray())
        assertTrue(JwParserRegistry.selectBest(source).second.any { it.type == JwProtocol.TYPE_KINGO_NEW && it.courseCount == old.size })
    }

    @Test fun `表头式列表按列名取值，学分与单双周写进数据库实体`() {
        fun list(credit: String?, parity: String = "单", weeks: String = "1-5", nodes: String = "周日[100-101节]", reversed: Boolean = false): String {
            val columns = listOfNotNull("课程" to "[MA101]高等数学", "教师" to "[T01]张老师", "地点" to "A101", "节次" to nodes,
                "周次" to weeks, "单双周" to parity, credit?.let { "学分" to it }).let { if (reversed) it.reversed() else it }
            return "<table><thead><tr>${columns.joinToString("") { "<td>${it.first}</td>" }}</tr></thead><tbody><tr>${columns.joinToString("") { "<td>${it.second}</td>" }}</tr></tbody></table>"
        }
        fun c(first: Int = 1, last: Int = 5, type: Int = 1, credit: Float = 0f) = JwCourse("高等数学", "A101", "张老师", 7, 100, 101, first, last, type, credit = credit)
        expect("学分", list("2.5"), c(credit = 2.5f))
        expect("列顺序颠倒", list(" 3.0 ", reversed = true), c(credit = 3f))
        for (credit in listOf(null, "", "invalid", "-1", "NaN", "Infinity", "1e99")) expect("学分 $credit", list(credit), c())
        for (label in listOf("", "全", "全周", "每周", "无")) expect("单双周列为 $label", list("0", label, "1-6,9-12"), c(1, 6, 0), c(9, 12, 0))
        expect("双周", list("0", "双周", "2-6"), c(2, 6, 2))
        for ((index, day) in "一二三四五六日天".withIndex()) assertEquals("周$day", minOf(index + 1, 7), JwKingoParser(list("2.5", nodes = "周$day[1-2节]")).generateCourseList().single().day)
        expect("只有必需列，th 表头与星期写法", "<table><thead><tr><th>课程</th><th>节次</th><th>周次</th></tr></thead><tbody><tr><td>算法</td><td>星期三[3-4节]</td><td>1-8</td></tr></tbody></table>",
            JwCourse("算法", "", "", 3, 3, 4, 1, 8))
        val entity = JwImportViewModel(android.app.Application()).toCourseEntities(JwKingoParser(list("2.5")).generateCourseList(), 9L, "#FF6750A4").single()
        assertEquals(listOf(7, 100, 2, 1, 5, 1, 2.5f), entity.run { listOf(day, startNode, step, startWeek, endWeek, type, credit) })
    }

    @Test fun `kbDiv 以行号为节次，课名括号与末位教室不混淆`() {
        val blank = "<td></td>"
        expect("五天网格", kbDiv("<tr>$blank<td>高等数学(下)(1-8 A101)</td>${blank.repeat(3)}</tr>"), JwCourse("高等数学(下)", "A101", "", 2, 1, 1, 1, 8))
        expect("节次列加七天，课名带数字括号，教室取最后一段", kbDiv("<tr><td>节次1</td>${blank.repeat(2)}<td>大学英语(2)(1-16周 中间字段 A101)</td>${blank.repeat(4)}</tr>"),
            JwCourse("大学英语(2)", "A101", "", 3, 1, 1, 1, 16))
        expect("第三十一行", kbDiv("<tr>${blank.repeat(7)}</tr>".repeat(30) + "<tr>$blank<td>实验(1-7周单 B202)</td>${blank.repeat(5)}</tr>"),
            JwCourse("实验", "B202", "", 2, 31, 31, 1, 7, 1))
        val a = "电力电子技术"; val lab = "3213电力电子技术实验室"
        assertEquals("一格多门课且末尾单双管住各段", """
            $a||$lab|4|1-1|6-17|2
            $a||$lab|1|2-2|3-4|2
            $a||$lab|1|2-2|8-11|2
            $a||$lab|1|2-2|3-4|1
            $a||$lab|1|2-2|8-11|1
            $a||$lab|4|2-2|3-4|2
            $a||$lab|4|2-2|7-7|0
        """.trimIndent(), jwRows(JwKingoParser(kbDiv("""
            <tr><td>时段</td><td>节次</td>${week.joinToString("") { "<td>$it</td>" }}</tr>
            <tr><td>上午</td><td>1(08:00-08:50)</td>${blank.repeat(3)}<td>$a(6-17双周 $lab)</td>${blank.repeat(3)}</tr>
            <tr><td>2(09:00-09:50)</td><td>$a(3-4,8-11双周 $lab)<br>$a(3-4,8-11单周 $lab)</td>${blank.repeat(2)}
                <td>$a(3-4双周 $lab) $a(7 $lab)</td>${blank.repeat(3)}</tr>""")).generateCourseList()))
    }

    @Test fun `旧目录声明可退回 EAMS，全部失败时汇总每条链的原因`() {
        val eams = """<script>var unitCount=12; var activity=null;
            activity=new TaskActivity('T1','孙老师','C1','高等代数(上)','R1','博学楼A-302','010101');
            index=3*unitCount+2; table0.marshalTable(1,1,5);</script>"""
        assertEquals(listOf(1, 3, 5).map { JwCourse("高等代数(上)", "博学楼A-302", "孙老师", 4, 3, 3, it, it) }, JwKingoParser(eams).generateCourseList())
        val error = assertThrows(IllegalStateException::class.java) { JwKingoParser("<html><body></body></html>").generateCourseList() }
        for (chain in listOf("chain1", "chain2", "chain3")) assertTrue(chain, chain in error.message.orEmpty())
    }
}
