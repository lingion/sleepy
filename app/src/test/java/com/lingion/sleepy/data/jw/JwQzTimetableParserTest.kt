package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 强智 table#timetable 页面：只认写明的周次与节次，忽略同格的简略视图。 */
class JwQzTimetableParserTest {
    private fun block(time: String, name: String = "示例课程") = """<div class="kbcontent" style="display:none">
        <div class="item-box" style="display:none">提示内容</div><font>$name</font><br><font title="教师">示例教师</font><br>
        <font title="周次(节次)">$time</font><br><font title="教室">示例教室</font></div>"""
    private fun row(content: String, day: Int = 1) = "<tr><td>第2大节</td>${(1..7).joinToString("") { "<td>${if (it == day) content else ""}</td>" }}</tr>"
    private fun table(rows: String) = "<table id='timetable'><tr><th></th>${"一二三四五六日".map { "<th>星期$it</th>" }.joinToString("")}</tr>$rows</table>"
    private fun c(day: Int, start: Int, end: Int, first: Int, last: Int, type: Int = 0, name: String = "示例课程") = JwCourse(name, "示例教室", "示例教师", day, start, end, first, last, type)
    private fun expect(label: String, rows: String, vararg expected: JwCourse) = assertEquals(label, expected.toList(), JwQzParser(table(rows)).generateCourseList())

    @Test fun `写明的节次与周次逐段还原`() {
        val main = row(block("2-4,6(周)[01-02-03-04节]"))
        expect("重复行只算一次", main + main, c(1, 1, 4, 2, 4), c(1, 1, 4, 6, 6))
        expect("周日列与单双周只管本段", row(block("1-4(单),6(周)[03-04-05节]"), day = 7), c(7, 3, 5, 1, 4, 1), c(7, 3, 5, 6, 6))
        expect("单值", row(block("7周[2节]")), c(1, 2, 2, 7, 7))
        expect("同格多门课且忽略简略视图", row("<div class='kbcontent1'><font>替代视图</font></div>" + block("2-16(双周)[06-07节]") + block("3,6-7(周)[08-09节]", "另一门课")),
            c(1, 6, 7, 2, 16, 2), c(1, 8, 9, 3, 3, name = "另一门课"), c(1, 8, 9, 6, 7, name = "另一门课"))
        fun inner(name: String, time: String) = "<font>$name</font><font title='老师'>示例教师</font><font title='周次(节次)'>$time</font>"
        expect("同一块内用横线分隔", row("<div class='kbcontent'>${inner("课程甲", "1-4(周)[01-02节]")}<br>----------------<br>${inner("课程乙", "5-8(周)[03-04节]")}</div>"),
            JwCourse("课程甲", "", "示例教师", 1, 1, 2, 1, 4), JwCourse("课程乙", "", "示例教师", 1, 3, 4, 5, 8))
    }

    @Test fun `缺课名、缺节次、无效周次节次都不生成课程，坏段不带走好段`() {
        val bad = listOf("1-19(周)", "bad[01-02节]", "6(单周)[01-02节]", "2-2147483648周[1-2节]", "2-4周[1-9223372036854775808节]")
        for (time in bad) expect(time, row(block(time, "坏课") + block("3-4周[5-6节]")), c(1, 5, 6, 3, 4))
        expect("缺课名", row(block("1-4周[1-2节]", "")))
        expect("坏段", row(block("2-2147483648周,5-6周[1-2节]")), c(1, 1, 2, 5, 6))
    }
}
