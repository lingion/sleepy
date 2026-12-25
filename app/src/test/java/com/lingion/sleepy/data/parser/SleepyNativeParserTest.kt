package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** sleepy-v1 解析:字段含义、三态处置(默认 / 钳制并上报 / 丢弃并上报)、分组与识别边界。 */
class SleepyNativeParserTest {
    private fun parse(text: String) = ScheduleParser.parse(text, 7L).getOrThrow()

    private fun CourseEntity.brief() = listOf(courseName, day, startNode, step, startWeek, endWeek, type)

    @Test
    fun minimalLineUsesDefaultsAndFullLineKeepsEveryField() {
        val minimal = parse("#sleepy-v1\nC高数|2|1-2")
        with(minimal.courses.single()) {
            assertEquals(listOf("高数", 2, 1, 2, 1, 16, 3), brief())
            assertEquals(listOf("", "", "", "", SleepyNativeFormat.AUTO_COLOR, false), listOf(teacher, room, note, alias, color, ownTime))
        }
        assertTrue(minimal.groupIdsAuthoritative)
        assertTrue(minimal.droppedLines.isEmpty() && minimal.warnings.isEmpty())
        val blank = parse("#sleepy-v1\nNd\nC课|||||||||")
        assertEquals("星期留空按周一", 1, blank.courses.single().day)
        assertEquals("冻结预设是 12 节", 12, blank.nodesPerDay)

        val full = parse("#sleepy-v1\nT测试表|2026-03-04|20|12|n=1\nC高等数学A|1|1-2|1-16|张三|A101|1|带\\|习题册|19:00-21:30|7|微积分")
        with(full.courses.single()) {
            assertEquals(listOf("高等数学A", 1, 1, 2, 1, 16, 0), brief())
            assertEquals(listOf("张三", "A101", "#FFEADDFF", "带|习题册", "微积分"), listOf(teacher, room, color, note, alias))
            assertEquals(listOf(true, "19:00", "21:30"), listOf(ownTime, startTime, endTime))
        }
        // 周三的学期首日静默归到周一,不算钳制。
        assertEquals(listOf("测试表", "2026-03-02", 20, 12), listOf(full.tableName, full.startDate, full.maxWeek, full.nodesPerDay))
        assertTrue("${full.warnings}", full.warnings.isEmpty())
    }

