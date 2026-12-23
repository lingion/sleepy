package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

/** 单次上课。用来比较排课含义，而不受解析器如何拆分周段的影响。 */
internal data class JwOccurrence(
    val name: String, val room: String, val teacher: String, val week: Int, val day: Int, val node: Int,
    val credit: Float, val note: String, val start: String, val end: String,
)

/** 展开为逐周逐节的上课，排好序；同一次课重复出现时会保留重复项。 */
internal fun List<JwCourse>.occurrences(): List<JwOccurrence> = flatMap { c ->
    (c.startWeek..c.endWeek).filter { c.type == 0 || it % 2 == c.type % 2 }.flatMap { week ->
        (c.startNode..c.endNode).map { JwOccurrence(c.name, c.room, c.teacher, week, c.day, it, c.credit, c.note, c.startTime, c.endTime) }
    }
}.sortedBy(JwOccurrence::toString)

/** 期望值：一门课在给定各周、各节的全部上课。 */
internal fun meetings(
    name: String, room: String, teacher: String, weeks: Iterable<Int>, day: Int, nodes: Iterable<Int>,
    credit: Float = 0f, note: String = "", start: String = "", end: String = "",
): List<JwOccurrence> = weeks.flatMap { week -> nodes.map { JwOccurrence(name, room, teacher, week, day, it, credit, note, start, end) } }
    .sortedBy(JwOccurrence::toString)

internal fun expect(vararg courses: List<JwOccurrence>) = courses.toList().flatten().sortedBy(JwOccurrence::toString)

/**
 * 只能由学校条目声明的协议：解析器、协议选择和导入三条入口的上课必须一致，且不参与自动识别，
 * 课程经草稿保存后不变。返回解析器原始结果。
 */
internal fun assertDeclaredOnly(type: String, source: String, vararg expected: List<JwOccurrence>): List<JwCourse> {
    val want = expect(*expected)
    val rows = JwParserRegistry.parserFor(type, source).generateCourseList()
    assertEquals(want, rows.occurrences())
    assertEquals(want, JwParserRegistry.selectBest(source, type).first.occurrences())
    assertEquals(want, JwImportViewModel.parseHtmlStatic(source, type).first.occurrences())
    assertFalse(type, JwParserRegistry.allCandidates(source).any { it.first == type })
    val draft = JwImportDraftSnapshot(JwSchoolInfo("T", "草稿", type = type), rows, emptyList())
    assertEquals(draft, JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft)))
    return rows
}
