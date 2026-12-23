package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** jz 协议的两种网页：Element UI 页面与 CourseFormTable 表格；课程 JSON 数组见 JwXbellsoftOccurrenceTest。 */
class JwJzParserTest {
    private fun block(timing: String, name: String = "实验") = "<div style='position:relative'><div></div><div></div><div style='display:none'>摘要</div>" +
        "<div>$name</div><div>王老师</div><div>班级</div><div>$timing</div><div>A101</div></div>"
    private fun row(label: String, content: String = "") = "<tr><td>$label</td>${(1..7).joinToString("") { "<td>${if (it == 3) content else ""}</td>" }}</tr>"
    private fun page(rows: String) = "<div class='el-table__body-wrapper'><table><tbody>$rows</tbody></table></div>"
    private fun parse(source: String) = JwParserRegistry.parserFor("jz", source).generateCourseList()
    private fun c(start: Int, end: Int, first: Int = 1, last: Int = 7, type: Int = 1) = JwCourse("实验", "A101", "王老师", 3, start, end, first, last, type)

    @Test fun `真实页面逐门还原`() = assertEquals("""
        大学英语Ⅲ[A班]|叶邵宁|5B402|1|3-4|1-16|0
        体育Ⅲ[排球分组25]|邵东明|华山排球场|2|3-4|1-16|0
        合同法总论|魏旭|5C804|4|3-4|1-8|0
        毛泽东思想和中国特色社会主义理论体系概论[人文01]|刘俐|5D405|2|8-9|1-16|0
        刑法分论|林友|5D506|3|8-9|1-16|0
        毛泽东思想和中国特色社会主义理论体系概论[人文01]|刘俐|5D405|4|8-9|1-16|0
        刑法分论|林友|5B805|5|8-9|1-16|0
        知识产权法(理论)|杜菁|5B703|1|10-12|1-12|0
        知识产权法(理论)|杜菁|5B703|1|10-11|13-14|0
        合同法总论|魏旭|5C801|2|10-11|1-8|0
        大学生职业生涯发展与就业力提升|李玮舜|5D605|3|10-11|1-8|0
        民事诉讼法(理论)|赵蕾|5C504|4|10-11|1-10|0
        担保法(理论)|田屹|5B303|3|13-15|1-10|0
        担保法(理论)|田屹|5B303|3|13-14|11-11|0
        形势与政策Ⅱ|||3|13-15|13-15|0
        生命因你而精彩|李培|4502|4|13-15|1-11|0
        民事诉讼法(理论)|赵蕾|5B203|5|13-15|1-12|0
    """.trimIndent(), jwRows(parse(jwFixture("jz_super/jz_njw2017_sample.html"))))

    @Test fun `节次依次取单元格、行标签、六行默认作息`() {
        for ((label, timing, expected) in listOf(
            Triple("3-5节", "03-04节(2-16周)", c(3, 4, 2, 16, 0)),
            Triple("1-2节", "31节(1-7单周)", c(31, 31)),
            Triple("1-2节", "365-366节(1-7单周)", c(365, 366)),
            Triple("100-101节", "(1-7单周)", c(100, 101)),
        )) assertJwRoutes("jz", page(row(label, block(timing))), listOf(expected), "$label $timing")
        assertEquals("默认作息", listOf(1 to 2, 3 to 5, 6 to 7, 8 to 9, 10 to 12, 13 to 15).map { c(it.first, it.second) }, parse(page(row("", block("(1-7单周)")).repeat(6))))
        assertEquals("课名前的星号去掉", listOf(c(1, 2)), parse(page(row("1-2节", block("1-2节(1-7单周)", "* 实验")))))
    }

    @Test fun `写明却无效的节次不退回默认，也不挡住后面的课`() {
        for (bad in listOf("0节", "5-3节", "367节", "2147483648节", "31-2147483648节")) {
            assertEquals("单元格 $bad", listOf(c(3, 3)), parse(page(row("1-2节", block("$bad(1-7单周)", "坏课") + block("3节(1-7单周)")))))
            assertEquals("行标签 $bad", emptyList<JwCourse>(), parse(page(row(bad, block("(1-7单周)")))))
        }
    }

    @Test fun `CourseFormTable 逐段保留单双周`() {
        assertEquals("数据结构|钱老师|教2-301|1|5-6|1-16|1\n数据结构|钱老师|教2-301|1|5-6|18-18|0", jwRows(parse("""<table id="CourseFormTable">
            <tr><td class="firstHiddenTd">&nbsp;</td><td style="text-align:center">星期一</td></tr>
            <tr><td style="text-align:center">第5节</td><td>数据结构<br>1-16单,18<br>钱老师<br>第5-6节<br>教2-301</td></tr></table>""")))
        assertEquals("没有课程的表", emptyList<JwCourse>(), parse("<table id='CourseFormTable'><tr><td>fallback</td></tr></table>"))
    }
}
