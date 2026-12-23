package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 各校默认作息的完整数据表，以及“页面里采集到的作息优先于默认值”。 */
class JwSourcePeriodsSchoolClocksTest {
    private val shtu = "08:15-09:00 09:10-09:55 10:15-11:00 11:10-11:55 13:00-13:45 13:55-14:40 15:00-15:45 15:55-16:40 16:50-17:35 18:00-18:45 18:55-19:40 19:50-20:35 20:45-21:30"
    private val clocks = mapOf(
        "shtu_post" to shtu,
        "shtu_post_2024" to shtu,
        "xjtu_post" to "08:00-08:50 09:00-09:50 10:10-11:00 11:10-12:00 14:30-15:20 15:30-16:20 16:40-17:30 17:40-18:30 19:40-20:30 20:40-21:30 21:40-22:30",
        "ustc_post" to "07:50-08:35 08:40-09:25 09:45-10:30 10:35-11:20 11:25-12:10 14:00-14:45 14:50-15:35 15:55-16:40 16:45-17:30 17:35-18:20 19:30-20:15 20:20-21:05 21:10-21:55",
        "bfa_post" to "08:30-09:15 09:15-10:00 10:15-11:00 11:00-11:45 13:30-14:15 14:15-15:00 15:15-16:00 16:00-16:45 18:00-18:45 18:45-19:30 19:45-20:30 20:30-21:15",
        "lngd" to "08:20-09:05 09:15-10:00 10:10-10:55 11:05-11:50 13:20-14:05 14:15-15:00 15:10-15:55 16:05-16:50 17:15-18:00 18:10-18:55 19:05-19:50 20:00-20:45",
        "yzzy" to "08:00-08:40 08:50-09:30 09:40-10:20 10:30-11:10 11:20-12:00 12:50-13:30 13:40-14:20 14:30-15:10 15:20-16:00 16:10-16:50 17:00-17:40 19:30-20:10 20:20-21:00",
        "thu" to "08:00-08:45 08:50-09:35 09:50-10:35 10:40-11:25 11:30-12:15 13:30-14:15 14:20-15:05 15:20-16:05 16:10-16:55 17:05-17:50 17:55-18:40 19:20-20:05 20:10-20:55 21:00-21:45",
        "shu2024" to "08:00-08:45 08:55-09:40 10:00-10:45 10:55-11:40 13:00-13:45 13:55-14:40 15:00-15:45 15:55-16:40 18:00-18:45 18:55-19:40 20:00-20:45 20:55-21:40",
        // 校区或季节无法判断的学校不编造作息。
        "nwpu_post" to "",
        "unknown" to "",
    )

    private fun resolve(type: String, captured: List<Triple<Int, String, String>> = emptyList()) =
        JwSourcePeriods.resolve("<html></html>", type, "", captured)

    @Test fun everyPeriodOfEachSchoolDefault() {
        for ((type, clock) in clocks) assertEquals(type, clock.split(' ').filter { it.isNotEmpty() }.mapIndexed { index, time ->
            Triple(index + 1, time.substringBefore('-'), time.substringAfter('-'))
        }, resolve(type))
        assertEquals(15 to Triple(15, "20:20", "21:00"), resolve("sues").let { it.size to it.last() })
    }

    @Test fun capturedTimesOverrideSchoolDefaults() {
        val captured = listOf(Triple(1, "09:01", "09:46"), Triple(2, "10:01", "10:46"))
        for (type in clocks.keys + listOf("sues", "shsmu")) assertEquals(type, captured, resolve(type, captured))
    }

    @Test fun nwpuPostgraduateTermHasTwentyTwoWeeks() {
        assertEquals(22, JwSourceCalendar.resolveWeekCount("<table id='sample-table-1'></table>", "nwpu_post"))
        assertEquals(0, JwSourceCalendar.resolveWeekCount("<html></html>", "unknown"))
    }
}
