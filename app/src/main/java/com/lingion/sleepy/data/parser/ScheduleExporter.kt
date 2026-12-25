package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.entity.encodeSelectedWeeks
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 课表导出器 — 支持两种格式：
 *
 * 1. **WakeUp 兼容 JSON** — 可以被原版 WakeUp app 导入（兼容 schema: name/position/type/day/startNode/step/startWeek/endWeek/color）
 * 2. **ICS 日历** — 可以导入到系统日历 / Google Calendar / Apple Calendar
 */
object ScheduleExporter {

    private val json = kotlinx.serialization.json.Json {
        prettyPrint = true
        encodeDefaults = true
    }

    /** 导出 WakeUp 兼容 JSON */
    fun exportWakeUpJson(table: TimeTableEntity, courses: List<CourseEntity>): String {
        val courseArr = buildJsonArray {
            courses.forEach { c ->
                add(buildJsonObject {
                    put("name", c.courseName)
                    put("teacher", c.teacher)
                    put("position", c.room)
                    put("day", c.day)
                    put("startNode", c.startNode)
                    put("step", c.step)
                    put("startWeek", c.startWeek)
                    put("endWeek", c.endWeek)
                    put("type", c.type)
                    if (c.selectedWeeks.isNotBlank()) put("selectedWeeks", c.selectedWeeks)
                    c.fixedDate?.let { put("fixedDate", it) }
                    put("color", c.color)
                    if (c.colorMode != 0) put("colorMode", c.colorMode)
                    if (c.note.isNotBlank()) put("note", c.note)
                    if (c.alias.isNotBlank()) put("alias", c.alias)
                    if (c.isIrregularNode) put("isIrregularNode", true)
                    // issue#55: 非标准时间课程往返保真 — startTime/endTime 为该卡覆盖值,
                    // 丢了导入端会退化成按节次定位(用户实测 20:50-22:00 变 11-12 节)
                    if (c.ownTime && c.startTime.isNotBlank() && c.endTime.isNotBlank()) {
                        put("startTime", c.startTime)
                        put("endTime", c.endTime)
                    }
                })
            }
        }

        val obj = buildJsonObject {
            put("name", table.name)
            put("startDate", table.startDate)
            put("tableInfo", buildJsonObject {
                put("name", table.name)
                put("startDate", table.startDate)
                put("maxWeek", table.maxWeek)
                put("nodesPerDay", table.nodesPerDay)
                put("time", table.timeJson)
                put("importSourceJson", table.importSourceJson)
                put("jwSchoolSourceJson", table.jwSchoolSourceJson)
            })
            put("courses", courseArr)
        }

        return json.encodeToString(JsonObject.serializer(), obj)
    }

    /** 导出 WakeUp 分享文本格式 (URL 编码的 JSON 字符串) */
    fun exportWakeUpShareText(table: TimeTableEntity, courses: List<CourseEntity>): String {
        val courseArr = buildJsonArray {
            courses.forEach { c ->
                add(buildJsonObject {
                    put("name", c.courseName)
                    put("teacher", c.teacher)
                    put("position", c.room)
                    put("day", c.day)
                    put("startNode", c.startNode)
                    put("step", c.step)
                    put("startWeek", c.startWeek)
                    put("endWeek", c.endWeek)
                    put("type", c.type)
                    if (c.selectedWeeks.isNotBlank()) put("selectedWeeks", c.selectedWeeks)
                    c.fixedDate?.let { put("fixedDate", it) }
                    put("color", c.color)
                    if (c.colorMode != 0) put("colorMode", c.colorMode)
                    if (c.note.isNotBlank()) put("note", c.note)
                    if (c.alias.isNotBlank()) put("alias", c.alias)
                    if (c.isIrregularNode) put("isIrregularNode", true)
                    // issue#55: 非标准时间课程往返保真, 同 exportWakeUpJson
                    if (c.ownTime && c.startTime.isNotBlank() && c.endTime.isNotBlank()) {
                        put("startTime", c.startTime)
                        put("endTime", c.endTime)
                    }
                })
            }
        }
        val courseDetailJson = json.encodeToString(JsonArray.serializer(), courseArr)
        val encoded = java.net.URLEncoder.encode(courseDetailJson, "UTF-8")

        val root = buildJsonObject {
            put("name", table.name)
            put("startDate", table.startDate)
            put("courseDetailJson", encoded)
            put("tableInfo", buildJsonObject {
                put("importSourceJson", table.importSourceJson)
                put("jwSchoolSourceJson", table.jwSchoolSourceJson)
            })
        }

        return "【来自Sleepy】\n课程分享：\n\n" +
                json.encodeToString(JsonObject.serializer(), root)
    }

