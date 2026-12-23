package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.ConflictDetailReporter.ConflictDetail
import org.junit.Assert.assertEquals
import org.junit.Test

/** 保存课程时的冲突明细: 只报新草稿与存量课的冲突, 并写清周、节与课名。 */
class ConflictDetailReporterTest {
    private val dayNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    private fun course(
        name: String, day: Int = 1, start: Int = 1, step: Int = 1,
        weeks: IntRange = 1..16, type: Int = 0, set: String = ""
    ) = CourseEntity(
        id = name.hashCode().toLong(), groupId = name, tableId = 1L, courseName = name, day = day,
        startNode = start, step = step, startWeek = weeks.first, endWeek = weeks.last,
        type = type, color = "", selectedWeeks = set
    )

    private fun own(name: String, from: String, to: String, start: Int = 1, step: Int = 2) =
        course(name, start = start, step = step)
            .copy(ownTime = true, isIrregularTime = true, startTime = from, endTime = to)

    private fun details(draft: CourseEntity, vararg stored: CourseEntity) =
        ConflictDetailReporter.draftConflictDetails(listOf(draft), stored.toList(), dayNames)

    @Test
    fun `week text lists only weeks both courses really share`() {
        fun w(weeks: IntRange, type: Int = 0, set: String = "") = course("w$weeks$type$set", weeks = weeks, type = type, set = set)
        listOf(
            Triple(w(1..5), w(6..10), null),
            Triple(w(1..5), w(3..8), "第3-5周"),
            Triple(w(5..5), w(5..10), "第5周"),
            Triple(w(1..5, 1), w(2..8, 2), null),
            Triple(w(1..5, 1), w(3..8, 1), "单周 第3-5周"),
            Triple(w(1..5), w(3..8, 1), "单周 第3-5周"),
            Triple(w(3..8, 1), w(1..5), "单周 第3-5周"),
            Triple(w(2..6), w(1..5, 2), "双周 第2-4周"),
            Triple(w(2..8, 3, "2,5,8"), w(3..9, 3, "3,5,9"), "第5周"),
            Triple(w(4..6, 3, "4,5,6"), w(1..16), "第4,5,6周"),
            Triple(w(1..16), w(4..6, 3, "4,5,6"), "第4,5,6周"),
            Triple(w(3..8, 3), w(5..10), "第5-8周"),
            Triple(w(5..10), w(3..8, 3), "第5-8周"),
        ).forEach { (a, b, text) ->
            assertEquals("${a.courseName} 与 ${b.courseName}", text, details(b, a).singleOrNull()?.weekText)
        }
    }

    @Test
    fun `each hit carries full detail ordered by start node and ignores stored only conflicts`() {
        val draft = course("大学英语", day = 5, start = 4, step = 3)
        val stored = arrayOf(
            course("线代", day = 5, start = 5, step = 4),
            course("高等数学", day = 5, start = 3, step = 2),
            course("撞线代但不撞草稿", day = 5, start = 8),
            course("别的天", day = 4, start = 4),
        )
        val out = details(draft, *stored)
        assertEquals(
            listOf(
                ConflictDetail("高等数学", "大学英语", 5, "周五", "4", "第1-16周"),
                ConflictDetail("线代", "大学英语", 5, "周五", "5-6", "第1-16周"),
            ),
            out
        )
        assertEquals(
            "周五 第5-6节 第1-16周 与「线代」冲突",
            ConflictDetailReporter.formatDetail(out[1], "%1\$s 第%2\$s节 %3\$s 与「%4\$s」冲突")
        )
        assertEquals(emptyList<ConflictDetail>(), details(draft))
        assertEquals("当天没有存量课", emptyList<ConflictDetail>(), details(draft.copy(day = 6), *stored))
        assertEquals(emptyList<ConflictDetail>(), ConflictDetailReporter.draftConflictDetails(emptyList(), stored.toList(), dayNames))
    }

    @Test
    fun `own time courses are compared by clock not by stored nodes`() {
        val draft = own("自定义", "10:00", "11:40")
        assertEquals("落库节点相同但钟点不撞", 0, details(draft, course("一二节", step = 2)).size)
        assertEquals("钟点撞第 3 节", 1, details(draft, course("第三节", start = 3)).size)
        assertEquals(0, details(own("上午", "10:30", "12:30"), own("下午", "14:00", "16:00")).size)
        val noClock = own("缺时间", "", "", start = 3)
        assertEquals("没有钟点时退回比较节次", "3", details(noClock, course("第三节", start = 3)).single().nodeRangeText)
        assertEquals(0, details(noClock, course("第一节"), course("第六节", start = 6)).size)
        assertEquals("起止倒置同样退回节次", 1, details(own("倒置", "11:00", "10:00"), course("第四节", start = 4)).size)
    }
}
