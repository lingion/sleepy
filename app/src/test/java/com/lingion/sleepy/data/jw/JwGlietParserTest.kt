package com.lingion.sleepy.data.jw

import org.junit.Test

/** 桂林电子科技大学系：按行位置定节次，一格内多门课以课号分隔。 */
class JwGlietParserTest {
    private fun page(vararg rows: List<String>) = "<table role='presentation'>" + rows.mapIndexed { i, cells ->
        "<tr><td>第${i * 2 + 1}、${i * 2 + 2}节</td>" + cells.joinToString("") { "<td>$it</td>" } + "</tr>"
    }.joinToString("") + "</table>"

    @Test fun `all course blocks keep their arrangements rooms and valid week ranges`() {
        assertDeclaredOnly("gliet", page(listOf("<div>课号:101张老师<br>电路<br>(1-2)A<br>(7-8)B<br>课号:102李老师<br>信号<br>(4)C</div>",
            "<div><div>课号:103王老师<br>数学<br>(3-5)D<br>(-1-3)E<br>(4-1)F</div></div>")),
            meetings("电路", "A", "张老师", 1..2, 1, 1..2), meetings("电路", "B", "张老师", 7..8, 1, 1..2),
            meetings("信号", "C", "李老师", 4..4, 1, 1..2), meetings("数学", "D", "王老师", 3..5, 2, 1..2))
    }

    @Test fun `sixth and seventh rows are the single 11th and 13th periods`() {
        assertDeclaredOnly("gliet", page(*Array(7) { listOf(if (it < 5) "" else "<div>课号:101张<br>晚课<br>(9)A</div>") }),
            meetings("晚课", "A", "张", 9..9, 1, listOf(11, 13)))
    }
}