    /**
     * 导出 ICS 日历。
     *
     * 指定周次(type=3)的课逐周写单次事件, 并用 X-SLEEPY-WEEKS 记下周集合供本应用还原;
     * 其余课用每周/隔周 RRULE。X-SLEEPY-* 扩展字段与网页端同名, 其他日历应用会忽略。
     */
    fun exportIcs(table: TimeTableEntity, courses: List<CourseEntity>, transfers: List<com.lingion.sleepy.util.HolidayTransferEntry> = emptyList()): String {
        val sb = StringBuilder()
        fun line(text: String) = appendFolded(sb, text)
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//Sleepy//课程表//ZH")
        line("CALSCALE:GREGORIAN")
        line("METHOD:PUBLISH")
        line("X-WR-CALNAME:${escapeIcs(table.name)}")
        line("X-SLEEPY-START-DATE:${table.startDate}")
        line("X-SLEEPY-MAX-WEEK:${table.maxWeek}")

        // 学期起始日规范化为周一(应用约定 day=1 对应周一;导入数据可能非周一,直接 plusDays(day-1) 会整体偏移)
        val start = java.time.LocalDate.parse(table.startDate)
            .with(java.time.DayOfWeek.MONDAY)
        val nodeTimes = parseNodeTimes(table.timeJson)

        fun event(
            c: CourseEntity,
            date: java.time.LocalDate,
            rrule: String?,
            uidSuffix: String,
            extra: List<String>,
        ) {
            // ownTime 课程用自身自定义时间,否则按节次号反查(作息表可能稀疏或含第 0 节)
            val own = c.ownTime && c.startTime.isNotBlank() && c.endTime.isNotBlank()
            val nodeStart = nodeTimes[c.startNode]?.first
            val nodeEnd = nodeTimes[c.startNode + c.step - 1]?.second
            val missing = !own && (nodeStart == null || nodeEnd == null)
            val startTime = if (own) compactTime(c.startTime) else if (missing) "080000" else nodeStart
            val endTime = if (own) compactTime(c.endTime) else if (missing) "090000" else nodeEnd
            val ymd = date.toString().replace("-", "")

            line("BEGIN:VEVENT")
            line("UID:${c.id}-${c.courseName.hashCode()}$uidSuffix@sleepy")
            line("DTSTAMP:${java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).toString().replace(Regex("[^0-9TZ]"), "").take(15)}Z")
            line("DTSTART:${ymd}T$startTime")
            line("DTEND:${ymd}T$endTime")
            rrule?.let { line(it) }
            line("SUMMARY:${escapeIcs(c.courseName)}")
            if (c.room.isNotBlank()) line("LOCATION:${escapeIcs(c.room)}")
            // DESCRIPTION 布局固定为 节次\n教室\n教师[\n时间], 空项保留空行, 与 WakeUp 按行号读取一致
            val ownTimeLine = if (own) "\\n${c.startTime}-${c.endTime}" else ""
            line("DESCRIPTION:第${c.startNode} - ${c.startNode + c.step - 1}节" +
                "\\n${escapeIcs(c.room)}\\n${escapeIcs(c.teacher)}" + ownTimeLine)
            line("X-SLEEPY-TEACHER:${escapeIcs(c.teacher)}")
            line("X-SLEEPY-NOTE:${escapeIcs(c.note)}")
            if (own) line("X-SLEEPY-OWN-TIME:TRUE")
            // 兜底时间不是真实作息, 回导时不得收进节次表
            if (missing) line("X-SLEEPY-NO-TIME:TRUE")
            extra.forEach(::line)
            line("END:VEVENT")
        }

        fun dateOf(week: Int, day: Int) = start.plusWeeks((week - 1).toLong()).plusDays((day - 1).toLong())

        if (transfers.isNotEmpty()) {
            // 调休后的实际日期逐次写出; 只有本来就指定日期的课带固定日期标记
            com.lingion.sleepy.util.CourseOccurrences.dates(table, transfers).forEach { date ->
                com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.coursesForDate(
                    date, table.startDate, table.maxWeek, courses, transfers
                ).forEach { c ->
                    val extra = if (c.fixedDate != null) listOf("X-SLEEPY-FIXED-DATE:$date") else emptyList()
                    event(c, date, null, "-$date", extra)
                }
            }
        } else for (c in courses) {
            val fixed = c.fixedDate
            val selected = if (c.type == 3) c.explicitWeeks()?.sorted() else null
            if (fixed != null) {
                event(c, java.time.LocalDate.parse(fixed), null, "-$fixed", listOf("X-SLEEPY-FIXED-DATE:$fixed"))
            } else if (selected != null) {
                val marker = "X-SLEEPY-WEEKS:${escapeIcs(encodeSelectedWeeks(selected))}"
                selected.forEach { week -> event(c, dateOf(week, c.day), null, "-w$week", listOf(marker)) }
            } else {
                // 单双周(type=1 单周/2 双周)按起止周奇偶选第一个实际发生周
                val firstWeek = when (c.type) {
                    1 -> if (c.startWeek % 2 == 1) c.startWeek else c.startWeek + 1
                    2 -> if (c.startWeek % 2 == 0) c.startWeek else c.startWeek + 1
                    else -> c.startWeek
                }
                // 起止周奇偶不符导致无实际发生周时跳过,避免生成错误事件
                if (firstWeek > c.endWeek) continue

                val byDay = when (c.day) {
                    1 -> "MO"; 2 -> "TU"; 3 -> "WE"; 4 -> "TH"
                    5 -> "FR"; 6 -> "SA"; 7 -> "SU"; else -> null
                }
                // 单双周加 INTERVAL=2 表示隔周重复
                val interval = if (c.type == 1 || c.type == 2) ";INTERVAL=2" else ""
                val until = ";UNTIL=${dateOf(c.endWeek, c.day).toString().replace("-", "")}T235959Z"
                val rrule = "RRULE:FREQ=WEEKLY" + byDay?.let { ";BYDAY=$it" }.orEmpty() + interval + until
                event(c, dateOf(firstWeek, c.day), rrule, "", emptyList())
            }
        }
        line("END:VCALENDAR")
        return sb.toString()
    }