    /** 真实用户的 AI 输出:39 行全部入库,含一行多出尾列。 */
    @Test
    fun realAiOutputImportsCompletely() {
        val doc = """#sleepy-v1
C算法设计与分析 \(理论\)|1|1-2|1-12|王锐|三教337||||
CLinux操作系统课程实训 \(环节\)|1|1-2|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|1|1-2|18定|王锐|三教337||||
C毛泽东思想和中国特色社会主义理论体系概论 \(理论\)|1|3-4|1-16|赵丽娜|二教B105||||
CLinux操作系统课程实训 \(环节\)|1|3-4|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|1|3-4|18定|王锐|三教337||||
C操作系统 \(理论\)|1|5-6|1-14|吴玉山|实验楼A202||||
C线性代数A3 \(理论\)|2|1-2|1-16|张艳妮|二教B203||||
CLinux操作系统课程实训 \(环节\)|2|1-2|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|2|1-2|18定|王锐|三教337||||
C线性代数A3 \(理论\)|2|3-4|1-16|张艳妮|二教B203||||
CLinux操作系统课程实训 \(环节\)|2|3-4|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|2|3-4|18定|王锐|三教337||||
C体育3 \(理论\)|2|5-6|1-16|徐义山||||||
CLinux操作系统 \(理论\)|2|7-8|1-14|辛钢|三教318||||
C创业基础 \(理论\)|2|9-10|2定|李力|二教B203||||
C创业基础 \(理论\)|2|9-10|7定|李力|二教B203||||
C创业基础 \(理论\)|2|9-10|11定|李力|二教B203||||
CPython程序设计 \(理论\)|3|1-2|1-14|付欣|三教318||||
CLinux操作系统课程实训 \(环节\)|3|1-2|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|3|1-2|18定|王锐|三教337||||
CPython程序设计 \(理论\)|3|3-4|1-14|付欣|三教318||||
CLinux操作系统课程实训 \(环节\)|3|3-4|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|3|3-4|18定|王锐|三教337||||
CLinux操作系统课程实训 \(环节\)|4|1-2|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|4|1-2|18定|王锐|三教337||||
CPython程序设计 \(理论\)|4|3-4|1-14|付欣|三教318||||
CLinux操作系统课程实训 \(环节\)|4|3-4|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|4|3-4|18定|王锐|三教337||||
C毛泽东思想和中国特色社会主义理论体系概论 \(理论\)|4|5-6|2-16双|赵丽娜|二教B121||||
C操作系统 \(理论\)|4|7-8|1-14|吴玉山|实验楼A202||||
CLinux操作系统 \(理论\)|4|9-10|1-14|辛钢|三教318||||
CLinux操作系统课程实训 \(环节\)|5|1-2|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|5|1-2|18定|王锐|三教337||||
C线性代数A3 \(理论\)|5|1-2|2-16双|张艳妮|二教B203||||
CLinux操作系统课程实训 \(环节\)|5|3-4|17定|辛钢|三教337||||
C算法设计与分析课程实训 \(环节\)|5|3-4|18定|王锐|三教337||||
C线性代数A3 \(理论\)|5|3-4|2-16双|张艳妮|二教B203||||
C算法设计与分析 \(理论\)|5|5-6|1-12|王锐|三教337||||"""
        val parsed = parse(doc)
        assertEquals(39, parsed.courses.size)
        assertEquals(emptyList<String>(), parsed.droppedLines + parsed.warnings)
        assertEquals("算法设计与分析 (理论)", parsed.courses.first().courseName)
        fun rows(name: String) = parsed.courses.filter { name in it.courseName }
        assertEquals(listOf(2, 7, 11).map { listOf(it, it, 3) }, rows("创业基础").map { listOf(it.startWeek, it.endWeek, it.type) })
        assertEquals(listOf(listOf(1, 1, 16, 0), listOf(4, 2, 16, 2)), rows("毛泽东").map { listOf(it.day, it.startWeek, it.endWeek, it.type) })
        with(rows("体育3").single()) { assertEquals(listOf("徐义山", "", 2, 5), listOf(teacher, room, day, startNode)) }
        val practice = rows("Linux操作系统课程实训").map { it.groupId }.distinct()
        val theory = rows("Linux操作系统 (理论)").map { it.groupId }.distinct()
        assertEquals(1, practice.size)
        assertEquals(1, theory.size)
        assertNotEquals(practice, theory)
    }

    @Test
    fun outOfRangeValuesAreClampedAndReported() {
        val days = parse("#sleepy-v1\nC甲|0|1-2|1-16\nC乙|8|1-2|1-16")
        assertEquals(listOf(1, 7), days.courses.map { it.day })
        assertEquals(2, days.droppedLines.size)
        val reversed = parse("#sleepy-v1\nC甲|1|4-3|16-1")
        assertEquals(listOf("甲", 1, 3, 2, 1, 16, 0), reversed.courses.single().brief())
        assertTrue(reversed.droppedLines.isNotEmpty())
        val header = parse("#sleepy-v1\nT|2026-13-99|99|999").warnings
        listOf("开始日期", "总周数", "每天节数").forEach { field -> assertTrue("$header", header.any { field in it }) }
        // 课程超出声明节数时抬升节数;超出 maxWeek 的周次原样保留。
        val reach = parse("#sleepy-v1\nT|2026-03-02|20|12\nC高节次课|1|13-15|1-23")
        assertEquals(15, reach.nodesPerDay)
        assertEquals(23, reach.courses.single().endWeek)
        assertEquals(1, reach.warnings.size)
    }

