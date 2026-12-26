package com.lingion.sleepy.data.jw

import org.jsoup.Jsoup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Ellucian Banner「Self-Service」学生课表解析器
 * （Student Detail Schedule，页面路径形如 `bwskfshd.P_CrseSchdDetl` / `bwskfshd.P_CrseSchd`）。
 *
 * ## 协议来源与证据链
 * Banner 是跨校、跨国商用教务系统（Ellucian 出品）。不同学校仅域名与视觉皮肤不同，
 * 登录后课表页由同一套厂商代码生成，HTML 结构字段完全一致——这一点由三份互不相干、
 * 各自独立实现的开源项目交叉印证（均为真实登录后抓取个人课表，不是公开选课目录）：
 *   - 麦吉尔大学 Minerva 客户端 `minervaclient/minervaclient`（BSD-2-Clause）：
 *     `minervaclient/sched_parse.py` 的 `parse_schedule()`
 *   - 圣玛丽大学 `Glavin001/Self-Service`（MIT）：`lib/getCourse.js` / `lib/login.js`
 *   - `ralacher/banner-notifications`（MIT）
 * 三者字段布局与表格 `summary` 属性锚点完全一致（该文案是 Ellucian 代码里写死的
 * 无障碍辅助文本，不是某个开发者自创的）。本解析器的字段顺序直接移植自以上
 * 许可证兼容（MIT / BSD-2-Clause 均可并入本仓库的 GPL-3.0）的实现，而非凭空猜测。
 * 登录方式是 Banner 标准学号(SID)+PIN 表单登录（`twbkwbis.P_ValLogin`），与 Sleepy
 * 其它学校一样走 WebView 用户本人登录，不涉及绕过认证、验证码或 MFA。
 *
 * ## 已知限制（合并前必读，详见 docs/overseas-adapt-survey-part1.md）
 *   - 尚未用任何真实 Banner 账号/页面验证过——以上证据来自被引用项目的代码与
 *     多校交叉印证，不是 Sleepy 自己截取的真实 HTML。字段顺序、`summary` 文案在
 *     不同 Banner 版本/学校间理论上可能有细微出入，建议合并前至少用一所真实
 *     Banner 学校账号验证一次。
 *   - Banner 用「实际起止日期」描述整学期，没有「学期第几周」概念；本解析器用
 *     页面内出现的最早上课日期向前取整到周一，作为内部"第 1 周"参照，不依赖
 *     现有 `termStartDate` 自动识别机制（该机制目前只认页面自带的 JSON `startDate`
 *     字段，Banner 页面是纯 HTML，不会命中）。若用户实际课表表起始日与此处内部
 *     参照的周一不是同一天，渲染出的星期会整体偏移——首次导入后建议核对并
 *     按需修正整张课表的开始日期。
 *   - 只导入 Registered 状态的课节，候补（Waitlisted）与已退课（Withdrawn/Dropped）
 *     状态的条目会被跳过，不当作已排课导入。
 *   - `startNode`/`endNode` 固定为占位值 1/2——Banner 没有「节次」概念，真实上课
 *     时间全部来自 `startTime`/`endTime`（[JwCourse.hasActualTime]）。
 *   - 接入方式（2026-12-26 补注）：本解析器不需要 `JwWebViewLoginScreen.kt` 加任何
 *     新分支——课表页是普通登录后 HTML（不是 JSON API），`school.type == "banner"`
 *     已经足够让通用 DFS 抓取路径（`FrameTraversalTree.selectBestFrame` 的
 *     `JwParserRegistry.supports(declaredType)` 分支）直接在每个可达 frame 上跑
 *     本解析器，课程数 > 0 即判定命中。真正缺的只是 `schools.json` 里的学校条目
 *     （本轮已按本仓库 `scripts/generate_school_catalog.py` 的 baseline 流程补上
 *     McGill University / Saint Mary's University 两条，均标 `unverified`）。
 */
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

    override fun generateCourseList(): List<JwCourse> {
        val courseTables = document.select(COURSE_DETAIL_SELECTOR)
        val meetingTables = document.select(MEETING_TIMES_SELECTOR)
        if (courseTables.isEmpty() || meetingTables.isEmpty()) return emptyList()

        val raw = mutableListOf<RawMeeting>()
        for (index in 0 until minOf(courseTables.size, meetingTables.size)) {
            val course = courseTables[index]
            val sched = meetingTables[index]

            val caption = course.selectFirst("caption")?.text().orEmpty()
            val title = caption.split(" - ").getOrNull(0)?.trim()?.removeSuffix(".")?.trim().orEmpty()
            if (title.isEmpty()) continue

            val courseCells = course.select("td")
            if (courseCells.size != 8 && courseCells.size != 10) continue
            val status = courseCells.getOrNull(2)?.text()?.trim().orEmpty()
            if (INACTIVE_STATUS.any { status.contains(it, ignoreCase = true) }) continue
            val tenCell = courseCells.size == 10
            val instructorFromCourse = courseCells.getOrNull(if (tenCell) 5 else 3)?.text()?.trim().orEmpty()
            val credits = courseCells.getOrNull(if (tenCell) 7 else 5)?.text()?.trim()?.toFloatOrNull() ?: 0f

            val schedCells = sched.select("td")
            if (schedCells.size < 6) continue

            raw += RawMeeting(
                title = title,
                instructorFromCourse = instructorFromCourse,
                credits = credits,
                timeRange = schedCells[0].text().trim(),
                days = schedCells[1].text().trim(),
                location = schedCells[2].text().trim(),
                dateRange = schedCells[3].text().trim(),
                meetingType = schedCells[4].text().trim(),
                instructorsFromMeeting = schedCells[5].text().trim(),
            )
        }
        if (raw.isEmpty()) return emptyList()

        val dateRanges = raw.mapNotNull { parseDateRange(it.dateRange) }
        if (dateRanges.isEmpty()) return emptyList()
        val earliestStart = dateRanges.minOf { it.first }
        val mondayOffset = (earliestStart.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
        val referenceMonday = earliestStart.minusDays(mondayOffset.toLong())

        val output = mutableListOf<JwCourse>()
        for (meeting in raw) {
            val (dStart, dEnd) = parseDateRange(meeting.dateRange) ?: continue
            if (dEnd.isBefore(dStart)) continue
            val startWeek = weekOf(dStart, referenceMonday)
            val endWeek = weekOf(dEnd, referenceMonday)
            if (startWeek < 1 || endWeek < startWeek) continue

            val clock = parseTimeRange(meeting.timeRange)
            val teacher = meeting.instructorsFromMeeting.ifBlank { meeting.instructorFromCourse }
                .replace("(P)", "").trim()

            for (dayChar in meeting.days) {
                val day = BANNER_WEEKDAY[dayChar.uppercaseChar()] ?: continue
                val base = JwCourse(
                    name = meeting.title,
                    room = meeting.location,
                    teacher = teacher,
                    day = day,
                    startNode = 1,
                    endNode = 2,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    type = 0,
                    credit = meeting.credits,
                    note = meeting.meetingType,
                )
                output += if (clock != null && JwCourse.isValidTimeRange(clock.first, clock.second)) {
                    base.copy(startTime = clock.first, endTime = clock.second)
                } else {
                    base
                }
            }
        }
        return output.distinct()
    }

    private fun weekOf(date: LocalDate, referenceMonday: LocalDate): Int =
        (ChronoUnit.DAYS.between(referenceMonday, date) / 7).toInt() + 1

    private fun parseDateRange(raw: String): Pair<LocalDate, LocalDate>? {
        val parts = raw.split(" - ").map { it.trim() }
        if (parts.size != 2) return null
        val start = runCatching { LocalDate.parse(parts[0], BANNER_DATE_FORMAT) }.getOrNull() ?: return null
        val end = runCatching { LocalDate.parse(parts[1], BANNER_DATE_FORMAT) }.getOrNull() ?: return null
        return start to end
    }

    private fun parseTimeRange(raw: String): Pair<String, String>? {
        if (raw.isBlank() || raw.contains("TBA", ignoreCase = true)) return null
        val parts = raw.split("-").map { it.trim() }
        if (parts.size != 2) return null
        val start = parseClock(parts[0]) ?: return null
        val end = parseClock(parts[1]) ?: return null
        return start to end
    }

    private fun parseClock(raw: String): String? {
        val match = CLOCK_PATTERN.find(raw.trim()) ?: return null
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        when (match.groupValues[3].lowercase()) {
            "pm" -> if (hour != 12) hour += 12
            "am" -> if (hour == 12) hour = 0
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return "%02d:%02d".format(hour, minute)
    }

    private data class RawMeeting(
        val title: String,
        val instructorFromCourse: String,
        val credits: Float,
        val timeRange: String,
        val days: String,
        val location: String,
        val dateRange: String,
        val meetingType: String,
        val instructorsFromMeeting: String,
    )

    companion object {
        private const val COURSE_DETAIL_SELECTOR = "table[summary*=\"schedule course detail\"]"
        private const val MEETING_TIMES_SELECTOR = "table[summary*=\"scheduled meeting times\"]"
        private val INACTIVE_STATUS = listOf("Waitlisted", "Withdrawn", "Dropped", "Cancelled")
        private val CLOCK_PATTERN = Regex("(?i)(\\d{1,2}):(\\d{2})\\s*(am|pm)")

        // Ellucian Banner 标准单字母星期代码：M/T/W/R/F/S/U
        // （R = Thursday, U = Sunday —— Minerva / Self-Service / banner-notifications 三份实现一致）
        private val BANNER_WEEKDAY: Map<Char, Int> = mapOf(
            'M' to 1, 'T' to 2, 'W' to 3, 'R' to 4, 'F' to 5, 'S' to 6, 'U' to 7,
        )
        private val BANNER_DATE_FORMAT: DateTimeFormatter = DateTimeFormatterBuilder()
            .appendPattern("MMM dd, yyyy")
            .toFormatter(Locale.ENGLISH)
    }
}
