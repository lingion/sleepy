package com.lingion.sleepy.ui.screen.edit

import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 改组色草稿落到待保存的草稿行(用户报障 2026-11-28: 改组色后点保存不生效)。
 * 只动跟随组色的行; 自动散色行和自定义色行原样不动; 没有草稿时什么都不改。
 * 整条界面管线另见 GroupColorSavePipelineTest。
 */
class ApplyGroupColorDraftTest {

    private fun row(id: Long, mode: Int, color: String) = CourseEntity(
        id = id, tableId = 1, groupId = "math", courseName = "Math", day = 1,
        startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    private val drafts = listOf(
        row(1, CourseColorMode.GROUP, "#FF3399DD"),
        row(2, CourseColorMode.GROUP, "#FF3399DD"),
        row(3, CourseColorMode.AUTO, ""),
        row(4, CourseColorMode.CUSTOM, "#FFAA0000"),
    )

    @Test
    fun rowsThatFollowTheGroupTakeTheDraftColorAndNothingElseChanges() {
        val applied = applyGroupColorDraft(drafts, "#FF00FF00")
        assertEquals(drafts[0].copy(color = "#FF00FF00"), applied[0])
        assertEquals(drafts[1].copy(color = "#FF00FF00"), applied[1])
    }

    @Test
    fun autoAndCustomRowsKeepTheirOwnColorAndMode() {
        val applied = applyGroupColorDraft(drafts, "#FF00FF00")
        assertEquals(drafts[2], applied[2])
        assertEquals("", applied[2].color)
        assertEquals(CourseColorMode.AUTO, applied[2].colorMode)
        assertEquals(drafts[3], applied[3])
        assertEquals("#FFAA0000", applied[3].color)
        assertEquals(CourseColorMode.CUSTOM, applied[3].colorMode)
    }

    @Test
    fun groupRowsThatDriftedApartAreAllBroughtToTheDraftColor() {
        val drifted = listOf(
            row(1, CourseColorMode.GROUP, "#FF3399DD"),
            row(2, CourseColorMode.GROUP, "#FF112233"),
        )
        val applied = applyGroupColorDraft(drifted, "#FF00FF00")
        assertEquals(listOf("#FF00FF00", "#FF00FF00"), applied.map { it.color })
    }

    @Test
    fun withoutADraftTheRowsAreReturnedUntouched() {
        assertSame(drafts, applyGroupColorDraft(drafts, null))
    }
}
