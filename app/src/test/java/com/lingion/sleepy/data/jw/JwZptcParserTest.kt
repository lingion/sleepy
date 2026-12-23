package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 漳州职业技术学院课表。DOM 按来源解析器合成。 */
class JwZptcParserTest {
    private fun course(id: String, name: String, parity: String, nodes: String, weeks: String, teacher: String = "张老师", room: String = "A101") =
        "<div class='pbtd' id='$id'>$name/$parity/第${nodes}节[教学班][$weeks]【$teacher】【$room】</div>"
    private fun table(body: String, vararg headers: String = arrayOf("时间", "周日", "周二", "周一")) = "<table id='kb'><tr>" +
        headers.joinToString("") { "<th>$it</th>" } + "</tr><tr><td>说明列</td><td>$body</td></tr></table>"

    @Test fun `own table header gives the weekday and each record keeps its parity and sparse weeks`() {
        val repeated = course("x1_1", "网络&amp;协议", "每周", "1-2", "1,3,7-8", "张&amp;李", "A&amp;B")
        assertDeclaredOnly("zptc", course("x1_1", "表外课", "每周", "1-2", "1-2") + table(course("x1_1", "奇数课", "单周", "3-4", "1-7") +
            course("x2_1", "每周课", "每周", "5-6", "2-4", "李老师", "B202") + course("x3_1", "偶数课", "双周", "9-10", "1-6", "王老师", "C303") +
            repeated + repeated + course("x1_2", "网络&amp;协议", "每周", "1-2", "7-9", "张&amp;李", "A&amp;B") +
            "<div class='pbtd' id='x1_1'>信息在前/每周/第5-6节【张老师】【B202】[教学班][7-8]</div>") +
            table(course("x1_1", "周三课", "每周", "7-8", "6"), "时间", "周三"),
            meetings("奇数课", "A101", "张老师", listOf(1, 3, 5, 7), 7, 3..4), meetings("每周课", "B202", "李老师", 2..4, 2, 5..6),
            meetings("偶数课", "C303", "王老师", listOf(2, 4, 6), 1, 9..10),
            meetings("网络&协议", "A&B", "张&李", listOf(1, 3, 7, 8, 9), 7, 1..2),
            meetings("信息在前", "B202", "张老师", 7..8, 7, 5..6), meetings("周三课", "A101", "张老师", 6..6, 3, 7..8))
    }

    @Test fun `invalid id parity node or week does not invent an arrangement`() {
        val invalid = listOf("x0_1", "x8_1", "x1.5_1", "x-1_1").joinToString("") { course(it, "坏日", "每周", "1-2", "1-4") } +
            course("x1_1", "未知单双周", "待定", "1-2", "1-4") +
            listOf("0-1", "1.5-2", "4-3", "1-4").joinToString("") { course("x1_1", "坏节", "每周", it, "1-4") } +
            listOf("1-4,待定", "-1-4", "1.5-4").joinToString("") { course("x1_1", "坏周", "每周", "1-2", it) }
        assertEquals(meetings("好课", "", "", 9..9, 7, 3..4),
            JwZptcParser(table(invalid + course("x1_1", "好课", "每周", "3-4", "9", "", ""))).generateCourseList().occurrences())
    }
}
