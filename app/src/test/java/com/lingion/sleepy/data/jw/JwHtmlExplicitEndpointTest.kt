package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 写明但溢出的终点必须拒绝，不能当成缺省终点退化为单周或单节。 */
class JwHtmlExplicitEndpointTest {
    @Test fun `overflowing explicit endpoint is not treated as a missing endpoint`() {
        val single = JwCourse("数学", "A", "王老师", 1, 2, 2, 1, 4)
        for ((name, parse) in mapOf(
            "旧强智" to { nodes: String -> JwOldQzSuperParser("<table id='kbtable'><tr><td>节次</td><td><div>数学<br>王老师<br>" +
                "1-4周[${nodes}节]<br>A</div></td></tr></table>", JwOldQzSuperParser.Form.BASE).generateCourseList() },
            "新正方网格" to { nodes: String -> JwNewZfParser("<table id='kbgrid_table_0'><tr><td id='1-1'><div class='timetable_con'>" +
                "<div class='title'>数学</div><p>1-4周(${nodes}节)</p><p>A</p><p>王老师</p></div></td></tr></table>").generateCourseList() },
            "新正方列表" to { nodes: String -> JwNewZfParser("<table id='kblist_table'><tbody><tr><td>表头</td></tr></tbody><tbody><tr><td>$nodes</td>" +
                "<td><div class='title'>数学</div>周数：1-4周 上课地点：A 教师：王老师</td></tr></tbody></table>").generateCourseList() },
        )) {
            assertEquals(name, listOf(single), parse("2"))
            assertEquals(name, emptyList<JwCourse>(), parse("1-2147483648"))
        }
        assertEquals("旧强智周次", emptyList<JwCourse>(), JwOldQzSuperParser("<table id='kbtable'><tr><td>节次</td><td><div>数学<br>王老师<br>" +
            "2-2147483648周[1-2节]<br>A</div></td></tr></table>", JwOldQzSuperParser.Form.BASE).generateCourseList())
    }
}
