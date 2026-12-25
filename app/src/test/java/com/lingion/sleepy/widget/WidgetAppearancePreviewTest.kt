package com.lingion.sleepy.widget

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.ui.screen.widget.WidgetAppearancePreview
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = SleepyApp::class)
class WidgetAppearancePreviewTest {
    private val app get() = ApplicationProvider.getApplicationContext<SleepyApp>()
    private val today = LocalDate.of(2026, 12, 10)
    private lateinit var repo: ScheduleRepository

    @Before fun setup() {
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("database\$delegate").apply { isAccessible = true }.set(app, lazyOf(db))
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        AppClock.setAbsolute(today.atStartOfDay(AppClock.zone).toInstant().toEpochMilli())
        AppPrefs.setNearestBusyDay(app, true)
        AppPrefs.setNearestBusyDayWidgetToday(app, true)
    }

    @After fun tearDown() { AppClock.reset() }

    private suspend fun tableWithCourse(day: Int): Long {
        val tableId = repo.insertTable(TimeTableEntity(name = "Preview", startDate = "2026-12-07", isDefault = true))
        repo.insertCourses(listOf(CourseEntity(
            tableId = tableId, groupId = "real", courseName = "Real course", room = "Real room",
            day = day, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4"
        )))
        return tableId
    }

    @Test fun previewShowsRealCoursesOfTheCurrentDays() = runBlocking {
        tableWithCourse(today.dayOfWeek.value)
        val single = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today, single.date)
        assertEquals(listOf("Real course"), single.courses.map { it.courseName })
        val double = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(today, double.days.first().date)
        assertEquals(listOf("Real course"), double.days.flatMap { it.courses }.map { it.courseName })
    }

    @Test fun previewFallsForwardToTheNearestBusyDays() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        val single = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today.plusDays(2), single.date)
        assertEquals(listOf("Real course"), single.courses.map { it.courseName })
        val double = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(listOf(today.plusDays(2), today.plusDays(9)), double.days.map { it.date })
        assertEquals(2, double.days.flatMap { it.courses }.size)
    }

    @Test fun emptySchedulePreviewShowsSamplesWithoutWritingThem() = runBlocking {
        val samples = listOf(R.string.widget_preview_sample_math, R.string.widget_preview_sample_english).map(app::getString)
        val single = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today, single.date)
        assertEquals(samples, single.courses.map { it.courseName })
        val double = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(listOf(today, today.plusDays(1)), double.days.map { it.date })
        assertEquals(2, double.days.first().courses.size)
        assertTrue((single.courses + double.days.first().courses).all { it.id < 0 })
        assertTrue(repo.getAllCourses().isEmpty())
    }

    @Test fun samplePreviewsFollowTheUsersThemeAndDarkMode() = runBlocking {
        AppPrefs.setThemeKey(app, "ocean")
        AppPrefs.setThemeMode(app, AppPrefs.THEME_MODE_DARK)
        val noTable = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals("ocean", noTable.themeKey)
        assertTrue(noTable.isDark)
        repo.insertTable(TimeTableEntity(name = "Empty", startDate = "2026-12-07", isDefault = true))
        val twoDay = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals("ocean", twoDay.themeKey)
        assertTrue(twoDay.isDark)
    }

    /** 自动落在最近有课日时，按钮在“今天”与“最近有课日”间往返；明确选择次日零点失效。 */
    @Test fun nearestDayToggleRoundTripsAndExpiresAtMidnight() = runBlocking {
        val busy = today.plusDays(2)
        tableWithCourse(busy.dayOfWeek.value)
        fun shown() = TodayWidgetReceiver.loadDataSync(app, 81).date
        assertFalse(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(busy, shown())
        for (expected in listOf(today, busy, today)) {
            TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
            assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
            assertEquals(expected, TodayDateNavStore.target(app, 81, today))
            assertEquals(expected, shown())
        }

        AppClock.setAbsolute(today.plusDays(1).atStartOfDay(AppClock.zone).toInstant().toEpochMilli())
        assertFalse(TodayDateNavStore.hasNavigation(app, 81, today.plusDays(1)))
        assertEquals(busy, shown())
    }

    @Test fun nearestDayToggleDoesNothingWhenEitherSwitchIsOff() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        for ((global, widget) in listOf(false to true, true to false)) {
            AppPrefs.setNearestBusyDay(app, global)
            AppPrefs.setNearestBusyDayWidgetToday(app, widget)
            assertNull(TodayWidgetReceiver.loadDataSync(app, 81).nearestBusyTargetDate)
            TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
            assertFalse("global=$global widget=$widget", TodayDateNavStore.hasNavigation(app, 81, today))
        }
    }
}
