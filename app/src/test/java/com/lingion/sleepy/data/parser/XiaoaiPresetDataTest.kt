package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小爱课程表 presetData 契约 — 按官方 H5 (umi.js) 验证器逐条锁死:
 *
 * - courseInfos[].weeks / sections 必须是 int 数组 (验证器 d(): Array.isArray,
 *   字符串 errCode 4 直接拒收; 预览渲染 sections.filter 亦要求数组)
 * - weeks 值域 [1,30] 过滤 · day [1,7] · name ≤50 字节
 * - timerRes: totalWeek [1,30] · startSemester 13 位字符串 · forenoon [1,10] ·
 *   afternoon/night [0,10] · 三段之和 === sections.length (P 验证器)
 * - 时段边界: startTime <13:00 上午 · <18:00 下午 · 其余晚间 (f 验证器)
 * - 深链: voiceassist://aiweb/?source=&flag=268468224&url=<enc>&presetData=<enc>
 */
class XiaoaiPresetDataTest {

    private fun table() = TimeTableEntity(
        id = 1, name = "TestUni", startDate = "2026-09-07",
        maxWeek = 18, nodesPerDay = 12,
        timeJson = DEFAULT_TIME_JSON,
    )

    private val DEFAULT_TIME_JSON = """
        [{"node":1,"start":"08:00","end":"08:45"},
         {"node":2,"start":"08:55","end":"09:40"},
         {"node":3,"start":"10:00","end":"10:45"},
         {"node":4,"start":"10:55","end":"11:40"},
         {"node":5,"start":"12:40","end":"13:25"},
         {"node":6,"start":"13:35","end":"14:20"},
         {"node":7,"start":"14:40","end":"15:25"},
         {"node":8,"start":"15:35","end":"16:20"},
         {"node":9,"start":"18:30","end":"19:15"},
         {"node":10,"start":"19:25","end":"20:10"}]
    """.trimIndent()

    private fun course(
        name: String = "高等数学",
        day: Int = 1,
        startNode: Int = 1,
        step: Int = 2,
        startWeek: Int = 1,
        endWeek: Int = 16,
        type: Int = 0,
    ) = CourseEntity(
        id = 0, groupId = "", tableId = 1,
        courseName = name, teacher = "张三", room = "A101",
        day = day, startNode = startNode, step = step,
        startWeek = startWeek, endWeek = endWeek, type = type,
        color = "#FF6750A4",
    )

