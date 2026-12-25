package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.encodeSelectedWeeks
import com.lingion.sleepy.ui.component.CourseDrawItem
import com.lingion.sleepy.ui.component.overlayMarkOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 冲突引擎: 成簇、分层、置顶与轮转、栏位、置顶偏好清理。课程写作 id 与起止节次。 */
class ConflictLayoutEngineTest {
    private val engine = ConflictLayoutEngine

    /** 节 8 = 16:00-16:45, 节 9 = 17:05-17:50, 中间有 20 分钟空档。 */
    private val timeJson = """[{"node":1,"start":"08:00","end":"08:45"},
        {"node":2,"start":"08:55","end":"09:40"},{"node":3,"start":"09:50","end":"10:35"},
        {"node":4,"start":"10:45","end":"11:30"},{"node":5,"start":"11:40","end":"12:25"},
        {"node":6,"start":"14:00","end":"14:45"},{"node":7,"start":"14:55","end":"15:40"},
        {"node":8,"start":"16:00","end":"16:45"},{"node":9,"start":"17:05","end":"17:50"}]"""

    private fun c(id: Long, start: Int, end: Int, day: Int = 1) = CourseEntity(
        id = id, groupId = "g$id", tableId = 1L, courseName = "课$id", day = day,
        startNode = start, step = end - start + 1, startWeek = 1, endWeek = 16, color = ""
    )

    private fun own(id: Long, from: String, to: String, start: Int = 1, end: Int = 2) =
        c(id, start, end).copy(ownTime = true, isIrregularTime = true, startTime = from, endTime = to)

    private fun clusters(vararg courses: CourseEntity, json: String? = null) =
        engine.findClusters(courses.toList(), json).map { k -> k.day to k.courses.map { it.id } }

    /** 按叠放顺序输出, 例 "3 1:FOLD"; 前排链组成员带 ^。同时核对层序号连续、可见课无样式。 */
    private fun laid(
        style: String,
        courses: List<CourseEntity>,
        top: Long? = null,
        maxNode: Int? = null,
        order: List<Long>? = null
    ): String {
        val out = engine.layoutCluster(ConflictCluster(1, courses), style, top, maxNode, order)
        assertEquals(out.indices.toList(), out.map { it.zRank })
        return out.joinToString(" ") {
            "${it.course.id}" + (if (it.chainFront) "^" else "") +
                (if (it.hidden || it.variant != ConflictVariant.NONE) ":${it.variant}" else "")
        }
    }

    @Test
    fun `findClusters groups by shared nodes within one day`() {
        assertEquals("共享一节", listOf(1 to listOf(1L, 2L)), clusters(c(1, 1, 2), c(2, 2, 3)))
        assertEquals("链式传递", listOf(1 to listOf(1L, 2L, 3L)), clusters(c(1, 1, 2), c(2, 2, 3), c(3, 3, 4)))
        assertEquals("长课吞短课后继续相交", listOf(1 to listOf(1L, 3L, 2L)), clusters(c(1, 1, 9), c(2, 1, 3), c(3, 5, 9)))
        assertEquals("相邻不相交", emptyList<Any>(), clusters(c(1, 1, 2), c(2, 3, 4)))
        assertEquals("空档之后的簇", listOf(1 to listOf(2L, 3L)), clusters(c(1, 1, 1), c(2, 3, 4), c(3, 4, 5), c(4, 6, 6)))
        assertEquals("跨天", emptyList<Any>(), clusters(c(1, 1, 2), c(2, 1, 2, day = 2)))
        assertEquals("单课", emptyList<Any>(), clusters(c(1, 1, 2)))
        assertEquals("空", emptyList<Any>(), clusters())
        assertEquals(
            "天升序, 簇内按步长降、起始升、id 升",
            listOf(1 to listOf(6L, 5L), 3 to listOf(4L, 1L, 2L, 3L)),
            clusters(
                c(3, 2, 3, day = 3), c(2, 1, 2, day = 3), c(1, 1, 2, day = 3), c(4, 1, 3, day = 3),
                c(5, 5, 5), c(6, 5, 6)
            )
        )
    }

