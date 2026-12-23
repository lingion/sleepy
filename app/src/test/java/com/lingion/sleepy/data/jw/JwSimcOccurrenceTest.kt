package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 上海工程技术大学高职学院的 TaskActivity 变体；按 WakeUp 6.6.2 字节码合成。节次编号会重映射，并带真实钟点。 */
class JwSimcOccurrenceTest {
    private fun task(bitmap: String, vararg indices: Pair<Int, Int>, teacher: String = "张老师") =
        "activity = new TaskActivity(\"t\",\"$teacher\",\"c\",\"机电(1001)(A班)\",\"r\",\"实训楼301\",\"$bitmap\");\n" +
            indices.joinToString("\n") { (day, node) -> "index = $day*unitCount+$node; table.activities[index].push(activity);" }
    private fun page(tasks: String, marshal: String = "1,1,2", unitCount: String = "var unitCount = 14;") = """
        <div class="grid"><table><tr><th>代码</th><th>类别</th><th>课程</th><th>学分</th></tr>
        <tr><td>1001</td><td>必修</td><td>机电</td><td>2.5</td></tr></table></div>
        <script>$unitCount$tasks ${if (marshal.isEmpty()) "" else "table.marshalTable($marshal);"}</script>"""
    private fun c(day: Int, start: Int, end: Int, week: Int, from: String = "", to: String = "", teacher: String = "张老师") =
        JwCourse("机电", "实训楼301", teacher, day, start, end, week, week, startTime = from, endTime = to, credit = 2.5f)
    private fun expect(label: String, html: String, vararg expected: JwCourse) = assertJwRoutes("simc", html, expected.toList(), label)

    @Test fun `周次位图按偏移循环，节次重映射后每次上课都带真实钟点`() {
        val html = page(task("010101", 0 to 0, 0 to 1, 0 to 3, 0 to 4, 0 to 8, 0 to 13, 2 to 6), "5,2,8")
        val weeks = listOf(2, 4, 6, 8)
        expect("位图", html, *(weeks.flatMap { listOf(c(1, 1, 2, it, "08:30", "10:00"), c(1, 4, 4, it, "11:00", "11:45"), c(1, 5, 5, it, "13:00", "13:45"), c(1, 9, 10, it, "16:15", "17:45")) } +
            weeks.map { c(3, 7, 7, it, "14:45", "15:30") }).toTypedArray())
        assertFalse("不自动认领普通 TaskActivity 页面", JwParserRegistry.allCandidates(html).any { it.first == "simc" })
    }

    @Test fun `四种整段实训保留实际钟点并在午休处断开`() {
        for ((raw, ranges, time) in listOf(
            Triple(9, listOf(1 to 4, 5 to 5), "07:00" to "13:30"), Triple(10, listOf(6 to 10), "14:00" to "20:30"),
            Triple(11, listOf(1 to 4, 5 to 8), "08:15" to "15:30"), Triple(12, listOf(9 to 10), "16:00" to "22:00"),
        )) expect("编号 $raw，页面未声明每日节数", page(task("10", 6 to raw), unitCount = ""), *ranges.map { (first, last) -> c(7, first, last, 1, time.first, time.second) }.toTypedArray())
        expect("普通节与整段实训混排时没有完整钟点，留空", page(task("10", 0 to 13, 0 to 9)), c(1, 10, 11, 1))
    }

    @Test fun `重叠活动只在同周同教师同教室时合并`() = expect("合并",
        page(task("101", 0 to 0) + task("011", 0 to 1) + task("001", 0 to 2, teacher = "李老师"), "1,1,3"),
        c(1, 1, 1, 1, "08:30", "09:15"), c(1, 2, 2, 2, "09:15", "10:00"), c(1, 1, 2, 3, "08:30", "10:00"), c(1, 3, 3, 3, "10:15", "11:00", "李老师"))

    @Test fun `缺少或无效的周次声明与位图不退回通用语义`() {
        for ((bitmap, marshal) in listOf("010101" to "", "010101" to "0,1,6", "010101" to "1,9,3", "01x101" to "5,2,8", "010101" to "12,2,8"))
            expect("$bitmap $marshal", page(task(bitmap, 0 to 0), marshal))
    }

    @Test fun `写入课表时保留全部字段、钟点与学分`() {
        val courses = JwParserRegistry.selectBest(page(task("10", 2 to 4, 2 to 5)), "simc").first
        val e = JwImportViewModel(android.app.Application()).toCourseEntities(courses, 7L, "#FF6750A4").single()
        assertEquals(listOf(7L, "机电", "张老师", "实训楼301", 3, 5, 2, 1, 1, 0, "13:00", "14:30", 2.5f, true),
            listOf(e.tableId, e.courseName, e.teacher, e.room, e.day, e.startNode, e.step, e.startWeek, e.endWeek, e.type, e.startTime, e.endTime, e.credit, e.ownTime))
    }
}
