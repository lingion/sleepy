package com.lingion.sleepy.data.jw

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.migration.MigrationDatabaseCodec
import com.lingion.sleepy.data.parser.ScheduleExporter
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.data.parser.SleepyNativeExporter
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拾光来源信息经草稿、备份与导出后逐字保留，不补默认值；数据为合成。 */
class JwSgMetadataPersistenceTest {
    private val metadata = """{"schemaVersion":1,"adapter":{"schoolId":"UJS","adapterId":"UJS_02","name":"研究生","category":"研究生","importUrl":"https://example.edu.cn/yjs"},"config":{"semesterStartDate":null,"semesterTotalWeeks":24,"defaultClassDuration":50,"defaultBreakDuration":0,"firstDayOfWeek":7}}"""
    private val oldDraft = JwImportDraftSnapshot(JwSchoolInfo("U", "旧课表"), emptyList(), emptyList())
    private fun parse(text: String) = ScheduleParser.parse(text, 0L, "#FF6750A4").getOrThrow()

    @Test fun `草稿与备份保留所选入口和包括显式空值在内的每项配置`() {
        val draft = JSONObject(JwImportDraftCodec.toJson(oldDraft)).put("importSourceJson", metadata).put("selectedSgAdapterId", "UJS_02")
        val saved = JSONObject(JwImportDraftCodec.toJson(JwImportDraftCodec.fromJson(draft.toString())!!))
        assertEquals("UJS_02", saved.getString("selectedSgAdapterId"))
        val config = JSONObject(saved.getString("importSourceJson")).getJSONObject("config")
        assertTrue(config.has("semesterStartDate") && config.isNull("semesterStartDate"))
        assertEquals(listOf(24, 50, 0, 7), listOf("semesterTotalWeeks", "defaultClassDuration", "defaultBreakDuration", "firstDayOfWeek").map(config::getInt))
        assertEquals("没有来源字段的旧草稿仍可读", oldDraft, JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(oldDraft)))

        val backup = JSONObject().put("timeTables", JSONArray().put(JSONObject().put("id", 5).put("name", "回归课表").put("startDate", "2026-09-07")
            .put("timeJson", "[]").put("createdAt", 1).put("importSourceJson", metadata)))
        val decoded = MigrationDatabaseCodec.decode(backup.toString())
        val copied = MigrationDatabaseCodec.run { decoded.timeTables.single().toEntity().copy(name = "副本").toRow() }
        val table = JSONObject(MigrationDatabaseCodec.encode(decoded.copy(timeTables = listOf(copied)))).getJSONArray("timeTables").getJSONObject(0)
        assertEquals(listOf("副本", metadata), listOf(table.getString("name"), table.getString("importSourceJson")))
    }

    @Test fun `采集时只留入口与配置，不留课程原文`() {
        val capture = JSONObject(metadata).put("sleepySgAsset", true).put("coursesJson", "private courses").toString()
        val saved = JSONObject(JwSgSourceMetadata.capture(capture, JwProtocol.TYPE_SG_ASSET))
        assertFalse(saved.has("coursesJson") || saved.has("sleepySgAsset"))
        assertEquals("UJS_02", saved.getJSONObject("adapter").getString("adapterId"))
        assertTrue(saved.getJSONObject("config").isNull("semesterStartDate"))
        assertFalse("没给的字段不补", JSONObject(JwSgSourceMetadata.capture("""{"sleepySgAsset":true,"config":{}}""", JwProtocol.TYPE_SG_ASSET)).getJSONObject("config").has("semesterStartDate"))
        assertEquals("", JwSgSourceMetadata.capture(capture, "other"))
    }

    @Test fun `无效配置在草稿入口拒绝`() {
        val base = JSONObject(JwImportDraftCodec.toJson(oldDraft))
        for (config in listOf("[]", """{"firstDayOfWeek":8}""", """{"semesterStartDate":"2026-02-30"}""", """{"defaultClassDuration":0}""", """{"defaultBreakDuration":null}""", """{"semesterTotalWeeks":"24"}""")) {
            val source = """{"schemaVersion":1,"config":$config}"""
            assertNull(config, JwSgSourceMetadata.read(source))
            assertNull(config, JwImportDraftCodec.fromJson(base.put("importSourceJson", source).toString()))
        }
    }

    @Test fun `四种导出逐字保留来源文本，来源被改动时完整性校验能发现`() {
        val source = JSONObject(metadata).apply {
            getJSONObject("adapter").put("name", "研究生|入口\n二 Ａ１－～　𠮷").put("importUrl", "https://example.edu.cn/Ａ１?name=～")
        }.toString()
        val table = TimeTableEntity(name = "回归", startDate = "2026-09-07", importSourceJson = source)
        val course = CourseEntity(groupId = "regression", tableId = 0, courseName = "离散数学", teacher = "甲", room = "A",
            day = 3, startNode = 1, step = 2, startWeek = 1, endWeek = 4, color = "#FF6750A4")
        val native = SleepyNativeExporter.exportFile(table.name, table.startDate, 24, 12, table.timeJson, listOf(course), importSourceJson = source)
        for (text in listOf(native, SleepyNativeExporter.exportShareText(table.name, table.startDate, 24, 12, table.timeJson, listOf(course), importSourceJson = source),
            ScheduleExporter.exportWakeUpJson(table, listOf(course)), ScheduleExporter.exportWakeUpShareText(table, listOf(course)))) {
            val result = parse(text)
            assertEquals(source, result.importSourceJson)
            assertEquals("离散数学", result.courses.single().courseName)
            assertTrue(result.warnings.toString(), result.warnings.none { "完整性校验" in it })
        }
        val modified = native.replace("Ａ１－", "A1－")
        assertNotEquals(native, modified)
        assertTrue(parse(modified).warnings.any { "完整性校验" in it })
    }
}
