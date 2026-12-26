package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class JwBannerParserTest {

    @Test fun parsesRegisteredCoursesSplitsMultiDayAndComputesRelativeWeeks() {
        val courses = JwParserRegistry.parserFor(JwProtocol.TYPE_BANNER, FIXTURE).generateCourseList()
        assertEquals(
            listOf(
                // A: MWF -> 一条拆成三天, Sep 04 (周一) 起算为内部第 1 周, Dec 08 为第 14 周
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 1, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 3, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 5, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                // B: 10 格课程表 (含候补字段但本人非候补), TR -> 两天, pm 时间正确转 24 小时制
                JwCourse("Calculus II", "Leacock 132", "Lee, Anna", 2, 1, 2, 1, 7,
                    startTime = "13:05", endTime = "14:25", credit = 4f, note = "Lecture"),
                JwCourse("Calculus II", "Leacock 132", "Lee, Anna", 4, 1, 2, 1, 7,
                    startTime = "13:05", endTime = "14:25", credit = 4f, note = "Lecture"),
            ),
            courses,
        )
    }

    @Test fun confidenceAndMatchedFeaturesRequireBothBannerAnchorTables() {
        val parser = JwBannerParser(FIXTURE)
        assertEquals(90, parser.confidence())
        assertEquals(listOf("banner:course-detail-table", "banner:meeting-times-table"), parser.matchedFeatures())

        val onlyCourseTable = """<table summary="This layout table is used to present the schedule course detail"><caption>X. - Y 1 - 1</caption><tr><td>1</td></tr></table>"""
        assertEquals(55, JwBannerParser(onlyCourseTable).confidence())
        assertTrue(JwBannerParser(onlyCourseTable).generateCourseList().isEmpty())

        assertEquals(0, JwBannerParser("<html><body>not banner at all</body></html>").confidence())
    }

    private fun detail(name: String, status: String = "**Registered**") = """
        <table summary="schedule course detail"><caption>$name - TEST 100 - 001</caption>
        <tr><td>202309</td><td>12345</td><td>$status</td><td>Smith</td>
        <td>Standard</td><td>3.000</td><td>Undergraduate</td><td>Campus</td></tr></table>
    """

    private fun meetings(rows: String) = "<table summary=\"scheduled meeting times\">$rows</table>"

    private val lecture = """<tr><td>10:00 am - 10:50 am</td><td>MWF</td><td>Hall</td>
        <td>Sep 06, 2023 - Sep 12, 2023</td><td>Lecture</td><td></td></tr>"""

    @Test fun missingScheduleDoesNotStealNextCoursesRows() {
        val lab = lecture.replace("MWF", "T").replace("Hall", "Lab")
        val html = detail("Missing") + detail("Science") + meetings(lecture + lab)
        val courses = JwBannerParser(html).generateCourseList()
        assertEquals(listOf("Science"), courses.map { it.name }.distinct())
        assertEquals(listOf("Hall", "Hall", "Hall", "Lab"), courses.map { it.room })
        assertTrue(courses.all { it.teacher == "Smith" })
    }

    @Test fun clipsEachWeekdayToTheInclusiveDateRange() {
        val courses = JwBannerParser(detail("Science") + meetings(lecture)).generateCourseList()
        assertEquals(listOf(Triple(1, 2, 2), Triple(3, 1, 1), Triple(5, 1, 1)),
            courses.map { Triple(it.day, it.startWeek, it.endWeek) })
    }

    @Test fun parsesSaintMarysTypeColumnAndDayFirstDates() {
        val row = """<tr><td>Class</td><td>4:00 pm - 5:15 pm</td><td>TR</td>
            <td>Loyola Academic 273</td><td>03-SEP-2014 - 18-DEC-2014</td>
            <td>Lecture</td><td>Corrigan (P)</td></tr>"""
        val parser = JwBannerParser(detail("Business") + meetings(row))
        assertEquals("2014-09-01", JwSourceCalendar.resolveStartDate(detail("Business") + meetings(row),
            JwProtocol.TYPE_BANNER, "2020-01-01"))
        val courses = parser.generateCourseList()
        val tuesday = JwCourse("Business", "Loyola Academic 273", "Corrigan", 2, 1, 2, 2, 16,
            startTime = "16:00", endTime = "17:15", credit = 3f, note = "Lecture")
        assertEquals(listOf(tuesday, tuesday.copy(day = 4, startWeek = 1)), courses)
    }

    @Test fun limitsBothSingleRowsAndTheCombinedScheduleTo366Weeks() {
        val monday = LocalDate.of(2023, 9, 4)
        val format = DateTimeFormatter.ofPattern("MMM dd, uuuu", Locale.ENGLISH)
        val lastSunday = monday.plusWeeks(366).minusDays(1).format(format)
        val tooLate = monday.plusWeeks(366).format(format)
        fun row(start: String, end: String) = lecture.replace("MWF", "M")
            .replace("Sep 06, 2023 - Sep 12, 2023", "$start - $end")
        val valid = row("Sep 04, 2023", lastSunday)
        val invalid = row("Sep 04, 2023", tooLate)
        val html = detail("Science") + meetings(valid + invalid)
        assertEquals(366, JwBannerParser(html).generateCourseList().single().endWeek)
        assertEquals("2023-09-04", JwSourceCalendar.resolveStartDate(html, JwProtocol.TYPE_BANNER, ""))
        for (rows in listOf(invalid, valid + row(tooLate, tooLate))) {
            val rejected = detail("Science") + meetings(rows)
            assertTrue(JwBannerParser(rejected).generateCourseList().isEmpty())
            assertEquals("", JwSourceCalendar.resolveStartDate(rejected, JwProtocol.TYPE_BANNER, ""))
        }
    }

    @Test fun readsEveryRowAndResetsTheCourseAtAnInactiveDetail() {
        val lab = lecture.replace("MWF", "T").replace("Hall", "Lab")
        val html = detail("Science", "Web Registered on Aug 01, 2023") + meetings(lecture + lab) +
            detail("Inactive", "Pending") + meetings(lab.replace("Lab", "Other"))
        val courses = JwBannerParser(html).generateCourseList()
        assertEquals(listOf("Hall", "Hall", "Hall", "Lab"), courses.map { it.room })
        assertEquals(listOf(1, 3, 5, 2), courses.map { it.day })
    }

    @Test fun excludesUnregisteredAndUnscheduledRowsBeforeChoosingWeekOne() {
        for (status in listOf("Pending", "Not Registered", "Waitlisted", "Dropped", "")) {
            assertTrue(status, JwBannerParser(detail("Pending", status) + meetings(lecture)).generateCourseList().isEmpty())
        }
        val early = lecture.replace("Sep 06", "Aug 01")
        val rows = early.replace("MWF", "TBA") + early.replace("10:00 am - 10:50 am", "TBA") +
            early.replace("10:00 am", "13:00 am") + early.replace("10:00 am", "11:00 am") +
            early.replace("Aug 01", "Feb 30") + lecture.replace("Sep 12", "Sep 06")
        val course = JwBannerParser(detail("Science") + meetings(rows)).generateCourseList().single()
        assertEquals(3, course.day)
        assertEquals(1, course.startWeek)
        assertTrue(course.hasActualTime)
    }

    companion object {
        private val FIXTURE = """
            <html><body>
            <table summary="This layout table is used to present the schedule course detail">
              <caption>Introduction to Programming. - COMP 202 - 001</caption>
              <tr><td>202309</td><td>12345</td><td>**Registered** on Aug 15, 2023</td><td>Smith, John</td>
                  <td>Standard Letter-Graded</td><td>3.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>10:00 am - 10:50 am</td><td>MWF</td><td>Burnside Hall 1B39</td>
                  <td>Sep 04, 2023 - Dec 08, 2023</td><td>Lecture</td><td>Smith, John</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Calculus II. - MATH 141 - 002</caption>
              <tr><td>202309</td><td>23456</td><td>**Registered** on Aug 10, 2023</td><td></td><td></td>
                  <td>Lee, Anna</td><td>Standard Letter-Graded</td><td>4.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>1:05 pm - 2:25 pm</td><td>TR</td><td>Leacock 132</td>
                  <td>Sep 05, 2023 - Oct 19, 2023</td><td>Lecture</td><td>Lee, Anna</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Organic Chemistry. - CHEM 212 - 001</caption>
              <tr><td>202309</td><td>34567</td><td>Waitlisted on Aug 20, 2023</td><td>Nguyen, T.</td>
                  <td>Standard Letter-Graded</td><td>4.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>09:35 am - 10:55 am</td><td>TR</td><td>Otto Maass 10</td>
                  <td>Sep 05, 2023 - Dec 07, 2023</td><td>Lecture</td><td>Nguyen, T.</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Independent Study. - HIST 480 - 001</caption>
              <tr><td>202309</td><td>45678</td><td>**Registered** on Aug 18, 2023</td><td>Patel, R.</td>
                  <td>Satisfactory/Unsatisfactory</td><td>1.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>TBA</td><td>F</td><td>TBA</td>
                  <td>Sep 11, 2023 - Dec 01, 2023</td><td>Independent Study</td><td>Patel, R.</td></tr>
            </table>
            </body></html>
        """.trimIndent()
    }
}
