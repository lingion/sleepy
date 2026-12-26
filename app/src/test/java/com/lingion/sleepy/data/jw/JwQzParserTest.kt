package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 强智 #kbtable 家族（qz、qz_br、qz_with_node）与 2017、2024 两代新页面。 */
class JwQzParserTest {
    private val blank = "<td></td>"
    private fun course(start: Int = 5, end: Int = 6, first: Int = 2, last: Int = 8, type: Int = 0, day: Int = 1, name: String = "离散数学") =
        JwCourse(name, "理科楼305", "陈老师", day, start, end, first, last, type)
    private fun title(name: String, value: String) = "<font title='$name'>$value</font><br>"
    private fun time(value: String) = title("周次(节次)", value)
    private fun block(time: String, name: String = "离散数学") = "$name<br>${title("老师", "陈老师")}${title("教室", "理科楼305")}$time"
    private fun table(content: String, days: String = "一二三四五六日") = "<table id='kbtable'><tr><th>节次</th>${days.map { "<th>星期$it</th>" }.joinToString("")}</tr>" +
        "<tr><td>上午</td><td>$content</td>${blank.repeat(6)}</tr></table>"
    private fun cell(content: String) = "<div class='kbcontent'>$content</div>"
    private fun expect(label: String, html: String, vararg expected: JwCourse) {
        for (type in listOf("qz", "qz_with_node")) assertJwRoutes(type, html, expected.toList(), "$type $label")
        assertEquals("自动识别 $label", expected.toList(), JwParserRegistry.selectBest(html).first)
    }

    @Test fun `三份采集样本逐门还原，空表返回空`() {
        assertEquals("qz_br", """
            高等数学|张老师|教一101|1|1-2|1-16|0
            大学英语|王老师|外语楼302|3|1-2|2-16|0
            线性代数|李老师|教二205|1|3-4|1-16|0
            思政|赵老师|综合楼401|5|3-4|5-12|0
            数据结构实验|孙老师|实验楼303|4|5-6|10-17|0
            大学物理|周老师|物理楼501|1|9-10|1-16|0
            计算机网络|吴老师|信息楼201|1|9-10|5-15|0
            计算机网络|吴老师|信息楼201|1|9-10|17-17|0
        """.trimIndent(), jwRows(JwQzBrParser(jwClasspathText("jw_fixtures/qz-br-withnode/timetable_qzbr_normal.html")).generateCourseList()))
        assertEquals("标题里空格分隔周次与节次", """
            大学英语|王老师|外语楼302|1|1-2|1-16|0
            高等数学|张老师|教一101|3|1-2|3-15|1
            数据结构|李老师|教二205|3|3-4|1-16|0
            体育|孙老师|体育馆|5|3-4|1-16|0
            大学物理实验|赵老师|实验楼303|2|5-6|5-12|0
            计算机网络|吴老师|信息楼201|1|9-10|1-16|0
        """.trimIndent(), jwRows(JwQzWithNodeParser(jwClasspathText("jw_fixtures/qz-br-withnode/timetable_qzbr_withnode_space.html")).generateCourseList()))
        assertEquals("周次与节次各占一个标题", """
            大学英语|王老师|外语楼302|1|1-2|1-16|0
            高等数学|张老师|教一101|3|1-2|3-15|1
            数据结构|李老师|教二205|2|3-4|1-16|0
            大学物理|周老师|物理楼501|1|5-6|5-15|0
            大学物理|周老师|物理楼501|1|5-6|17-17|0
        """.trimIndent(), jwRows(JwQzWithNodeParser(jwClasspathText("jw_fixtures/qz-br-withnode/timetable_qzbr_withnode_split_title.html")).generateCourseList()))
        assertEquals(emptyList<JwCourse>(), JwQzBrParser(jwClasspathText("jw_fixtures/qz-br-withnode/timetable_kbtable_empty.html")).generateCourseList())
        assertEquals(emptyList<JwCourse>(), JwQzWithNodeParser(jwClasspathText("jw_fixtures/qz-br-withnode/timetable_kbtable_empty.html")).generateCourseList())
    }

    @Test fun `缺少课表容器时每个变体都抛出同一种可诊断异常`() {
        for (html in listOf("<html><body>no timetable</body></html>", jwClasspathText("jw_fixtures/qz-br-withnode/login_page.html")))
            for (parser in listOf(JwQzParser(html), JwQzBrParser(html), JwQzWithNodeParser(html), JwQzCrazyParser(html))) {
                val name = parser.javaClass.simpleName
                val attempt = assertThrows(name, JwParseException::class.java) { parser.generateCourseList() }.attempts.first()
                assertEquals(name, listOf("JwQzParser", 0, "NO_TABLE_CONTAINER_MARKER"), attempt.run { listOf(parserName, courseCount, exception) })
            }
    }

    @Test fun `周次与节次的每种写法`() {
        fun one(label: String, time: String, vararg expected: JwCourse) = expect(label, table(cell(block(time))), *expected)
        one("单双标记只管本段", time("1-5(单),8(周)[5-6节]"), course(5, 6, 1, 5, 1), course(5, 6, 8, 8))
        one("四种分隔符", time("2、4，6\\8(周) [5-6节]"), *listOf(2, 4, 6, 8).map { course(5, 6, it, it) }.toTypedArray())
        one("单值", time("7周[2节]"), course(2, 2, 7, 7))
        one("独立标题与紧凑节次", title("周次", "2-8周") + title("节次", "0102节"), course(1, 2))
        one("写在选课人数第二行", title("选课人数", "40<br>2-8(周)[5-6节]"), course())
        one("四位数字按两位一节", time("2-8周[9899节]"), course(98, 99))
        one("三位节次", time("2-8周 100-101节"), course(100, 101))
        one("不连续节次", time("2-8周[99,101节]"), course(99, 99), course(101, 101))
        one("上限", time("2-8周[1-366节]"), course(1, 366))
        one("坏周段不带走好周段", time("2-2147483648周,5-6周[1-2节]"), course(1, 2, 5, 6))
    }

