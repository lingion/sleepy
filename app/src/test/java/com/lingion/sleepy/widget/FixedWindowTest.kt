package com.lingion.sleepy.widget

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.ConflictLayoutEngine
import com.lingion.sleepy.widget.FixedWindowCore.Mode
import com.lingion.sleepy.widget.FixedWindowCore.Status
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 固定窗口(默认不滚动)的取行规则, 以及四族小组件各自的高度口径。 */
class FixedWindowTest {
    private data class Shown(
        val ids: List<Long>, val hidden: Int = 0, val footer: Boolean = false, val status: Status = Status.NONE,
    )

    private fun shown(result: FixedWindowCore.WindowResult) = Shown(
        result.visible.flatMap { entry -> entry.row.courses.map { it.id } },
        result.hiddenAheadCourses, result.footer, result.status,
    )

    private fun min(time: String) = time.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    private fun course(id: Long, start: String, end: String, node: Int = id.toInt() * 2 - 1, step: Int = 1) = CourseEntity(
        id = id, groupId = "g$id", tableId = 1L, courseName = "课$id",
        day = 1, startNode = node, step = step, startWeek = 1, endWeek = 20, color = "blue",
        ownTime = true, isIrregularTime = true, startTime = start, endTime = end,
    )

    /** 从 08:00 起首尾相接的 n 节课, 每节 100 分钟。 */
    private fun courses(n: Int) = (0 until n).map { i ->
        fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)
        course(i + 1L, clock(480 + i * 100), clock(580 + i * 100))
    }

    @Test
    fun `window keeps whole rows from the anchor and never reports a broken time as finished`() {
        val three = courses(3)
        val overlap = listOf(
            course(1, "10:00", "11:40", node = 1, step = 2),
            course(2, "10:00", "12:30", node = 2, step = 2),
        )
        data class Case(
            val name: String, val courses: List<CourseEntity>, val now: String?, val availH: Float,
            val expected: Shown, val rowH: Float = 38f, val gap: Float = 0f, val footerH: Float = FixedWindowCore.FOOTER_H_DP,
        )
        val cases = listOf(
            Case("无课", emptyList(), "10:00", 198f, Shown(emptyList())),
            Case("全部下课, 即使放得下", three, "21:00", 198f, Shown(emptyList(), status = Status.ALL_DONE)),
            Case("时间不可解析", listOf(course(9, "", "", node = 1)), "23:00", 198f, Shown(listOf(9))),
            Case("恰在此刻下课算已结束", three, "09:40", 198f, Shown(listOf(2, 3))),
            Case("一行预算锚定进行中", three, "10:30", 38f, Shown(listOf(2), hidden = 1)),
            Case("锚行超高也保留", three, "10:30", 38f, Shown(listOf(2), hidden = 1), rowH = 100f),
            Case("冲突行整体进出", overlap + course(3, "14:00", "15:40"), "10:30", 38f, Shown(listOf(1, 2), hidden = 1)),
            Case("进行中按真实分钟而非节次", listOf(course(1, "14:00", "15:40"), course(2, "08:00", "09:40")), "08:30", 198f, Shown(listOf(2))),
            Case("最近将来按真实分钟", listOf(course(1, "14:00", "15:40"), course(2, "09:00", "09:40")), "08:30", 198f, Shown(listOf(2))),
            Case("课间跳过已结束的课", listOf(three[0], course(2, "14:00", "15:40")), "12:00", 198f, Shown(listOf(2))),
            Case("非今日从首行起", three, null, 38f, Shown(listOf(1), hidden = 2)),
            Case("隐藏课程显示页脚", three, null, 106f, Shown(listOf(1, 2), hidden = 1, footer = true), gap = 10f),
            Case("差四 dp 放不下第二行", courses(2), null, 72f, Shown(listOf(1), hidden = 1, footer = true)),
            Case("恰好两行", courses(2), null, 76f, Shown(listOf(1, 2))),
            Case("页脚不占高时画满两行", courses(4), null, 86f, Shown(listOf(1, 2), hidden = 2, footer = true), gap = 10f, footerH = 0f),
            Case("页脚占高时让出一行", courses(4), null, 86f, Shown(listOf(1), hidden = 3, footer = true), gap = 10f),
            Case("不足一行仍保首行", three, null, 30f, Shown(listOf(1), hidden = 2, footer = true), gap = 10f, footerH = 0f),
        )
        for (case in cases) {
            val entries = FixedWindowCore.entriesOf(ConflictLayoutEngine.weekLaneRows(case.courses), null) { case.rowH }
            val mode = if (case.now == null) Mode.HEAD else Mode.TIME_WINDOW
            val result = FixedWindowCore.window(entries, case.availH, mode, case.now?.let(::min), case.gap, case.footerH)
            assertEquals(case.name, case.expected, shown(result))
        }
        val row = FixedWindowCore.entriesOf(ConflictLayoutEngine.weekLaneRows(overlap), null) { 38f }.single()
        assertEquals("行时间取并集", min("10:00") to min("12:30"), row.startMin to row.endMin)
        val byNode = course(1, "", "").copy(ownTime = false, isIrregularTime = false)
        assertEquals("按节次上课的课取作息表时间", 330 to 345,
            FixedWindowCore.courseStartEndMin(byNode, """[{"node":1,"start":"05:30","end":"05:45"}]"""))
    }

    @Test
    fun `today window follows widget height and current time`() {
        data class Case(val height: Float, val count: Int, val now: String?, val expected: Shown)
        for (case in listOf(
            Case(40f, 5, "07:00", Shown(listOf(1), hidden = 4, footer = true)),
            Case(80f, 5, "07:00", Shown(listOf(1), hidden = 4, footer = true)),
            Case(110f, 5, null, Shown(listOf(1), hidden = 4, footer = true)),
            Case(160f, 5, "07:00", Shown(listOf(1, 2, 3), hidden = 2, footer = true)),
            Case(160f, 5, "11:50", Shown(listOf(3, 4, 5))),
            Case(160f, 2, "23:00", Shown(emptyList(), status = Status.ALL_DONE)),
            Case(600f, 5, "07:00", Shown(listOf(1, 2, 3, 4, 5))),
        )) {
            val data = WidgetData(LocalDate.now(AppClock), courses(case.count), timeJson = "", hasTable = true)
            assertEquals("$case", case.expected, shown(TodayWidgetReceiver.computeTodayWindow(data, case.height, case.now?.let(::min))))
        }
    }

    @Test
    fun `two day columns are windowed independently and only today can be all done`() {
        val today = LocalDate.now(AppClock)
        fun windows(first: Int, second: Int, height: Float, now: String?, footerH: Float = FixedWindowCore.FOOTER_H_DP) =
            TwoDayWidgetReceiver.computeTwoDayWindows(
                TwoDayData(listOf(DayData(today, 1, courses(first), ""), DayData(today.plusDays(1), 2, courses(second), "")), hasTable = true),
                height, now?.let(::min), footerH,
            ).map(::shown)
        fun cut(count: Int, visible: Int, footer: Boolean = true) =
            Shown((1L..visible).toList(), hidden = count - visible, footer = footer)
        val done = Shown(emptyList(), status = Status.ALL_DONE)
        assertEquals(listOf(cut(4, 2), cut(3, 2)), windows(4, 3, 160f, "07:00"))
        assertEquals(listOf(done, cut(5, 2)), windows(2, 5, 160f, "23:00"))
        assertEquals(listOf(done, Shown(emptyList())), windows(2, 0, 160f, "23:00"))
        assertEquals("预览不带当前时刻", cut(2, 2, footer = false), windows(2, 0, 160f, null).first())
        for (height in listOf(40f, 80f)) {
            assertEquals("$height", listOf(cut(4, 1, footer = false), cut(3, 1, footer = false)), windows(4, 3, height, "07:00"))
        }
        assertEquals(listOf(cut(4, 4, footer = false), cut(3, 3, footer = false)), windows(4, 3, 600f, "07:00"))
        assertEquals("胶囊隐藏时收回页脚高度", listOf(1, 2), listOf(FixedWindowCore.FOOTER_H_DP, 0f).map { footerH ->
            windows(5, 0, 140f, "07:00", footerH).first().ids.size
        })
    }

    @Test
    fun `week columns are windowed from their first course without an all done state`() {
        fun day(count: Int) = DayData(LocalDate.now(AppClock), 1, courses(count), "")
        fun list(height: Float, status: Float, vararg counts: Int) =
            WeekListWidgetReceiver.computeWeekListWindows(counts.map(::day), height, status).map(::shown)
        fun view(height: Float, count: Int, titleLines: Int = 1) =
            WeekViewWidgetReceiver.computeWeekViewWindows(listOf(day(count)), height, 0f, 12f) { titleLines * 12f + 3f }
                .map(::shown).single()
        val oneOfFive = Shown(listOf(1), hidden = 4, footer = true)
        assertEquals("各列互不影响", listOf(oneOfFive, Shown(listOf(1, 2))), list(110f, 0f, 5, 2))
        assertEquals("状态行挤掉页脚", listOf(oneOfFive.copy(footer = false)), list(110f, 16f, 5))
        assertEquals(Shown(listOf(1, 2), hidden = 3, footer = true), view(110f, 5))
        assertEquals("折行标题计入高度", oneOfFive, view(110f, 5, titleLines = 2))
        assertEquals(Shown(listOf(1, 2, 3)), view(110f, 3))
        for (height in listOf(40f, 80f)) {
            assertEquals("$height", listOf(oneOfFive.copy(footer = false)), list(height, 0f, 5))
            assertEquals("$height", oneOfFive.copy(footer = false), view(height, 5))
        }
        assertEquals(listOf(Shown((1L..5).toList())), list(600f, 0f, 5))
        assertEquals(Shown((1L..5).toList()), view(600f, 5))
    }

    @Test
    fun `today bottom bar needs room for its capsule and buttons`() {
        fun fits(width: Int, today: Boolean, capsule: Boolean, nav: Boolean = true) =
            TodayWidgetReceiver.bottomBarWideFits(width, isToday = today, navEnabled = nav, showCapsule = capsule)
        for ((expected, today, capsule) in listOf(
            Triple(140, true, true), Triple(192, false, true), Triple(100, true, false), Triple(152, false, false),
        )) {
            assertEquals("today=$today capsule=$capsule", listOf(false, true), listOf(expected - 1, expected).map { fits(it, today, capsule) })
        }
        assertEquals("最近忙日目标占第三个按钮", listOf(false, true), listOf(191, 192).map {
            TodayWidgetReceiver.bottomBarWideFits(it, isToday = true, navEnabled = true, showCenterButton = true)
        })
        assertEquals("无翻页键或宽度未知", listOf(true, true, true),
            listOf(fits(60, true, true, nav = false), fits(0, false, true), fits(-1, true, true)))
    }
}
