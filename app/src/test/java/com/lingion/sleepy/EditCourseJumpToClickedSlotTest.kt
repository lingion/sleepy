package com.lingion.sleepy

import androidx.compose.runtime.mutableStateListOf
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.screen.edit.MeetingBlockDraft
import com.lingion.sleepy.ui.screen.edit.findTargetBlockIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * findTargetBlockIndex 纯函数 JVM 直测 — 锁匹配公式正确性, 重点覆盖歧义场景。
 */
class FindTargetBlockIndexTest {

    private fun block(id: Int, sourceIds: List<Long>, days: List<Int> = listOf(1), startNode: Int = 1, step: Int = 2) =
        MeetingBlockDraft(
            id = id,
            sourceIds = sourceIds,
            days = mutableStateListOf<Int>().apply { addAll(days) },
            startNode = startNode,
            step = step,
            startTime = "08:00",
            endTime = "09:40"
        )

    private fun course(id: Long, day: Int = 1, startNode: Int = 1, step: Int = 2) =
        CourseEntity(
            id = id,
            groupId = "g1", tableId = 1, courseName = "n", alias = "",
            teacher = "", room = "", note = "",
            day = day, startNode = startNode, step = step,
            startWeek = 1, endWeek = 16, type = 0,
            color = "", colorMode = com.lingion.sleepy.data.entity.CourseColorMode.GROUP,
            isIrregularNode = false, isIrregularTime = false, ownTime = false,
            startTime = "", endTime = ""
        )

    /** 多个时段块的星期与起始节相同(节数或周次不同)时,只能按课程编号认,否则会跳到排在前面的块。 */
    @Test
    fun `clicked course resolves to its own block by id`() {
        val blocks = listOf(block(1, listOf(10L, 11L)), block(2, listOf(20L), step = 1), block(3, listOf(30L)))
        for ((course, index) in listOf(
            course(11) to 0, course(20, step = 1) to 1, course(30).copy(startWeek = 9) to 2, course(999) to -1, null to -1,
        )) assertEquals("${course?.id}", index, findTargetBlockIndex(blocks, course))
    }
}
