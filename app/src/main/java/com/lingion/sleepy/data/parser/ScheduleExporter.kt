package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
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

    /** 导出 ICS 日历 */
    fun exportIcs(table: TimeTableEntity, courses: List<CourseEntity>, transfers: List<com.lingion.sleepy.util.HolidayTransferEntry> = emptyList()): String {
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//Sleepy//课程表//ZH")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("METHOD:PUBLISH")
        sb.appendLine("X-WR-CALNAME:${table.name}")

        // 学期起始日规范化为周一(应用约定 day=1 对应周一;导入数据可能非周一,直接 plusDays(day-1) 会整体偏移)
        val start = java.time.LocalDate.parse(table.startDate)
            .with(java.time.DayOfWeek.MONDAY)
        val nodeStartTimes = parseNodeTimes(table.timeJson)

        val exported = if (transfers.isEmpty()) courses else com.lingion.sleepy.util.CourseOccurrences.dates(table, transfers).flatMap { date ->
            com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.coursesForDate(
                date, table.startDate, table.maxWeek, courses, transfers
            ).map { it.copy(fixedDate = date.toString()) }
        }
        for (c in exported) {
            // 单双周(type=1 单周/2 双周)按起止周奇偶选第一个实际发生周
            val firstWeek = when (c.type) {
                1 -> if (c.startWeek % 2 == 1) c.startWeek else c.startWeek + 1
                2 -> if (c.startWeek % 2 == 0) c.startWeek else c.startWeek + 1
                else -> c.startWeek
            }
            // 起止周奇偶不符导致无实际发生周时跳过,避免生成错误事件
            if (firstWeek > c.endWeek) continue

            val startDate = c.fixedDate?.let(java.time.LocalDate::parse) ?: start.plusWeeks((firstWeek - 1).toLong())
                .plusDays((c.day - 1).toLong())
            val endDate = if (c.fixedDate != null) startDate else start.plusWeeks((c.endWeek - 1).toLong())
                .plusDays((c.day - 1).toLong())

            // ownTime 课程用自身自定义时间,否则按节次反查
            val startTime: String
            val endTime: String
            if (c.ownTime && c.startTime.isNotBlank() && c.endTime.isNotBlank()) {
                startTime = compactTime(c.startTime)
                endTime = compactTime(c.endTime)
            } else {
                startTime = nodeStartTimes.getOrNull(c.startNode - 1)?.first ?: "080000"
                endTime = nodeStartTimes.getOrNull(c.startNode + c.step - 2)?.second ?: "090000"
            }

            val dtStart = "${startDate.toString().replace("-", "")}T$startTime"
            val dtEnd = "${startDate.toString().replace("-", "")}T$endTime"

            val byDay = when (c.day) {
                1 -> "MO"; 2 -> "TU"; 3 -> "WE"; 4 -> "TH"
                5 -> "FR"; 6 -> "SA"; 7 -> "SU"; else -> null
            }

            // 单双周加 INTERVAL=2 表示隔周重复
            val interval = if (c.type == 1 || c.type == 2) ";INTERVAL=2" else ""
            val until = ";UNTIL=${endDate.toString().replace("-", "")}T235959Z"

            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${c.id}-${c.courseName.hashCode()}${c.fixedDate?.let { "-$it" }.orEmpty()}@sleepy")
            sb.appendLine("DTSTAMP:${java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).toString().replace(Regex("[^0-9TZ]"), "").take(15)}Z")
            sb.appendLine("DTSTART:$dtStart")
            sb.appendLine("DTEND:$dtEnd")
            if (c.fixedDate != null) {
                // A concrete date is a single event, including transferred occurrences.
            } else if (byDay != null) {
                sb.appendLine("RRULE:FREQ=WEEKLY;BYDAY=$byDay$interval$until")
            } else {
                sb.appendLine("RRULE:FREQ=WEEKLY$interval$until")
            }
            sb.appendLine("SUMMARY:${escapeIcs(c.courseName)}")
            if (c.room.isNotBlank()) sb.appendLine("LOCATION:${escapeIcs(c.room)}")
            // v7.10.16k 无损闭环: DESCRIPTION 写"第X-Y节"(字面 \n 转义换行, 与 WakeUp 格式一致:
            // 第X - Y节\n教室\n教师)。旧版只写"老师：X", 导入端读不到节次,
            // 只能按钟点估算 → 11-13节被估成第1节。
            val ownTimeLine = if (c.ownTime && c.startTime.isNotBlank() && c.endTime.isNotBlank())
                "\\n${c.startTime}-${c.endTime}" else ""
            sb.appendLine("DESCRIPTION:第${c.startNode} - ${c.startNode + c.step - 1}节" +
                (if (c.room.isNotBlank()) "\\n${escapeIcs(c.room)}" else "") +
                (if (c.teacher.isNotBlank()) "\\n${escapeIcs(c.teacher)}" else "") + ownTimeLine)
            sb.appendLine("END:VEVENT")
        }
        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun escapeIcs(s: String): String =
        s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    /** 将 "HH:mm" 自定义时间压缩为 ICS 的 "HHmmss" 格式(补足秒) */
    private fun compactTime(hhmm: String): String {
        val t = hhmm.replace(":", "").trim()
        return when (t.length) {
            4 -> "${t}00"
            else -> t
        }
    }

    private fun parseNodeTimes(jsonStr: String): List<Pair<String, String>> {
        return try {
            val arr = kotlinx.serialization.json.Json.parseToJsonElement(jsonStr).let { (it as JsonArray) }
            arr.map { obj ->
                val o = obj as JsonObject
                val start = (o["start"]?.let { (it as JsonPrimitive).content } ?: "00:00").replace(":", "")
                val end = (o["end"]?.let { (it as JsonPrimitive).content } ?: "00:00").replace(":", "")
                val startCompact = if (start.length == 4) "${start}00" else start
                val endCompact = if (end.length == 4) "${end}00" else end
                startCompact to endCompact
            }
        } catch (e: Exception) { emptyList() }
    }
}
