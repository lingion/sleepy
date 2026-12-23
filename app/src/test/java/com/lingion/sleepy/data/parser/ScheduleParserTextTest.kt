package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 粘贴文本 / CSV / HTML 三条导入通路。
 * AI 输出常带客套话、写歪的标识、Markdown 与全角字符;这些都必须得到同样的课,
 * 解析不了的行必须出现在 droppedLines 里,不许静默丢失。
 */
class ScheduleParserTextTest {
    private fun parse(text: String) = ScheduleParser.parse(text, 0L).getOrThrow()

    private val twoCourses = "高等数学\t张三\tA101\t1\t1-2\t1-16\t0\n大学英语\t李四\tB202\t3\t3-4\t1-16\t1"

    private fun CourseEntity.brief() =
        listOf(courseName, teacher, room, day, startNode, step, startWeek, endWeek, type)

    private val twoCoursesExpected = listOf(
        listOf("高等数学", "张三", "A101", 1, 1, 2, 1, 16, 0),
        listOf("大学英语", "李四", "B202", 3, 3, 2, 1, 16, 1),
    )

    @Test
    fun wrappersAroundTheDataPacketDoNotChangeTheCourses() {
        val wrappers = mapOf(
            "无标识的手写文本" to twoCourses,
            "首尾有客套话" to "好的，转换结果：\n<<<SLEEPY-BEGIN>>>\n$twoCourses\n<<<SLEEPY-END>>>\n希望有帮助～",
            "缺 END" to "转换如下：\n<<<SLEEPY-BEGIN>>>\n$twoCourses",
            "缺 BEGIN" to "$twoCourses\n<<<SLEEPY-END>>>\n祝使用愉快！",
            "代码块包裹" to "结果：\n```\n<<<SLEEPY-BEGIN>>>\n$twoCourses\n<<<SLEEPY-END>>>\n```",
            "标识写歪" to "转换结果：\n{{SLEEPY BEGIN}}\n$twoCourses\n<<sleepy-end>>\n祝好！",
        )
        wrappers.forEach { (name, text) ->
            val parsed = parse(text)
            assertEquals(name, twoCoursesExpected, parsed.courses.map { it.brief() })
            // 没有作息行就不伪造时间;节数仍要承认课程到达第 4 节。
            assertEquals(name, "", parsed.timeJson)
            assertEquals(name, 4, parsed.nodesPerDay)
        }
    }

    @Test
    fun markdownTableAndGarbageLinesKeepCoursesAndReportTheRest() {
        val table = """
            <<<SLEEPY-BEGIN>>>
            | 课程 | 老师 | 教室 | 星期 | 节次 | 周次 | 类型 |
            |---|---|---|---|---|---|---|
            | 高等数学 | 张三 | A101 | 1 | 1-2 | 1-16 | 0 |
            | 大学英语 | 李四 | B202 | 3 | 3-4 | 1-16 | 1 |
            <<<SLEEPY-END>>>
        """.trimIndent()
        val fromTable = parse(table)
        assertTrue(fromTable.courses.map { it.brief() }.containsAll(twoCoursesExpected))
        assertTrue("表头行要让用户看见", fromTable.droppedLines.isNotEmpty())

        val garbage = parse("<<<SLEEPY-BEGIN>>>\n$twoCourses\n这是AI瞎说的一行\n高数\t张三\n<<<SLEEPY-END>>>")
        assertEquals(2, garbage.courses.size)
        assertEquals(2, garbage.droppedLines.size)
        assertTrue(garbage.droppedLines.any { it.contains("这是AI瞎说的") })
    }

    @Test
    fun sloppyFieldValuesAreNormalizedInsteadOfCreatingInvisibleCourses() {
        val expected = listOf("高等数学", "张三", "A101", 1, 1, 2, 1, 16, 0)
        mapOf(
            "中文星期" to "高等数学\t张三\tA101\t周一\t1-2\t1-16\t0",
            "全角数字与横线" to "高等数学\t张三\tＡ１０１\t１\t１－２\t１－１６\t０",
            "反写区间" to "高等数学\t张三\tA101\t1\t2-1\t16-1\t0",
            "星期 0 钳到周一" to "高等数学\t张三\tA101\t0\t1-2\t1-16\t0",
            "加粗课名" to "**高等数学**\t张三\tA101\t1\t1-2\t1-16\t0",
        ).forEach { (name, line) ->
            assertEquals(name, expected, parse("<<<SLEEPY-BEGIN>>>\n$line\n<<<SLEEPY-END>>>").courses.single().brief())
        }
        assertEquals(2, parse("英语 李四 B202 周二 3-4 1-16 0").courses.single().day)
        assertEquals(7, parse("高等数学\t张三\tA101\t8\t1-2\t1-16\t0").courses.single().day)
    }

