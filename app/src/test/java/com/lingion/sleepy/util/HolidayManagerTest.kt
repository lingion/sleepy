package com.lingion.sleepy.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HolidayManagerTest {
    private val holiday = LocalDate.of(2025, 1, 1)
    private val saturday = LocalDate.of(2025, 1, 4)
    private val monday = LocalDate.of(2025, 1, 6)
    private val makeupSunday = LocalDate.of(2025, 1, 26)
    private val cached = listOf(HolidayEntry(holiday, "元旦", HolidayManager.TYPE_PUBLIC_HOLIDAY))

    @Test
    fun decideGrey_followsTogglesMakeupAndTransfers() {
        fun grey(date: LocalDate, holidayOn: Boolean, weekendOn: Boolean, ignoreMakeup: Boolean, moved: Boolean = false) =
            HolidayManager.decideGrey(date, setOf(holiday), setOf(makeupSunday), holidayOn, weekendOn, ignoreMakeup, moved)
        for ((name, actual, expected) in listOf(
            Triple("假日开", grey(holiday, true, false, false), true),
            Triple("假日关", grey(holiday, false, false, false), false),
            Triple("周末开", grey(saturday, false, true, true), true),
            Triple("周末关", grey(saturday, true, false, false), false),
            Triple("补班日按上课显示", grey(makeupSunday, false, true, true), false),
            Triple("补班日仍按周末显示", grey(makeupSunday, false, true, false), true),
            Triple("普通工作日", grey(monday, true, true, false), false),
            Triple("已设调休映射的假日", grey(holiday, true, true, true, moved = true), false),
        )) assertEquals(name, expected, actual)
    }

    /** 提醒跳过只看假日与映射，与周末无关。 */
    @Test
    fun decideSkipPublicHoliday_skipsOnlyUnmappedHoliday() {
        assertEquals(true, HolidayManager.decideSkipPublicHoliday(holiday, setOf(holiday), false))
        assertEquals(false, HolidayManager.decideSkipPublicHoliday(holiday, setOf(holiday), true))
        assertEquals(false, HolidayManager.decideSkipPublicHoliday(saturday, setOf(holiday), false))
    }

    @Test
    fun failedFetch_isNotRetriedWithinCooldown() {
        assertEquals(false, HolidayManager.inFailureCooldown(null, 1_000))
        assertEquals(true, HolidayManager.inFailureCooldown(1_000, 1_000 + 60_000))
        assertEquals(false, HolidayManager.inFailureCooldown(1_000, 1_000 + 5 * 60_000))
    }

    /** 拉取失败与当年确实没有数据必须能区分，失败时不能丢掉已有缓存。 */
    @Test
    fun refresh_keepsCacheOnFailureAndReportsAvailability() {
        val none = emptyList<HolidayEntry>()
        assertEquals(cached, HolidayManager.refreshedEntries(cached, none, fetchFailed = true))
        assertEquals(none, HolidayManager.refreshedEntries(null, none, fetchFailed = true))
        assertEquals(none, HolidayManager.refreshedEntries(cached, none, fetchFailed = false))

        assertEquals(HolidayYearData(cached, true), HolidayManager.yearData(cached, fetchFailed = true, hasCachedData = true))
        assertEquals(HolidayYearData(none, true), HolidayManager.yearData(none, fetchFailed = false, hasCachedData = false))
        assertEquals(
            "只有用户自定义条目时，联网数据仍算不可用",
            HolidayYearData(cached, false),
            HolidayManager.yearData(cached, fetchFailed = true, hasCachedData = false),
        )
    }

    @Test
    fun parseEntries_sortsAndSkipsBadRows() {
        val json = """{"year":2025,"dates":[
            {"date":"2025-01-26","name":"春节","type":"transfer_workday"},
            {"date":"bad","name":"x","type":"public_holiday"},
            {"date":"2025-01-01","name":"元旦","type":"public_holiday"}]}"""
        assertEquals(
            cached + HolidayEntry(makeupSunday, "春节", HolidayManager.TYPE_TRANSFER_WORKDAY),
            HolidayManager.parseEntries(json),
        )
        for (bad in listOf("{not json", "{}")) {
            assertEquals(bad, emptyList<HolidayEntry>(), HolidayManager.parseEntries(bad))
        }
    }
}
