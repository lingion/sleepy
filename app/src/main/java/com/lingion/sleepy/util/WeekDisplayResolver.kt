package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 展示日期的单一事实来源。
 *
 * v2 (用户 2026-09-20 改向):
 *   焦点从"切下周"改成"显示最近一个还有课的日子"。
 *   - 今天还有未结束的课 → 落在今天
 *   - 今天之后（学期范围内）还有任何课 → 落在那个日子
 *   - 全空（学期结束/开关关/无课） → 落在今天，让 UI 用 semesterStatus 自己画状态文案
 *
 * 老 API (displayWeek / NEXT_WEEK / WEEKEND_CURRENT / CURRENT_ENDED) 已彻底删除；
 * widget/UI 在后续 slice 内切到 targetDate / targetWeek。
 */
enum class WeekDisplayStatus {
    /** 落在今天或用户手动选择周，没有自动跳转。 */
    NORMAL,
    /** 已自动跳到今天之后最近的某一天有课那天。 */
    NEAREST_BUSY_DAY
}

/**
 * 触发「最近有课的一天」自动跳转的条件：
 * - [AFTER_CLASSES]: 今天剩余课程全部结束后即跳转（默认）
 * - [EMPTY_DAY]: 仅今天全天无课时跳转（今天上完课仍停留在今天）
 */
enum class NearestBusyDayTrigger {
    AFTER_CLASSES,
    EMPTY_DAY
}

data class WeekDisplayContext(
    /** 当前学期周数（不随开关或跳转变化）。 */
    val actualWeek: Int,
    /** 默认应该展示的日期（语义：null 已不可能——今日或跳到的未来某天）。 */
    val targetDate: LocalDate,
    /** targetDate 所在周（1-based）。 */
    val targetWeek: Int,
    /** 今天是否还有未结束的课；false 表示今天已空但跳到了之后某天。 */
    val todayHasRemaining: Boolean,
    val status: WeekDisplayStatus,
    val semesterStatus: DateUtils.SemesterStatus,
    val today: LocalDate,
    val enabled: Boolean
)

object WeekDisplayResolver {
    fun resolve(
        startDate: String,
        maxWeek: Int,
        now: LocalDateTime,
        courses: List<CourseEntity>,
        timeJson: String,
        enabled: Boolean,
        transfers: List<HolidayTransferEntry> = emptyList(),
        trigger: NearestBusyDayTrigger = NearestBusyDayTrigger.AFTER_CLASSES
    ): WeekDisplayContext {
        val safeMaxWeek = maxWeek.coerceAtLeast(1)
        val today = now.toLocalDate()
        val semesterStatus = DateUtils.semesterStatus(startDate, safeMaxWeek, today)
        val actualWeek = DateUtils.currentWeek(startDate, today).coerceIn(1, safeMaxWeek)

        val todayCourses = HolidayRangeOps.HolidayTransferOps
            .coursesForDate(today, startDate, safeMaxWeek, courses, transfers)
        val todayHasRemaining = when (trigger) {
            NearestBusyDayTrigger.AFTER_CLASSES -> todayCourses.any { course ->
                courseEndMinutes(course, timeJson)?.let { it > now.hour * 60 + now.minute } ?: true
            }
            NearestBusyDayTrigger.EMPTY_DAY -> todayCourses.isNotEmpty()
        }

        val targetDate = when {
            !enabled -> today
            semesterStatus != DateUtils.SemesterStatus.IN_RANGE -> today
            todayHasRemaining -> today
            else -> findNearestBusyDays(
                startDate = startDate,
                actualWeek = actualWeek,
                maxWeek = safeMaxWeek,
                today = today,
                courses = courses,
                count = 1, transfers = transfers
            ).firstOrNull() ?: today
        }
        val targetWeek = if (targetDate == today && transfers.none { it.targetDate == today && DateUtils.semesterStatus(startDate, safeMaxWeek, it.sourceDate) == DateUtils.SemesterStatus.IN_RANGE }) actualWeek
            else DateUtils.currentWeek(startDate, targetDate)

        val status = when {
            !enabled || semesterStatus != DateUtils.SemesterStatus.IN_RANGE ->
                WeekDisplayStatus.NORMAL
            targetDate == today -> WeekDisplayStatus.NORMAL
            else -> WeekDisplayStatus.NEAREST_BUSY_DAY
        }
        return WeekDisplayContext(
            actualWeek = actualWeek,
            targetDate = targetDate,
            targetWeek = targetWeek,
            todayHasRemaining = todayHasRemaining,
            status = status,
            semesterStatus = semesterStatus,
            today = today,
            enabled = enabled
        )
    }

