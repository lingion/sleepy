package com.lingion.sleepy.ui.screen.today

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DailyAgendaRouteTest {
    @Test fun oldNotificationsRetainTheirAbsoluteDateAcrossMonthAndYearBoundaries() {
        val date = LocalDate.of(2026, 12, 31)
        assertEquals(date, DailyAgendaRoute.parse(date.toString()))
        assertEquals("sleepy://daily-agenda/2026-12-31", DailyAgendaRoute.identity(date))
        assertEquals("相邻两天的通知不能共用同一个 PendingIntent",
            "sleepy://daily-agenda/2027-01-01", DailyAgendaRoute.identity(date.plusDays(1)))
    }
    @Test fun malformedAndMissingDatesDoNotSilentlyOpenToday() {
        listOf(null, "", "tomorrow", "2026-02-30", "2026-13-01").forEach {
            assertNull(DailyAgendaRoute.parse(it))
        }
    }
}
