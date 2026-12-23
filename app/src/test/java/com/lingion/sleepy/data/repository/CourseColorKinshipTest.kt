package com.lingion.sleepy.data.repository

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.CourseColorUtil
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 重新导入时同名课沿用旧课程组,颜色因此不变;只给新课补色。 */
class CourseColorKinshipTest {
    private fun row(name: String, group: String = UUID.randomUUID().toString()) = CourseEntity(
        id = 0, groupId = group, tableId = 1, courseName = name,
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "",
    )

    @Test
    fun sameNameInheritsTheOldGroupAndNewNamesGetOneGroupPerName() {
        val known = knownNameToGroupId(listOf(row(" Discrete  Math ", "old"), row("复变函数", "a"), row("复变函数", "b")))
        assertEquals("同名冲突取首个", mapOf("discrete math" to "old", "复变函数" to "a"), known)
        val groups = normalizedImportGroups(
            listOf(row("discrete math"), row("复变函数"), row("新课", "preset"), row("全新课", ""), row("全新课", "")), known,
        ).map { it.groupId }
        assertEquals(listOf("old", "a", "preset"), groups.take(3))
        assertTrue("空组号分配新组", groups[3].isNotBlank() && groups[3] !in groups.take(3))
        assertEquals("同批同名归一组", groups[3], groups[4])
    }

    @Test
    fun onlyNewGroupsGetAHueThatStaysApartFromExistingOnes() {
        val anchor = 275f
        val existing = CourseColorUtil.planHuesForGroups(anchor, emptyList(), listOf("a", "b", "c"))
        val added = CourseColorUtil.planHuesForGroups(anchor, existing.values.toList(), listOf("new"))
        assertEquals(setOf("a", "b", "c"), existing.keys)
        assertEquals(setOf("new"), added.keys)
        val hues = (existing.values + added.values).map { ((it - anchor) % 360f + 360f) % 360f }.sorted()
        // 相对主题色只能落在两段允许弧内。
        assertTrue("$hues", hues.all { it in 30f..150f || it in 210f..330f })
        assertTrue("$hues", hues.zipWithNext().all { (a, b) -> b - a >= 10f })
        assertTrue("经典配色不写入", CourseColorUtil.planHuesForGroups(null, emptyList(), listOf("a")).isEmpty())
    }
}
