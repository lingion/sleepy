package com.lingion.sleepy.data.jw

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** Hohai's displayed undergraduate semester grid. No endpoint requests or account data. */
internal class JwHhuTimetableParser(source: String) : JwParser(source) {
    private val rows by lazy { hhuRows(source) }

    fun matches(): Boolean = rows != null
    override fun confidence() = if (matches()) 100 else 0
    override fun matchedFeatures() = if (matches()) listOf("HHU semester selector", "five timetable bands") else emptyList()

    override fun generateCourseList(): List<JwCourse> {
        val result = linkedSetOf<JwCourse>()
        val bands = rows ?: return emptyList()
        for ((bandIndex, row) in bands.withIndex()) {
            for ((dayIndex, cell) in row.drop(1).withIndex()) {
                for (content in cell.children()) {
                    if (content.tagName() != "div" || !content.hasClass("kbcontent")) continue
                    val data = parseCell(content, dayIndex + 1, sectionBands[bandIndex]) ?: return emptyList()
                    result += data
                }
            }
        }
        return result.toList()
    }

    private fun parseCell(content: Element, day: Int, band: IntRange): List<JwCourse>? {
        val courses = mutableListOf<JwCourse>()
        var name = ""
        var room = ""
        var building = ""
        var teacher = ""
        var time = ""

        fun finish(): Boolean {
            if (name.isBlank()) return time.isEmpty()
            val match = timePattern.matchEntire(time.replace('（', '(').replace('）', ')')) ?: return false
            val rawWeeks = match.groupValues[1].replace(Regex("""\(周\)"""), "周")
            val weekRanges = schoolWeekRanges(rawWeeks, trailingParityAppliesToAll = true)
            if (weekRanges.isEmpty()) return false
            val rawNodes = match.groupValues[2].split(Regex("[-,，、\\s]+"))
            val nodes = rawNodes.map { it.toIntOrNull() ?: return false }
            if (nodes.any { it !in band } || nodes.zipWithNext().any { (a, b) -> a >= b }) return false
            val runs = mutableListOf<IntRange>()
            for (node in nodes) {
                val prior = runs.lastOrNull()
                if (prior != null && prior.last + 1 == node) runs[runs.lastIndex] = prior.first..node
                else runs += node..node
            }
            val place = listOf(building, room).filter { it.isNotEmpty() }.distinct().joinToString(" ")
            for ((start, end, parity) in weekRanges) {
                val first = if (parity != 0 && start % 2 != parity % 2) start + 1 else start
                if (first > end) continue
                for (run in runs) courses += JwCourse(name, place, teacher, day, run.first, run.last, first, end, parity)
            }
            return true
        }

        for (field in content.children()) {
            if (field.tagName() != "font" || inlineDisplayNone.containsMatchIn(field.attr("style"))) continue
            val text = field.text().trim()
            when {
                !field.hasAttr("title") && text.isNotEmpty() -> {
                    if (!finish()) return null
                    name = text
                    room = ""
                    building = ""
                    teacher = ""
                    time = ""
                }
                field.attr("title") == "教师" -> teacher = text
                field.attr("title") == "教学楼" -> building = text
                field.attr("title") == "教室" -> room = text
                field.attr("title") == "周次(节次)" -> {
                    if (name.isBlank() || time.isNotEmpty()) return null
                    time = text
                }
            }
        }
        return if (finish()) courses else null
    }

    private companion object {
        // The grid interleaves inline-hidden duplicate/action fonts with displayed course fields.
        val inlineDisplayNone = Regex("""(?i)(?:^|;)\s*display\s*:\s*none\s*(?:!\s*important\s*)?(?:;|$)""")
        val timePattern = Regex("""(.+?)\s*\[([0-9,，、\s-]+)节?]\s*""")
        val sectionBands = listOf(1..2, 3..5, 6..7, 8..9, 10..12)
        val dayLabels = "一二三四五六日".map { "星期$it" }
        val bandLabels = "一二三四五".map { "第${it}大节" }

        fun hhuRows(source: String): List<List<Element>>? {
            if (!source.contains("xnxq01id") || !source.contains("timetable")) return null
            val page = Jsoup.parse(source)
            val term = page.selectFirst("select#xnxq01id[name=xnxq01id]") ?: return null
            if (term.select("option").none { Regex("""\d{4}-\d{4}-[1-3]""").matches(it.attr("value")) }) return null
            val table = page.selectFirst("table#timetable") ?: return null
            val rows = table.select("tr").filter { it.closest("table") == table }
                .map { row -> row.children().filter { it.tagName() in setOf("th", "td") } }
            val header = rows.indexOfFirst { it.size == 8 && it.drop(1).map(Element::text) == dayLabels }
            if (header < 0 || rows.size <= header + 5) return null
            val bands = rows.subList(header + 1, header + 6)
            if (bands.any { row -> row.size != 8 || row.drop(1).any { it.attr("colspan").toIntOrNull()?.let { n -> n != 1 } == true } }) return null
            if (bands.map { it.first().text() } != bandLabels) return null
            return bands
        }
    }
}
