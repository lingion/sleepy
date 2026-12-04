package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.mutableStateListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekSelectionPickerTest {

    private fun block(weekType: Int, startWeek: Int = 1, endWeek: Int = 16, selected: Set<Int> = emptySet()) =
        MeetingBlockDraft(
            id = 1,
            days = mutableStateListOf(1),
            startNode = 1,
            step = 2,
            startTime = "08:00",
            endTime = "09:40",
            startWeek = startWeek,
            endWeek = endWeek,
            weekType = weekType,
            selectedWeeks = selected
        )

    @Test fun toggleAddsAndRemovesOneWeek() {
        assertEquals(setOf(2, 5), toggleWeek(setOf(2), 5))
        assertEquals(setOf(2), toggleWeek(setOf(2, 5), 5))
    }

    @Test fun spanIsMinAndMaxOfInRangeSelection() {
        assertEquals(1 to 9, weekSpanOf(setOf(9, 1, 4), 16))
        assertEquals(3 to 5, weekSpanOf(setOf(3, 5, 40), 16))
    }

    @Test fun spanIsNullWhenNoWeekInRange() {
        assertNull(weekSpanOf(emptySet(), 16))
        assertNull(weekSpanOf(setOf(20), 16))
    }

    @Test fun rangeSeedClampsToMaxWeek() {
        assertEquals(setOf(14, 15, 16), weeksFromRange(14, 20, 16))
    }

    @Test fun customModeSeedsSelectionFromRangeWhenNoExplicitList() {
        assertEquals(setOf(3, 4, 5), block(weekType = 3, startWeek = 3, endWeek = 5).selectedWeeks)
    }

    @Test fun explicitSelectionIsKeptAndNotOverwrittenBySeed() {
        assertEquals(setOf(2, 7, 11), block(weekType = 3, selected = setOf(2, 7, 11)).selectedWeeks)
    }

    @Test fun saveBoundsUseExplicitSelectionInCustomMode() {
        assertEquals(2 to 11, weekBoundsForSave(block(weekType = 3, selected = setOf(2, 7, 11))))
    }

    @Test fun saveBoundsUseRangeInRegularModes() {
        assertEquals(1 to 16, weekBoundsForSave(block(weekType = 0, startWeek = 1, endWeek = 16, selected = setOf(2, 3))))
    }
}
