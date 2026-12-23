package com.lingion.sleepy.ui.component

import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.screen.schedule.ScheduleFloatWeekEffect
import com.lingion.sleepy.ui.screen.schedule.ScheduleWeekPager
import com.lingion.sleepy.ui.screen.schedule.ScheduleWeekSelectionEffect
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Contract for the long-press float interaction: the card lifts above the grid with a blurred
 * backdrop and a popup (edit / delete), may be resized by its edges (pending until confirmed,
 * contract D), drags to a new cell where the drop asks before moving (contract C, resolved via
 * the onResult callback), and one continuous press can lift-then-drag without lifting the
 * finger (contract A). Empty cells open the add capsule only on long-press in float mode
 * (contract B); legacy tap-open stays for the non-float grid.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class CourseOccurrenceFloatDragTest {
    @get:Rule val compose = createComposeRule()
    private val course = CourseEntity(id = 7, tableId = 1, groupId = "math", courseName = "FloatMath",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")
    private val other = CourseEntity(id = 8, tableId = 1, groupId = "eng", courseName = "OtherCourse",
        day = 3, startNode = 4, step = 1, startWeek = 1, endWeek = 16, color = "#FF00A000")
    private val slots = TimeTableUtils.timeSlotsFor(TimeTableUtils.DEFAULT_TIME_JSON)
    private val state = CourseFloatState()
    private val moves = mutableListOf<Move>()
    private val deleted = mutableListOf<Long>()
    private val longPressed = mutableListOf<Long>()
    private val occurrenceEdited = mutableListOf<Long>()
    private val dedicatedEdit = mutableStateOf(false)
    private val edgeCalls = mutableListOf<Int>()
    // 单网格的翻页替身: currentWeek 跟住 floatState.week, 模拟换宿主。
    private val hostWeek = mutableIntStateOf(1)
    private var clicks = 0
    // 落库回调: true=已保存收层, false=否决弹回, null=等待用户确认。
    private var saved: Boolean? = true

    data class Move(val id: Long, val day: Int, val node: Int, val step: Int,
        val resizeOnly: Boolean = false, val week: Int = 1)

    private fun grid(
        courses: List<CourseEntity> = listOf(course),
        floatEnabled: Boolean = true,
        floatMaxWeek: Int = 0,
        height: Int = 640,
        dark: Boolean = false,
    ) = compose.setContent {
        SleepyThemeProvider(darkTheme = dark, themeKey = "default") {
            Box(Modifier.size(360.dp, height.dp)) {
                CardsGridView(courses = courses, modifier = Modifier.testTag("grid-surface"),
                    timeSlots = slots, floatState = state, currentWeek = hostWeek.intValue,
                    onQuickAdd = { _, _, _ -> },
                    onOccurrenceMove = if (!floatEnabled) null else { c, d, n, s, resizeOnly, result ->
                        moves.add(Move(c.id, d, n, s, resizeOnly, state.week)); saved?.let(result)
                    },
                    onOccurrenceDelete = { deleted.add(it.id) },
                    onOccurrenceEdit = if (dedicatedEdit.value) { { occurrenceEdited.add(it.id) } } else null,
                    onEdgeDrag = { edgeCalls.add(it); hostWeek.intValue = state.week },
                    floatMaxWeek = floatMaxWeek,
                    onCourseClick = { clicks++ }, onCourseLongClick = { longPressed.add(it.id) })
            }
        }
    }

    private val card get() = compose.onNodeWithTag("float-card")
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun lift(name: String = "FloatMath") =
        compose.onNodeWithText(name).performTouchInput { longClick() }
    private fun assertLifted(shown: Boolean) {
        for (tag in listOf("float-card", "float-popup", "float-backdrop")) compose.onNodeWithTag(tag).apply {
            if (shown) assertIsDisplayed() else assertDoesNotExist()
        }
        compose.runOnIdle { assertEquals(shown, state.active); assertFalse(state.dragging) }
    }

    /** 浮起后重新按住卡片, 把卡顶与中心对到目标格; 不松手。 */
    private fun dragTo(day: Int, node: Int, overshoot: Offset = Offset.Zero) {
        val from = bounds("float-card")
        val target = bounds("add-course-$day-$node")
        card.performTouchInput {
            down(center)
            moveBy(Offset(target.center.x - from.center.x, target.top - from.top), 300)
            if (overshoot != Offset.Zero) moveBy(overshoot, 200)
        }
    }
    private fun release() = compose.onRoot().performTouchInput { up() }
    private fun takeMoves() = compose.runOnIdle { moves.toList().also { moves.clear() } }

    /** 底边下拖一行: 跨度变成三节, 但不落库。 */
    private fun stretchBottomHandle() {
        val rowHeight = bounds("add-course-1-3").top - bounds("add-course-1-2").top
        compose.onNodeWithTag("float-bottom", useUnmergedTree = true).performTouchInput {
            swipe(center, center + Offset(0f, rowHeight), 300)
        }
        compose.runOnIdle {
            assertEquals(3, state.endNode)
            assertTrue(state.spanChanged)
            assertTrue(moves.isEmpty())
        }
    }

    @Test fun pressesRouteToDetailMenuActionsOrDismissal() {
        grid()
        compose.onNodeWithText("FloatMath").performTouchInput { down(center); up() }
        compose.runOnIdle { assertEquals(1, clicks); assertFalse(state.active) }

        lift()
        assertLifted(true)
        compose.onNodeWithTag("add-course-3-2").performTouchInput { click() }
        assertLifted(false)
        compose.onNodeWithTag("quick-add-capsule").assertDoesNotExist()
        compose.runOnIdle { assertTrue(longPressed.isEmpty() && deleted.isEmpty()) }

        lift()
        compose.onNodeWithTag("float-delete").performClick()
        compose.runOnIdle { assertEquals(listOf(7L), deleted); assertTrue(longPressed.isEmpty()) }
        assertLifted(false)

        lift()
        compose.onNodeWithTag("float-edit").performClick()
        compose.runOnIdle { assertEquals(listOf(7L), longPressed) }
        assertLifted(false)

        // 提供直达回调后, 「调整本次」不再借用长按通道。
        compose.runOnIdle { dedicatedEdit.value = true }
        lift()
        compose.onNodeWithTag("float-edit").performClick()
        compose.runOnIdle { assertEquals(listOf(7L), occurrenceEdited); assertEquals(1, longPressed.size) }
        assertLifted(false)

        compose.onNodeWithTag("add-course-3-2").performTouchInput { click() }
        compose.onNodeWithTag("quick-add-capsule").assertDoesNotExist()
        compose.onNodeWithTag("add-course-3-2").performTouchInput { longClick() }
        compose.onNodeWithTag("quick-add-capsule").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, clicks); assertTrue(moves.isEmpty()) }
    }

    @Test fun gridWithoutMoveSupportKeepsLongPressEditAndTapToAdd() {
        grid(floatEnabled = false)
        lift()
        compose.onNodeWithTag("float-popup").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(7L), longPressed) }
        compose.onNodeWithTag("add-course-3-2").performTouchInput { click() }
        compose.onNodeWithTag("quick-add-capsule").assertIsDisplayed()
    }

    @Test fun oneContinuousPressIgnoresJitterThenDragsAndDimsOnlyItsOrigin() {
        // 同列不相交的课各自成卡; 作息里已不存在的节次静默跳过, 不能越界崩溃。
        grid(courses = listOf(course, other, other.copy(id = 9, startNode = 1, courseName = "SameDay"),
            other.copy(id = 10, startNode = 99, courseName = "StaleNode")))
        compose.onNodeWithText("SameDay").assertIsDisplayed()
        compose.onNodeWithText("StaleNode").assertDoesNotExist()
        val text = compose.onNodeWithText("FloatMath").fetchSemanticsNode().boundsInRoot
        val origin = bounds("add-course-1-1")
        val target = bounds("add-course-4-4")
        compose.onNodeWithText("FloatMath").performTouchInput {
            down(center)
            moveTo(center, delayMillis = 900)
            moveBy(Offset(24f, 18f), 100) // 30px, 未越过 32px 死区
        }
        assertLifted(true)
        compose.runOnIdle {
            assertEquals(state.originX, state.x)
            assertEquals(state.originY, state.y)
        }
        compose.onNodeWithTag("float-dim").assertDoesNotExist()
        card.performTouchInput {
            moveBy(Offset(target.center.x - text.center.x - 24f, target.top - origin.top - 18f), 300)
        }
        compose.runOnIdle { assertTrue(state.dragging) }
        compose.onNodeWithTag("float-popup").assertDoesNotExist()
        compose.onAllNodesWithTag("float-dim").assertCountEquals(1)
        release()
        assertEquals(listOf(Move(7, 4, 4, 2)), takeMoves())
        assertLifted(false)
        compose.onNodeWithTag("float-dim").assertDoesNotExist()
    }

    @Test fun rejectedAndOutOfRangeDropsSpringBackWhileHorizontalOverflowClampsToTheLastDay() {
        grid()
        lift()
        val home = bounds("float-card").top
        saved = false
        dragTo(3, 4); release()
        assertEquals(listOf(Move(7, 3, 4, 2)), takeMoves())
        assertLifted(true)
        assertEquals(home, bounds("float-card").top, 0.5f)

        // 卡顶越到第 12 节, 两节跨度放不下: 不提交并弹回。
        saved = true
        dragTo(7, 4, overshoot = Offset(0f, 900f)); release()
        assertTrue(takeMoves().isEmpty())
        assertLifted(true)
        assertEquals(home, bounds("float-card").top, 0.5f)

        dragTo(7, 4, overshoot = Offset(120f, 0f)); release()
        assertEquals(listOf(Move(7, 7, 4, 2)), takeMoves())
        assertLifted(false)
    }

    @Test fun stretchedSpanWaitsForConfirmationAndSurvivesADrag() {
        grid()
        lift()
        stretchBottomHandle()
        saved = false
        compose.onNodeWithTag("add-course-3-2").performTouchInput { click() }
        assertEquals(listOf(Move(7, 1, 1, 3, resizeOnly = true)), takeMoves())
        assertLifted(true)
        compose.runOnIdle {
            assertEquals("否决后恢复原跨度", 2, state.endNode)
            assertFalse(state.spanChanged)
            assertEquals(state.originY, state.y)
        }

        saved = true
        stretchBottomHandle()
        compose.onNodeWithTag("add-course-3-2").performTouchInput { click() }
        assertEquals(listOf(Move(7, 1, 1, 3, resizeOnly = true)), takeMoves())
        assertLifted(false)

        lift()
        stretchBottomHandle()
        dragTo(3, 1); release()
        assertEquals(listOf(Move(7, 3, 1, 3)), takeMoves())

        // 拖回原起点也不是空操作: 跨度变了就要提交。
        lift()
        stretchBottomHandle()
        card.performTouchInput {
            down(center)
            moveBy(Offset(160f, 0f), 150)
            moveBy(Offset(-160f, 0f), 150)
            up()
        }
        assertEquals(listOf(Move(7, 1, 1, 3)), takeMoves())
        assertLifted(false)
    }

    @Test fun returningToTheOriginClosesWithoutSavingUnlessTheWeekChanged() {
        saved = null
        grid()
        fun outAndBack() {
            lift()
            card.performTouchInput {
                down(center)
                moveBy(Offset(160f, 0f), 150)
                moveBy(Offset(-160f, 0f), 150)
            }
            compose.runOnIdle { assertTrue(state.dragging) }
        }
        outAndBack()
        compose.mainClock.autoAdvance = false
        release()
        repeat(24) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            compose.onNodeWithTag("float-popup").assertDoesNotExist()
            compose.onNodeWithTag("float-backdrop").assertDoesNotExist()
        }
        compose.mainClock.autoAdvance = true
        assertLifted(false)
        assertTrue("没有改动就不能走保存", takeMoves().isEmpty())

        saved = true
        outAndBack()
        compose.runOnIdle { state.week = 2; hostWeek.intValue = 2 }
        release()
        assertEquals(listOf(Move(7, 1, 1, 2, week = 2)), takeMoves())
        assertLifted(false)
    }

    /** 边缘轮询在进入拖拽或换页后重启, 先放行两拍。 */
    private fun flushEdgePolling() {
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(FLOAT_EDGE_DWELL_STEP_MS * 2)
    }
    private fun dwell(extra: Long = 0) = compose.mainClock.advanceTimeBy(FLOAT_EDGE_DWELL_MS + extra)

    /** 以 state 真值把卡中心开到 targetCx.dp; 首程会被拖拽 slop 吃掉一段, 所以重读补差。 */
    private fun driveCxTo(targetCx: Int) {
        repeat(3) {
            val delta = compose.runOnIdle {
                with(compose.density) { (targetCx.dp - state.x - state.width / 2f).toPx() }
            }
            if (kotlin.math.abs(delta) <= 1f) return
            card.performTouchInput { moveBy(Offset(delta, 0f), 20) }
        }
    }
    private fun assertPaging(week: Int, dir: Int, vararg calls: Int) = compose.runOnIdle {
        assertEquals("week", week, state.week)
        assertEquals("edgeDir", dir, state.edgeDir)
        assertEquals(calls.toList(), edgeCalls)
    }

    @Test fun holdingAnEdgeFlipsOnePagePerDwellUntilRetracted() {
        grid(floatMaxWeek = 16)
        lift()
        val start = bounds("float-card")
        // 抓住卡片右侧: 手指已到屏缘, 卡中心仍在触发线内。
        card.performTouchInput {
            down(Offset(width - 2f, height / 2f))
            moveBy(Offset(358.dp.toPx() - (start.right - 2f), 0f), 100)
        }
        flushEdgePolling()
        assertPaging(1, 1)
        compose.onNodeWithTag("float-peek-right").assertExists()
        dwell()
        assertPaging(2, 1, 1)
        dwell(100)
        assertPaging(3, 1, 1, 1)
        dwell(100)
        assertPaging(4, 1, 1, 1, 1)
        driveCxTo(180)
        flushEdgePolling()
        dwell(1_000)
        assertPaging(4, 0, 1, 1, 1)
        release()
        assertEquals(listOf(Move(7, 3, 1, 2, week = 4)), takeMoves())
        assertLifted(false)
    }

    @Test fun edgeZonesAreMirroredAndChangingDirectionRestartsTheDwell() {
        hostWeek.intValue = 2
        grid(floatMaxWeek = 16)
        lift()
        card.performTouchInput { down(center) }
        driveCxTo(20)
        flushEdgePolling(); dwell(500)
        assertPaging(2, 0)
        driveCxTo(5)
        flushEdgePolling(); dwell()
        assertPaging(1, -1, -1)
        compose.onNodeWithTag("float-peek-left").assertExists() // 第一周左侧没有更多页

        driveCxTo(355)
        dwell(-100)
        assertPaging(1, 1, -1)
        compose.mainClock.advanceTimeBy(200)
        assertPaging(2, 1, -1, 1)
        release()
    }

    @Test fun sundayColumnIsADropTargetButTheEdgeZoneFollowsTheFinger() {
        grid(floatMaxWeek = 16)
        lift()
        card.performTouchInput {
            down(center)
            moveBy(Offset(330.dp.toPx(), 40f), 100)
        }
        flushEdgePolling()
        compose.runOnIdle {
            assertTrue(state.dragging)
            assertNull("翻页带内不吸附周日", state.dropTarget)
            assertEquals(state.x, state.snapX)
        }
        driveCxTo(320)
        flushEdgePolling()
        compose.runOnIdle { assertEquals(6, state.dropTarget?.dayIndex) }
        dwell(500)
        assertPaging(1, 0)
        release()
        assertEquals(listOf(Move(7, 7, 1, 2)), takeMoves())
    }

    @Test fun semesterEndsBlockPagingOnlyInsideTheEdgeZone() {
        grid(floatMaxWeek = 16)
        for ((week, cx, dir) in listOf(Triple(1, 5, -1), Triple(16, 355, 1))) {
            compose.runOnIdle { hostWeek.intValue = week }
            lift()
            card.performTouchInput { down(center); moveBy(Offset(20.dp.toPx(), 0f), 50) }
            flushEdgePolling()
            compose.runOnIdle {
                assertTrue(state.dragging)
                assertEquals("week $week: 未到边缘不得提示", 0, state.edgeBlocked)
                assertEquals(0f, state.peekProgress)
            }
            driveCxTo(cx)
            flushEdgePolling()
            dwell(500)
            compose.runOnIdle {
                assertEquals(dir, state.edgeBlocked)
                assertEquals(1f, state.peekProgress)
                assertEquals(week, state.week)
                assertTrue(edgeCalls.isEmpty())
            }
            compose.onNodeWithTag(if (dir < 0) "float-peek-left" else "float-peek-right").assertExists()
            release()
            compose.runOnIdle { state.dismiss() }
        }
    }

    /** #300: 换一门课浮起时直接到位, 自由拖拽也不经过补间。 */
    @Test fun liftingAnotherCourseAndFreeDragBothSkipPositionTweens() {
        grid(courses = listOf(course.copy(step = 1), other))
        val first = compose.onNodeWithText("FloatMath").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("OtherCourse").fetchSemanticsNode().boundsInRoot
        lift()
        val (x, y) = compose.runOnIdle { state.x to state.y }
        lift("OtherCourse")
        compose.runOnIdle {
            assertEquals("OtherCourse", state.course?.courseName)
            with(compose.density) {
                assertEquals(second.left - first.left, (state.x - x).toPx(), 1f)
                assertEquals(second.top - first.top, (state.y - y).toPx(), 1f)
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            state.dragging = true
            state.dropTarget = null
            state.x = 280.dp; state.y = 180.dp
            state.snapX = state.x; state.snapY = state.y
        }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(state.anchorRootLeftPx + with(compose.density) { 280.dp.toPx() },
            bounds("float-card").left, 1f)
    }

    /** scrollBy 是挂起调用, 必须逐拍推进才能走完帧管线。 */
    private fun settleAutoScroll() =
        repeat(30) { compose.mainClock.advanceTimeBy(50L); compose.waitForIdle() }

    @Test fun verticalEdgesAutoScrollBothWaysAndStopAtTheTop() {
        grid(height = 400)
        lift()
        card.performTouchInput { down(center); moveBy(Offset(0f, 220.dp.toPx()), 10) }
        settleAutoScroll()
        compose.runOnIdle {
            assertEquals(1, state.lastDragDirY)
            assertTrue("滚动应带动卡片越过手势位移: ${state.y}", state.y > 300.dp)
            assertTrue("锚点应随滚动更新: ${state.anchorScrollDp}", state.anchorScrollDp > 100.dp)
        }
        card.performTouchInput { moveBy(Offset(0f, -400.dp.toPx()), 10) }
        settleAutoScroll()
        compose.runOnIdle {
            assertEquals(-1, state.lastDragDirY)
            assertEquals("回到顶端即停", 0.dp, state.anchorScrollDp)
        }
        release()
    }

    /** #275: 长卡同时压住上下触发区时按手势方向单向滚动。 */
    @Test fun aCardTouchingBothVerticalEdgesScrollsInTheDragDirection() {
        grid(courses = listOf(course.copy(step = 6)), height = 400)
        lift()
        card.performTouchInput { down(center); moveBy(Offset(0f, 40.dp.toPx()), 10) }
        settleAutoScroll()
        compose.runOnIdle {
            assertEquals(1, state.lastDragDirY)
            assertTrue("${state.y}", state.y > 200.dp)
            assertTrue("${state.anchorScrollDp}", state.anchorScrollDp > 100.dp)
        }
        release()
    }

    @Test fun scaledBackdropCoversTheRoundedSurfaceAndClearsWhileDragging() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val originalScale = AppPrefs.getGridScale(context)
        try {
            AppPrefs.setGridScale(context, 1.1f)
            grid(dark = true)
            fun surface() = compose.onNodeWithTag("grid-surface").captureToImage().toPixelMap()
            val before = surface()
            lift()
            val lifted = surface()
            assertEquals("遮罩覆盖整张面板，包含内边距", bounds("grid-surface"), bounds("float-backdrop"))
            for (x in listOf(1, before.width - 2)) for (y in listOf(1, before.height - 2)) {
                assertEquals("圆角外不应出现遮罩", before[x, y], lifted[x, y])
            }
            assertNotEquals("内边距也必须被遮罩覆盖", before[before.width / 2, 2], lifted[lifted.width / 2, 2])

            card.performTouchInput { down(center); moveBy(Offset(40f, 0f), 100) }
            compose.runOnIdle { assertTrue(state.dragging) }
            compose.onNodeWithTag("float-backdrop").assertDoesNotExist()
            compose.runOnIdle { state.dragging = false }
            compose.onNodeWithTag("float-backdrop").assertExists()
            card.performTouchInput { cancel() }

            compose.runOnIdle { state.dismiss() }
            compose.onNodeWithTag("float-backdrop").assertDoesNotExist()
            val dismissed = surface()
            for (x in 0 until before.width step 13) for (y in 0 until before.height step 13) {
                assertEquals("收起后必须清除模糊和遮罩", before[x, y], dismissed[x, y])
            }
        } finally {
            AppPrefs.setGridScale(context, originalScale)
        }
    }

    @Test fun realPagerKeepsTheGestureSourceAliveAcrossPagesAndReleasesItAfterwards() {
        val composedPages = mutableSetOf<Int>()
        var maxPages = 0
        var turnPage: (Int) -> Unit = {}
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                val pager = rememberPagerState { 100 }
                val scope = rememberCoroutineScope()
                turnPage = { week -> scope.launch { pager.animateScrollToPage(week - 1) } }
                ScheduleWeekPager(pager, draggingCourse = state.dragging, modifier = Modifier.size(360.dp, 640.dp)) { page ->
                    if (!shouldComposeFloatDragPage(page + 1, pager.currentPage + 1, state)) return@ScheduleWeekPager
                    DisposableEffect(page) {
                        composedPages.add(page)
                        maxPages = maxOf(maxPages, composedPages.size)
                        onDispose { composedPages.remove(page) }
                    }
                    CardsGridView(courses = if (page == 0) listOf(course) else emptyList(),
                        timeSlots = slots, currentWeek = page + 1, floatState = state,
                        onCourseClick = {}, onOccurrenceMove = { _, _, _, _, _, _ -> })
                }
            }
        }
        // 长按起拖由网格源块接管, 松手后再抓由浮卡自己接管, 两条路径各自管理页层级。
        for (regrab in listOf(false, true)) {
            val entry = if (regrab) "再次抓住浮卡" else "长按起拖"
            maxPages = 0
            if (regrab) {
                lift()
                card.performTouchInput { down(center); moveBy(Offset(100f, 0f), 50) }
            } else compose.onNodeWithText("FloatMath").performTouchInput {
                down(center)
                moveTo(center, 900)
                moveBy(Offset(100f, 0f), 50)
            }
            compose.runOnIdle { assertTrue(entry, state.dragging) }
            fun cardColor() = card.captureToImage().toPixelMap().let { it[it.width / 2, it.height * 3 / 4] }
            val expectedColor = cardColor()
            for (week in 2..9) {
                compose.runOnIdle { state.week = week; turnPage(week) }
                compose.waitForIdle()
                card.assertIsDisplayed()
            }
            compose.runOnIdle {
                assertTrue("$entry: 起拖页不能被回收", 0 in composedPages)
                assertTrue("$entry: 只保留起拖页和附近网格: $maxPages", maxPages <= 6)
            }
            assertEquals("$entry: 浮卡不能被目标页遮罩盖住", expectedColor, cardColor())
            val before = state.x
            card.performTouchInput { moveBy(Offset(-60f, 0f), 50) }
            compose.runOnIdle { assertTrue("$entry: 翻页后原手势仍能回拉", state.x < before) }
            card.performTouchInput { up() }
            compose.waitForIdle()
            compose.runOnIdle { assertFalse("$entry: 松手释放来源页", 0 in composedPages) }
            compose.runOnIdle { state.dismiss(); state.week = 1; turnPage(1) }
            compose.waitForIdle()
        }
    }

    @Test fun releasingDuringAPageFlipStopsPagingAndACanceledDropReturnsToTheFloatingCard() {
        val selectedWeek = mutableIntStateOf(1)
        var confirmMove: ((Boolean) -> Unit)? = null
        lateinit var pager: PagerState
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                pager = rememberPagerState { 3 }
                val scope = rememberCoroutineScope()
                ScheduleWeekSelectionEffect(pager, selectedWeek.intValue, state.dragging) { selectedWeek.intValue = it }
                ScheduleFloatWeekEffect(pager, selectedWeek.intValue, state)
                ScheduleWeekPager(pager, state.dragging, Modifier.size(360.dp, 640.dp)) { page ->
                    CardsGridView(
                        courses = if (page == 0) listOf(course) else emptyList(),
                        timeSlots = slots, currentWeek = page + 1, floatState = state, floatMaxWeek = 3,
                        onCourseClick = {},
                        onOccurrenceMove = { _, _, _, _, _, onResult -> confirmMove = onResult },
                        onEdgeDrag = {
                            edgeCalls.add(it)
                            scope.launch {
                                pager.animateScrollToPage(state.week - 1, animationSpec = tween(
                                    FLOAT_PAGE_ANIM_MS.toInt(), easing = FLOAT_PAGE_EASING))
                            }
                        },
                    )
                }
            }
        }
        lift()
        card.performTouchInput { down(center); moveBy(Offset(100f, 0f), 50) }
        compose.runOnIdle { assertTrue(state.dragging) }
        compose.mainClock.autoAdvance = false
        card.performTouchInput { moveBy(Offset(360.dp.toPx(), 0f), 100) }
        compose.mainClock.advanceTimeUntil(2000) {
            state.week == 2 && pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f
        }
        // 再走一拍轮询: 旧页实例看到周号已换必须退出, 不能重复翻页。
        compose.mainClock.advanceTimeBy(FLOAT_EDGE_DWELL_STEP_MS)
        release()
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertNotNull(confirmMove)
            assertFalse(state.dragging)
            assertEquals(0, state.edgeDir)
            assertEquals(0f, state.peekProgress)
            assertTrue(pager.isScrollInProgress)
            assertEquals(1, selectedWeek.intValue)
            assertTrue("页面停稳前浮卡不能消失", state.active)
        }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(FLOAT_EDGE_DWELL_MS * 3)
        compose.runOnIdle {
            assertEquals("等待确认期间不得继续翻页", listOf(1), edgeCalls)
            assertEquals(2, selectedWeek.intValue)
            assertEquals(2, state.week)
            assertFalse(state.chipPending)
            assertNotEquals(state.originX, state.x)
            checkNotNull(confirmMove)(false)
        }
        card.assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(state.originX, state.x)
            assertEquals(state.originY, state.y)
            selectedWeek.intValue = 3
        }
        card.assertDoesNotExist()
    }

    @Test fun edgeDirectionUsesPointerAndCardButNeverTheRestingPosition() {
        for ((center, expected) in listOf(5f to -1, 20f to 0, 340f to 0, 355f to 1)) {
            assertEquals("$center", expected, floatEdgeDirection(center, center, 180f, 360f))
        }
        assertEquals(1, floatEdgeDirection(335f, 355f, 180f, 360f))
        assertEquals(-1, floatEdgeDirection(25f, 5f, 180f, 360f))
        assertEquals(0, floatEdgeDirection(355f, 355f, 355f, 360f))
    }

    @Test fun backdropBlursOnlyAStationaryCardAndDarkensMoreWithoutBlurSupport() {
        for ((sdk, alpha) in listOf(26 to 0.35f, 30 to 0.35f, 31 to 0.12f, 35 to 0.12f)) {
            assertEquals("SDK $sdk", alpha, scrimAlphaFor(sdk), 0f)
        }
        for (active in listOf(false, true)) for (dragging in listOf(false, true)) {
            assertEquals("active=$active dragging=$dragging", if (active && !dragging) 20.dp else 0.dp,
                floatBlurRadiusDp(active, dragging))
        }
    }
}
