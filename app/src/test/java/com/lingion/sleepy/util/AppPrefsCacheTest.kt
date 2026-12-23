package com.lingion.sleepy.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 偏好读写：内存缓存与失效、按课表隔离、首屏视图、最近有课日总开关。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AppPrefsCacheTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
    }

    @Test
    fun cachedCollections_returnSameInstanceAndRefreshOnWrite() {
        AppPrefs.setVisibleDays(context, setOf(1, 2, 3, 4, 5))
        assertEquals(setOf(1, 2, 3, 4, 5), AppPrefs.getVisibleDays(context))
        assertSame(AppPrefs.getVisibleDays(context), AppPrefs.getVisibleDays(context))
        AppPrefs.setVisibleDays(context, (1..7).toSet())
        assertEquals((1..7).toSet(), AppPrefs.getVisibleDays(context))

        val holiday = HolidayRange(
            "test-1", "国庆节", LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 7),
            HolidayManager.TYPE_PUBLIC_HOLIDAY, null,
        )
        AppPrefs.setHolidayRanges(context, listOf(holiday))
        assertEquals(listOf(holiday), AppPrefs.getHolidayRanges(context))
        assertSame(AppPrefs.getHolidayRanges(context), AppPrefs.getHolidayRanges(context))
        AppPrefs.setHolidayRanges(context, emptyList())
        assertEquals(emptyList<HolidayRange>(), AppPrefs.getHolidayRanges(context))

        AppPrefs.recordRecentJwSchool(context, "test_school_a")
        assertEquals(listOf("test_school_a"), AppPrefs.getRecentJwSchoolKeys(context).toList())
        assertSame(AppPrefs.getRecentJwSchoolKeys(context), AppPrefs.getRecentJwSchoolKeys(context))
    }

    @Test
    fun holidayTransfers_areCachedAndClearedPerTable() {
        fun entry(source: Int, segment: String) = listOf(
            HolidayTransferEntry(LocalDate.of(2025, 10, source), LocalDate.of(2025, 10, 11), segment)
        )
        AppPrefs.setHolidayTransfers(context, 101L, entry(4, "seg-1"))
        AppPrefs.setHolidayTransfers(context, 102L, entry(5, "seg-2"))
        assertEquals(entry(4, "seg-1"), AppPrefs.getHolidayTransfers(context, 101L))
        assertSame(AppPrefs.getHolidayTransfers(context, 101L), AppPrefs.getHolidayTransfers(context, 101L))

        AppPrefs.clearHolidayTransfers(context, 101L)
        assertEquals(emptyList<HolidayTransferEntry>(), AppPrefs.getHolidayTransfers(context, 101L))
        assertEquals(entry(5, "seg-2"), AppPrefs.getHolidayTransfers(context, 102L))
    }

    @Test
    fun startView_defaultsToCardsAndEmitsChanges() = runBlocking {
        assertEquals("cards", AppPrefs.getStartView(context))
        for (view in listOf("today", "full")) {
            AppPrefs.setStartView(context, view)
            assertEquals(view, AppPrefs.getStartView(context))
            assertEquals(view, AppPrefs.startViewFlow(context).first())
        }
    }

    @Test
    fun nearestBusyDay_masterSwitchGatesEveryScope() {
        fun scopes() = listOf(
            AppPrefs.isNearestBusyDayEnabledForSchedule(context),
            AppPrefs.isNearestBusyDayEnabledForToday(context),
            AppPrefs.isNearestBusyDayEnabledForWidgetToday(context),
            AppPrefs.isNearestBusyDayEnabledForWidgetTwoDay(context),
            AppPrefs.isNearestBusyDayEnabledForWidgetWeekGrid(context),
            AppPrefs.isNearestBusyDayEnabledForWidgetWeekList(context),
        )
        assertEquals("总开关默认关闭", List(6) { false }, scopes())
        assertEquals(NearestBusyDayTrigger.AFTER_CLASSES, AppPrefs.getNearestBusyDayTrigger(context))

        AppPrefs.setNearestBusyDay(context, true)
        assertEquals("分项默认全开", List(6) { true }, scopes())

        AppPrefs.setNearestBusyDayToday(context, false)
        AppPrefs.setNearestBusyDayWidgetWeekGrid(context, false)
        AppPrefs.setNearestBusyDayTrigger(context, AppPrefs.NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY)
        assertEquals("分项互不影响", listOf(true, false, true, true, false, true), scopes())
        assertEquals(NearestBusyDayTrigger.EMPTY_DAY, AppPrefs.getNearestBusyDayTrigger(context))
    }
}
