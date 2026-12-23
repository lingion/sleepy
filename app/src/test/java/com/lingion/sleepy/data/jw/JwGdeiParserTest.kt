package com.lingion.sleepy.data.jw

import org.junit.Test

/** 广东第二师范学院系网格：行首给默认节次，课程内可另写节次。 */
class JwGdeiParserTest {
    private fun course(name: String, week: String, node: String?, room: String, teacher: String) =
        "<div><div>$name</div><div><span>$week</span>" + (node?.let { "<span>$it</span>" } ?: "") +
            "</div><div>未用</div><div>$room</div><div>$teacher</div></div>"
    private fun page(label: String, vararg cells: String) =
        "<table><tbody><tr><td>$label</td>" + cells.joinToString("") { "<td>$it</td>" } + "</tr></tbody></table>"

    @Test fun `node override is local to each course and only the capacity suffix is removed`() {
        assertDeclaredOnly("gdei", page("第1-2节(上午)", course("课甲", "第1-5单周;第8-10双周", "第5,7节", "实验楼(A座)(40人)", "张") +
            course("课乙", "第12周", null, "主楼(30人)", "李"), course("课丙", "第6周", null, "工坊", "王")),
            meetings("课甲", "实验楼(A座)", "张", listOf(1, 3, 5, 8, 10), 1, listOf(5, 7)),
            meetings("课乙", "主楼", "李", 12..12, 1, 1..2), meetings("课丙", "工坊", "王", 6..6, 2, 1..2))
    }

    @Test fun `malformed override or week cannot fall back to the row periods`() {
        assertDeclaredOnly("gdei", page("第3-4节", course("坏节", "第1-4周", "第-1-2节", "A", "张") +
            course("坏周", "第1-4周;待定", null, "B", "李") + course("好课", "第9周", null, "C", "王")),
            meetings("好课", "C", "王", 9..9, 1, 3..4))
    }
}
