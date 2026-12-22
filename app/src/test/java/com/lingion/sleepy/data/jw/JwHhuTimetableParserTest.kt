package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class JwHhuTimetableParserTest {
    private val hhu = JwSchoolInfo("H", "河海大学", type = JwProtocol.TYPE_URP, catalogId = "H_河海大学")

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
        val declared = JwParserRegistry.parserFor(JwProtocol.TYPE_URP, html, hhu).generateCourseList()
        assertEquals(8, declared.size)
        assertEquals(declared, JwParserRegistry.selectBest(html, JwProtocol.TYPE_URP, hhu).first)
        assertEquals(declared, JwParserRegistry.selectBest(html, school = hhu).first)
        assertEquals(declared, JwParserRegistry.parserFor(JwProtocol.TYPE_QZ, html, hhu).generateCourseList())
        assertFalse(declared.any { it.hasActualTime || it.note.isNotEmpty() })
        val moved = declared.filter { it.name == "例课甲" }
        assertEquals(listOf(Triple(2, 9, 13), Triple(4, 15, 15)), moved.map { Triple(it.day, it.startWeek, it.endWeek) })
        val disjoint = declared.filter { it.name == "例课乙" }
        assertEquals(setOf(3, 5), disjoint.map { it.startNode }.toSet())
        assertEquals(setOf(1 to 4, 6 to 6), disjoint.map { it.startWeek to it.endWeek }.toSet())
        assertEquals(setOf(1, 2), declared.filter { it.name == "例课丙" }.map { it.type }.toSet())
        assertEquals("示例楼 C区", declared.first { it.name == "例课丙" }.room)
    }

    @Test fun sameGridLeavesOtherAndUnknownSchoolsOnTheirOriginalParsers() {
        val other = JwSchoolInfo("X", "示例大学", catalogId = "X_示例大学")
        for (source in listOf(other, null)) {
            for (type in listOf(JwProtocol.TYPE_QZ, JwProtocol.TYPE_URP)) {
                val original = JwParserRegistry.parserFor(type, "<html></html>")
                assertEquals(original.javaClass, JwParserRegistry.parserFor(type, html, source).javaClass)
                assertFalse(JwParserRegistry.selectBest(html, type, source).second.any { it.parserName == "JwHhuTimetableParser" })
            }
            assertFalse(JwParserRegistry.selectBest(html, school = source).second.any { it.parserName == "JwHhuTimetableParser" })
        }
    }

    @Test fun nanningCaptureKeepsItsQzCourses() {
        val page = checkNotNull(javaClass.getResource("/jw/qz/nnnu_timetable.html")).readText()
        val nanning = JwSchoolInfo("N", "南宁师范大学", type = JwProtocol.TYPE_QZ, catalogId = "N_南宁师范大学")
        val expected = JwQzParser(page).generateCourseList()
        assertFalse(expected.isEmpty())
        assertEquals(expected, JwImportViewModel.parseHtmlStatic(page, JwProtocol.TYPE_QZ, nanning).first)
    }

    @Test fun customEntryNeedsAnExactOfficialHost() {
        fun custom(url: String) = JwSchoolInfo("", "自定义教务", url, type = JwProtocol.TYPE_QZ)
        for (url in listOf("https://jwxt.hhu.edu.cn/jsxsd/", "https://webvpn.hhu.edu.cn/")) {
            val courses = JwImportViewModel.parseHtmlStatic(html, JwProtocol.TYPE_QZ, custom(url)).first
            assertEquals(8, courses.size)
        }
        for (url in listOf("https://example.edu.cn/jwxt.hhu.edu.cn", "https://jwxt.hhu.edu.cn.example.org/",
            "https://jwxt.hhu.edu.cn@example.org/", "https://example.org/?school=河海大学")) {
            assertFalse(JwParserRegistry.parserFor(JwProtocol.TYPE_QZ, html, custom(url)) is JwHhuTimetableParser)
        }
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
        val parser = JwParserRegistry.parserFor(JwProtocol.TYPE_URP, page, hhu)
        val courses = parser.generateCourseList()
        assertEquals(courses, parser.generateCourseList())
        assertEquals(courses, JwParserRegistry.selectBest(page, JwProtocol.TYPE_QZ, hhu).first)
        val rooms = courses.filter { it.name == "例课丁" }
        assertEquals(3, rooms.size)
        assertEquals(
            listOf("A101", "A101", "A101", "B202", null, "A101"),
            (1..6).map { week -> rooms.singleOrNull { week in it.startWeek..it.endWeek }?.room }
        )
    }

    private fun crossBandGrid(vararg bands: String): String {
        val entry = """<div class="kbcontent"><font>跨节示例</font><font title="周次(节次)">1-10(周)[6-7-8节]</font></div>"""
        return bands.fold(html) { page, band ->
            val cell = "<th>$band</th><td></td>"
            check(cell in page)
            page.replace(cell, "<th>$band</th><td>$entry</td>")
        }
    }

    @Test fun crossBandCourseUsesItsDisplayedPeriodRange() {
        val page = crossBandGrid("第三大节")
        val courses = JwImportViewModel.parseHtmlStatic(page, JwProtocol.TYPE_URP, hhu).first
        val crossBand = JwCourse("跨节示例", day = 1, startNode = 6, endNode = 8, startWeek = 1, endWeek = 10)
        assertEquals(9, courses.size)
        assertEquals(crossBand, courses.single { it.name == "跨节示例" })
    }

    @Test fun sameCrossBandCourseInBothRowsIsImportedOnce() {
        fun parse(vararg bands: String) =
            JwImportViewModel.parseHtmlStatic(crossBandGrid(*bands), JwProtocol.TYPE_URP, hhu).first
        val expected = parse("第三大节")
        assertEquals(1, expected.count { it.name == "跨节示例" })
        assertEquals(expected, parse("第三大节", "第四大节"))
    }

    @Test fun periodsOutsideTheSchoolDayStillInvalidateTheGrid() {
        for (range in listOf("[0-1节]", "[12-13节]")) {
            val page = crossBandGrid("第三大节").replace("[6-7-8节]", range)
            assertEquals(emptyList<JwCourse>(), JwHhuTimetableParser(page).generateCourseList())
        }
    }

    @Test fun recognizedMalformedPageDoesNotEmitAPartialSchedule() {
        assertEquals(emptyList<JwCourse>(), JwParserRegistry.selectBest(
            html.replace("[06-07]", "[xx]").replace("9-13(周)", "坏数据"), JwProtocol.TYPE_URP, hhu
        ).first)
    }
}
