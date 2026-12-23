package com.lingion.sleepy.ui.screen.schedule

import com.lingion.sleepy.data.entity.PeriodTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 作息冲突三选项的编辑会话: 按值判断有没有改, 改动后旧选择作废, 取消恢复打开时的作息。 */
class ScheduleEditPolicyStateTest {
    private val original = PeriodTableEntity(id = 7, name = "2024 秋季作息", nodesPerDay = 12,
        timeJson = """[{"node":1,"start":"08:00","end":"08:45"}]""")

    private fun ScheduleEditPolicyState.assertPristine(expected: PeriodTableEntity?) {
        assertEquals(expected, draftEffectiveSchedule.value)
        assertEquals(SchedulePolicy.NONE, pendingSchedulePolicy.value)
        assertFalse(hasScheduleChanged())
    }

    @Test fun choiceIsVoidedByFurtherEditsAndCancelRestoresTheOriginal() {
        val s = ScheduleEditPolicyState(1L, original)
        s.assertPristine(original)
        s.updateDraft(original.copy(timeJson = "a"))
        s.selectPolicy(SchedulePolicy.CREATE_NEW)
        assertEquals(SchedulePolicy.CREATE_NEW, s.pendingSchedulePolicy.value)
        assertEquals("a", s.draftEffectiveSchedule.value!!.timeJson)
        s.updateDraft(original.copy(timeJson = "b"))
        assertEquals("选择后又改了作息, 必须重新选", SchedulePolicy.NONE, s.pendingSchedulePolicy.value)
        assertTrue(s.hasScheduleChanged())
        s.selectPolicy(SchedulePolicy.SYNC)
        s.cancelPolicy()
        s.assertPristine(original)
        s.updateDraft(original.copy(name = "临时名"))
        s.updateDraft(original.copy())
        s.assertPristine(original)
    }

    @Test fun tableWithoutSharedScheduleTracksANullOriginal() {
        val s = ScheduleEditPolicyState(2L, null)
        s.assertPristine(null)
        s.updateDraft(original)
        assertTrue(s.hasScheduleChanged())
        s.cancelPolicy()
        s.assertPristine(null)
    }
}
