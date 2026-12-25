package com.lingion.sleepy.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import org.junit.rules.ExternalResource

/** 内存数据库加真实仓库;SleepyApp 的单例指向同一个仓库。 */
class RepositoryRule : ExternalResource() {
    lateinit var app: SleepyApp
    lateinit var db: AppDatabase
    lateinit var repo: ScheduleRepository

    override fun before() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        // 偏好的内存缓存是进程级静态量, 不清会把上一个测试类的调休映射带进来。
        AppPrefs.clearMemoryCachesForTesting()
    }

    override fun after() {
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        db.close()
    }
}
