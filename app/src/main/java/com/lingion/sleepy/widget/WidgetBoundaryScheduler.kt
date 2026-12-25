package com.lingion.sleepy.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.util.Log
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.ConflictLayoutEngine
import com.lingion.sleepy.util.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import com.lingion.sleepy.util.AppClock

/**
 * 课程边界刷新调度器 (设计文稿 widget-redesign-2026-09 §5)。
 *
 * FIXED 窗口的锚点/页脚在「一行结束」的瞬间变化(进行中→下一节 / 全结束→ALL_DONE),
 * 15-min 周期兜底最长晚 15+ 分钟。本调度器枚举今日在屏的窗口族实例(Today 系/
 * TwoDay 系/网格小档 — 后两者无导航, loadDataSync 目标日恒=今天), 收集全部行
 * end 分钟, 在**全局最小边界(end+1 分钟, 让「已结束」判定生效)排一颗单次闹钟**;
 * 到点 → [WidgetBoundaryReceiver] → notifyDataChanged 全量重推 → 链内自续重排。
 *
 * 权限降级 (评审 #12): S+ 无精确闹钟权限 → setAndAllowWhileIdle 静默不精确,
 * 正确性由 15-min 周期兜底保证, 不打扰用户。Boot/替换包无条件重排。
 */
object WidgetBoundaryScheduler {

    private const val TAG = "WidgetBoundaryScheduler"
    private const val RC = 7601

    /** 窗口锚点随课程边界变化的族 (WeekList/WeekView 为 HEAD 列式, 无边界语义)。 */
    internal val BOUNDARY_FAMILIES: List<Class<*>> = ALL_WIDGET_VARIANTS
        .map { it.receiverClass }
        .filter {
            TodayWidgetReceiver::class.java.isAssignableFrom(it) ||
                TwoDayWidgetReceiver::class.java.isAssignableFrom(it) ||
                it == WeekGridSmallWidgetProvider::class.java
        }

    /** 纯函数: 下一边界分钟 = min(end+1) 且 > nowMin; 无未来边界 → null。 */
    internal fun nextBoundaryMin(endMins: List<Int>, nowMin: Int): Int? =
        endMins.asSequence().map { it + 1 }.filter { it > nowMin }.minOrNull()

    internal fun nextWidePeriodBoundary(periods: List<WidePeriod>, now: LocalDateTime, capacity: Int): LocalDateTime? {
        val minute = now.hour * 60 + now.minute
        val current = WeekGridWideWindowCore.visiblePeriods(periods, minute, capacity)
        return periods.mapNotNull { it.endMinute }.filter { it in 0..1439 && it > minute }.sorted()
            .firstOrNull { WeekGridWideWindowCore.visiblePeriods(periods, it, capacity) != current }
            ?.let { now.toLocalDate().atStartOfDay().plusMinutes(it.toLong()) }
    }

    internal fun wideBoundaryEpoch(time: LocalDateTime): Long =
        time.atZone(AppClock.zone).toInstant().toEpochMilli()

    /** 课表时区下某天第 [minute] 分钟的时间戳。 */
    internal fun minuteEpoch(date: LocalDate, minute: Int): Long =
        wideBoundaryEpoch(date.atStartOfDay().plusMinutes(minute.toLong()))

    /** 行 end 分钟 — 与 FIXED 锚点同一契约 (effectiveCourseTime 真实分钟, 行取 max)。 */
    internal fun rowEndMins(courses: List<CourseEntity>, timeJson: String?): List<Int> =
        FixedWindowCore
            .entriesOf(ConflictLayoutEngine.weekLaneRows(courses, timeJson), timeJson) { 38f }
            .mapNotNull { it.endMin }

    /**
     * 重排下一边界闹钟 (幂等: 同 RC cancel+重排)。阻塞读库 (loadDataSync 内
     * runBlocking + Once 缓存) — 只允许在 IO 线程调用。
     */
    @Synchronized
    fun armNext(context: Context) {
        try {
            val awm = AppWidgetManager.getInstance(context)
            val now = LocalDateTime.now(AppClock)
            val nowMin = now.hour * 60 + now.minute
            val endMins = ArrayList<Int>()
            for (cls in BOUNDARY_FAMILIES) {
                val ids = awm.getAppWidgetIds(ComponentName(context, cls))
                for (id in ids) {
                    val data = TodayWidgetReceiver.loadDataSync(context, id)
                    if (data.isToday && data.hasTable &&
                        data.semesterStatus == DateUtils.SemesterStatus.IN_RANGE
                    ) {
                        endMins += rowEndMins(data.courses, data.timeJson)
                    }
                }
            }
            val nextMin = nextBoundaryMin(endMins, nowMin)
            val legacyTrigger = nextMin?.let { minuteEpoch(LocalDate.now(AppClock), it) }
            val candidates = mutableListOf<Long>()
            legacyTrigger?.let(candidates::add)
            // New receiver only: individual periods, not multi-period course-row ends.
            for (id in awm.getAppWidgetIds(ComponentName(context, WeekGridVerticalWidgetProvider::class.java))) {
                val source = kotlinx.coroutines.runBlocking { WidgetWeekDataLoader.resolve(id, now) } ?: continue
                val periods = WeekGridWideRenderer.periods(source.table.timeJson)
                val (_, height) = RemoteViewsWidgetHelper.computeSizeDp(awm.getAppWidgetOptions(id))
                val capacity = WeekGridWideRenderer.capacity(context, (height * context.resources.displayMetrics.density).toInt())
                nextWidePeriodBoundary(periods, now, capacity)?.let { candidates += wideBoundaryEpoch(it) }
            }
            // 跨天: 只要桌面上有小组件就把下一个零点也排进同一颗闹钟, 休眠时不靠可推迟的后台任务。
            if (ALL_WIDGET_VARIANTS.any { awm.getAppWidgetIds(ComponentName(context, it.receiverClass)).isNotEmpty() }) {
                candidates += wideBoundaryEpoch(now.toLocalDate().plusDays(1).atStartOfDay())
            }
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildPendingIntent(context)
            am.cancel(pending)
            val triggerAt = candidates.filter { it > AppClock.millis() }.minOrNull() ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                // 无精确权限 → 不精确 + 15-min 周期兜底, 静默降级 (评审 #12)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                Log.d(TAG, "inexact arm at +${(triggerAt - AppClock.millis()) / 60000}min (no exact-alarm permission)")
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                Log.d(TAG, "exact arm at +${(triggerAt - AppClock.millis()) / 60000}min (endMins=${endMins.size})")
            } else {
                // API 21/22 (Android 5): 无 Doze, setExact 即可; setExactAndAllowWhileIdle 是 API 23+
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                Log.d(TAG, "exact arm at +${(triggerAt - AppClock.millis()) / 60000}min (endMins=${endMins.size})")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "armNext failed", t)
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, RC,
            Intent(context, WidgetBoundaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

/** 边界到点 → 全量重推 (notifyDataChanged 尾部自重排下一边界, 链自续)。 */
class WidgetBoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 进程可能是被闹钟冷启动的, 不续命的话推送与下一次排闹钟会被系统杀掉。
        val pending: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdater.notifyDataChanged(context)
            } finally {
                pending?.finish()
            }
        }
    }
}
