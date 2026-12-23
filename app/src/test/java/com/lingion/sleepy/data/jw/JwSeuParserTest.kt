package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 东南大学：课程行 JSON（KCM、SKXQ、KSJC、JSJC、ZCMC、SKZC），可带 datas.xskcb.rows 外壳。 */
class JwSeuParserTest {
    private fun parse(source: String) = JwSeuParser(source).generateCourseList()
    private fun rows(row: String) = """{"datas":{"xskcb":{"rows":[$row]}}}"""

    @Test fun `fixture maps every field parity and separate weeks`() {
        val parser = JwSeuParser(jwClasspathText("jw/fixtures/seu/courses.sample.json"))
        assertEquals(listOf(
        JwCourse("高等数学", "九龙湖A楼301", "张老师", 1, 1, 2, 1, 16),
        JwCourse("大学物理", "九龙湖B楼202", "李老师", 3, 5, 6, 3, 15, 1),
    ) + (2..6 step 2).map { JwCourse("数据结构实验", "计算机楼401", "王老师", 5, 7, 8, it, it) } + listOf(
        JwCourse("英语口语", "外语楼501", "Sarah", 2, 9, 10, 2, 16, 2),
    ), parser.generateCourseList())
        assertTrue(parser.confidence() >= 80)
        assertTrue(parser.matchedFeatures().any { it.contains("KCM") })
    }

    @Test fun `null teacher and literal null room become empty`() {
        for (fields in listOf("\"SKJS\":null,\"JASMC\":\"null\"", "\"SKJS\":\"null\",\"JASMC\":null", "\"XH\":1")) {
            assertEquals(fields, listOf(JwCourse("测试课", "", "", 4, 3, 4, 1, 8)),
                parse("""[{"KCM":"测试课","SKXQ":4,"KSJC":3,"JSJC":4,"ZCMC":"1-8周",$fields}]"""))
        }
    }

    @Test fun `each week segment uses its own parity and never inverts`() {
        val parser = JwSeuParser("{}")
        assertEquals(listOf(Triple(1, 8, 1), Triple(10, 16, 2)), parser.parseWeekRanges("1-8(单),9-16(双)"))
        assertEquals(listOf(Triple(7, 7, 1)), parser.parseWeekRanges("6-6(单)"))
    }

    @Test fun `unexpected root shapes return no courses`() {
        for (source in listOf("42", """{"data":{"nested":1}}""", """{"datas":[],"data":{"nested":1}}""", """{"datas":{"xskcb":null}}""")) {
            assertEquals(source, emptyList<JwCourse>(), parse(source))
        }
    }

    @Test fun `valid week bitmap wins over the label and invalid bitmap falls back`() {
        val course = JwCourse("数据结构", "教一楼301", "张老师", 3, 3, 4, 1, 16)
        fun row(label: String, bits: String) = rows("""{"KCM":"数据结构","SKJS":"张老师","JASMC":"教一楼301","SKXQ":3,"KSJC":3,"JSJC":4,"ZCMC":"$label","SKZC":$bits}""")
        for ((source, expected) in listOf(
            row("1-16周", "null") to listOf(course),
            row("1-16周", "\"1010100000000000\"") to listOf(course.copy(endWeek = 5, type = 1)),
            row("", "\"110110\"") to listOf(course.copy(endWeek = 2), course.copy(startWeek = 4, endWeek = 5)),
            row("1-16周", "\"0000000000000000\"") to emptyList(),
            row("2-3周", "\"1x01\"") to listOf(course.copy(startWeek = 2, endWeek = 3)),
        )) assertEquals(source, expected, parse(source))
    }
}
