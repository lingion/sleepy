package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** sleepy-v1 导出:往返无损、紧凑写法、独立作息表。 */
class SleepyNativeExporterTest {
    private fun parse(text: String) = ScheduleParser.parse(text, 1L).getOrThrow()

    private fun course(
        name: String, day: Int, node: Int, step: Int, start: Int = 1, end: Int = 16, type: Int = 0, group: String = "",
        color: String = "#FF6750A4", note: String = "", alias: String = "", weeks: String = "",
    ) = CourseEntity(
        id = 0, groupId = group, tableId = 1, courseName = name, teacher = "张三", room = "A101", note = note, alias = alias,
        day = day, startNode = node, step = step, startWeek = start, endWeek = end, type = type, color = color, selectedWeeks = weeks,
    )

    private val timeJson = """[{"node":1,"start":"08:20","end":"09:05"},{"node":2,"start":"09:15","end":"10:00"}]"""

    private fun export(
        courses: List<CourseEntity>, times: String = "", period: SleepyNativeExporter.PeriodTableExport? = null, source: String = "",
    ) = SleepyNativeExporter.exportFile(
        "软件工程2026春", "2026-03-02", 20, 12, times, courses, periodTable = period, jwSchoolSourceJson = source,
    )

    private fun times(json: String) = TimeTableUtils.parseNodes(json).map { "${it.node} ${it.start}-${it.end}" }

    @Test
    fun fullTableRoundTripIsLosslessAndStable() {
        val courses = listOf(
            course("无组课", 6, 5, 1),
            course("高等数学A", 1, 1, 2, group = "g01", color = "#FFEADDFF", alias = "微积分"),
            course("高等数学A", 3, 3, 2, group = "g01"),
            course("大学英语", 2, 3, 2, 1, 15, 1, "g02", color = "#80388E3C"),
            course("数据结构", 2, 3, 2, 2, 16, 2, "g03", color = "#FF388E3C"),
            course("体育", 4, 5, 2, 3, 4, 3, "g04"),
            course("物理实验", 5, 8, 2, 8, 8, 3, "g05", note = "穿实验服"),
            course("Java实战", 4, 9, 3, group = "g06").copy(ownTime = true, startTime = "19:00", endTime = "21:30"),
            course("电磁场", 2, 6, 2, 1, 8, 0, "g07"),
            course("电磁场", 2, 6, 2, 11, 16, 0, "g07"),
            course("影视鉴赏", 7, 6, 1, 10, 16, 2, "g08", note = "A|B候选", alias = "A|B\\C组"),
            course("散周课", 6, 1, 2, 3, 9, 3, "g09", weeks = "3,5,7,8,9"),
            // 同名但属于两个组,导出必须写出组号。
            course("同名", 1, 5, 1, group = "g10"),
            course("同名", 2, 1, 1, group = "g11"),
        )
        val source = """{"schemaVersion":1,"sourceType":"jw","school":{"name":"示例大学","url":"https://jw.example.edu.cn/"}}"""
        val exported = export(courses, timeJson, source = source)
        val parsed = parse(exported)
        assertEquals(emptyList<String>(), parsed.droppedLines + parsed.warnings)
        fun content(row: CourseEntity) = row.copy(id = 0, groupId = "", tableId = 0)
        assertEquals(courses.map(::content), parsed.courses.map(::content))
        val groups = courses.zip(parsed.courses).map { (before, after) -> before.groupId to after.groupId }.toSet()
        assertEquals("组与组一一对应", listOf(12, 12), listOf(groups.map { it.first }.toSet().size, groups.map { it.second }.toSet().size))
        assertEquals(12, groups.size)
        assertEquals(source, parsed.jwSchoolSourceJson)
        assertEquals(times(timeJson), times(parsed.timeJson))
        assertTrue("文件形态带校验和", Regex("(?m)^z\\|chk=crc32:[0-9a-f]{8}$").containsMatchIn(exported))

        val again = export(parsed.courses, parsed.timeJson, source = source)
        // 导入会给无组课补组号,所以第二次导出的组号可能不同,课程内容和作息不变。
        val second = parse(again)
        assertEquals(courses.map(::content).toSet(), second.courses.map(::content).toSet())
        assertEquals(times(timeJson), times(second.timeJson))
    }

    @Test
    fun compactFormsKeepOldReadersWorking() {
        fun line(course: CourseEntity) = export(listOf(course)).lineSequence().single { it.startsWith("C") }
        assertEquals("自动色留空,没有别名时保持 10 列", "C课|1|1-2|1-16|张三|A101||||", line(course("课", 1, 1, 2)))
        assertTrue(line(course("课", 1, 1, 2, color = "#FFEADDFF")).contains("|A101|1|"))
        assertTrue(line(course("课", 1, 1, 2, color = "#FF388E3C")).contains("|#388E3C|"))
        // 不同名的课不写组号,再次导出逐字节不变。
        val plain = export(listOf(course("高数", 1, 1, 2, group = "g1"), course("英语", 2, 3, 2, 1, 15, 1, "g2")), timeJson)
        assertTrue(plain, plain.lines().filter { it.startsWith("C") }.all { it.endsWith("||||") })
        assertEquals(plain, parse(plain).let { export(it.courses, it.timeJson) })
        val sameGroup = export(listOf(course("课", 1, 1, 2, group = "g1"), course("课", 2, 1, 2, group = "g1")))
        assertEquals("同组多行共用一个组号", 1, parse(sameGroup).courses.map { it.groupId }.toSet().size)
        assertTrue("空课表名有兜底", "T导入的课表|" in SleepyNativeExporter.exportFile("", "2026-03-02", 20, 12, "", emptyList()))
        // 等于冻结预设的作息折叠为一行,其他作息逐节写出。
        val preset = export(emptyList(), TimeTableUtils.DEFAULT_TIME_JSON)
        assertTrue("Nd" in preset.lines())
        assertEquals(times(TimeTableUtils.DEFAULT_TIME_JSON), times(parse(preset).timeJson))
        assertFalse("Nd" in export(emptyList(), timeJson).lines())
        val share = SleepyNativeExporter.exportShareText("t", "2026-03-02", 20, 12, "", listOf(course("课", 1, 1, 2)))
        assertTrue(share, share.startsWith("【来自Sleepy】") && "<<<SLEEPY-BEGIN>>>" in share && "<<<SLEEPY-END>>>" in share && "z|chk=" !in share)
        assertEquals("课", parse(share).courses.single().courseName)
    }

