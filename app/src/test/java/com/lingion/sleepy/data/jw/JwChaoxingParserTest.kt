package com.lingion.sleepy.data.jw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 超星综合教务。真实样本：吉林工商学院 queryKbForGrdb (2026-09-05, 22 行)、
 * 闽江师范高等专科学校 sdpkkbList (2026-09-30, 42 行，同一节按周次换教室)。
 * 旧式 djc/zc 行形状来自 moeshin/ai-schedule-chaoxing 4650f598：djc 是单个节号，不是节数或结束节。
 */
class JwChaoxingParserTest {
    private fun parse(source: String) = JwChaoxingParser(source).generateCourseList()

    @Test fun `两校真实样本逐周逐节对账并合并为连堂课块`() {
        for ((school, cards) in listOf("fzmjtc" to 41, "jlbtc" to 11)) {
            val source = jwFixture("chaoxing/$school-grdb.json")
            // 原始行是单节加逗号周次，期望值直接由原始行展开，不经过任何产品代码。
            val expected = Json.parseToJsonElement(source).jsonObject["rows"]!!.jsonArray.flatMap { row ->
                val r = row.jsonObject
                fun text(key: String) = Jsoup.parseBodyFragment(r[key]!!.jsonPrimitive.content).text()
                r["zcstr"]!!.jsonPrimitive.content.split(',').map { week ->
                    JwLessonSlot(text("kcmc"), text("tmc"), text("croommc"),
                        r["xingqi"]!!.jsonPrimitive.int, week.toInt(), r["xjc"]!!.jsonPrimitive.int)
                }
            }.toSet()
            val courses = parse(source)
            assertEquals(school, expected, jwLessonSlots(courses, school))
            assertEquals("$school 课块数", cards, courses.size)
            assertJwRoutes("chaoxing", source, courses, school)
            assertEquals("$school 自动识别", courses, JwParserRegistry.selectBest(source).first)
        }
    }

    @Test fun `不同周次节次教室教师不会交叉相乘`() {
        val source = """{"rows":[
            {"kcmc":"实验","xingqi":2,"xjc":1,"zcstr":"1,3","tmc":"张","croommc":"A"},
            {"kcmc":"实验","xingqi":2,"xjc":2,"zcstr":"3,5","tmc":"张","croommc":"A"},
            {"kcmc":"实验","xingqi":2,"xjc":4,"zcstr":"2","tmc":"张","croommc":"B"},
            {"kcmc":"实验","xingqi":2,"xjc":4,"zcstr":"2","tmc":"李","croommc":"C"},
            {"kcmc":"实验","xingqi":2,"xjc":1,"zcstr":"1,3","tmc":"张","croommc":"A"}
        ]}"""
        assertEquals(setOf(
            JwLessonSlot("实验", "张", "A", 2, 1, 1), JwLessonSlot("实验", "张", "A", 2, 3, 1),
            JwLessonSlot("实验", "张", "A", 2, 3, 2), JwLessonSlot("实验", "张", "A", 2, 5, 2),
            JwLessonSlot("实验", "张", "B", 2, 2, 4), JwLessonSlot("实验", "李", "C", 2, 2, 4),
        ), jwLessonSlots(parse(source)))
    }

    @Test fun `旧式顶层数组的字符串数字与数组周次都按原安排保留`() {
        val source = """[
            {"kcmc":"<a>实验</a>","djc":"3","zc":"1-1,3-3周","xingqi":"2","tmc":"<a>张</a>","croommc":"<a>A101</a>","xqmc":"东校区"},
            {"kcmc":"实验","djc":5,"zc":[2,4],"xingqi":2,"tmc":"李","croommc":"A101","xqmc":"西校区"},
            {"kcmc":"实验","djc":6,"zc":"4周","xingqi":2,"tmc":"李","croommc":"A101","xqmc":"西校区"},
            {"kcmc":"讨论","djc":7,"zc":"1-6(单),8-12(双)周","xingqi":7,"tmc":"师","croommc":"室"}
        ]"""
        assertEquals(setOf(
            JwLessonSlot("实验", "张", "A101（东校区）", 2, 1, 3), JwLessonSlot("实验", "张", "A101（东校区）", 2, 3, 3),
            JwLessonSlot("实验", "李", "A101（西校区）", 2, 2, 5), JwLessonSlot("实验", "李", "A101（西校区）", 2, 4, 5),
            JwLessonSlot("实验", "李", "A101（西校区）", 2, 4, 6),
        ) + listOf(1, 3, 5, 8, 10, 12).map { JwLessonSlot("讨论", "师", "室", 7, it, 7) }, jwLessonSlots(parse(source)))
    }