    @Test fun `写明却无效的周次或节次拒绝整条，不退回行号，也不挡住下一门课`() {
        val good = block(time("2-8周[5-6节]"))
        for (bad in listOf("", time("待定[5-6节]"), time("8-2(周)[5-6节]"), time("2-9223372036854775808周[5-6节]")) +
            listOf("0-2", "6-5", "待定", "367", "366-367", "1-2147483648", "2147483648").map { time("2-8(周)[$it 节]") }) {
            expect("单独出现 $bad", table(cell(block(bad, "坏课"))))
            expect("后接好课 $bad", table(cell(block(bad, "坏课") + "-----<br>" + good)), course())
        }
    }

    @Test fun `单元格结构与星期列`() {
        val first = block(time("2-8(周)[5-6节]")); val second = block(time("10-12(周)[9-10节]"), "实验课")
        val both = arrayOf(course(), course(9, 10, 10, 12, name = "实验课"))
        expect("多层容器加短横分隔", table("<div><div>${cell("$first-----$second")}</div></div>"), *both)
        expect("无分隔线的相邻课程", table(cell(first + second)), *both)
        expect("周日在最左", table(cell(first), "日一二三四五六"), course(day = 7))
        val aliases = "离散数学<br><span title='教师'>陈老师</span><br><span title='上课地点'>理科楼305</span><br><span title='周次(节次)'>2-8(周)[5-6节]</span>"
        expect("教师与上课地点别名", table(cell(aliases)), course())
        val inferred = table(cell(block(time("2-8(周)"), "<b>信号 &amp; 系统</b>"))).replace("<tr><td>上午", "<tr>${blank.repeat(7)}</tr><tr><td>上午")
        for (parser in listOf(JwQzParser(inferred), JwQzBrParser(inferred)))
            assertEquals("未写节次时按所在行推算，空行仍占位", listOf(course(3, 4, name = "信号 & 系统")), parser.generateCourseList())
        fun lone(cells: String) = "<table id='kbtable'><tr>$cells</tr></table>"
        expect("不足七列时去掉节次列再从周一数起", lone("<td>第一节</td><td>${cell(first)}</td>"), course())
        expect("合并列无法确定星期", lone("<td colspan='2'>${cell(first)}</td>"))
        assertEquals("qz_br 课名不混入后续字段", listOf(course()), JwQzBrParser(table(cell(aliases))).generateCourseList())
    }

    @Test fun `2024 版提示层逐条解析，缺节次不猜`() {
        fun tip(time: String, name: String = "离散数学") = "<li class='qz-toolitiplists'><div class='qz-tooltipContent-title'>$name</div>" +
            listOf("老师：陈老师", "地点：理科楼305", "时间：$time").joinToString("") { "<div class='qz-tooltipContent-detailitem'>$it</div>" } + "</li>"
        fun page(content: String) = "<table><tr><td>上午</td><td name='kbDataTd'></td><td name='kbDataTd'><ul>$content</ul></td>${"<td name='kbDataTd'></td>".repeat(5)}</tr></table>"
        val html = page(tip("1-5单周,8周[3-4节]") + tip("2-6双周[100-101节]", "实验课") + tip("1-5周", "缺节次") + tip("2-2147483648周[1-2节]", "坏周次") + tip("2-4周[1-2147483648节]", "坏节次"))
        for (type in listOf("qz", "qz_2024")) assertJwRoutes(type, html, listOf(course(3, 4, 1, 5, 1, 2), course(3, 4, 8, 8, 0, 2), course(100, 101, 2, 6, 2, 2, "实验课")), type)
        val parser = JwQzParser(html)
        assertEquals(100, parser.confidence())
        assertTrue("qz-2024-tooltip" in parser.matchedFeatures())
    }

    @Test fun `2017 版表头与表体分离，末行为三节，斜杠写法以写明节次为准`() {
        fun page(days: String, timing: String = "1-5周(单)"): String {
            fun wrap(content: String) = "<td><div class='cell' style='text-align: center;'>$content</div></td>"
            val content = "<div>${listOf("离散数学", "陈老师", "课程属性", timing, "理科楼305").joinToString("") { "<div>$it</div>" }}</div>"
            return "<table class='el-table__header'><tr><th>节次</th>${days.map { "<th><div>星期$it</div></th>" }.joinToString("")}</tr></table>" +
                "<table class='el-table__body'><tbody>${"<tr>${wrap("").repeat(7)}</tr>".repeat(2)}<tr>${wrap(content)}${wrap("").repeat(6)}</tr></tbody></table>"
        }
        for ((days, day) in listOf("一二三四五六日" to 1, "日一二三四五六" to 7)) assertJwRoutes("qz_2017", page(days), listOf(course(5, 7, 1, 5, 1, day)), days)
        assertEquals(listOf(course(3, 4, 1, 5, 1, 7)), JwQzParser(page("日一二三四五六", "理科楼305/3-4节/1-5周(单)")).generateCourseList())
        val parser = JwQzParser(page("一二三四五六日"))
        assertEquals(100, parser.confidence())
        assertTrue("qz-2017-element-table" in parser.matchedFeatures())
    }
}