    @Test
    fun `findClusters compares clock intervals when a period table is given`() {
        val morning = own(1, "08:20", "09:05")
        val late = own(2, "16:40", "16:50")
        assertEquals("节点相同但钟点不相交", emptyList<Any>(), clusters(morning, late, json = timeJson))
        assertEquals("不给作息时仍按节点", 1, clusters(morning, late).size)
        assertEquals("与第 8 节重叠五分钟", 1, clusters(c(1, 8, 8), late.copy(startNode = 8, step = 1), json = timeJson).size)

        val noon = own(1, "10:30", "12:30", 3, 5)
        assertEquals("常规 3-4 节", 1, clusters(noon, c(2, 3, 4), json = timeJson).size)
        assertEquals("常规 6-7 节", 0, clusters(noon, c(2, 6, 7), json = timeJson).size)
        assertEquals("自定义时间相交", 1, clusters(noon, own(2, "12:00", "13:00", 5, 6), json = timeJson).size)
        assertEquals("时间缺失的脏课不与钟点课并簇", 0, clusters(own(1, "08:20", "09:10"), own(2, "", "", 99, 99), json = timeJson).size)
        fun untimed(id: Long, start: Int, end: Int) = own(id, "", "", start, end)
        assertEquals("都缺时间时按节点相交", 1, clusters(untimed(1, 1, 2), untimed(2, 2, 3), json = timeJson).size)
        assertEquals("都缺时间且节点相邻", 0, clusters(untimed(1, 1, 2), untimed(2, 3, 4), json = timeJson).size)
    }

    @Test
    fun `chainGroups splits a cluster into layers of non overlapping courses`() {
        fun layers(vararg courses: CourseEntity) = engine.chainGroups(courses.toList()).map { l -> l.map { it.id } }
        assertEquals(listOf(listOf(2L, 3L), listOf(1L)), layers(c(1, 1, 9), c(2, 1, 3), c(3, 5, 9)))
        assertEquals("首尾共节不能同层", listOf(listOf(1L), listOf(2L)), layers(c(1, 1, 3), c(2, 3, 5)))
        assertEquals(listOf(listOf(1L, 3L), listOf(2L)), layers(c(1, 1, 2), c(2, 2, 3), c(3, 3, 4)))
        assertEquals("完全相同", listOf(listOf(1L), listOf(2L), listOf(3L)), layers(c(1, 1, 2), c(2, 1, 2), c(3, 1, 2)))
        assertEquals(emptyList<Any>(), layers())
    }

    @Test
    fun `plain cluster hides fully covered courses with the chosen style`() {
        val same = listOf(c(1, 1, 2), c(2, 1, 2), c(3, 1, 2))
        assertEquals("1 2:STACK 3:STACK", laid("stack", same))
        assertEquals("1 2:FOLD 3:FOLD", laid("fold", same))
        assertEquals("1 2:RAIL 3:RAIL", laid("rail", same))

        val partial = listOf(c(1, 1, 5), c(2, 2, 6))
        assertEquals("部分露出的课保持可见", "2 1", laid("stack", partial, top = 2))
        assertEquals("折角样式下层一律虚线占位", "2 1:FOLD", laid("fold", partial, top = 2))
        assertEquals("置顶不在簇内时用默认", "1 2", laid("stack", partial, top = 999))
    }

    @Test
    fun `chain layers move together when switched`() {
        val chain = listOf(c(1, 1, 3), c(2, 4, 6), c(3, 1, 4))
        assertEquals("3 1 2", laid("stack", chain))
        for (top in listOf(1L, 2L)) assertEquals("置顶 $top", "1^ 2^ 3", laid("stack", chain, top))
        assertEquals("3 1:FOLD 2:FOLD", laid("fold", chain))
        assertEquals("1^ 2^ 3:FOLD", laid("fold", chain, top = 1))

        val five = listOf(c(1, 1, 3), c(2, 4, 6), c(3, 7, 9), c(4, 2, 4), c(5, 5, 8))
        assertEquals("4^ 5^ 1 2 3", laid("stack", five))
        assertEquals("1^ 2^ 3^ 4 5", laid("stack", five, top = 1))
    }

    @Test
    fun `nodes past the grid end are clipped before hiding is decided`() {
        val tail = listOf(c(1, 10, 12), c(2, 11, 13))
        assertEquals("裁掉 13 节后被全遮", "1 2:RAIL", laid("rail", tail, maxNode = 12))
        assertEquals("不裁剪则露出", "1 2", laid("rail", tail))
        assertEquals("整门在网格外", "1:STACK 2", laid("stack", listOf(c(1, 13, 15), c(2, 12, 13)), maxNode = 12))
    }

