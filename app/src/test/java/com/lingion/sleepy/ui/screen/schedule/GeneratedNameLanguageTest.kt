package com.lingion.sleepy.ui.screen.schedule

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.awaitOnMainLooper
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 写进用户数据的默认名称按应用内语言生成, 不按系统语言。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en", application = SleepyApp::class)
class GeneratedNameLanguageTest {
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var model: ScheduleViewModel
    private lateinit var previousLocale: Locale
    private lateinit var previousLanguage: String

    @Before fun setup() {
        previousLocale = Locale.getDefault()
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }
            .set(app, lazyOf(ScheduleRepository(db)))
        previousLanguage = AppPrefs.getLanguage(app)
        AppPrefs.setLanguage(app, "zh-CN")
        AppPrefs.clearCurrentTableId(app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        model = ScheduleViewModel()
    }

    @After fun cleanup() {
        val modelJob = model.viewModelScope.coroutineContext[Job]!!
        modelJob.cancel()
        awaitOnMainLooper { modelJob.isCompleted }
        runBlocking { modelJob.cancelAndJoin() }
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        AppPrefs.clearCurrentTableId(app)
        AppPrefs.setLanguage(app, previousLanguage)
        Locale.setDefault(previousLocale)
        db.close()
    }

    @Test fun newTimetableNameFollowsAppLanguage() {
        var id: Long? = null
        model.viewModelScope.launch {
            id = model.createEmptyTable(commitSelection = false, notifyWidgets = false)
        }
        awaitOnMainLooper { id != null }
        val name = runBlocking { db.timeTableDao().getById(id!!)!!.name }
        assertTrue(name, name.matches(Regex("默认\\d+")))
    }
}