    /** RFC 5545: 行尾 CRLF, 单行超过 75 字节时折行(续行以空格开头), 不拆开码点。 */
    private fun appendFolded(sb: StringBuilder, text: String) {
        var bytes = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val size = when {
                cp < 0x80 -> 1
                cp < 0x800 -> 2
                cp < 0x10000 -> 3
                else -> 4
            }
            if (bytes + size > 75) {
                sb.append("\r\n ")
                bytes = 1
            }
            sb.appendCodePoint(cp)
            bytes += size
            i += Character.charCount(cp)
        }
        sb.append("\r\n")
    }

    private fun escapeIcs(s: String): String =
        s.replace("\r\n", "\n").replace("\r", "\n")
            .replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    /** 将 "HH:mm" 自定义时间压缩为 ICS 的 "HHmmss" 格式(补足秒) */
    private fun compactTime(hhmm: String): String {
        val t = hhmm.replace(":", "").trim()
        return when (t.length) {
            4 -> "${t}00"
            else -> t
        }
    }

    /** 节次号 → (开始, 结束) 的 ICS 时间。 */
    private fun parseNodeTimes(jsonStr: String): Map<Int, Pair<String, String>> =
        com.lingion.sleepy.util.TimeTableUtils.parseNodes(jsonStr).associate {
            it.node to (compactTime(it.start.toString()) to compactTime(it.end.toString()))
        }
}
