package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import java.io.File

/** 一门课在某一周、某一天、某一节的一次上课。 */
internal data class JwLessonSlot(
    val name: String, val teacher: String, val room: String, val day: Int, val week: Int, val node: Int,
)

/** 把课程段展开成逐周逐节的集合；同一次上课出现两遍直接判失败。 */
internal fun jwLessonSlots(courses: List<JwCourse>, label: String = ""): Set<JwLessonSlot> {
    val slots = courses.flatMap { c ->
        (c.startWeek..c.endWeek).filter { c.type == 0 || it % 2 == c.type % 2 }.flatMap { week ->
            (c.startNode..c.endNode).map { JwLessonSlot(c.name, c.teacher, c.room, c.day, week, it) }
        }
    }
    assertEquals("$label 重复排课", slots.toSet().size, slots.size)
    return slots.toSet()
}

/** 真实样本整表对账用的一行：课名|教师|教室|星期|节次|周次|单双周。 */
internal fun jwRows(courses: List<JwCourse>): String = courses.joinToString("\n") {
    "${it.name}|${it.teacher}|${it.room}|${it.day}|${it.startNode}-${it.endNode}|${it.startWeek}-${it.endWeek}|${it.type}"
}

/** 指定协议解析、自动择优、导入入口三条路径必须给出同一份完整课程，且能原样存取草稿。 */
internal fun assertJwRoutes(type: String, source: String, expected: List<JwCourse>, label: String = source) {
    assertEquals(label, expected, JwParserRegistry.parserFor(type, source).generateCourseList())
    assertEquals(label, expected, JwParserRegistry.selectBest(source, type).first)
    assertEquals(label, expected, JwImportViewModel.parseHtmlStatic(source, type).first)
    val draft = JwImportDraftSnapshot(JwSchoolInfo("T", "协议回归", type = type), expected, emptyList())
    assertEquals(label, expected, JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft))!!.courses)
}

/** 路径相对 src/test/resources/jw。 */
internal fun jwResource(path: String): String = File("src/test/resources/jw/$path").readText()

internal fun jwFixture(path: String): String = jwResource("fixtures/$path")

/** 大样本整表对账：同课名、教师、教室合成一行，后面依次是“星期/节次/周次”，单双周附在末尾。 */
internal fun jwGroupedRows(courses: List<JwCourse>): String = courses.groupBy { "${it.name}|${it.teacher}|${it.room}" }.entries.joinToString("\n") { (key, rows) ->
    "$key|" + rows.joinToString(" ") { "${it.day}/${it.startNode}-${it.endNode}/${it.startWeek}-${it.endWeek}${listOf("", "单", "双")[it.type]}" }
}
