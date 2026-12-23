package com.lingion.sleepy.util

import com.lingion.sleepy.util.HolidayReminderPolicy.Category
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HolidayReminderPolicyTest {
    private val monday = LocalDate.of(2026, 9, 7)
    private val saturday = LocalDate.of(2026, 9, 12)
    private val holiday = LocalDate.of(2026, 10, 1)
    private val mappedHoliday = LocalDate.of(2026, 10, 3) // 周六，既是假日又被调走
    private val makeup = LocalDate.of(2026, 10, 10) // 周六补班，同时故意放进假日与映射里验证优先级

    private fun decide(date: LocalDate, gates: Set<Category>, enabled: Boolean = true, available: Boolean = true, mapped: List<LocalDate> = listOf(mappedHoliday, makeup, monday)) =
        HolidayReminderPolicy.decide(
            date = date,
            publicHolidays = setOf(holiday, mappedHoliday, makeup),
            transferWorkdays = setOf(makeup),
            transfers = mapped.map { HolidayTransferEntry(it, it.plusDays(20), "s") },
            rulesEnabled = enabled,
            publicHolidayReminder = Category.PUBLIC_HOLIDAY in gates,
            transferHolidayReminder = Category.TRANSFER_HOLIDAY in gates,
            makeupWorkdayReminder = Category.MAKEUP_WORKDAY in gates,
            ordinaryWeekendReminder = Category.ORDINARY_WEEKEND in gates,
            dataAvailable = available,
        )

    /** 每类日子只受自己的开关控制；补班优先于调休假，调休假优先于假日，假日优先于周末。 */
    @Test
    fun eachCategory_obeysOnlyItsOwnGate() {
        val gated = mapOf(
            holiday to Category.PUBLIC_HOLIDAY,
            mappedHoliday to Category.TRANSFER_HOLIDAY,
            makeup to Category.MAKEUP_WORKDAY,
            saturday to Category.ORDINARY_WEEKEND,
        )
        for ((date, category) in gated) for (gate in gated.values) {
            assertEquals(
                "$category 仅打开 $gate",
                HolidayReminderPolicy.Result(category, gate == category),
                decide(date, setOf(gate)),
            )
        }
        assertEquals(
            "普通工作日即使有映射也照常提醒",
            HolidayReminderPolicy.Result(Category.NORMAL_WEEKDAY, true),
            decide(monday, emptySet()),
        )
        assertEquals("没有调休映射时仍是假日", Category.PUBLIC_HOLIDAY, decide(mappedHoliday, emptySet(), mapped = emptyList()).category)
    }

    /** 总开关关闭或数据缺失时宁可提醒，不能漏课。 */
    @Test
    fun disabledRulesOrMissingData_alwaysRemind() {
        assertEquals(HolidayReminderPolicy.Result(Category.PUBLIC_HOLIDAY, true), decide(holiday, emptySet(), enabled = false))
        assertEquals(HolidayReminderPolicy.Result(Category.DATA_UNAVAILABLE, true), decide(holiday, emptySet(), available = false))
    }
}
