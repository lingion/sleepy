package com.lingion.sleepy.data.jw

import org.junit.Test

/** 山东大学选课结果表：固定列，每行一个节次。 */
class JwSduParserTest {
    private fun row(name: String, weeks: String, day: String, node: String, teacher: String = "李老师", room: String = "中心楼A") =
        listOf("序号", "代码", name, "无关", "无关", "无关", "无关", teacher, weeks, day, node, "无关", room)
            .joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
    private fun table(vararg rows: String) = "<table id=\"ysjddDataTableId\"><tr><th>排课</th></tr>${rows.joinToString("")}</table>"

    @Test fun `fixed columns keep single periods room and local week parity`() {
        val noExtraColumn = listOf("序号", "代码", "数学", "", "", "", "", "王老师", "1-8周", "2", "366", "A")
            .joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
        assertDeclaredOnly("sdu", table(row("课程甲", "1-5单,8-10双,14周", "2", "7"), row("课程甲", "3周", "7", "1", "赵老师", "东楼B"), noExtraColumn),
            meetings("课程甲", "中心楼A", "李老师", listOf(1, 3, 5, 8, 10, 14), 2, 7..7), meetings("课程甲", "东楼B", "赵老师", 3..3, 7, 1..1),
            meetings("数学", "A", "王老师", 1..8, 2, 366..366))
    }

    @Test fun `malformed rows neither inherit weeks nor become twenty week courses`() {
        assertDeclaredOnly("sdu", table(row("空周", "", "1", "1"), row("坏周", "待定", "1", "1"), row("混合", "1-4,待定", "1", "1"),
            row("坏日", "1-2周", "0", "1"), row("坏节", "1-2周", "1", "0"), row("负节", "1-2周", "1", "-1"), row("超界节", "1-2周", "1", "367"),
            row("负周", "-1-2周", "1", "1"), "<tr><td>短行</td></tr>", row("有效", "12周", "6", "3")),
            meetings("有效", "中心楼A", "李老师", 12..12, 6, 3..3))
    }
}
