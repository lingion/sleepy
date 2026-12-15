package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class JwHhuTimetableParserTest {
    @Test
    fun hiddenFontsAreNotCourseNamesButVisibleFormattingIsRetained() {
        val base = checkNotNull(javaClass.getResourceAsStream("/jw/hhu/hhu_semester_grid_synthetic.html"))
            .bufferedReader().use { it.readText() }
        val widget = """<font style="color:red; DISPLAY : none ! important; margin:0"><br>示例操作</font>"""
        val withActions = base.replace("<font title=\"班级\">忽略项</font>", "<font title=\"班级\">忽略项</font>$widget")
        org.junit.Assert.assertNotEquals(base, withActions)
        val expected = JwHhuTimetableParser(base).generateCourseList()
        assertEquals(8, expected.size)
        val withFormatting = withActions.replace("<font>例课甲</font>", "<font><b>例课甲</b></font>")
        org.junit.Assert.assertNotEquals(withActions, withFormatting)
        assertEquals(expected, JwHhuTimetableParser(withFormatting).generateCourseList())
    }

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

    @Test fun roomChangeKeepsSkippedWeeksAndIgnoresDuplicateEntries() {
        fun slot(weeks: String, room: String) = """
            <font>例课丁</font>
            <font title="周次(节次)">${weeks}(周)[01-02]</font>
            <font title="教室">$room</font>
        """.trimIndent()
        val regular = slot("1-3,6", "A101")
        val moved = slot("4", "B202")
        val page = html.replaceFirst(
            "<th>第一大节</th><td></td>",
            """<th>第一大节</th><td><div class="kbcontent">$regular$moved$moved</div></td>"""
        )
        val parser = JwParserRegistry.parserFor(JwProtocol.TYPE_URP, page)
        val courses = parser.generateCourseList()
        assertEquals(courses, parser.generateCourseList())
        assertEquals(courses, JwParserRegistry.selectBest(page, JwProtocol.TYPE_QZ).first)
        val rooms = courses.filter { it.name == "例课丁" }
        assertEquals(3, rooms.size)
        assertEquals(
            listOf("A101", "A101", "A101", "B202", null, "A101"),
            (1..6).map { week -> rooms.singleOrNull { week in it.startWeek..it.endWeek }?.room }
        )
    }

    @Test fun recognizedMalformedPageDoesNotEmitAPartialSchedule() {
        assertEquals(emptyList<JwCourse>(), JwParserRegistry.selectBest(
            html.replace("[06-07]", "[xx]").replace("9-13(周)", "坏数据"), JwProtocol.TYPE_URP
        ).first)
    }
}
