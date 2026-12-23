package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 中国科学技术大学：fixture 全字段；其余字段口径与 pyustc 50174b8 核对过，未使用学生会话。 */
class JwUstcParserTest {
    @Test fun `sample keeps every field and discrete week`() {
        val source = jwClasspathText("jw/fixtures/ustc/courses.sample.json")
        assertImportRoutes("ustc", source, listOf(
        JwCourse("高等数学A", "教二楼301", "王教授", 1, 1, 2, 1, 16, 0, "08:00", "09:40", credit = 4.0f, note = "0102"),
        JwCourse("大学物理B", "教一楼202", "李老师", 3, 5, 6, 3, 15, 1, "13:30", "15:10", credit = 3.0f, note = "0506"),
    ) + (2..16 step 2).map { JwCourse("数据结构实验", "计算机楼401", "张老师", 5, 7, 8, it, it, 0, "15:20", "16:50", credit = 1.5f, note = "0708") } + listOf(
        JwCourse("英语口语", "在线", "Smith", 2, 9, 10, 2, 16, 2, "18:00", "19:40", credit = 2.0f, note = "0910"),
    ))
        val parser = JwUstcParser(source)
        assertTrue(parser.confidence() >= 80)
        assertTrue(parser.matchedFeatures().any { "studentTableVm" in it })
        assertEquals(0, JwUstcParser("""{"other":{}}""").confidence())
    }

    @Test fun `explicit units win over lesson code and nested teachers join`() {
        assertEquals(rows(1 to 5, 9 to 13), parse(source("")))
        assertEquals("张老师 王老师", parse(source(""","teachers":["张老师","王老师"]""")).first().teacher)
        for (credits in listOf("-1", "\"NaN\"")) assertEquals(credits, 0f, parse(source("").replace("\"credits\":2.5", "\"credits\":$credits")).first().credit)
    }

    /** 没有节次时只保留真实时刻，课程编号不参与推断；时刻也没有就不导入。 */
    @Test fun `lesson code alone never supplies period numbers`() {
        val clockOnly = source("").replace("\"startUnit\":3,\"endUnit\":4,", "")
        assertEquals(rows(1 to 5, 9 to 13).map { it.copy(startNode = 1, endNode = 1) }, parse(clockOnly))
        assertEquals(parse(clockOnly).map { it.copy(note = it.note.replace("0708", "9999")) }, parse(clockOnly.replace("0708", "9999")))
        assertEquals(emptyList<JwCourse>(), parse(clockOnly.replace("\"startDate\":\"09:45\",\"endDate\":\"11:20\",", "")))
    }

    @Test fun `each week segment keeps its parity and any malformed unit or week rejects the row`() {
        fun weeks(text: String) = parse(source("").replace("1-5,9-13(单)周", text))
        assertEquals(listOf(Triple(2, 4, 2), Triple(7, 11, 1), Triple(14, 14, 0)),
            weeks("1-4(双)周,7-11(单)周,14周").map { Triple(it.startWeek, it.endWeek, it.type) })
        for (bad in listOf("8-2周", "3-invalid", "0-4周", "1-3周,garbage", "")) assertEquals(bad, emptyList<JwCourse>(), weeks(bad))
        for ((start, end) in listOf("0" to "4", "5" to "4", "3" to "\"invalid\"", "3" to "367")) assertEquals("$start-$end", emptyList<JwCourse>(),
            parse(source("").replace("\"startUnit\":3,\"endUnit\":4", "\"startUnit\":$start,\"endUnit\":$end")))
        assertEquals("第三十节以后", rows(1 to 5, 9 to 13).map { it.copy(startNode = 31, endNode = 32) },
            parse(source("").replace("\"startUnit\":3,\"endUnit\":4", "\"startUnit\":31,\"endUnit\":32")))
    }

    @Test fun `actual USTC clock survives draft and entity conversion`() {
        val courses = JwUstcParser(source("")).generateCourseList()
        val draft = JwImportDraftSnapshot(JwSchoolInfo("Z","中国科学技术大学",type=JwProtocol.TYPE_USTC), courses, emptyList())
        val restored = JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft))!!
        assertEquals(courses, restored.courses)
        val entity = JwImportViewModel(android.app.Application()).toCourseEntities(restored.courses, 1L, "#FF6750A4").first()
        assertEquals("09:45", entity.startTime)
        assertEquals("11:20", entity.endTime)
        assertTrue(entity.ownTime)
        assertTrue(entity.isIrregularTime)
    }

    private fun parse(source: String) = JwUstcParser(source).generateCourseList()

    private fun rows(vararg weeks: Pair<Int, Int>) = weeks.mapIndexed { i, (from, to) ->
        JwCourse("拓扑学", "线上教室", "王老师 李老师", 3, 3, 4, from, to, i, "09:45", "11:20", 2.5f, "0708研讨课")
    }

    private fun source(fields: String) = """{"studentTableVm":{"activities":[{
        "courseName":"拓扑学","weekday":3,"weeksStr":"1-5,9-13(单)周",
        "lessonCode":"0708","startUnit":3,"endUnit":4,
        "startDate":"09:45","endDate":"11:20","room":null,"customPlace":"线上教室",
        "teacherDeepVms":[{"person":{"nameZh":"王老师"}},{"person":{"nameZh":"李老师"}}],
        "credits":2.5,"lessonRemark":"研讨课"$fields
    }]}}"""
}
