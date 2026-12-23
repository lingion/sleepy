package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.mutableStateListOf
import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** 课程编辑页的纯规则: 不需要界面和数据库。整条界面流程见 CourseEditScreenFlowTest。 */
class CourseEditRulesTest {
    private fun row(id: Long, mode: Int = CourseColorMode.GROUP, color: String = SAVED, name: String = "Math") =
        CourseEntity(id = id, tableId = 1, groupId = "math", courseName = name, day = 1,
            startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    private fun block(
        weekType: Int = 0, weeks: IntRange = 1..16, selected: Set<Int> = emptySet(),
        irregularNode: Boolean = false, irregularTime: Boolean = false,
    ) = MeetingBlockDraft(id = 1, days = mutableStateListOf(1), startNode = 1, step = 2,
        startTime = "08:00", endTime = "09:40", startWeek = weeks.first, endWeek = weeks.last,
        weekType = weekType, selectedWeeks = selected,
        isIrregularNode = irregularNode, isIrregularTime = irregularTime)

    @Test fun groupColorOnlyReachesRowsThatFollowTheGroup() {
        val own = listOf(row(3, CourseColorMode.AUTO, ""), row(4, CourseColorMode.CUSTOM, "#FFAA0000"))
        // 改色草稿: 跟随组色的行即使原先颜色不一致也全部落新色
        val drifted = row(2, color = "#FF112233")
        assertEquals(listOf(row(1, color = PICKED), row(2, color = PICKED)) + own,
            applyGroupColorDraft(listOf(row(1), drifted) + own, PICKED))

        // 没有改色: 只给「跟随组色却没有颜色值」的行补上已落库的组色, 自带颜色值的行原样返回
        val uncolored = listOf("", UNSET, UNSET.lowercase()).mapIndexed { i, hex -> row(10L + i, color = hex) }
        val colored = listOf(row(1), drifted) + own
        val filled = applySavedGroupColorToUncoloredRows(uncolored + colored, SAVED)
        assertEquals(uncolored.map { it.copy(color = SAVED) }, filled.take(3))
        colored.forEachIndexed { i, original -> assertSame(original, filled[3 + i]) }

        assertSame(own, applyGroupColorDraft(own, null))
        assertSame(uncolored, applySavedGroupColorToUncoloredRows(uncolored, null))
    }

    /** 忽略大小写、首尾空格和连续空格的数量; 中间有没有空格算不同名; 多门同名取先建的。 */
    @Test fun sameNameCourseIsFoundByNormalizedName() {
        val existing = listOf(row(9, name = "math 101"), row(1, name = "线性代数"), row(2, name = "Math 101"))
        mapOf(
            "Math 101" to 2L, "  MATH   101 " to 2L, " 线性代数 " to 1L,
            "线性 代数" to null, "Math101" to null, "Chemistry" to null, "   " to null,
        ).forEach { (typed, id) -> assertEquals("「$typed」", id, findSameNameCourse(existing, typed)?.id) }
        assertNull(findSameNameCourse(emptyList(), "Math 101"))
    }

    /** 同一张时段卡只收拢完全相同的上课时间; 星期不同也分开, 否则点周四的课会落到周五的卡上。 */
    @Test fun rowsShareACardOnlyWhenEverySlotFieldMatches() {
        val base = row(1)
        val timed = base.copy(ownTime = true, startTime = "08:00", endTime = "09:40")
        mapOf(
            "星期" to (base to base.copy(day = 3)),
            "节次" to (base to base.copy(startNode = 5)),
            "周次" to (base.copy(endWeek = 8) to base.copy(startWeek = 9)),
            "单双周" to (base.copy(type = 1) to base.copy(type = 2)),
            "自定义时间" to (timed to timed.copy(startTime = "10:00", endTime = "11:40")),
        ).forEach { (field, pair) ->
            assertEquals("${field}不同要分成两张卡", listOf(listOf(pair.first), listOf(pair.second)),
                groupSlotsForEdit(pair.toList()).sortedBy { it != listOf(pair.first) })
        }
        assertEquals(listOf(listOf(base, base.copy(id = 2))), groupSlotsForEdit(listOf(base, base.copy(id = 2))))
    }

    @Test fun savedRowTrimsAlias() {
        mapOf("  高数  " to "高数", "   " to "").forEach { (typed, alias) ->
            val saved = buildCourseEntity(7, "g9", "高等数学", block(), day = 2, alias = typed)
            assertEquals(listOf(7L, "g9", "高等数学", alias, 2, 1, 2),
                listOf(saved.tableId, saved.groupId, saved.courseName, saved.alias, saved.day, saved.startNode, saved.step))
        }
    }

    @Test fun chosenWeeksAreSeededFromTheRangeAndDecideSavedBounds() {
        assertEquals(setOf(2, 5), toggleWeek(setOf(2), 5))
        assertEquals(setOf(2), toggleWeek(setOf(2, 5), 5))
        assertEquals(1 to 16, weekSpanOf(setOf(16, 0, 1, 17), 16))
        assertNull(weekSpanOf(emptySet(), 16))
        assertNull(weekSpanOf(setOf(20), 16))
        assertEquals(setOf(14, 15, 16), weeksFromRange(14, 20, 16))

        assertEquals(setOf(3, 4, 5), block(weekType = 3, weeks = 3..5).selectedWeeks)
        val explicit = block(weekType = 3, selected = setOf(2, 7, 11))
        assertEquals(setOf(2, 7, 11), explicit.selectedWeeks)
        assertEquals(2 to 11, weekBoundsForSave(explicit))
        assertEquals("不按周次时忽略选中周", 1 to 16, weekBoundsForSave(block(selected = setOf(2, 3))))
    }

    /** 折叠栏默认收起, 已启用非常规项时自动展开; 收起时栏头写出启用了什么。 */
    @Test fun irregularOptionsAreFoldedUntilInUseAndSummarized() {
        assertFalse(block().expanded)
        data class Case(val node: Boolean, val time: Boolean, val end: String, val summary: String)
        listOf(
            Case(false, false, "20:40", ""),
            Case(true, false, "", "非常规节次 · 第 0 节"),
            Case(false, true, "20:40", "非常规时间 · 19:00–20:40"),
            Case(true, true, "20:40", "非常规节次 · 第 0 节 / 非常规时间 · 19:00–20:40"),
            Case(false, true, "", "非常规时间"), // 跨午夜会清空结束时间, 不拼半截区间
        ).forEach {
            assertEquals("$it", it.node || it.time,
                block(irregularNode = it.node, irregularTime = it.time).irregularOptionsExpanded)
            assertEquals("$it", it.summary, irregularOptionsSummary(it.node, it.time, "19:00", it.end,
                nodeSwitchLabel = "非常规节次", edgeNodeLabel = "第 0 节", timeSwitchLabel = "非常规时间"))
        }
    }

    /** 保存时逐个写入新建的边缘槽位, 编号从标准节次两端依次向外排。 */
    @Test fun edgeSlotsAreNumberedOutwardFromTheStandardPeriods() {
        val saved = (List(3) { EdgeClass.Before } + List(3) { EdgeClass.After })
            .foldIndexed(TimeTableUtils.DEFAULT_TIME_JSON) { i, json, edge ->
                TimeTableUtils.insertEdgeNode(json, edge, "0$i:00", "0$i:30")
            }
        assertEquals(mapOf(0 to "00:00", -1 to "01:00", -2 to "02:00", 13 to "03:00", 14 to "04:00", 15 to "05:00"),
            TimeTableUtils.parseTimeSlotRows(saved).filter { it.edgeClass != null }.associate { it.node to it.start })
    }

    private companion object {
        const val SAVED = "#FF3399DD"
        const val PICKED = "#FF00FF00"
        const val UNSET = "#FF6750A4"
    }
}