    @Test
    fun missingOrUnknownTypeMeansByWeekNotEveryWeek() {
        mapOf(
            "" to 3, "\t0" to 0, "\t每周" to 0, "\t1" to 1, "\t单周" to 1, "\t2" to 2, "\t双周" to 2,
            "\t3" to 3, "\t按周次" to 3, "\t自定义" to 3, "\t99" to 3, "\t??" to 3, "\t每周都上但我不确定" to 3,
        ).forEach { (suffix, type) ->
            assertEquals("类型列 <$suffix>", type, parse("实验\t李平\t-\t4\t11-13\t6$suffix").courses.single().type)
        }
        // 用户截图里的单次实验:只在第 6 周上。
        val lab = parse("实验\t李平\t-\t4\t11-13\t6").courses.single()
        assertEquals(listOf(6), (1..20).filter(lab::inWeek))
    }

    @Test
    fun timeRowsAreHarvestedFromEveryTextShape() {
        val course = "高等数学\t张三\tA101\t1\t1-2\t1-16\t0"
        val rows = "第1节 08:00-09:35\n第2节 09:55-11:30"
        mapOf(
            "混排" to "$rows\n$course",
            "时间表 空格形" to "时间表 1 08:00 09:35\n时间表 2 09:55 11:30\n$course",
            "TIME 块" to "<<<SLEEPY-TIME-BEGIN>>>\n$rows\n<<<SLEEPY-TIME-END>>>\n$course",
            "TIME 块缺 END" to "<<<SLEEPY-TIME-BEGIN>>>\n$rows\n$course",
            "TIME 块换括号" to "{{{SLEEPY-TIME-BEGIN}}}\n$rows\n{{{SLEEPY-TIME-END}}}\n$course",
            "TIME 块在外层标识内" to
                "<<<SLEEPY-BEGIN>>>\n<<<SLEEPY-TIME-BEGIN>>>\n$rows\n<<<SLEEPY-TIME-END>>>\n$course\n<<<SLEEPY-END>>>",
        ).forEach { (name, text) ->
            val parsed = parse(text)
            assertEquals(name, 1, parsed.courses.size)
            assertEquals(name, 2, parsed.nodesPerDay)
            assertEquals(
                name, listOf("1 08:00-09:35", "2 09:55-11:30"),
                TimeTableUtils.parseNodes(parsed.timeJson).map { "${it.node} ${it.start}-${it.end}" },
            )
        }
        // 真实 AI 输出把两节写成一行。
        val ranges = parse("<<<SLEEPY-TIME-BEGIN>>>\n第1-2节 08:20-10:00\n第9-10节 18:00-19:50\n<<<SLEEPY-TIME-END>>>\n$course")
        assertEquals(1, ranges.courses.size)
        assertEquals(10, ranges.nodesPerDay)
    }

    /** 课程到达第 13 节就必须承认 13 节,否则落库时会被旧课表的节数钳住。 */
    @Test
    fun courseReachIsNeverShrunkByDeclaredPeriods() {
        val share = """
            【来自Sleepy】
            课程分享：
            {
                "name": "补实验",
                "startDate": "2026-08-31",
                "courseDetailJson": "%5B%0A++++%7B%0A++++++++%22name%22%3A+%22%E8%BF%88%E5%85%8B%E5%B0%94%E9%80%8A-11%232003-3%22%2C%0A++++++++%22teacher%22%3A+%22%E6%9D%8E%E5%B9%B3%22%2C%0A++++++++%22position%22%3A+%2211%232003%22%2C%0A++++++++%22day%22%3A+4%2C%0A++++++++%22startNode%22%3A+11%2C%0A++++++++%22step%22%3A+3%2C%0A++++++++%22startWeek%22%3A+6%2C%0A++++++++%22endWeek%22%3A+6%2C%0A++++++++%22type%22%3A+0%2C%0A++++++++%22color%22%3A+%22%23FF6750A4%22%0A++++%7D%0A%5D"
            }
        """.trimIndent()
        val cases = mapOf(
            "纯文本" to "大物 王五 B202 2 13 1-16",
            "作息只到 10 节" to "第1节 08:00-08:45\n第10节 19:50-20:35\n高数 张三 A101 1 12-13 1-16",
            "真实 WakeUp 分享" to share,
            "CSV" to "课程,教师,教室,星期,节次,周次,开始时间,结束时间\n高数,张三,A101,1,12-13,1-16,,\n体育,李四,操场,2,1-2,1-16,08:00,09:40",
            "HTML" to "<html><body><table><tr><th>课程</th><th>教师</th><th>教室</th><th>星期</th><th>节次</th><th>周次</th></tr>" +
                "<tr><td>高数</td><td>张三</td><td>A101</td><td>1</td><td>11-13</td><td>1-16</td></tr></table></body></html>",
        )
        cases.forEach { (name, text) -> assertEquals(name, 13, parse(text).nodesPerDay) }
        val shared = parse(share)
        assertEquals("", shared.timeJson)
        assertEquals(listOf("迈克尔逊-11#2003-3", "李平", "11#2003", 4, 11, 3, 6, 6, 0), shared.courses.single().brief())
        assertFalse("原生 WakeUp 分享没有时间字段", shared.courses.single().ownTime)
    }

