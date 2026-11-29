package com.lingion.sleepy.ui.screen.edit

import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 编辑已有课程时, 「跟随组色却没有颜色值」的待保存行在保存时补上已落库的组色。
 * 起因: 编辑页点「新增一个上课时段」加的卡默认跟随组色, 卡上没有颜色值。本课组色是
 * 自定义色时, 课表上每一行只看自己带的颜色值, 新时段保存后显示成另一种颜色。
 * 整条界面管线另见 GroupColorSavePipelineTest。
 */
class SavedGroupColorFollowTest {

    private val groupColor = "#FF3399DD"
    private val unset = "#FF6750A4"

    private fun row(id: Long, mode: Int, color: String) = CourseEntity(
        id = id, tableId = 1, groupId = "math", courseName = "Math", day = 1,
        startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    @Test
    fun rowsThatFollowTheGroupWithoutAColorTakeTheSavedGroupColor() {
        val rows = listOf(
            row(1, CourseColorMode.GROUP, ""),
            row(2, CourseColorMode.GROUP, unset),
            row(3, CourseColorMode.GROUP, unset.lowercase()),
        )
        val filled = applySavedGroupColorToUncoloredRows(rows, groupColor)
        assertEquals(listOf(groupColor, groupColor, groupColor), filled.map { it.color })
        // 只改颜色值, 颜色模式和其它字段原样
        assertEquals(rows.map { it.copy(color = "") }, filled.map { it.copy(color = "") })
    }

    @Test
    fun rowsThatAlreadyCarryAColorAreReturnedAsTheyAre() {
        val rows = listOf(
            row(1, CourseColorMode.GROUP, "#FF112233"), // 跟随组色, 但自己带着别的颜色值
            row(2, CourseColorMode.GROUP, groupColor), // 已经是组色
            row(3, CourseColorMode.AUTO, ""),
            row(4, CourseColorMode.CUSTOM, "#FFAA0000"),
        )
        val filled = applySavedGroupColorToUncoloredRows(rows, groupColor)
        rows.indices.forEach { assertSame(rows[it], filled[it]) }
    }

    @Test
    fun withoutASavedGroupColorTheRowsAreReturnedUntouched() {
        val rows = listOf(row(1, CourseColorMode.GROUP, unset))
        assertSame(rows, applySavedGroupColorToUncoloredRows(rows, null))
    }
}
