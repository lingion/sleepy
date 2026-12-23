package com.lingion.sleepy.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.ui.screen.schedule.SchedulePresentationCache
import com.lingion.sleepy.ui.screen.schedule.ScheduleState
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 首帧灰显：只用内存与磁盘缓存，不联网。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HolidayFastComputeGreyDaysTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
        AppPrefs.setHolidayGreyHoliday(context, true)
        AppPrefs.setHolidayGreyWeekend(context, true)
        AppPrefs.setHolidayIgnoreWorkday(context, true)
    }

    private fun writeDiskCache(year: Int, json: String) {
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("holiday_entries_${year}_loaded", true)
            .putString("holiday_entries_$year", json)
            .commit()
    }

    /** 2044-01-01 是周五元旦，01-03 周日补班；01-02 周六被课表自己的调休占用为上课日。 */
    @Test
    fun greyDays_combineHolidayWeekendMakeupAndTableTransfers() {
        writeDiskCache(2044, """[{"date":"2044-01-01","name":"元旦","type":"public_holiday"},
            {"date":"2044-01-03","name":"补班","type":"transfer_workday"}]""")
        val dates = (1..3).associate { it + 4 to LocalDate.of(2044, 1, it) }
        assertEquals(setOf(5, 6), HolidayManager.fastComputeGreyDays(context, dates))

        val toSaturday = listOf(HolidayTransferEntry(LocalDate.of(2044, 1, 1), LocalDate.of(2044, 1, 2), "seg"))
        assertEquals(
            emptySet<Int>(),
            HolidayManager.fastComputeGreyDays(context, dates, tableId = 1L, transfers = toSaturday),
        )

        AppPrefs.setHolidayGreyHoliday(context, false)
        AppPrefs.setHolidayGreyWeekend(context, false)
        assertEquals("开关全关", emptySet<Int>(), HolidayManager.fastComputeGreyDays(context, dates))
    }

    @Test
    fun presentationCache_reusesWeekGreyDays() {
        val table = TimeTableEntity(id = 100L, name = "表", startDate = "2025-01-06", maxWeek = 20, nodesPerDay = 12)
        val state = ScheduleState(tables = listOf(table), selectedTableId = table.id, transfers = emptyList())
        val cache = SchedulePresentationCache()
        val first = cache.weekGreyDays(context, state, 1)
        assertEquals(setOf(6, 7), first)
        assertSame(first, cache.weekGreyDays(context, state, 1))
    }

    /** 首帧偷看不允许触发磁盘读取；已加载的空年份返回空列表，未加载返回空值。 */
    @Test
    fun memorySnapshot_exposesOnlyLoadedYears() = runBlocking {
        writeDiskCache(2043, """[{"date":"2043-01-01","name":"New Year","type":"public_holiday"}]""")
        writeDiskCache(2045, "[]")
        assertNull(HolidayManager.peekYearEntries(2043))
        val entries = HolidayManager.getYearEntries(context, 2043)
        assertEquals(LocalDate.of(2043, 1, 1), entries.single().date)
        assertSame(entries, HolidayManager.peekYearEntries(2043))
        HolidayManager.getYearEntries(context, 2045)
        assertEquals(emptyList<HolidayEntry>(), HolidayManager.peekYearEntries(2045))
        assertNull(HolidayManager.peekYearEntries(2046))
    }
}
