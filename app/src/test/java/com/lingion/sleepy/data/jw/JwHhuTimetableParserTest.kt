package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class JwHhuTimetableParserTest {
    private val html = checkNotNull(javaClass.getResource("/jw/hhu/hhu_semester_grid_synthetic.html")).readText()

    @Test fun existingSchoolUsesTheModernGridThroughBothImportEntrypoints() {
        val declared = JwParserRegistry.parserFor(JwProtocol.TYPE_URP, html).generateCourseList()
        assertEquals(8, declared.size)
        assertEquals(declared, JwParserRegistry.selectBest(html, JwProtocol.TYPE_URP).first)
        assertEquals(declared, JwParserRegistry.selectBest(html).first)
        assertEquals(declared, JwParserRegistry.parserFor(JwProtocol.TYPE_QZ, html).generateCourseList())
        assertFalse(declared.any { it.hasActualTime || it.note.isNotEmpty() })
        val moved = declared.filter { it.name == "例课甲" }
        assertEquals(listOf(Triple(2, 9, 13), Triple(4, 15, 15)), moved.map { Triple(it.day, it.startWeek, it.endWeek) })
        val disjoint = declared.filter { it.name == "例课乙" }
        assertEquals(setOf(3, 5), disjoint.map { it.startNode }.toSet())
        assertEquals(setOf(1 to 4, 6 to 6), disjoint.map { it.startWeek to it.endWeek }.toSet())
        assertEquals(setOf(1, 2), declared.filter { it.name == "例课丙" }.map { it.type }.toSet())
        assertEquals("示例楼 C区", declared.first { it.name == "例课丙" }.room)
    }

    @Test fun recognizedMalformedPageDoesNotEmitAPartialSchedule() {
        assertEquals(emptyList<JwCourse>(), JwParserRegistry.selectBest(
            html.replace("[06-07]", "[xx]").replace("9-13(周)", "坏数据"), JwProtocol.TYPE_URP
        ).first)
    }
}
