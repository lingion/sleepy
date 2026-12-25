package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** 导入草稿:进程被杀后要逐字段恢复;缺字段、越界或类型不对的草稿整份拒绝。 */
class JwImportDraftTest {

    private val school = JwSchoolInfo(
        sortKey = "H", name = "哈尔滨工程大学", url = "https://jw.example.edu.cn", type = "qz",
        status = JwSchoolInfo.STATUS_SUPPORTED, aliases = listOf("哈工程"), sortKeyFull = "haerbingongchengdaxue",
        enableFetch = true, catalogId = "school:hrbeu",
    )
    private val snapshot = JwImportDraftSnapshot(
        school = school,
        courses = listOf(
            JwCourse("高等数学", "教一101", "张老师", 1, 1, 2, 1, 16),
            JwCourse("实验课", "实验楼", "李老师", 3, 5, 5, 2, 8, 2, "19:15", "21:05", 2.5f, "分组"),
        ),
        periods = listOf(JwImportDraftPeriod(1, "08:00", "08:45"), JwImportDraftPeriod(2, "08:55", "09:40")),
        termStartDate = "2026-09-07",
        tableName = "教务导入 - 哈工程",
        smartConfigJson = """{"enabled":true,"morningStart":"08:00"}""",
        termWeekCount = 24,
    )

    private fun restore(json: Any) = JwImportDraftCodec.fromJson(json.toString())
    private fun roundTrip(draft: JwImportDraftSnapshot) = restore(JwImportDraftCodec.toJson(draft))
    private fun edited(base: JwImportDraftSnapshot = snapshot, edit: JSONObject.() -> Unit) =
        JSONObject(JwImportDraftCodec.toJson(base)).apply(edit)

    @Test
    fun `complete, minimal and login drafts restore every field`() {
        val minimal = snapshot.copy(school = JwSchoolInfo(sortKey = "X", name = "测试学校"),
            termStartDate = "", tableName = "", periods = emptyList())
        val login = snapshot.copy(courses = emptyList(), periods = emptyList(), phase = JwImportDraftPhase.WEBVIEW_LOGIN)
        for (draft in listOf(snapshot, minimal, login)) assertEquals(draft, roundTrip(draft))

        // 旧版草稿没有目录标识和别名,仍按原先的键识别学校。
        val legacy = restore(edited { getJSONObject("school").apply { remove("catalogId"); remove("aliases") } })!!.school
        assertEquals("H_哈尔滨工程大学" to emptyList<String>(), legacy.stableKey to legacy.aliases)
    }

    @Test
    fun `target timetable survives and older drafts stay new imports`() {
        assertEquals(7L, roundTrip(snapshot.copy(targetTableId = 7))!!.targetTableId)
        assertFalse(edited { }.has("targetTableId"))
        assertEquals(0L, restore(edited { })!!.targetTableId)
        assertEquals(0L, restore(edited { put("targetTableId", -3) })!!.targetTableId)
    }

    @Test
    fun `merged backups point drafts at the renumbered timetable`() {
        fun remapped(target: Long) = JwImportDraftCodec.remapTargetTable(
            JwImportDraftCodec.toJson(snapshot.copy(targetTableId = target)), mapOf(7L to 12L),
        )
        assertEquals(snapshot.copy(targetTableId = 12), restore(remapped(7)))
        assertEquals("备份里没有这张课表,改为新建", snapshot, restore(remapped(8)))
        assertEquals(snapshot, restore(remapped(0)))
        assertEquals("not-json", JwImportDraftCodec.remapTargetTable("not-json", mapOf(7L to 12L)))
    }

    @Test
    fun `semester text keeps unfinished input but never relaxes the numeric bound`() {
        for (text in listOf("367", "", "abc", "00024")) {
            val restored = restore(edited(snapshot.copy(termWeekCount = 0)) { put("termWeekText", text) })!!
            assertEquals(text, JSONObject(JwImportDraftCodec.toJson(restored)).opt("termWeekText"))
            assertEquals(snapshot.courses, restored.courses)
        }
        assertFalse(edited { }.has("termWeekText"))
        for (value in listOf(JSONObject.NULL, 367, true, JSONArray())) {
            assertNull("$value", restore(edited { put("termWeekText", value) }))
        }
        assertNull(restore(edited(snapshot.copy(termWeekCount = 367)) { put("termWeekText", "367") }))
    }

    @Test
    fun `half filled and reversed period rows stay recoverable`() {
        val unfinished = snapshot.copy(periods = listOf(
            JwImportDraftPeriod(1, "08:00", ""),
            JwImportDraftPeriod(2, "", "09:40"),
            JwImportDraftPeriod(3, "11:00", "10:00"),
            JwImportDraftPeriod(4, "", ""),
        ))
        assertEquals(unfinished, roundTrip(unfinished))
    }

    @Test
    fun `malformed drafts are rejected whole`() {
        fun course(edit: JSONObject.() -> Unit) = edited { getJSONArray("courses").getJSONObject(0).edit() }
        fun clock(start: String, end: String) = course { put("startTime", start).put("endTime", end) }
        for ((case, json) in mapOf(
            "不是 JSON" to "not-json",
            "未知版本" to edited { put("schemaVersion", 99) },
            "学校无名" to edited { getJSONObject("school").put("name", "") },
            "课程无名" to course { put("name", "") },
            "节次编号为零" to edited { getJSONArray("periods").getJSONObject(0).put("node", 0) },
            "小时越界" to clock("25:00", "26:00"),
            "分钟越界" to clock("09:70", "10:30"),
            "时间倒置" to clock("10:30", "09:30"),
            "缺少结束时间" to clock("09:30", ""),
        )) assertNull(case, restore(json))
    }

    @Test
    fun `restored login pages need confirmation unless the school is supported`() {
        val login = snapshot.copy(phase = JwImportDraftPhase.WEBVIEW_LOGIN)
        fun needsConfirmation(school: JwSchoolInfo) = roundTrip(login.copy(school = school))!!.requiresSchoolConfirmation
        for ((status, expected) in mapOf(
            JwSchoolInfo.STATUS_SUPPORTED to false,
            JwSchoolInfo.STATUS_GRAD_SUPPORTED to false,
            JwSchoolInfo.STATUS_UNVERIFIED to true,
            JwSchoolInfo.STATUS_GRAD_UNVERIFIED to true,
            JwSchoolInfo.STATUS_PENDING to true,
            "unknown_status" to true,
        )) assertEquals(status, expected, needsConfirmation(school.copy(status = status)))
        assertEquals("缺少入口", true, needsConfirmation(school.copy(url = "")))
        assertEquals("未知协议", true,
            needsConfirmation(school.copy(status = JwSchoolInfo.STATUS_UNVERIFIED, type = "unknown_protocol")))
        // 已经解析出课程的预览不会重新打开登录页。
        assertFalse(snapshot.copy(school = school.copy(status = JwSchoolInfo.STATUS_UNVERIFIED)).requiresSchoolConfirmation)

        // 未知状态降为待适配,协议的 JSON null 不能变成字符串。
        val future = restore(edited { getJSONObject("school").put("status", "future").put("type", JSONObject.NULL) })!!.school
        assertEquals(JwSchoolInfo.STATUS_PENDING, future.status)
        assertNull(future.type)
    }
}
