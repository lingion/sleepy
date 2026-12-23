package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.PeriodTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class ImportedPeriodTableDraftTest {
    private val confirmed = """[{"node":1,"start":"09:10","end":"10:00"},{"node":2,"start":"10:15","end":"11:05"}]"""
    private val combo = """{"name":"s","publicSchedules":[{"name":"summer","startDate":"2026-05-01","endDate":"2026-09-30","timeSlots":[{"number":2,"startTime":"10:00","endTime":"10:50"}]}]}"""
    private val june = LocalDate.of(2026, 6, 1)

    @Test fun newScheduleOwnsConfirmedRowsAndItsSeasonalCombination() {
        val draft = importedPeriodTableDraft(null, "Imported", confirmed, combo)!!
        assertEquals(PeriodTableEntity(name = "Imported", nodesPerDay = 2, timeJson = confirmed, comboScheduleJson = combo,
            createdAt = 0, updatedAt = 0), draft.copy(createdAt = 0, updatedAt = 0))
        assertEquals("10:00", TimeTableUtils.parseTimeSlotRows(draft.effectiveTimeJson(june)).last().start)
        assertEquals(confirmed, draft.effectiveTimeJson(LocalDate.of(2026, 1, 1)))
    }

    @Test fun sharedBindingCreatesNothingAndCannotSilentlyDropACombination() {
        assertNull(importedPeriodTableDraft(7, "Imported", confirmed))
        assertThrows(IllegalArgumentException::class.java) { importedPeriodTableDraft(7, "Imported", confirmed, combo) }
    }

    @Test fun unusableCombinationFallsBackToTheConfirmedBase() {
        val draft = importedPeriodTableDraft(null, "Imported", confirmed, combo.replace("2026-09-30", "2026-04-01"))!!
        assertEquals("不可用的组合不落库", "", draft.comboScheduleJson)
        assertEquals(confirmed, draft.effectiveTimeJson(june))
        assertEquals("没有组合", "", importedPeriodTableDraft(null, "Imported", confirmed)!!.comboScheduleJson)
        assertEquals("已存的损坏组合", confirmed, draft.copy(comboScheduleJson = "{not json").effectiveTimeJson(june))
    }
}
