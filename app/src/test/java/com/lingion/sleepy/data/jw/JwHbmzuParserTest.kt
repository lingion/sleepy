package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 湖北民族大学系：第几行就是第几大节，第一列是周一。 */
class JwHbmzuParserTest {
    private fun course(name: String, weeks: String, room: String, teacher: String) =
        "<p><span>$name</span><span>$weeks</span><span>$room</span><span>$teacher</span></p>"
    private fun page(rows: String) = "<table class='list_table tac'>$rows</table>"

    @Test fun `empty cells and rows keep positions and broken blocks do not affect neighbours`() {
        assertDeclaredOnly("hbmzu", page("<tr><td>" + course("课&amp;甲", "第1-5单周,第8-10双周", "A", "张") + course("课乙", "第12周", "B", "李") +
            "</td><td></td><td>" + course("课丙", "第3周", "C", "王") + "</td></tr><tr><td></td><td></td><td></td></tr><tr><td>" +
            course("坏周", "第1-4,待定周", "A", "T") + "<p><span>缺字段</span></p>" + course("课丁", "第6周", "D", "赵") + "</td></tr>"),
            meetings("课&甲", "A", "张", listOf(1, 3, 5, 8, 10), 1, 1..2), meetings("课乙", "B", "李", 12..12, 1, 1..2),
            meetings("课丙", "C", "王", 3..3, 3, 1..2), meetings("课丁", "D", "赵", 6..6, 1, 5..6))
    }

    @Test fun `physical rows above fifteen are kept up to the resource boundary`() {
        fun parse(group: Int) = JwHbmzuParser(page("<tr><td></td></tr>".repeat(group - 1) +
            "<tr><td>${course("数学", "1-8周", "A", "王老师")}</td></tr>")).generateCourseList()
        assertEquals(listOf(JwCourse("数学", "A", "王老师", 1, 365, 366, 1, 8)), parse(183))
        assertEquals(emptyList<JwCourse>(), parse(184))
    }
}
