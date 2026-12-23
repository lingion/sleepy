package com.lingion.sleepy.data.diff

import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** 重新导入时按节次认回旧课程:保留本机字段,认不准就不猜。 */
class CourseUpdateTest {
    private val old = CourseEntity(
        id = 42, tableId = 1, groupId = "math", courseName = "Math", teacher = "旧老师", room = "旧教室",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16,
        color = "#FF00FF00", alias = "My math", note = "Bring book",
    )

    private fun fresh(node: Int) =
        old.copy(id = 0, groupId = "", startNode = node, color = "#FF6750A4", alias = "", note = "")

    @Test
    fun changedCourseTakesRemoteFieldsAndKeepsLocalOnes() {
        val diff = diffImportedCourses(listOf(old), listOf(fresh(1).copy(teacher = "新老师", room = "新教室")))
        assertEquals(listOf(old.copy(teacher = "新老师", room = "新教室")), diff.merged)
        assertEquals(1, diff.changed.size)
        assertEquals(0, diff.added.size + diff.removed.size)
    }

    @Test
    fun exactRowsKeepTheirIdentityRegardlessOfIncomingOrder() {
        for (incoming in listOf(listOf(fresh(3), fresh(1)), listOf(fresh(1), fresh(3)))) {
            val diff = diffImportedCourses(listOf(old), incoming)
            assertEquals(old, diff.merged.single { it.startNode == 1 })
            assertEquals(listOf(0L to 3), diff.added.map { it.id to it.startNode })
            assertEquals(0, diff.changed.size + diff.removed.size)
        }
    }

    @Test
    fun ambiguousFallbackOnEitherSideStaysAddedAndRemoved() {
        val twoNew = diffImportedCourses(listOf(old), listOf(fresh(3), fresh(5)))
        assertEquals(listOf(2, 0, 1), listOf(twoNew.added.size, twoNew.changed.size, twoNew.removed.size))
        assertEquals(listOf(0L, 0L), twoNew.merged.map { it.id })
        val twoOld = diffImportedCourses(listOf(old, old.copy(id = 43, startNode = 3)), listOf(fresh(5)))
        assertEquals(listOf(1, 0, 2), listOf(twoOld.added.size, twoOld.changed.size, twoOld.removed.size))
    }

    @Test
    fun newCourseKeepsItsOwnFieldsUnlessExactlyOneGroupMatches() {
        val incoming = fresh(1).copy(day = 3, groupId = "own", alias = "own")
        for (existing in listOf(
            emptyList(),
            listOf(old, old.copy(id = 43, groupId = "math2", day = 2)),
            listOf(old.copy(groupId = "")),
        )) {
            assertEquals(listOf(incoming), diffImportedCourses(existing, listOf(incoming)).added)
        }
        val ownColour = old.copy(colorMode = CourseColorMode.CUSTOM)
        assertEquals("单行自定义颜色不外传", incoming.color, diffImportedCourses(listOf(ownColour), listOf(incoming)).added.single().color)
    }

    @Test
    fun newMeetingOfAnExistingCourseInheritsGroupAliasAndColourButNotNote() {
        val diff = diffImportedCourses(listOf(old), listOf(fresh(1), fresh(1).copy(day = 3)))
        val added = diff.added.single()
        assertEquals(listOf("math", "My math", old.color, ""), listOf(added.groupId, added.alias, added.color, added.note))
        assertEquals(old, diff.merged.single { it.day == 1 })
    }
}
