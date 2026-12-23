package com.lingion.sleepy.widget

import com.lingion.sleepy.R
import com.lingion.sleepy.util.WeekDisplayStatus
import com.lingion.sleepy.widget.TodayDateNavCore.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** 今日课程小组件的日期导航：状态、按钮动作、标题。 */
class TodayDateNavTest {
    private val today = LocalDate.of(2026, 9, 9).toEpochDay()

    @Test
    fun `selection lives until midnight then returns to today`() {
        listOf(
            "没有状态" to null,
            "昨天的选择" to Entry(today + 1, today - 1),
            "锚点在未来" to Entry(today + 7, today + 5),
        ).forEach { (name, entry) ->
            assertEquals(name, today, TodayDateNavCore.resolveTargetEpochDay(entry, today))
            assertEquals("$name，点击后从今天起算", Entry(today + 1, today), TodayDateNavCore.shift(entry, today, 1))
        }
        assertEquals(today + 1, TodayDateNavCore.resolveTargetEpochDay(Entry(today + 1, today), today))
    }

    @Test
    fun `clicks accumulate and stop 92 days away`() {
        fun click(times: Int, delta: Long) =
            (1..times).fold(null as Entry?) { entry, _ -> TodayDateNavCore.shift(entry, today, delta) }!!
        assertEquals(today + 2, click(2, 1).selectedEpochDay)
        assertEquals(today - 2, click(2, -1).selectedEpochDay)
        assertEquals(today + 92, click(200, 1).selectedEpochDay)
        assertEquals(today - 92, click(200, -1).selectedEpochDay)
    }

    @Test
    fun `each widget keeps its own persisted selection`() {
        val raw = mutableMapOf<String, Long>()
        TodayDateNavCore.write(raw, 42, Entry(today + 1, today))
        TodayDateNavCore.write(raw, 43, Entry(today - 1, today))
        // 键名是已安装用户的落盘格式，改名会丢状态。
        assertEquals(
            setOf("today_nav_sel_42", "today_nav_anchor_42", "today_nav_sel_43", "today_nav_anchor_43"), raw.keys,
        )
        assertEquals(Entry(today + 1, today), TodayDateNavCore.read(raw, 42))
        TodayDateNavCore.delete(raw, 42)
        assertNull(TodayDateNavCore.read(raw, 42))
        assertEquals(Entry(today - 1, today), TodayDateNavCore.read(raw, 43))
        assertEquals(
            "忽略外来键、错误类型与残缺记录",
            mapOf(43 to Entry(today - 1, today)),
            TodayDateNavCore.parseAll(
                raw + mapOf("today_nav_sel_abc" to 7L, "today_nav_anchor_x" to 7L, "app_widget_1" to 9L,
                    "today_nav_sel_5" to 1L, "today_nav_sel_6" to "文本"),
            ),
        )
    }

    @Test
    fun `buttons map to distinct intents and targets`() {
        assertEquals(-1L, TodayWidgetReceiver.navDelta(TodayWidgetReceiver.ACTION_PREV_DAY))
        assertEquals(1L, TodayWidgetReceiver.navDelta(TodayWidgetReceiver.ACTION_NEXT_DAY))
        listOf(TodayWidgetReceiver.ACTION_RESET_DAY, null, "android.appwidget.action.APPWIDGET_UPDATE")
            .forEach { assertNull("$it", TodayWidgetReceiver.navDelta(it)) }

        val codes = (1..6).flatMap { id -> (0..2).map { TodayWidgetReceiver.navRequestCode(id, it) } }
        assertEquals("PendingIntent 请求码不得相互覆盖", codes.size, codes.toSet().size)
        assertFalse(TodayWidgetReceiver.navRequestCode(42, 0) == 42)

        val day = LocalDate.of(2026, 12, 10)
        val nearest = day.plusDays(2)
        assertEquals(day, TodayWidgetReceiver.resolveCenterButtonTarget(nearest, nearest, day))
        assertEquals(nearest, TodayWidgetReceiver.resolveCenterButtonTarget(day, nearest, day))
        assertNull(TodayWidgetReceiver.resolveCenterButtonTarget(day, null))
    }

    @Test
    fun `header shows the date once and offers a way back`() {
        val names = mapOf(
            R.string.today_today to "今天",
            R.string.today_nav_back_to_today to "回到今天",
            R.string.schedule_nearest_busy_day to "最近有课",
        )
        fun header(isToday: Boolean, showDate: Boolean, back: Boolean = true, nearest: Boolean = false) =
            WidgetBitmapRenderers.todayHeaderParts(
                data = WidgetData(
                    LocalDate.of(2026, 9, 9), emptyList(), "", hasTable = true, isToday = isToday,
                    weekDisplayStatus = if (nearest) WeekDisplayStatus.NEAREST_BUSY_DAY else WeekDisplayStatus.NORMAL,
                ),
                dayName = "周三", showDate = showDate, resolve = names::getValue, showBackToToday = back,
            ).let { Triple(it.title, it.rightText, it.rightIsAction) }

        assertEquals(Triple("今天 · 周三", "9/9", false), header(isToday = true, showDate = true))
        assertEquals(Triple("今天 · 周三", null, false), header(isToday = true, showDate = false))
        assertEquals(Triple("9/9 · 周三", "回到今天", true), header(isToday = false, showDate = true))
        assertEquals("关闭日期不隐藏返回入口", Triple("9/9 · 周三", "回到今天", true), header(isToday = false, showDate = false))
        assertEquals("标题已有日期，不再重复", null, header(isToday = false, showDate = true, back = false).second)
        assertEquals(Triple("最近有课 · 周三", "回到今天", true), header(isToday = false, showDate = true, nearest = true))
    }
}
