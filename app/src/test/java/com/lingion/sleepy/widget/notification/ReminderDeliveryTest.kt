package com.lingion.sleepy.widget.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 提醒的投递链路: 通知编号、流体云兜底、闹钟附加数据、接收器存活与时间变更。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class ReminderDeliveryTest {
    private val app get() = ApplicationProvider.getApplicationContext<SleepyApp>()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Before
    fun setup() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AppPrefs.setReminderEnabled(app, true)
        AppPrefs.setBeforeClassEnabled(app, true)
        AppPrefs.setDailyReminderEnabled(app, true)
        AppPrefs.setTodayReminderEnabled(app, true)
        AppPrefs.setTomorrowReminderEnabled(app, true)
    }

    private fun banner(courseId: Long) = Intent()
        .putExtra("courseName", "课$courseId")
        .putExtra("courseId", courseId)

    @Test
    fun `流体云模式下非当前课表退回横幅, 同时段两门课各占一条通知`() {
        AppPrefs.setBeforeClassMode(app, AppPrefs.BEFORE_CLASS_MODE_FLUID)
        val receiver = BeforeClassNotifyReceiver()
        receiver.handle(app, banner(7), null, ownerTableId = 2L, currentTableId = 1L)
        receiver.handle(app, banner(8), null, ownerTableId = 2L, currentTableId = 1L)

        val posted = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertEquals("课7", shadowOf(posted.getNotification(2007)).contentTitle)
        assertEquals("课8", shadowOf(posted.getNotification(2008)).contentTitle)
    }

    @Test
    fun `课前闹钟保留整数节次号`() {
        AndroidBeforeClassAlarmPort(app).setExact(107, System.currentTimeMillis() + 60_000, mapOf("startNode" to 3))

        val saved = alarms.scheduledAlarms.map { shadowOf(it.operation).savedIntent }
            .single { it.component?.className == BeforeClassNotifyReceiver::class.java.name }
        assertEquals(3, saved.getIntExtra("startNode", 0))
    }

    @Test
    fun `摘要与开机接收器在协程结束前保持广播存活`() {
        val cases: List<Pair<BroadcastReceiver, Intent>> = listOf(
            DailyNotifyReceiver() to Intent(),
            TomorrowNotifyReceiver() to Intent(),
            BootReceiver() to Intent(Intent.ACTION_BOOT_COMPLETED),
            BootReceiver() to Intent(Intent.ACTION_TIME_CHANGED),
            BootReceiver() to Intent(Intent.ACTION_TIMEZONE_CHANGED),
        )
        for ((receiver, intent) in cases) {
            receiver.onReceive(app, intent)
            assertTrue("${receiver.javaClass.simpleName} ${intent.action}", shadowOf(receiver).wentAsync())
        }
    }

    @Test
    fun `每日摘要触发后续排下一天的单次闹钟`() {
        DailyNotifyReceiver().onReceive(app, Intent())

        val next = alarms.scheduledAlarms.single {
            shadowOf(it.operation).savedIntent.component?.className == DailyNotifyReceiver::class.java.name
        }
        assertEquals(0L, next.intervalMs)
    }

    @Test
    fun `清单订阅了时间与时区变更`() {
        for (action in listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val matches = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertTrue(action, matches.any { it.activityInfo.name == BootReceiver::class.java.name })
        }
    }
}
