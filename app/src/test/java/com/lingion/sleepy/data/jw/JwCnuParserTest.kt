package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 长春师范大学 curriculum-item 课表。按来源解析器合成。 */
class JwCnuParserTest {
    private fun course(name: String, timing: String, teacher: String = "张老师", room: String = "A301") =
        """<div class="curriculum-item"><div><span>$name</span><span>查看更多</span></div><div>$teacher</div><div>$timing</div><div>$room</div></div>"""
    private fun row(gutters: Int, day: Int, content: String) = "<tr>" + "<td>标签</td>".repeat(gutters) +
        (1..7).joinToString("") { "<td>${if (it == day) content else ""}</td>" } + "</tr>"
    private fun table(vararg rows: String) = "<table><tbody>${rows.joinToString("")}</tbody></table>"

    @Test fun `one or two label columns keep weekdays separate courses sparse periods and parity`() {
        val repeated = course("课程甲", "1-4周[7-8节]")
        assertDeclaredOnly("cnu", table("<tr><td>菜单</td></tr>") + table(row(1, 1, course("数学I", "1-3,7-8周[1-2节]")),
            row(2, 7, course("数学II", "2-4周[5-6节]", "李老师", "B202")),
            row(1, 3, course("数据库", "2-4周[3-4节]") + course("编译原理", "6-7周[3-4节]", "王老师", "C303")),
            row(1, 2, course("实验", "1-7单周[1,3-4节]") + course("高级实验", "1-8周[31节]")), row(1, 4, repeated + repeated)),
            meetings("数学I", "A301", "张老师", listOf(1, 2, 3, 7, 8), 1, 1..2), meetings("数学II", "B202", "李老师", 2..4, 7, 5..6),
            meetings("数据库", "A301", "张老师", 2..4, 3, 3..4), meetings("编译原理", "C303", "王老师", 6..7, 3, 3..4),
            meetings("实验", "A301", "张老师", listOf(1, 3, 5, 7), 2, listOf(1, 3, 4)), meetings("高级实验", "A301", "张老师", 1..8, 2, 31..31),
            meetings("课程甲", "A301", "张老师", 1..4, 4, 7..8))
    }

    @Test fun `invalid timing label cells and unknown row width create no course`() {
        for (html in listOf("周[1-2节]", "0-8周[1-2节]", "1-8周[0-2节]", "1-8周[5-3节]", "-1-8周[1-2节]", "1-8周[1.5节]",
            "1-8周[2147483648节]", "1-8,待定周[1-2节]").map { row(1, 1, course("错误课", it)) } +
            "<tr><td>${course("标签课", "1-8周[1-2节]")}</td>${"<td></td>".repeat(7)}</tr>" +
            "<tr><td>标签</td><td>${course("列不完整", "1-8周[1-2节]")}</td></tr>") {
            assertEquals(html, emptyList<JwCourse>(), JwCnuParser(table(html)).generateCourseList())
        }
    }
}
