package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 金智 Element 表格课表(华南农业大学等)。 */
class JwJzSuperParserTest {

    private fun parse(html: String) = JwParserRegistry.parserFor(JwProtocol.TYPE_JZ, html).generateCourseList()

    private fun block(name: String, timing: String) = "<div style='position:relative'><div></div><div></div><div></div>" +
        "<div>$name</div><div>教师</div><div>班级</div><div>$timing</div><div>A101</div><hr></div>"

    private fun page(rows: String) = "<div class='el-table__body-wrapper'><table><tbody>$rows</tbody></table></div>"
    private fun row(node: String, blocks: String = "") =
        "<tr><td>$node</td><td><div class='cell'><div class='cell'>$blocks</div></div></td>${"<td></td>".repeat(6)}</tr>"

    @Test
    fun `malformed blocks are dropped and a seventh unlabelled row is still read`() {
        val rows = row("3-5节", block("坏周次", "3节(1-2-3周)") + block("溢出节次", "999999999节(1-8周)") + block("单节", "3节(1-8周)")) +
            row("1-2节").repeat(5) + row("", block("*高数", "16-17节(1-8周)"))
        assertEquals(
            listOf(JwCourse("单节", "A101", "教师", 1, 3, 3, 1, 8), JwCourse("高数", "A101", "教师", 1, 16, 17, 1, 8)),
            parse(page(rows)),
        )
    }

    @Test
    fun `SCAU capture keeps the observed coordinates`() {
        val courses = parse(javaClass.getResource("/jw/fixtures/jz_super/jz_njw2017_sample.html")!!.readText())
        fun rows(name: String) = courses.filter { it.name == name && it.day == 1 }
            .map { listOf(it.teacher, it.startNode, it.endNode, it.startWeek, it.endWeek) }
        assertEquals(listOf(listOf("叶邵宁", 3, 4, 1, 16)), rows("大学英语Ⅲ[A班]"))
        assertEquals(setOf(listOf(10, 12, 1, 12), listOf(10, 11, 13, 14)), rows("知识产权法(理论)").map { it.drop(1) }.toSet())
    }
}
