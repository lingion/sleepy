package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 需要指定学校协议的强智变体：行号与节次的对应关系无法从页面推断，因此绝不参与自动猜测。 */
class JwQzSchoolParserTest {
    private val maps = linkedMapOf(
        "qz_single_node" to listOf(1 to 1, 2 to 2, 3 to 3, 4 to 4, 5 to 5, 6 to 6, 7 to 7, 8 to 8),
        "qz_njust" to listOf(1 to 3, 4 to 5, 6 to 7, 8 to 10, 11 to 13, 11 to 12),
        "qz_wit" to listOf(1 to 2, 3 to 4, 6 to 7, 8 to 9, 10 to 12, 11 to 12),
        "qz_ecust" to listOf(1 to 2, 3 to 4, 4 to 4, 5 to 6, 7 to 8, 8 to 8, 9 to 10, 11 to 12, 17 to 18),
        "qz_ahut" to listOf(1 to 2, 3 to 4, 5 to 6, 7 to 8, 9 to 11, 12 to 12, 13 to 14),
        "qz_bjfu" to listOf(1 to 2, 3 to 4, 5 to 5, 6 to 7, 8 to 9, 10 to 11, 12 to 12, 15 to 16),
    )
    private fun page(type: String, rows: Int, nodes: String = "") = "<table id='kbtable'>" + (1..rows).joinToString("") { row ->
        "<tr><th>第${row}大节</th><td><div class='${if (type in setOf("qz_wit", "qz_ahut")) "kbcontent1" else "kbcontent"}'>课程$row<br>" +
            "<font title='老师'>教师$row</font><br><font title='教室'>教室$row</font><br><font title='周次(节次)'>2-10(双周)$nodes</font></div></td>${"<td></td>".repeat(6)}</tr>"
    } + "</table>"
    private fun course(row: Int, start: Int, end: Int) = JwCourse("课程$row", "教室$row", "教师$row", 1, start, end, 2, 10, 2)

    @Test fun `六所学校的行号对应表逐行生效，写明节次时以写明为准`() {
        for ((type, nodes) in maps) {
            val html = page(type, nodes.size)
            val expected = nodes.mapIndexed { index, (start, end) -> course(index + 1, start, end) }
            assertJwRoutes(type, html, expected, type)
            assertEquals("$type 换成 timetable 容器", expected, JwParserRegistry.selectBest(html.replace("id='kbtable'", "id='timetable'"), type).first)
            assertEquals("$type 写明节次", listOf(course(1, 13, 14)), JwParserRegistry.selectBest(page(type, 1, "[13-14节]"), type).first)
        }
        val automatic = JwParserRegistry.allCandidates(page("qz_njust", 1)).map { it.first }
        assertTrue("$automatic", automatic.none { it in maps })
    }

    private fun single(content: String) = "<table id='kbtable'><tr>${"一二三四五六日".map { "<th>星期$it</th>" }.joinToString("")}</tr>" +
        "<tr><td><div><div class='kbcontent'>$content</div></div></td>${"<td></td>".repeat(6)}</tr></table>"

    @Test fun `北科大教室字段尾部带周次，教室名内的空格不是分隔符`() {
        assertJwRoutes("qz_ustb", single("""
            离散数学<br><font title='老师'>陈老师</font><br><font title='上课地点'>[教学区]</font><br>
            <font title='教室'>理科楼 305&nbsp;&nbsp;1-5单周</font><br><font title='节次'>9-10节</font><br>
            实验课<br><font title='老师'>李老师</font><br><font title='教室'>实验楼201&nbsp;&nbsp;8周</font><br><font title='节次'>1-2节</font>"""),
            listOf(JwCourse("离散数学", "教学区理科楼 305", "陈老师", 1, 1, 2, 1, 5, 1), JwCourse("实验课", "实验楼201", "李老师", 1, 1, 2, 8, 8)), "ustb")
    }

    @Test fun `佛山职院按所在行定节次，作息为十二节且可被采集结果覆盖`() {
        val html = single("离散数学<br><font title='老师'>陈老师</font><br><font title='教室'>理科楼305</font><br><font title='周次(节次)'>1-5(单),8(周)[9-10节]</font>")
        assertJwRoutes("qz_fspt", html, listOf(JwCourse("离散数学", "理科楼305", "陈老师", 1, 1, 2, 1, 5, 1), JwCourse("离散数学", "理科楼305", "陈老师", 1, 1, 2, 8, 8)), "fspt")
        fun periods(captured: List<Triple<Int, String, String>>) = JwSourcePeriods.resolve("", "qz_fspt", "佛山职业技术学院", captured)
        assertEquals("08:40-09:20 09:25-10:05 10:25-11:05 11:10-11:50 14:00-14:40 14:45-15:25 15:45-16:25 16:30-17:10 19:00-19:40 19:45-20:25 20:35-21:15 21:20-22:00"
            .split(' ').mapIndexed { index, value -> Triple(index + 1, value.substringBefore('-'), value.substringAfter('-')) }, periods(emptyList()))
        val captured = listOf(Triple(1, "09:00", "09:45"))
        assertEquals(captured, periods(captured))
    }
}
