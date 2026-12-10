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

    @Test fun todayPreviewUsesRealCoursesFromToday() = runBlocking {
        tableWithCourse(today.dayOfWeek.value)
        val preview = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today, preview.date)
        assertEquals(listOf("Real course"), preview.courses.map { it.courseName })
    }

    @Test fun todayPreviewUsesNearestBusyDayWhenTodayIsEmpty() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        val preview = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today.plusDays(2), preview.date)
        assertEquals(listOf("Real course"), preview.courses.map { it.courseName })
    }

    @Test fun emptySchedulePreviewShowsLocalizedSamplesWithoutWritingThem() = runBlocking {
        val preview = WidgetAppearancePreview.loadToday(app, 81)
        assertEquals(today, preview.date)
        assertEquals(listOf(
            app.getString(R.string.widget_preview_sample_math),
            app.getString(R.string.widget_preview_sample_english)
        ), preview.courses.map { it.courseName })
        assertTrue(preview.courses.all { it.id < 0 })
        assertTrue(repo.getAllCourses().isEmpty())
    }

    @Test fun twoDayPreviewUsesRealTodayAndTomorrow() = runBlocking {
        tableWithCourse(today.dayOfWeek.value)
        val preview = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(today, preview.days.first().date)
        assertEquals(listOf("Real course"), preview.days.flatMap { it.courses }.map { it.courseName })
    }

    @Test fun twoDayPreviewUsesNearestBusyDaysWhenTodayAndTomorrowAreEmpty() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        val preview = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(today.plusDays(2), preview.days.first().date)
        assertEquals(listOf(today.plusDays(2), today.plusDays(9)), preview.days.map { it.date })
        assertEquals(2, preview.days.flatMap { it.courses }.size)
    }

    @Test fun refreshRoundTripPersistsExplicitNearestDayThenClearsBackToToday() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        TodayDateNavStore.select(app, 81, today, today)
        assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(today, TodayDateNavStore.target(app, 81, today))
        assertEquals(today, TodayWidgetReceiver.loadDataSync(app, 81).date)

        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(today.plusDays(2), TodayDateNavStore.target(app, 81, today))
        assertEquals(today.plusDays(2), TodayWidgetReceiver.loadDataSync(app, 81).date)

        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(today, TodayDateNavStore.target(app, 81, today))
        assertEquals(today, TodayWidgetReceiver.loadDataSync(app, 81).date)

        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(today.plusDays(2), TodayWidgetReceiver.loadDataSync(app, 81).date)
    }

    @Test fun nearestDayToggleRespectsGlobalAndTodaySwitches() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        AppPrefs.setNearestBusyDay(app, false)
        assertNull(TodayWidgetReceiver.loadDataSync(app, 81).nearestBusyTargetDate)
        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertFalse(TodayDateNavStore.hasNavigation(app, 81, today))

        AppPrefs.setNearestBusyDay(app, true)
        AppPrefs.setNearestBusyDayWidgetToday(app, false)
        assertNull(TodayWidgetReceiver.loadDataSync(app, 81).nearestBusyTargetDate)
        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertFalse(TodayDateNavStore.hasNavigation(app, 81, today))
    }

    @Test fun explicitTodayExpiresAtMidnightAndRestoresAutomaticNearestDay() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        TodayDateNavStore.select(app, 81, today, today)
        assertEquals(today, TodayWidgetReceiver.loadDataSync(app, 81).date)

        AppClock.setAbsolute(today.plusDays(1).atStartOfDay(AppClock.zone).toInstant().toEpochMilli())
        assertFalse(TodayDateNavStore.hasNavigation(app, 81, today.plusDays(1)))
        assertEquals(today.plusDays(2), TodayWidgetReceiver.loadDataSync(app, 81).date)
    }

    @Test fun automaticNearestDayReturnsToExplicitTodayWithoutBouncingBack() = runBlocking {
        tableWithCourse(today.plusDays(2).dayOfWeek.value)
        assertEquals(today.plusDays(2), TodayWidgetReceiver.loadDataSync(app, 81).date)
        TodayWidgetReceiver.toggleNearestBusyDay(app, 81)
        assertTrue(TodayDateNavStore.hasNavigation(app, 81, today))
        assertEquals(today, TodayWidgetReceiver.loadDataSync(app, 81).date)
    }

    @Test fun emptyTwoDayPreviewShowsSamplesWithoutWritingThem() = runBlocking {
        val preview = WidgetAppearancePreview.loadTwoDay(app, 81)
        assertEquals(listOf(today, today.plusDays(1)), preview.days.map { it.date })
        assertEquals(2, preview.days.first().courses.size)
        assertTrue(preview.days.first().courses.all { it.id < 0 })
        assertTrue(repo.getAllCourses().isEmpty())
    }
}