    @Test
    fun invalidLinesAreReportedAndValidNeighboursSurvive() {
        val parsed = parse(
            "#sleepy-v1\n# 注释\n\nC好课|1|1-2|1-16\nC好课|1|1-2|1-16\nC坏课|张三|1-2|1-16\nC坏周|1|1-2|1-16x\nC|1|1-2|1-16\nX未知行|数据",
        )
        assertEquals("重复行只收一次", listOf("好课"), parsed.courses.map { it.courseName })
        assertEquals("${parsed.droppedLines}", 5, parsed.droppedLines.size)
        // 私有时间非法时课程仍按节次落位。
        val times = parse("#sleepy-v1\nC晚课|1|9-10|1-16|||||25:00-26:00\nC晚课|2|9-10|1-16|||||19:00-18:00")
        assertEquals(listOf(false, false), times.courses.map { it.ownTime })
        // 颜色 0 是自动色,超出色板的序号钳制并上报;第 12 列日期无效时丢日期不丢课。
        val columns = parse("#sleepy-v1\nC甲|1|1-2|1-16|||0|||||2026-09-07\nC乙|2|1-2|1-16|||12|||||2026-13-99")
        assertEquals(SleepyNativeFormat.AUTO_COLOR, columns.courses[0].color)
        assertEquals(listOf("2026-09-07", null), columns.courses.map { it.fixedDate })
        assertEquals("颜色和日期各上报一次", List(2) { "C乙|2|1-2|1-16|||12|||||2026-13-99" }, columns.droppedLines)
        // 全部课程行都无效时必须失败,不能当成空表覆盖。
        listOf("C|1|1-2\nC坏|xyz", "C甲|1|1-2|1-16x").forEach {
            val error = ScheduleParser.parse("#sleepy-v1\n$it", 7L).exceptionOrNull()!!.message!!
            assertTrue(error, error.contains("没进去") || error.contains("未能"))
        }
        // 按错误编码读出的内容不能静默成功。
        val garbled = String("#sleepy-v1\nC高数|1|1-2|1-16".toByteArray(charset("GBK")), Charsets.UTF_8)
        ScheduleParser.parse(garbled, 7L).onSuccess { assertTrue(it.courses.isEmpty() || it.droppedLines.isNotEmpty()) }
    }

    @Test
    fun groupsFollowTokensAndFallBackToCourseName() {
        val doc = "#sleepy-v1\nC甲课|1|1-2|1-16\nC甲课|2|3-4|1-16\nC乙课|3|1-2|1-16\nC同名|1|1-2|1-16||||||1\nC同名|2|3-4|1-16||||||2"
        val groups = parse(doc).courses.map { it.groupId }
        assertEquals(groups[0], groups[1])
        assertEquals("甲课、乙课、两个显式同名组", 4, groups.toSet().size)
        assertEquals("重复导入得到同一组号", groups, parse(doc).courses.map { it.groupId })
    }

    @Test
    fun periodRowsSupportPresetOverrideAndRejectBadRows() {
        fun nodes(rows: String) = TimeTableUtils.parseNodes(parse("#sleepy-v1\n$rows\nC高数|1|1-2|1-16").timeJson)
        val preset = nodes("Nd\nN3|10:20|11:05")
        assertEquals(12, preset.size)
        assertEquals("10:20", preset[2].start.toString())
        assertEquals("重复节号以第一行为准", listOf("08:00"), nodes("N1|08:00|08:45\nN1|09:00|09:45").map { it.start.toString() })
        assertEquals(3, parse("#sleepy-v1\nNabc|08:00|08:45\nN2|xx|yy\nN3|09:00|08:00\nC高数|1|1-2|1-16").droppedLines.size)
        // 只有作息表头、没有任何时间行:不能伪造一张作息表。
        assertNull(parse("#sleepy-v1\nP春季作息|7|3\n").periodTable)
    }

    @Test
    fun documentLevelRowsWarnWithoutLosingCourses() {
        // 前缀大小写不敏感,T 行可以写在课程之后。
        val late = parse("#sleepy-v1\nc高数|1|1-2|1-16\nt后置表|2026-03-02|18|14")
        assertEquals(listOf("后置表", 18, 14, 1), listOf(late.tableName, late.maxWeek, late.nodesPerDay, late.courses.size))
        val empty = parse("#sleepy-v1\nT空表备份|2026-03-02|20|12")
        assertEquals(listOf("空表备份", 0, 0), listOf(empty.tableName, empty.courses.size, empty.droppedLines.size))
        mapOf(
            "#sleepy-v1\nC甲|1|1-2|1-16\n#sleepy-v1\nT第二张表\nC乙|2|1-2|1-16" to "第 2 张",
            "#sleepy-v1\nC高数|1|1-2|1-16\nz|chk=crc32:deadbeef" to "校验",
            "#sleepy-v1\nT表|2026-03-02|20|12|n=5\nC高数|1|1-2|1-16" to "n=",
        ).forEach { (doc, warning) ->
            val parsed = parse(doc)
            assertTrue("$warning: ${parsed.warnings}", parsed.warnings.any { warning in it })
            assertFalse(parsed.courses.isEmpty())
        }
        val twoHeaders = parse("#sleepy-v1\nT甲表\nC高数|1|1-2|1-16\nT乙表")
        assertEquals("甲表", twoHeaders.tableName)
        assertEquals(listOf("T乙表"), twoHeaders.droppedLines)
        assertTrue(twoHeaders.warnings.toString(), twoHeaders.warnings.any { "第 2 张" in it })
        val v2 = ScheduleParser.parse("#sleepy-v2\nC高数|1|1-2", 7L).exceptionOrNull()!!.message!!
        assertTrue(v2, v2.contains("升级") && v2.contains("v2"))
    }

