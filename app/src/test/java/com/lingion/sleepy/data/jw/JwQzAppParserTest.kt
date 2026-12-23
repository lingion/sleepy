package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 强智移动教务 JSON。脚本侧不得解码 classTime 的约束见 JwQzAppWebViewContractTest。 */
class JwQzAppParserTest {
    private fun parse(source: String) = JwQzAppParser(source).generateCourseList()
    private fun row(name: String, time: String = "10304", weeks: String = "\"classWeek\":\"1-4,6-19\"") = """{"courseName":"$name","classTime":"$time",$weeks}"""
    private fun week(vararg rows: String) = """{"code":"1","data":[{"courses":[${rows.joinToString(",")}]}]}"""

    @Test fun `采集样本逐门还原，多周合并后不丢只在后续周出现的课`() {
        val single = """
            广告策划与创意|贾菲璠|Z5-117|1|3-4|1-4|0
            广告策划与创意|贾菲璠|Z5-117|1|3-4|6-19|0
            数字营销|冯娇|Z5-118|2|3-4|1-4|0
            数字营销|冯娇|Z5-118|2|3-4|6-19|0
            管理学|陈伟|Z5-103|3|3-4|1-4|0
            管理学|陈伟|Z5-103|3|3-4|6-10|0
            财务管理（市场营销专业）|陈伟|Z5-105|3|7-8|1-4|0
            财务管理（市场营销专业）|陈伟|Z5-105|3|7-8|6-17|0
            消费行为分析|胡美娜|Z5-117|4|1-2|1-4|0
            消费行为分析|胡美娜|Z5-117|4|1-2|6-19|0
            管理学|陈伟|Z5-105|4|3-4|1-4|0
            管理学|陈伟|Z5-105|4|3-4|6-19|0
            商务数据分析|贾菲璠|Z微机室（二）A102|5|1-2|1-4|0
            商务数据分析|贾菲璠|Z微机室（二）A102|5|1-2|6-14|0
            商务数据分析|贾菲璠|Z微机室（二）A102|5|3-4|1-4|0
            商务数据分析|贾菲璠|Z微机室（二）A102|5|3-4|6-15|0
            短视频策划与制作|安金鹏|Z5-107|5|5-6|1-4|0
            短视频策划与制作|安金鹏|Z5-107|5|5-6|6-10|0
            短视频策划与制作|安金鹏|Z5-107|5|7-8|1-4|0
            短视频策划与制作|安金鹏|Z5-107|5|7-8|6-10|0
        """.trimIndent()
        assertEquals(single, jwRows(parse(jwFixture("qz_app/curriculum.sample.json"))))
        assertEquals("$single\n" + """
            客户关系管理|朱容佳|Z5-105|2|1-2|3-4|0
            客户关系管理|朱容佳|Z5-105|2|1-2|6-17|0
            消费行为分析|胡美娜|Z5-113|1|1-2|11-19|0
            广告策划与创意|贾菲璠|Z5-103|2|5-6|7-15|0
            ITMC市场营销沙盘模拟（二）|冯娇|Z微机室（三）D103|3|1-2|11-19|0
            ITMC市场营销沙盘模拟（二）|冯娇|Z微机室（三）D103|3|3-4|11-19|0
            客户关系管理|朱容佳|Z5-115|3|5-6|4-4|0
            客户关系管理|朱容佳|Z5-115|3|5-6|6-17|0
            数字营销|冯娇|Z5-105|1|5-6|13-18|0
        """.trimIndent(), jwRows(parse(jwFixture("qz_app/curriculum.multiweek.sample.json"))))
    }

    @Test fun `classTime 首位为星期，其后每两位一个节次`() {
        val p = JwQzAppParser("")
        for ((code, expected) in listOf(
            "10304" to listOf(Triple(1, 3, 4)), "701" to listOf(Triple(7, 1, 1)), "21112" to listOf(Triple(2, 11, 12)),
            "301020304" to listOf(Triple(3, 1, 2), Triple(3, 3, 4)),
            "" to emptyList(), "1034" to emptyList(), "1030a" to emptyList(), "0304" to emptyList(), "8304" to emptyList(),
            "14213" to emptyList(), "10403" to emptyList(), "-10304" to emptyList(),
        )) assertEquals("[$code]", expected, p.parseClassTime(code))
    }

    @Test fun `周次串展开后按连续段或单双周收拢`() {
        val p = JwQzAppParser("")
        for ((spec, expected) in listOf("1-4,6-7" to listOf(1, 2, 3, 4, 6, 7), "3" to listOf(3), "" to emptyList(),
            "1,30,31,0,-1,abc,1-" to listOf(1, 30), "1-3,5-2" to listOf(1, 2, 3))) assertEquals("[$spec]", expected, p.parseWeekSpec(spec))
        for ((weeks, expected) in listOf(emptyList<Int>() to emptyList(), listOf(3) to listOf(Triple(3, 3, 0)),
            listOf(1, 3, 5) to listOf(Triple(1, 5, 1)), listOf(2, 4, 6) to listOf(Triple(2, 6, 2)),
            listOf(1, 2, 4, 5) to listOf(Triple(1, 2, 0), Triple(4, 5, 0)))) assertEquals("$weeks", expected, p.weekRuns(weeks))
    }

    @Test fun `坏行只丢自己，空学期与未登录返回空，非 JSON 记为解析异常`() {
        val good = listOf(JwCourse("正常课", "", "", 1, 3, 4, 1, 4), JwCourse("正常课", "", "", 1, 3, 4, 6, 19))
        assertEquals(good, parse(week(row("   "), row("坏时间", "X0304"), row("正常课"))))
        for (empty in listOf("""{"code":"401","Msg":"非法访问","data":null}""", """{"code":"1","data":[]}""", """{"code":"1","data":[{"date":[]}]}""",
            """{"weeks":[]}""", """{"weeks":[null,"x",3,{"data":{"courses":[]}}]}""")) assertEquals(empty, emptyList<JwCourse>(), parse(empty))
        for (invalid in listOf("", "not json at all")) {
            val (courses, attempts) = JwParserRegistry.selectBest(invalid, JwProtocol.TYPE_QZ_APP)
            assertTrue(invalid, courses.isEmpty() && attempts.any { it.type == JwProtocol.TYPE_QZ_APP && it.exception != null })
        }
    }

    @Test fun `识别依据为 classTime 加任一周次字段`() {
        for ((source, confidence) in listOf(week(row("x", weeks = "\"classWeekDetails\":\",1,2,\"")) to 90, week(row("x")) to 85,
            """{"code":"1"}""" to 0, """{"classTime":"10304"}""" to 0, """{"classWeek":"1-4"}""" to 0)) assertEquals(source, confidence, JwQzAppParser(source).confidence())
        assertEquals(setOf("classWeekDetails", "classTime", "courses[]", "code/Msg envelope"),
            JwQzAppParser("""{"classWeekDetails":",1,","classTime":"10304","courses":[],"code":"1","Msg":"x"}""").matchedFeatures().toSet())
    }
}
