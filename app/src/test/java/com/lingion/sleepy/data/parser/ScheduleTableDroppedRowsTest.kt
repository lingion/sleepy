package com.lingion.sleepy.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CSV 与 HTML 表格:星期写法识别,以及解析不了的行计入未导入提示。 */
class ScheduleTableDroppedRowsTest {
    private fun parse(text: String) = ScheduleParser.parse(text, defaultTableId = 9L).getOrThrow()

    @Test
    fun csvReadsLongWeekdayNamesAndReportsBadRows() {
        val parsed = parse(
            "课程名,教师,星期,节次,周次\n" +
                "高数,张三,星期一,1-2,1-16\n" +
                "英语,李四,礼拜天,3-4,1-16\n" +
                "坏星期,王五,某天,1-2,1-16\n" +
                "坏节次,王五,周二,待定,1-16\n" +
                "坏周次,王五,周三,1-2,待定\n",
        )
        assertEquals(mapOf("高数" to 1, "英语" to 7), parsed.courses.associate { it.courseName to it.day })
        assertEquals(3, parsed.droppedLines.size)
        assertTrue(parsed.droppedLines.first().startsWith("坏星期"))
    }

    @Test
    fun htmlTableReportsBadRows() {
        fun row(vararg cells: String) = cells.joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
        val parsed = parse(
            "<html><body><table>" +
                row("课程", "教师", "星期", "节次", "周次") +
                row("高数", "张三", "星期二", "1-2", "1-16") +
                row("坏星期", "王五", "某天", "1-2", "1-16") +
                "</table></body></html>",
        )
        assertEquals(2, parsed.courses.single().day)
        assertEquals(1, parsed.droppedLines.size)
    }
}