    @Test
    fun missingDayOrPeriodImportsAtDefaultWithOneWarning() {
        val parsed = parse("#sleepy-v1\nC缺星期||3-4|1-16\nC缺节次|2||1-16\nC都缺\\|了|||1-16\nC完整|3|1-2|1-16")
        assertEquals(
            listOf(listOf(1, 3, 2), listOf(2, 1, 1), listOf(1, 1, 1), listOf(3, 1, 2)),
            parsed.courses.map { listOf(it.day, it.startNode, it.step) },
        )
        assertEquals(
            listOf(
                "课程「缺星期」没有写星期，已放到周一，请核对",
                "课程「缺节次」没有写节次，已放到第 1 节，请核对",
                "课程「都缺|了」没有写星期和节次，已放到周一第 1 节，请核对",
            ),
            parsed.warnings,
        )
        assertTrue(parsed.droppedLines.isEmpty())
        // 没有导入的行只上报,不再说它已放到周一。
        val rejected = parse("#sleepy-v1\nC好课|1|1-2|1-16\nC坏周||1-2|1-16x")
        assertEquals(listOf(0, 1), listOf(rejected.warnings.size, rejected.droppedLines.size))
    }

    @Test
    fun invalidFixedDateIsReportedAndCourseKeepsItsWeeks() {
        listOf("2026-02-30", "2026/03/04", "abc").forEach { date ->
            val line = "C高数|3|1-2|1-16||||||||$date"
            val parsed = parse("#sleepy-v1\n$line")
            assertEquals(date, listOf("高数", 3, 1, 2, 1, 16, 0), parsed.courses.single().brief())
            assertEquals(date, null, parsed.courses.single().fixedDate)
            assertEquals(date, listOf(line), parsed.droppedLines)
        }
        listOf("2026-03-04" to "2026-03-04", " " to null).forEach { (date, expected) ->
            val parsed = parse("#sleepy-v1\nC高数|3|1-2|1-16||||||||$date")
            assertEquals(expected, parsed.courses.single().fixedDate)
            assertTrue(parsed.droppedLines.isEmpty())
        }
    }

    @Test
    fun periodColumnAcceptsEnDashAndDropsOtherShapes() {
        val parsed = parse("#sleepy-v1\nC好课|1|5–6|1-16\nC逗号|1|5,6|1-16\nC后缀|1|3x|1-16")
        assertEquals(listOf("好课", 1, 5, 2, 1, 16, 0), parsed.courses.single().brief())
        assertEquals(listOf("C逗号|1|5,6|1-16", "C后缀|1|3x|1-16"), parsed.droppedLines)
    }

    @Test
    fun codeFenceLinesAreIgnoredSilently() {
        val course = "C高数|1|1-2|1-16"
        listOf("```\n#sleepy-v1\n$course\n```", "#sleepy-v1\n```text\n$course\n````", "#sleepy-v1\n``` text\n$course\n```").forEach {
            val parsed = parse(it)
            assertEquals(it, listOf(1, 0, 0), listOf(parsed.courses.size, parsed.droppedLines.size, parsed.warnings.size))
        }
        listOf("``", "```a b", "```$course", "```text```").forEach {
            assertEquals(it, listOf(it), parse("#sleepy-v1\n$course\n$it").droppedLines)
        }
    }

    @Test
    fun nativeDocumentsWinInsideWrappersAndForeignLookingText() {
        // 列数已经足够时,课名里的全角竖线是正文,不能当分隔符。
        assertEquals("A｜B课", parse("#sleepy-v1\nCA｜B课|1|1-2|1-16").courses.single().courseName)
        val course = "C高数|1|1-2|1-16"
        listOf(
            "{{{SLEEPY-BEGIN}}}\n#sleepy-v1\n$course\n{{{SLEEPY-END}}}",
            "转换结果：\n<<<SLEEPY-BEGIN>>>\n# SLEEPY v1\n$course\n<<<SLEEPY-END>>>",
            (1..20).joinToString("\n") { "转发第 $it 行" } + "\n#sleepy-v1\n$course",
            "#sleepy-v1\n$course|张三|A101||\"courseDetailJson\"在备注||",
        ).forEach { assertEquals(it, listOf("高数", 1, 1, 2, 1, 16, 0), parse(it).courses.single().brief()) }
    }
}