    /** issue #40:课表随附的独立作息表按来源编号恢复;旧版读者仍能从 N 行得到作息。 */
    @Test
    fun boundPeriodTableTravelsWithTheTimetable() {
        fun period(json: String) = SleepyNativeExporter.PeriodTableExport(id = 5L, name = "春季作息", nodesPerDay = 2, timeJson = json)
        val file = parse(export(emptyList(), timeJson, period(timeJson)))
        val share = parse(
            SleepyNativeExporter.exportShareText("t", "2026-03-02", 20, 2, timeJson, emptyList(), periodTable = period(timeJson)),
        )
        for (parsed in listOf(file, share)) {
            val restored = parsed.periodTable!!
            assertEquals(listOf(5L, "春季作息", 2), listOf(restored.sourceId, restored.name, restored.nodesPerDay))
            assertEquals(times(timeJson), times(restored.timeJson))
            assertEquals("兼容列", times(timeJson), times(parsed.timeJson))
            assertEquals(emptyList<String>(), parsed.warnings)
        }
        val preset = export(emptyList(), timeJson, period(TimeTableUtils.DEFAULT_TIME_JSON))
        assertTrue("Pd" in preset.lines())
        assertEquals(times(TimeTableUtils.DEFAULT_TIME_JSON), times(parse(preset).periodTable!!.timeJson))
        assertNull(parse(export(emptyList(), timeJson)).periodTable)
    }

    @Test
    fun beforeEdgePeriodsSurviveRoundTrip() {
        val json = """[{"node":-1,"start":"06:30","end":"07:10","edge":"before"},{"node":0,"start":"07:20","end":"08:00","edge":"before"},{"node":1,"start":"08:20","end":"09:05"}]"""
        val courses = listOf(
            course("晨跑", 1, -1, 1),
            course("早读", 2, 0, 1),
            course("高数", 3, 1, 1),
        )
        val parsed = parse(export(courses, json))
        // 导出按课程名排序, 用课名对应节次, 不依赖行序。
        assertEquals(mapOf("晨跑" to -1, "早读" to 0, "高数" to 1), parsed.courses.associate { it.courseName to it.startNode })
        assertEquals(listOf(1, 1, 1), parsed.courses.map { it.step })
        assertEquals(listOf(true, true, false), parsed.courses.map { it.isIrregularNode })
        val rows = TimeTableUtils.parseTimeSlotRows(parsed.timeJson)
        assertEquals(listOf(-1, 0, 1), rows.map { it.node })
        assertEquals(
            listOf(TimeTableUtils.EdgeClass.Before, TimeTableUtils.EdgeClass.Before, null), rows.map { it.edgeClass },
        )
        // 导入确认页的合并也不能丢掉课前时段。
        val merged = TimeTableUtils.parseTimeSlotRows(TimeTableUtils.mergeMostComplete("", parsed.timeJson, 2))
        assertEquals(listOf(-1, 0, 1, 2), merged.map { it.node })
        assertEquals(rows.map { it.edgeClass }, merged.take(3).map { it.edgeClass })
        // 没有声明时间行的 0 节仍按第 1 节处理并上报。
        val undeclared = parse("#sleepy-v1\nC早读|1|0|1-16")
        assertEquals(listOf(1, 1), listOf(undeclared.courses[0].startNode, undeclared.courses[0].step))
        assertEquals(1, undeclared.droppedLines.size)
    }

    @Test
    fun standalonePeriodTableExportsImportWithoutCourses() {
        val table = PeriodTableEntity(id = 7L, name = "春季作息", nodesPerDay = 2, timeJson = timeJson)
        val text = SleepyNativeExporter.exportPeriodTableShareText(table)
        assertTrue(text, text.lines().none { it.startsWith("C") || it.startsWith("T") })
        val json = SleepyNativeExporter.exportPeriodTableJson(table)
        assertTrue("中文不转成编码: $json", "春季作息" in json)
        for (exported in listOf(text, json)) {
            val parsed = parse(exported)
            assertEquals(0, parsed.courses.size)
            assertEquals(listOf("春季作息", 2), listOf(parsed.periodTable!!.name, parsed.periodTable.nodesPerDay))
            assertEquals(times(timeJson), times(parsed.periodTable.timeJson))
        }
        assertTrue("Pd" in SleepyNativeExporter.exportPeriodTableShareText(table.copy(timeJson = TimeTableUtils.DEFAULT_TIME_JSON)).lines())
    }
}