    @Test
    fun csvHarvestsPeriodTimesAndAllowsMissingTeacherColumn() {
        val timed = parse(
            "课程,教师,教室,星期,节次,周次,开始时间,结束时间\n" +
                "高等数学,张三,A101,1,1-2,1-16,08:00,09:35\n大学英语,李四,B202,3,3-4,1-16,13:30,15:05",
        )
        assertEquals(listOf(false, false), timed.courses.map { it.ownTime })
        assertEquals(4, timed.nodesPerDay)
        val nodes = TimeTableUtils.parseNodes(timed.timeJson).associateBy { it.node }
        assertEquals(
            listOf("08:00", "09:35", "13:30", "15:05"),
            listOf(nodes[1]!!.start, nodes[2]!!.end, nodes[3]!!.start, nodes[4]!!.end).map { it.toString() },
        )
        assertEquals(
            "星期支持中文与英文", listOf(3, 7, 1),
            parse("课程,教室,星期,节次,周次\n甲,A1,周三,1-2,1-16\n乙,A1,周日,1-2,1-16\n丙,A1,Monday,3-4,1-16").courses.map { it.day },
        )
        for (header in listOf("课程名", "课程", "course", "name")) {
            val rows = parse("$header,教室,星期,节次,周次\n甲,A1,周二,1-2,1-16\n乙,A1,5,1-2,1-16").courses
            assertEquals(header, listOf("甲 2 3", "乙 5 3"), rows.map { "${it.courseName} ${it.day} ${it.type}" })
        }
        val noTeacher = parse("课程,教室,星期,节次,周次\n高等数学,A101,1,1-2,1-16").courses.single()
        assertEquals("", noTeacher.teacher)
        assertEquals("A101", noTeacher.room)
    }

    /** issue #55:非标准时间课程在三条第三方通路里都要恢复真实钟点。 */
    @Test
    fun ownTimeMarkersRestoreRealClockTimes() {
        fun csv(marker: String, start: String, end: String, header: String = "自定义时间") =
            "课程名,教师,教室,星期,节次,周次,开始时间,结束时间,$header\n晚课,李四,C301,3,11-12,1-16,$start,$end,$marker"
        fun html(marker: String) =
            "<table><tr><td>课程</td><td>教师</td><td>教室</td><td>星期</td><td>节次</td><td>周次</td><td>开始时间</td><td>结束时间</td><td>自定义时间</td></tr>" +
                "<tr><td>晚课</td><td>李四</td><td>C301</td><td>3</td><td>11-12</td><td>1-16</td><td>20:50</td><td>22:00</td><td>$marker</td></tr></table>"
        val text = "晚课\t李四\tC301\t3\t11-12\t1-16\t0"
        val restored = "true 20:50-22:00"
        val standard = "false -"
        mapOf(
            csv("是", "20:50", "22:00") to restored,
            csv("1", "20:50", "22:00") to restored,
            csv("True", "20:50", "22:00", header = "owntime") to restored,
            csv("是", "8:00", "8:45") to "true 08:00-08:45",
            csv("否", "20:50", "22:00") to standard,
            csv("是", "22:00", "20:00") to standard,
            html("是") to restored,
            html("") to standard,
            html("").replace("<tr>", "\n<TR>").replace("table>", "TABLE>") to standard,
            "$text\t20:50\t22:00" to restored,
            "$text\t20:50-22:00" to restored,
            "$text\t25:00-26:00" to standard,
            text to standard,
        ).forEach { (input, expected) ->
            val course = parse(input).courses.single()
            assertEquals(input, expected, "${course.ownTime} ${course.startTime}-${course.endTime}")
            assertEquals("节次定位仍保留: $input", listOf(3, 11, 2), listOf(course.day, course.startNode, course.step))
        }
        // 私有钟点不得混进公共作息。
        val mixed = parse(csv("是", "20:50", "22:00") + "\n高数,张三,A101,1,1-2,1-16,08:00,08:45,否")
        assertTrue(mixed.timeJson, mixed.timeJson.contains("08:00"))
        assertFalse(mixed.timeJson, mixed.timeJson.contains("20:50"))
    }

    /** issue #6:Excel“另存为网页”的入口文件不含课程,必须指出原因和出路。 */
    @Test
    fun excelFramesetFailsWithGuidanceAndPlainHtmlKeepsItsOwnError() {
        val frameset = """
            <html xmlns:x="urn:schemas-microsoft-com:office:excel">
            <head><meta name="Excel Workbook Frameset"><meta name=Generator content="Microsoft Excel 15">
            <link id="shLink" href="大二课表学期1.files/sheet001.html"></head>
            <frameset rows="*,18"><frame src="大二课表学期1.files/sheet001.html" name="frSheet"></frameset></html>
        """.trimIndent()
        assertEquals("大二课表学期1.files/sheet001.html", ScheduleParser.excelSheetRef(frameset))
        val guidance = ScheduleParser.parse(frameset, 0L).exceptionOrNull()!!.message.orEmpty()
        assertTrue(guidance, guidance.contains("Excel") && guidance.contains("CSV", ignoreCase = true))
        val plain = ScheduleParser.parse("<html><body><p>hello</p></body></html>", 0L).exceptionOrNull()!!
        assertFalse(plain.message.orEmpty().contains("Excel"))
    }
}