    @Test fun `单行周次节次与字段的各种写法`() {
        fun row(fields: String) = """{"rows":[{"kcmc":"课","tmc":"师","croommc":"室",$fields}]}"""
        fun c(day: Int, node: Int, first: Int, last: Int, type: Int = 0) = JwCourse("课", "室", "师", day, node, node, first, last, type)
        for ((label, source, expected) in listOf(
            Triple("djc 始终是一节", """[{"kcmc":"课","tmc":"师","croommc":"室","djc":13,"zc":"2","xingqi":1,"continuingSession":2}]""", listOf(c(1, 13, 2, 2))),
            Triple("新旧字段并存时新字段优先", row(""""xjc":"4","djc":9,"rqxl":609,"zcstr":"2,4","zc":"1-16周","xingqi":3"""), listOf(c(3, 4, 2, 4, 2))),
            Triple("缺 xjc 与星期时用 rqxl，周次可写区间", row(""""rqxl":"403","zcstr":"1-16""""), listOf(c(4, 3, 1, 16))),
            Triple("断开的周次拆段", row(""""xjc":1,"xingqi":1,"zcstr":"1,2,3,8,9""""), listOf(c(1, 1, 1, 3), c(1, 1, 8, 9))),
            Triple("实体只解码一次", """{"rows":[{"kcmc":"<a>A &amp; B</a>","xingqi":7,"xjc":3,"zcstr":"1","tmc":"张&nbsp;李","croommc":"A &lt; B"}]}""",
                listOf(JwCourse("A & B", "A < B", "张 李", 7, 3, 3, 1, 1))),
            Triple("缺星期的行跳过，不影响后一行", """{"rows":[{"kcmc":"无星期","zcstr":"1,2"},{"kcmc":"课","tmc":"师","croommc":"室","xjc":1,"xingqi":1,"zcstr":"1,2"}]}""", listOf(c(1, 1, 1, 2))),
        )) assertEquals(label, expected, parse(source))
    }

    @Test fun `显式坐标非法时整行拒绝且不由后备字段补救`() {
        val rows = listOf(
            // 旧式节号、周次、星期
            """"djc":0,"zc":"1周","xingqi":1""", """"djc":367,"zc":"1周","xingqi":1""", """"djc":"3-4","zc":"1周","xingqi":1""",
            """"djc":3,"zc":"1周","xingqi":0""", """"djc":3,"zc":"1周","xingqi":8""",
            """"djc":3,"zc":"1,garbage","xingqi":1""", """"djc":3,"zc":"3-1周","xingqi":1""", """"djc":3,"zc":"0-3周","xingqi":1""",
            """"djc":3,"zc":"1-367周","xingqi":1""", """"djc":3,"zc":[1,0],"xingqi":1""", """"djc":3,"zc":[1,"bad"],"xingqi":1""",
            """"djc":3,"zc":[],"xingqi":1""", """"djc":3,"zc":null,"xingqi":1""",
            // 新式节号与周次
            """"xingqi":1,"xjc":0,"zcstr":"1"""", """"xingqi":1,"xjc":1,"zcstr":"0-3"""", """"xingqi":1,"xjc":1,"zcstr":"3-1"""", """"xingqi":1,"xjc":1,"zcstr":"1,garbage"""",
            // 主字段损坏，后备字段完好
            """"xingqi":"bad","rqxl":103,"xjc":3,"zcstr":"1"""", """"xingqi":1,"xjc":"bad","djc":3,"rqxl":103,"zcstr":"1"""",
            """"xingqi":1,"djc":"bad","rqxl":103,"zc":"1"""", """"xingqi":1,"xjc":3,"zcstr":"bad","zc":"1"""",
        )
        for (row in rows) assertEquals(row, emptyList<JwCourse>(), parse("""{"rows":[{"kcmc":"坏安排",$row}]}"""))
        for (garbage in listOf("<html>404</html>", "")) assertEquals(garbage, emptyList<JwCourse>(), parse(garbage))
    }
}