    @Test
    fun `explicit layer order wins and is completed with the default order`() {
        val nested = listOf(c(1, 1, 2), c(2, 1, 3), c(3, 1, 4))
        fun ids(top: Long? = null, order: List<Long>? = null) =
            laid("stack", nested, top, order = order).replace(":STACK", "")
        assertEquals("3 2 1", ids())
        assertEquals("1 3 2", ids(top = 1))
        assertEquals("2 1 3", ids(top = 3, order = listOf(2, 1, 3)))
        assertEquals("未知层忽略, 缺的补齐", "2 3 1", ids(order = listOf(2, 999)))
        assertEquals("重复层只画一次", "2 3 1", ids(order = listOf(2, 2)))
    }

    @Test
    fun `layer rotation order and member mapping`() {
        val nested = listOf(c(1, 1, 2), c(2, 1, 3), c(3, 1, 4))
        assertEquals(listOf(3L, 2L, 1L), engine.overrideAwareLayerOrder(nested, null))
        assertEquals(listOf(1L, 3L, 2L), engine.overrideAwareLayerOrder(nested, 1))

        val six = listOf(c(1, 1, 2), c(2, 2, 3), c(3, 3, 4), c(4, 4, 9), c(5, 5, 6), c(6, 6, 7))
        val rep = engine.memberToLayerRep(six)
        assertEquals(listOf(2L, 5L, 6L), engine.defaultLayerIdOrder(six))
        assertEquals(mapOf(1L to 5L, 3L to 5L, 5L to 5L, 2L to 2L, 4L to 2L, 6L to 6L), rep)
        assertEquals("非代表成员经映射后置顶整层", "1^ 3^ 5^ 2 4 6",
            laid("stack", six, order = engine.overrideAwareLayerOrder(six, rep[1L])))

        val base = listOf(3L, 2L, 1L)
        assertEquals(listOf(2L, 1L, 3L), engine.applyLayerRotation(base, 1))
        assertEquals(listOf(1L, 3L, 2L), engine.applyLayerRotation(base, 2))
        assertEquals("反向", listOf(1L, 3L, 2L), engine.applyLayerRotation(base, -1))
        assertSame("整圈回原位", base, engine.applyLayerRotation(base, 6))
        assertEquals(listOf(7L), engine.applyLayerRotation(listOf(7L), 1))
        assertEquals(listOf(0, 0, 1, 5), listOf(0, 2, 3, 7).map(engine::hiddenLayerCount))
    }

    @Test
    fun `week rows and grid lanes place overlapping courses side by side`() {
        val day = listOf(
            c(1, 1, 4), c(2, 1, 3), c(3, 4, 6), c(4, 5, 7), c(5, 7, 8), c(6, 8, 9), c(7, 9, 11), c(20, 12, 12)
        )
        val (busy, solo) = engine.weekLaneRows(day)
        assertEquals(2, busy.laneCount)
        assertEquals(setOf(2L, 3L, 5L, 7L), busy.laneOf.filterValues { it == 0 }.keys)
        assertEquals(setOf(1L, 4L, 6L), busy.laneOf.filterValues { it == 1 }.keys)
        assertEquals(listOf(1, 1, 4, 5, 7, 8, 9), busy.courses.map { it.startNode })
        assertEquals("独占一行", listOf(20L) to 1, solo.courses.map { it.id } to solo.laneCount)
        assertTrue(solo.laneOf.isEmpty())

        val rects = engine.gridDayLanes(day).associate { it.course.id to (it.laneStartFraction to it.laneWidthFraction) }
        assertEquals(0f to 0.5f, rects[2L])
        assertEquals(0.5f to 0.5f, rects[1L])
        assertEquals(0f to 1f, rects[20L])

        val apart = listOf(own(1, "08:20", "09:05"), own(2, "16:40", "16:50"))
        assertEquals("钟点不相交各占一行", listOf(1, 1), engine.weekLaneRows(apart, timeJson).map { it.laneCount })
        assertEquals("钟点不相交各占全宽", listOf(1f, 1f), engine.gridDayLanes(apart, timeJson).map { it.laneWidthFraction })
        assertTrue(engine.weekLaneRows(emptyList()).isEmpty() && engine.gridDayLanes(emptyList()).isEmpty())
    }

    @Test
    fun `assignLanes reuses the first free lane`() {
        fun lanes(vararg spans: Pair<Float, Float>): List<Int> {
            val map = engine.assignLanes(spans.mapIndexed { i, s -> i.toLong() to s })
            return spans.indices.map { map.getValue(it.toLong()) }
        }
        assertEquals("小数行重叠", listOf(0, 1), lanes(6.0f to 2.0f, 6.44f to 1.11f))
        assertEquals("首尾相接共用", listOf(0, 0), lanes(0f to 1f, 1f to 1f))
        assertEquals("空出后复用", listOf(0, 1, 0), lanes(0f to 2f, 1f to 2f, 2.5f to 1.5f))
    }