    /**
     * 给主界面 / 可手动导航的小组件计算当前展示日的标题状态：
     * 仅当展示日恰好等于自动选中的最近有课日（非今天）时显示 NEAREST_BUSY_DAY 文案，
     * 同周内翻到其他日子 / 其他周 / 今天 / 关闭开关时统一 NORMAL。
     *
     * 按日期而非周次比较：「最近有课的一天」语义指向具体那一天，
     * 同周内的其他日子即使落在同一周也不该继续顶这个标签。
     */
    fun statusForSelectedDate(
        context: WeekDisplayContext,
        selectedDate: LocalDate
    ): WeekDisplayStatus = when {
        !context.enabled -> WeekDisplayStatus.NORMAL
        context.status == WeekDisplayStatus.NEAREST_BUSY_DAY &&
            selectedDate == context.targetDate -> WeekDisplayStatus.NEAREST_BUSY_DAY
        else -> WeekDisplayStatus.NORMAL
    }

    /**
     * 从今天（不含）开始按日历顺序取未来有课日期。结果最多 [count] 个；没有结果时
     * 返回 today，调用方可据此保持原有 NORMAL 降级语义。
     *
     * 关键不变量：扫描上限是 maxWeek 的周天，不会跨学期跳出；日期顺序永远递增。
     */
    fun findNearestBusyDays(
        startDate: String,
        actualWeek: Int,
        maxWeek: Int,
        today: LocalDate,
        courses: List<CourseEntity>,
        count: Int = 2,
        transfers: List<HolidayTransferEntry> = emptyList()
    ): List<LocalDate> {
        if (count <= 0) return emptyList()
        val semesterEnd = DateUtils.dateOfWeek(startDate, maxWeek, 7)
        val endDate = maxOf(semesterEnd, transfers.filter {
            DateUtils.semesterStatus(startDate, maxWeek, it.sourceDate) == DateUtils.SemesterStatus.IN_RANGE
        }.maxOfOrNull { it.targetDate } ?: semesterEnd)
        val result = mutableListOf<LocalDate>()
        var cursor = today.plusDays(1)
        while (!cursor.isAfter(endDate) && result.size < count) {
            val cursorWeek = DateUtils.currentWeek(startDate, cursor).coerceIn(1, maxWeek)
            if (HolidayRangeOps.HolidayTransferOps.coursesForDate(cursor, startDate, maxWeek, courses, transfers).isNotEmpty()) {
                result += cursor
            }
            cursor = cursor.plusDays(1)
        }
        return result.ifEmpty { listOf(today) }
    }

    /** 今天是否还有未结束的课：course.day > today → 未来；< today → 已过；= today → 解析 endTime。 */
    private fun courseEndMinutes(course: CourseEntity, timeJson: String): Int? {
        val effective = TimeTableUtils.effectiveCourseTime(
            course.isIrregularTime || course.ownTime,
            course.startTime,
            course.endTime,
            course.startNode,
            course.step,
            timeJson
        ) ?: return null
        return parseMinutesOfDay(effective.second)
    }

    /** 兼容 H:mm / HH:mm / HH:mm:ss 与前后空白，避免单数字小时触发 LocalTime.parse 异常。 */
    private fun parseMinutesOfDay(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        if (parts.size < 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }
}