    private fun parseImportData(presetData: String): JsonObject {
        val outer = Json.parseToJsonElement(presetData).jsonObject
        return Json.parseToJsonElement(outer["importData"]!!.jsonPrimitive.content).jsonObject
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.ints(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content.toInt() }

    private fun JsonObject.firstCourse() = getValue("parserRes").jsonObject.getValue("courseInfos").jsonArray[0].jsonObject

    @Test
    fun presetMatchesTheReceiverContract() {
        val data = parseImportData(
            XiaoaiPresetData.build(table(), listOf(course(startNode = 3, step = 3)), nowMillis = 1_700_000_000_000),
        )
        assertEquals(
            listOf("true", "0", "TestUni", "1700000000000"),
            listOf("isV2", "errorCode", "schoolName", "t").map { data.text(it) },
        )
        // 周次与节次必须是整数数组,字符串会被官方验证器拒收。
        assertEquals((1..16).toList(), data.firstCourse().ints("weeks"))
        assertEquals(listOf(3, 4, 5), data.firstCourse().ints("sections"))
        val timer = data.getValue("timerRes").jsonObject
        assertEquals(
            "2026-09-07 00:00 UTC+8;上午 5 节、下午 3 节、晚间 2 节",
            listOf("18", "1788710400000", "5", "3", "2"),
            listOf("totalWeek", "startSemester", "forenoon", "afternoon", "night").map { timer.text(it) },
        )
        val sections = timer.getValue("sections").jsonArray
        assertEquals("三段之和等于节数", 10, sections.size)
        assertEquals(
            listOf("1", "08:00", "08:45"),
            listOf("section", "startTime", "endTime").map { sections[0].jsonObject.text(it) },
        )
    }

    @Test
    fun weeksAndOwnTimesAreExpandedForTheReceiver() {
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), XiaoaiPresetData.expandWeeks(course(type = 1)))
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), XiaoaiPresetData.expandWeeks(course(type = 2)))
        // 自定义时间以真实钟点吸附节次,不看过期的 startNode;历史键形同样有效。
        val legacy = DEFAULT_TIME_JSON.replace("node", "nodeStart").replace("start", "startTime").replace("end", "endTime")
        fun sections(times: String, start: String, end: String) = parseImportData(
            XiaoaiPresetData.build(
                table().copy(timeJson = times), listOf(course().copy(ownTime = true, startTime = start, endTime = end)),
            ),
        ).firstCourse().ints("sections")
        assertEquals(listOf(10), sections(DEFAULT_TIME_JSON, "20:50", "22:00"))
        assertEquals(listOf(9, 10), sections(legacy, "18:30", "20:10"))
        assertEquals(0, XiaoaiPresetData.buildCourseInfos(emptyList(), DEFAULT_TIME_JSON).size)
    }

    @Test
    fun timerRowsAcceptStoredKeyShapesAndSplitSessionsAtThirteenAndEighteen() {
        assertEquals(
            listOf(Triple(1, "08:00", "08:45"), Triple(2, "08:50", "09:35")),
            XiaoaiPresetData.parseTimerSections(
                """[{"nodeStart":1,"startTime":"08:00","endTime":"08:45"},{"nodeStart":2,"startTime":"08:50","endTime":"09:35"}]""",
            ),
        )
        assertEquals(
            listOf(Triple(1, "08:00", "08:45")), XiaoaiPresetData.parseTimerSections("""[{"start":"08:00","end":"08:45"}]"""),
        )
        assertArrayEquals(
            intArrayOf(1, 1, 1),
            XiaoaiPresetData.inferSessionCounts(
                listOf(Triple(1, "12:59", "13:00"), Triple(2, "13:00", "13:45"), Triple(3, "18:00", "18:45")),
            ),
        )
    }

    @Test
    fun deepLinkCarriesTheWholePreset() {
        val presetData = XiaoaiPresetData.build(table(), listOf(course()))
        val link = XiaoaiPresetData.deepLink(presetData)
        assertTrue(link, link.startsWith("voiceassist://aiweb/?"))
        assertTrue(link, "flag=268468224" in link && "url=https%3A%2F%2Fi.ai.mi.com" in link)
        val encoded = Regex("presetData=([^&]+)").find(link)!!.groupValues[1]
        assertEquals(presetData, java.net.URLDecoder.decode(encoded, "UTF-8"))
    }

    /** 接收端会静默丢周、重编号或把学期挪到今天,所以这些输入必须在导出前拒绝。 */
    @Test
    fun inputsTheReceiverWouldSilentlyAlterAreRejected() {
        val rejected = mapOf(
            "31 周课表" to (table().copy(maxWeek = 31) to course()),
            "课程到第 31 周" to (table() to course(endWeek = 31)),
            "没有任何上课周" to (table() to course(startWeek = 2, endWeek = 2, type = 1)),
            "开学日期无效" to (table().copy(startDate = "bad-date") to course()),
        ) + mapOf(
            "节次重复" to """[{"node":1,"start":"08:00","end":"08:45"},{"node":1,"start":"09:00","end":"09:45"}]""",
            "不从第 1 节开始" to """[{"node":2,"start":"08:00","end":"08:45"}]""",
            "时间重叠" to """[{"node":1,"start":"08:00","end":"09:45"},{"node":2,"start":"09:00","end":"10:00"}]""",
            "上午没有节次" to """[{"node":1,"start":"13:00","end":"13:45"}]""",
            "钟点无效" to """[{"node":1,"start":"08:00","end":"28:45"}]""",
            "空行" to """[{"node":1,"start":"08:00","end":"08:45"},{}]""",
        ).mapValues { (_, times) -> table().copy(timeJson = times) to course(step = 1) }
        rejected.forEach { (name, input) ->
            assertThrows(name, IllegalArgumentException::class.java) { XiaoaiPresetData.build(input.first, listOf(input.second)) }
        }
    }

    // Reported schedule: 19 weeks, 13 declared periods, but only 12 clock rows.
    private val reportedTimes = """
        [{"node":1,"start":"08:30","end":"09:15"},
         {"node":2,"start":"09:20","end":"10:05"},
         {"node":3,"start":"10:25","end":"11:10"},
         {"node":4,"start":"11:15","end":"12:00"},
         {"node":5,"start":"13:50","end":"14:35"},
         {"node":6,"start":"14:40","end":"15:25"},
         {"node":7,"start":"15:30","end":"16:15"},
         {"node":8,"start":"16:30","end":"17:15"},
         {"node":9,"start":"17:20","end":"18:05"},
         {"node":10,"start":"18:30","end":"19:15"},
         {"node":11,"start":"19:20","end":"20:05"},
         {"node":12,"start":"20:10","end":"20:55"}]
    """.trimIndent()

    private fun reportedTable() = table().copy(
        startDate = "2026-08-31", maxWeek = 19, nodesPerDay = 13, timeJson = reportedTimes,
    )

    private fun reportedCourse() = course(
        name = "模拟电子技术实验", day = 2, startNode = 10, step = 4,
        startWeek = 13, endWeek = 16,
    )

    private val completeTimes = reportedTimes.dropLast(1) + """,{"node":13,"start":"21:00","end":"21:45"}]"""

    private fun bound(times: String) = PeriodTableEntity(name = "Bound", nodesPerDay = 13, timeJson = times)

    /** 绑定的作息表优先于课表自带作息,缺哪一节就报哪一节。 */
    @Test
    fun missingPeriodTimeNamesTheCourseAndPeriod() {
        fun missing(ownTimes: String, course: CourseEntity, bound: PeriodTableEntity? = null) =
            assertThrows(XiaoaiPresetData.MissingPeriodTimeException::class.java) {
                XiaoaiPresetData.build(reportedTable().copy(timeJson = ownTimes), listOf(course), bound)
            }.let { it.courseName to it.period }
        assertEquals("模拟电子技术实验" to 13, missing(reportedTimes, reportedCourse()))
        assertEquals("模拟电子技术实验" to 13, missing(completeTimes, reportedCourse(), bound(reportedTimes)))
        assertEquals("模拟电子技术实验" to 14, missing(reportedTimes, reportedCourse().copy(startNode = 14, step = 2)))
    }

    @Test
    fun completeOrUnusedThirteenthPeriodExports() {
        fun exported(ownTimes: String, course: CourseEntity, bound: PeriodTableEntity? = null) =
            parseImportData(XiaoaiPresetData.build(reportedTable().copy(timeJson = ownTimes), listOf(course), bound)).let {
                it.firstCourse().ints("sections") to it.getValue("timerRes").jsonObject.getValue("sections").jsonArray.size
            }
        val complete = listOf(10, 11, 12, 13) to 13
        assertEquals(complete, exported(completeTimes, reportedCourse()))
        assertEquals(complete, exported(reportedTimes, reportedCourse(), bound(completeTimes)))
        assertEquals("没有课用到第 13 节时不要求钟点", listOf(10, 11, 12) to 12, exported(reportedTimes, reportedCourse().copy(step = 3)))
    }
}