    @Test
    fun `stored default top survives only for live clusters and live courses`() {
        fun prune(stored: Map<String, Long>, vararg live: CourseEntity, json: String? = null) =
            engine.pruneConflictDefaultTop(stored, live.toList(), json)

        val a = c(1, 1, 3)
        val b = c(2, 2, 5)
        assertEquals("1:2:4", engine.conflictClusterKey(engine.findClusters(listOf(a, b)).single()))
        val stored = mapOf("1:2:4" to 1L, "1:7:2" to 3L)
        assertEquals("单课键清除, 有效键保留", mapOf("1:2:4" to 1L), prune(stored, a, b, c(3, 7, 8)))
        assertEquals("簇解体", emptyMap<String, Long>(), prune(stored, b))
        assertEquals("置顶课已删", emptyMap<String, Long>(), prune(mapOf("1:2:4" to 9L), a, b))
        assertEquals("课表清空", emptyMap<String, Long>(), prune(stored))
        assertEquals("无偏好", emptyMap<String, Long>(), prune(emptyMap(), a, b))

        val apart = arrayOf(own(1, "08:20", "09:05"), own(2, "16:40", "16:50"))
        assertEquals("与网格同用钟点判定", emptyMap<String, Long>(), prune(mapOf("1:1:2" to 2L), *apart, json = timeJson))
    }

    @Test
    fun `cards are drawn bottom up with marks above the top card`() {
        fun laidOut(id: Long, rank: Int, hidden: Boolean) = LaidOutCourse(
            c(id, 1, 2), rank, hidden, if (hidden) ConflictVariant.STACK else ConflictVariant.NONE
        )
        fun draw(vararg items: LaidOutCourse) = overlayMarkOrder(items.toList()).joinToString(" ") {
            when (it) {
                is CourseDrawItem.Card -> "Card:${it.laid.course.id}"
                is CourseDrawItem.Mark -> "Mark:${it.hiddenCourseId}:${it.variant}"
            }
        }
        assertEquals(
            "Card:3 Card:2 Card:1 Mark:2:STACK Mark:3:STACK",
            draw(laidOut(1, 0, false), laidOut(2, 1, true), laidOut(3, 2, true))
        )
        assertEquals("过滤掉最上层后由首个补位", "Card:3 Card:2", draw(laidOut(2, 1, false), laidOut(3, 2, false)))
        assertEquals("", draw())
    }

    @Test
    fun `days with hidden layers are found for courses that have no id yet`() {
        fun days(vararg courses: CourseEntity) =
            engine.daysWithHiddenLayers(courses.map { it.copy(id = 0) }, timeJson)

        assertEquals(emptyList<Int>(), days())
        assertEquals("两层都直接显示", emptyList<Int>(), days(c(1, 1, 3), c(2, 1, 4), c(3, 4, 6)))
        assertEquals(listOf(2, 5), days(
            c(1, 1, 2, day = 5), c(2, 1, 3, day = 5), c(3, 2, 4, day = 5),
            c(4, 6, 7, day = 2), c(5, 6, 7, day = 2), c(6, 7, 8, day = 2),
            c(7, 1, 2, day = 3), c(8, 1, 2, day = 3),
        ))
    }

    @Test
    fun `hidden layers are counted within one week and by real time`() {
        fun days(vararg courses: CourseEntity) = engine.daysWithHiddenLayers(courses.toList(), timeJson)
        val base = arrayOf(c(1, 1, 2), c(2, 1, 2))

        assertEquals("前后半学期不同时上", emptyList<Int>(),
            days(c(1, 1, 2), c(2, 1, 2).copy(endWeek = 8), c(3, 1, 2).copy(startWeek = 9)))
        assertEquals("单双周不同时上", emptyList<Int>(),
            days(c(1, 1, 2), c(2, 1, 2).copy(type = 1), c(3, 1, 2).copy(type = 2)))
        assertEquals("双周课从第 2 周才同时出现", listOf(1), days(*base, c(3, 1, 2).copy(type = 2)))
        assertEquals("只在列出的周次重叠", listOf(1),
            days(*base, c(3, 1, 2).copy(type = 3, selectedWeeks = encodeSelectedWeeks(setOf(7)))))
        assertEquals("节次相同但真实时间错开", emptyList<Int>(),
            days(*base, own(3, "09:45", "10:30")))
    }
}
