package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Stud.IP 核心 REST 课表。tleilax/studip-trunk 49d19b6 的 CalendarScheduleModel
 * 按周一为 0 的列号筛选显示日，Schedule.php 保留原键，连续键可能序列化为数组。
 * Semester.php 的 seminars_begin 和 seminars_end 是授课期的 Unix 秒数。
 * 接口仅提供典型周，无法区分隔周课和临时停课。
 */
internal class JwStudIpParser(source: String) : JwParser(source) {

    private val root = runCatching { JSONObject(source) }.getOrNull()?.takeIf { it.optBoolean(WRAPPER_FLAG) }
    private val term = root?.let(::teachingPeriod)
    private val schedule = when (val value = root?.opt(KEY_SCHEDULE)) {
        is JSONObject -> value
        is JSONArray -> if (value.length() in 1..7) JSONObject().apply {
            for (index in 0 until value.length()) put(index.toString(), value.opt(index))
        } else null
        else -> null
    }

    override fun confidence(): Int = if (term != null && schedule != null && looksLikeScheduleObject(schedule)) 90 else 0

    override fun matchedFeatures(): List<String> =
        if (confidence() > 0) listOf("studip:wrapped-schedule-json") else emptyList()

    override fun generateCourseList(): List<JwCourse> {
        val sched = schedule ?: return emptyList()
        val period = term ?: return emptyList()
        if (!looksLikeScheduleObject(sched)) return emptyList()

        val out = mutableListOf<JwCourse>()
        for (key in sched.keys()) {
            val day = key.toInt() + 1
            val startWeek = if (day < period.firstDay) 2 else 1
            val endWeek = period.weeks - if (day > period.lastDay) 1 else 0
            if (startWeek > endWeek) continue
            val entries = sched.optJSONObject(key) ?: continue
            val entryIds = entries.keys()
            while (entryIds.hasNext()) {
                val entry = entries.optJSONObject(entryIds.next()) ?: continue
                out += parseEntry(entry, day, startWeek, endWeek) ?: continue
            }
        }
        return out
    }

    private fun parseEntry(entry: JSONObject, day: Int, startWeek: Int, endWeek: Int): JwCourse? {
        if (entry.optString("type") != "sem") return null

        val startRaw = entry.opt("start")?.toString()?.toIntOrNull() ?: return null
        val endRaw = entry.opt("end")?.toString()?.toIntOrNull() ?: return null
        val startTime = hhmmToClock(startRaw) ?: return null
        val endTime = hhmmToClock(endRaw) ?: return null
        if (!JwCourse.isValidTimeRange(startTime, endTime)) return null

        val content = (entry.opt("content") as? String)?.trim() ?: return null
        if (content.isEmpty()) return null
        val (name, teacher) = splitContent(content)
        if (name.isEmpty()) return null

        val title = entry.optString("title").trim()
        val room = extractRooms(title)

        return JwCourse(
            name = name,
            room = room,
            teacher = teacher,
            day = day,
            startNode = 1,
            endNode = 2,
            startWeek = startWeek,
            endWeek = endWeek,
            type = 0,
            startTime = startTime,
            endTime = endTime,
        )
    }

    internal data class TeachingPeriod(val monday: LocalDate, val firstDay: Int, val lastDay: Int, val weeks: Int)

    companion object {
        /** 顶层包装标记，与 [JwSgAssetParser]/[JwThuCapturePayload] 的 sleepyXxx 约定一致。 */
        const val WRAPPER_FLAG = "sleepyStudIp"
        const val KEY_SCHEDULE = "schedule"
        const val KEY_SEMESTER_BEGIN = "semesterBegin"
        const val KEY_SEMESTER_END = "semesterEnd"

        private val CONTENT_NUMBER_PREFIX = Regex("^([0-9][0-9.\\-]*)\\s+(.+)$")
        private val TRAILING_PAREN_GROUP = Regex("\\(([^()]*)\\)\\s*$")
        private val ANY_PAREN_GROUP = Regex("\\(([^()]*)\\)")

        private fun looksLikeScheduleObject(obj: JSONObject): Boolean {
            val keys = obj.keys().asSequence().toList()
            if (keys.any { it.length != 1 || it[0] !in '0'..'6' }) return false
            return keys.any { key ->
                val bucket = obj.optJSONObject(key) ?: return@any false
                bucket.keys().asSequence().any { id ->
                    val e = bucket.optJSONObject(id) ?: return@any false
                    e.has("start") && e.has("end") && e.has("content") && e.has("title")
                }
            }
        }

        private fun hhmmToClock(value: Int): String? {
            if (value < 0) return null
            val hour = value / 100
            val minute = value % 100
            if (hour !in 0..23 || minute !in 0..59) return null
            return "%02d:%02d".format(Locale.ROOT, hour, minute)
        }

        /** content = "<编号> <课程名> (<教师, ...>)"；编号前缀与教师括号都可能不存在。 */
        internal fun splitContent(content: String): Pair<String, String> {
            val withoutNumber = CONTENT_NUMBER_PREFIX.find(content)?.groupValues?.get(2) ?: content
            val teacherMatch = TRAILING_PAREN_GROUP.find(withoutNumber)
            val teacher = teacherMatch?.groupValues?.get(1)?.trim().orEmpty()
            val name = if (teacherMatch != null) {
                withoutNumber.substring(0, teacherMatch.range.first).trim()
            } else withoutNumber.trim()
            return name to teacher
        }

        /** title = "<课型描述>(<教室>)[, (<教室2>)...]"；描述与教室都可能缺失。 */
        internal fun extractRooms(title: String): String =
            ANY_PAREN_GROUP.findAll(title).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }
                .joinToString("/")

        internal fun teachingPeriod(root: JSONObject): TeachingPeriod? {
            if (!root.optBoolean(WRAPPER_FLAG)) return null
            val begin = (root.opt(KEY_SEMESTER_BEGIN) as? Number)?.toString()?.toLongOrNull() ?: return null
            val end = (root.opt(KEY_SEMESTER_END) as? Number)?.toString()?.toLongOrNull() ?: return null
            if (begin <= 0 || end <= begin) return null
            val zone = ZoneId.of("Europe/Berlin")
            val first = runCatching { Instant.ofEpochSecond(begin).atZone(zone).toLocalDate() }.getOrNull() ?: return null
            val last = runCatching { Instant.ofEpochSecond(end).atZone(zone).toLocalDate() }.getOrNull() ?: return null
            val monday = first.minusDays(first.dayOfWeek.value - 1L)
            val weeks = ChronoUnit.WEEKS.between(monday, last) + 1
            if (weeks !in 1L..EXPLICIT_SCHEDULE_RESOURCE_BOUND.toLong()) return null
            return TeachingPeriod(monday, first.dayOfWeek.value, last.dayOfWeek.value, weeks.toInt())
        }

        const val CAPTURE_SCRIPT_CONTRACT = "sleepyStudIp.v1"
    }
}
