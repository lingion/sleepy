package com.lingion.sleepy.util

import com.lingion.sleepy.util.DateUtils.SemesterStatus.AFTER_END
import com.lingion.sleepy.util.DateUtils.SemesterStatus.BEFORE_START
import com.lingion.sleepy.util.DateUtils.SemesterStatus.IN_RANGE
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 学期日期换算。开学日可以不是周一，统一归到所在周的周一（2026-09-01 是周二，归到 08-31）。 */
class DateUtilsTest {
    private val start = "2026-09-01"
    private fun d(value: String) = LocalDate.parse(value)

    @Test
    fun semesterStatus_boundaries() {
        for ((case, expected) in listOf(
            Triple(start, 20, "2026-08-30") to BEFORE_START,
            Triple(start, 20, "2026-08-31") to IN_RANGE,
            Triple(start, 20, "2027-01-17") to IN_RANGE,
            Triple(start, 20, "2027-01-18") to AFTER_END,
            Triple(start, 1, "2026-09-06") to IN_RANGE,
            Triple(start, 1, "2026-09-07") to AFTER_END,
            Triple("garbage", 20, "2026-09-07") to IN_RANGE,
        )) {
            assertEquals("$case", expected, DateUtils.semesterStatus(case.first, case.second, d(case.third)))
        }
    }

    @Test
    fun currentWeek_turnsOnMondayAndNeverDropsBelowOne() {
        for ((case, expected) in listOf(
            (start to "2026-08-01") to 1,
            (start to "2026-09-06") to 1,
            (start to "2026-09-07") to 2,
            (start to "2027-02-01") to 23,
            ("bad" to "2026-09-07") to 1,
        )) {
            assertEquals("$case", expected, DateUtils.currentWeek(case.first, d(case.second)))
        }
    }

    @Test
    fun dateOfWeek_countsFromTheMondayOfTheStartWeek() {
        assertEquals(d("2026-08-31"), DateUtils.dateOfWeek(start, 1, 1))
        assertEquals(d("2026-09-13"), DateUtils.dateOfWeek(start, 2, 7))
        assertEquals("跨年", d("2027-01-01"), DateUtils.dateOfWeek(start, 18, 5))
    }

    @Test
    fun normalizeStartDate_movesToMondayAndPassesGarbageThrough() {
        for ((input, expected) in listOf(
            "2026-08-31" to "2026-08-31",
            "2026-09-06" to "2026-08-31",
            "2027-01-01" to "2026-12-28",
            "garbage" to "garbage",
            "" to "",
        )) {
            assertEquals(input, expected, DateUtils.normalizeStartDate(input))
        }
    }
}
