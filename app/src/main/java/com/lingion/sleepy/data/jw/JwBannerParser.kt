package com.lingion.sleepy.data.jw

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters.nextOrSame
import java.time.temporal.TemporalAdjusters.previousOrSame
import java.util.Locale

internal class JwBannerParser(source: String) : JwParser(source) {

    private val document by lazy { Jsoup.parse(source) }

    override fun confidence(): Int {
        val hasCourse = document.select(COURSE_DETAIL_SELECTOR).isNotEmpty()
        val hasMeeting = document.select(MEETING_TIMES_SELECTOR).isNotEmpty()
        return when {
            hasCourse && hasMeeting -> 90
            hasCourse || hasMeeting -> 55
            else -> 0
        }
    }

    override fun matchedFeatures(): List<String> = buildList {
        if (document.select(COURSE_DETAIL_SELECTOR).isNotEmpty()) add("banner:course-detail-table")
        if (document.select(MEETING_TIMES_SELECTOR).isNotEmpty()) add("banner:meeting-times-table")
    }

    private val meetings by lazy { readMeetings() }
    private val referenceMonday by lazy {
        meetings.minOfOrNull { it.rangeStart }?.with(previousOrSame(DayOfWeek.MONDAY))
            ?.takeIf { monday -> meetings.all { it.rangeEnd < monday.plusWeeks(MAX_WEEKS) } }
    }
    val termStartDate: String get() = referenceMonday?.toString().orEmpty()

    override fun generateCourseList(): List<JwCourse> {
        val monday = referenceMonday ?: return emptyList()
        return meetings.map { meeting ->
            JwCourse(
                name = meeting.course.title,
                room = meeting.location,
                teacher = meeting.teacher,
                day = meeting.first.dayOfWeek.value,
                startNode = 1,
                endNode = 2,
                startWeek = ChronoUnit.WEEKS.between(monday, meeting.first).toInt() + 1,
                endWeek = ChronoUnit.WEEKS.between(monday, meeting.last).toInt() + 1,
                startTime = meeting.startTime,
                endTime = meeting.endTime,
                credit = meeting.course.credits,
                note = meeting.meetingType,
            )
        }.distinct()
    }

    private fun readMeetings(): List<Meeting> = buildList {
        var current: CourseDetail? = null
        for (table in document.select("$COURSE_DETAIL_SELECTOR, $MEETING_TIMES_SELECTOR")) {
            if (table.`is`(COURSE_DETAIL_SELECTOR)) {
                current = parseDetail(table)
                continue
            }
            val course = current ?: continue
            for (row in table.select("tr")) {
                if (row.closest("table") != table) continue
                val cells = row.children().filter { it.normalName() == "td" }.map { it.text() }
                addAll(parseRow(course, cells))
            }
        }
    }

    private fun parseDetail(table: Element): CourseDetail? {
        val title = table.selectFirst("caption")?.text()?.substringBefore(" - ")
            ?.trim()?.removeSuffix(".")?.trim().orEmpty()
        if (title.isEmpty()) return null
        val cells = table.select("td").filter { it.closest("table") == table }
        if (cells.size != 8 && cells.size != 10) return null
        val status = cells[2].text().substringBefore(" on ").trim('*', ' ')
        if (!status.equals("Registered", ignoreCase = true) &&
            !status.equals("Web Registered", ignoreCase = true)) return null
        return CourseDetail(title, cells[cells.size - 5].text(), cells[cells.size - 3].text().toFloatOrNull() ?: 0f)
    }

    private fun parseRow(course: CourseDetail, cells: List<String>): List<Meeting> {
        if (cells.size !in 6..7) return emptyList()
        val offset = cells.size - 6
        val times = cells[offset].split('-')
        if (times.size != 2) return emptyList()
        val startTime = parseClock(times[0]) ?: return emptyList()
        val endTime = parseClock(times[1]) ?: return emptyList()
        if (!JwCourse.isValidTimeRange(startTime, endTime)) return emptyList()
        val days = cells[offset + 1].uppercase().filterNot { it.isWhitespace() }
        if (days.any { it !in WEEKDAYS }) return emptyList()
        val dates = cells[offset + 3].split(" - ")
        if (dates.size != 2) return emptyList()
        val start = parseDate(dates[0]) ?: return emptyList()
        val end = parseDate(dates[1]) ?: return emptyList()
        if (end < start || end >= start.with(previousOrSame(DayOfWeek.MONDAY)).plusWeeks(MAX_WEEKS)) {
            return emptyList()
        }
        val teacher = cells[offset + 5].ifBlank { course.teacher }.replace("(P)", "").trim()
        return days.mapNotNull { code ->
            val day = DayOfWeek.of(WEEKDAYS.indexOf(code) + 1)
            val first = start.with(nextOrSame(day))
            if (first > end) return@mapNotNull null
            Meeting(course, start, end, first, end.with(previousOrSame(day)), startTime, endTime,
                cells[offset + 2], cells[offset + 4], teacher)
        }
    }

    private fun parseDate(text: String): LocalDate? {
        val format = if ('-' in text) DAY_FIRST else MONTH_FIRST
        return runCatching { LocalDate.parse(text.trim(), format) }.getOrNull()?.takeIf { it.year in 1..9999 }
    }

    private fun parseClock(raw: String): String? {
        val match = CLOCK_PATTERN.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        if (hour !in 1..12) return null
        val hour24 = hour % 12 + if (match.groupValues[3].equals("pm", ignoreCase = true)) 12 else 0
        return "${hour24.toString().padStart(2, '0')}:${match.groupValues[2]}"
    }

    private data class CourseDetail(val title: String, val teacher: String, val credits: Float)

    private data class Meeting(
        val course: CourseDetail,
        val rangeStart: LocalDate,
        val rangeEnd: LocalDate,
        val first: LocalDate,
        val last: LocalDate,
        val startTime: String,
        val endTime: String,
        val location: String,
        val meetingType: String,
        val teacher: String,
    )

    companion object {
        private const val MAX_WEEKS = 366L
        private const val COURSE_DETAIL_SELECTOR = "table[summary*=\"schedule course detail\"]"
        private const val MEETING_TIMES_SELECTOR = "table[summary*=\"scheduled meeting times\"]"
        private const val WEEKDAYS = "MTWRFSU"
        private val CLOCK_PATTERN = Regex("""(?i)(\d{1,2}):([0-5]\d)\s*(am|pm)""")
        private val MONTH_FIRST = dateFormat("MMM d, uuuu")
        private val DAY_FIRST = dateFormat("d-MMM-uuuu")

        private fun dateFormat(pattern: String) = DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT)
    }
}
