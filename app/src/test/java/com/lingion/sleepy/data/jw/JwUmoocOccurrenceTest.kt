package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 优慕课课表；按源码页面结构合成，不是登录后采集。单元格 id 为“星期-节次”，表头写明节次时以表头为准。 */
class JwUmoocOccurrenceTest {
    private fun block(weeks: String, name: String = "离散数学", room: String = "A301", teacher: String = "陈老师") =
        "&lt;&lt;$name&gt;&gt;<br>$room<br>$teacher<br>32学时<br>$weeks<br>"
    private fun row(content: String, id: String = "3-5", header: String = "下午") = "<tr class='infolist_hr_common'><th>$header</th><td id='$id'>$content</td></tr>"
    private fun lessons(weeks: Iterable<Int>, name: String = "离散数学", room: String = "A301", teacher: String = "陈老师", node: Int = 5, day: Int = 3) =
        weeks.map { JwLessonSlot(name, teacher, room, day, it, node) }.toSet()
    private fun expect(label: String, rows: String, expected: Set<JwLessonSlot>) {
        val html = "<table id='timetable'>$rows</table>"
        val courses = JwUmoocParser(html).generateCourseList()
        assertJwRoutes("umooc", html, courses, label)
        assertEquals(label, expected, jwLessonSlots(courses, label))
    }

    @Test fun `周次与排除周次的每种写法`() {
        for ((text, weeks) in listOf(
            "1-10周（除3,5,8周）" to listOf(1, 2, 4, 6, 7, 9, 10), "1-10周(除第3、5、8周)" to listOf(1, 2, 4, 6, 7, 9, 10),
            "1-11单周(除3-7周)" to listOf(1, 9, 11), "1,3,7,11周(除3,11周)" to listOf(1, 7),
        )) expect(text, row(block(text)), lessons(weeks))
        expect("全周与单周按十八周，不受前一门课影响", row(block("7-9周", "短课") + block("全周(除2,4周)") + block("单周", "单周课")),
            lessons(7..9, "短课") + lessons((1..18) - setOf(2, 4)) + lessons(1..17 step 2, "单周课"))
        expect("重叠去重，换教室或教师另计", row(block("1-5周") + block("3-7周") + block("3周", room = "B202") + block("3周", teacher = "李老师")),
            lessons(1..7) + lessons(listOf(3), room = "B202") + lessons(listOf(3), teacher = "李老师"))
    }

    @Test fun `节次以写明的表头为先，其次取单元格编号，高节次保留到资源上限`() {
        for ((id, header, expected) in listOf(
            Triple("3-5", "第9节", 3 to 9), Triple("7-31", "下午", 7 to 31), Triple("7-32", "第31节", 7 to 31), Triple("1-366", "下午", 1 to 366), Triple("3-5", "第366节", 3 to 366),
        )) expect("$id $header", row(block("2周"), id, header), lessons(listOf(2), day = expected.first, node = expected.second))
    }

    @Test fun `无效坐标或周次整条拒绝，不影响独立课程，也不读取无关属性`() {
        val good = row(block("2周", "正确"), "3-31")
        for (id in listOf("0-5", "8-5", "3-0", "3-367", "3-2147483647", "3-5-7", "3-1.5")) expect(id, row(block("2周"), id) + good, lessons(listOf(2), "正确", node = 31))
        for (header in listOf("第0节", "第367节")) expect(header, row(block("2周"), header = header) + good, lessons(listOf(2), "正确", node = 31))
        for (weeks in listOf("1-8周(除x周)", "1-8周(除0周)", "1-8周(除5-3周)", "-1-8周", "1-8周,错误", "0-8周", "1-999999999周", "待定"))
            expect(weeks, row(block(weeks)) + good, lessons(listOf(2), "正确", node = 31))
        expect("通用 data 属性", row(block("1-8周(除x周)")).replace("<tr ", "<tr data-course='伪课程' data-day='1' data-node='1' data-weeks='1-16' ")
            .replace("</tr>", "<td>附加字段</td></tr>"), emptySet())
    }
}
