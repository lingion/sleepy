package com.lingion.sleepy.data.undo

import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 撤回与重做是两条独立的后进先出历史。 */
class UndoManagerTest {
    @Before
    @After
    fun reset() {
        UndoManager.restoring = false
        UndoManager.endBatch()
        UndoManager.applyMaxDepth(UndoManager.DEFAULT_MAX_DEPTH)
        UndoManager.clear()
    }

    private fun capture(vararg ids: Long) = ids.forEach { id ->
        UndoManager.capture(listOf(TimeTableEntity(id = id, name = "T$id", startDate = "")), emptyList(), id)
    }

    private fun snapshot(id: Long) = UndoSnapshot(tables = emptyList(), courses = emptyList(), defaultTableId = id)
    private fun drainUndo() = generateSequence { UndoManager.poll()?.defaultTableId }.toList()
    private fun drainRedo() = generateSequence { UndoManager.pollRedo()?.defaultTableId }.toList()

    @Test
    fun undoPopsNewestFirstWithEverythingCaptured() {
        capture(1)
        val periods = listOf(PeriodTableEntity(id = 5, name = "春季作息"))
        val tables = listOf(TimeTableEntity(id = 2, name = "T2", startDate = ""))
        UndoManager.capture(tables, emptyList(), 2L, periods)
        assertTrue(UndoManager.hasSnapshot)
        assertEquals(UndoSnapshot(periods, tables, emptyList(), 2L), UndoManager.poll())
        assertEquals(listOf(1L), drainUndo())
        assertFalse(UndoManager.hasSnapshot)
    }

    @Test
    fun oneBatchIsOneStepOnTopOfThePreviousAction() {
        capture(1)
        UndoManager.beginBatch()
        capture(2, 3)
        UndoManager.endBatch()
        assertEquals("批内保留首拍,上一动作的快照不被复用也不丢", listOf(2L, 1L), drainUndo())
    }

    @Test
    fun restoringDoesNotCreateASnapshot() {
        UndoManager.restoring = true
        capture(1)
        assertFalse(UndoManager.hasSnapshot)
    }

    @Test
    fun redoIsIndependentUntilANewActionInvalidatesIt() {
        capture(1)
        UndoManager.recordRedo(snapshot(11))
        UndoManager.recordRedo(snapshot(22))
        assertEquals(22L, UndoManager.pollRedo()?.defaultTableId)
        UndoManager.reinsertForRedoSymmetry(snapshot(33))
        assertTrue(UndoManager.hasRedoSnapshot)
        capture(2)
        assertFalse(UndoManager.hasRedoSnapshot)
        assertEquals(listOf(2L, 33L, 1L), drainUndo())

        capture(1)
        UndoManager.recordRedo(snapshot(1))
        UndoManager.clear()
        assertFalse(UndoManager.hasSnapshot || UndoManager.hasRedoSnapshot)
    }

    @Test
    fun depthLimitsBothHistories() {
        capture(*LongArray(6) { it + 1L })
        assertEquals("默认保留五步", listOf(6L, 5L, 4L, 3L, 2L), drainUndo())
        UndoManager.applyMaxDepth(-1)
        capture(*LongArray(30) { it + 1L })
        (1L..4L).forEach { UndoManager.recordRedo(snapshot(it)) }
        UndoManager.applyMaxDepth(2)
        assertEquals(listOf(30L, 29L), drainUndo())
        assertEquals(listOf(4L, 3L), drainRedo())
        UndoManager.applyMaxDepth(-1)
        capture(*LongArray(30) { it + 1L })
        assertEquals("无限", 30, drainUndo().size)
        capture(1)
        UndoManager.recordRedo(snapshot(1))
        UndoManager.applyMaxDepth(0)
        assertFalse("置零立即清空", UndoManager.hasSnapshot || UndoManager.hasRedoSnapshot)
        capture(2)
        assertFalse("置零后不再记录", UndoManager.hasSnapshot)
    }
}
