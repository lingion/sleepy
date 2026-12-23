package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-10-26 用户定令: 加课四路径先进逐组勾选界面。
 * 锁勾选主键的纯函数语义 — 同一组课程在分组与过滤两侧必须得到同一稳定键,
 * 不依赖对象身份/解析顺序。
 */
class CourseSelectionContractTest {

    private fun course(
        groupId: String = "",
        name: String,
        teacher: String = "",
        room: String = "",
        day: Int = 1,
        startNode: Int = 1,
    ) = CourseEntity(
        id = 0L,
        groupId = groupId,
        tableId = 0L,
        courseName = name,
        teacher = teacher,
        room = room,
        day = day,
        startNode = startNode,
        step = 1,
        startWeek = 1,
        endWeek = 16,
        color = "#FF6750A4",
    )

    /** 勾选时的分组键与保存时的过滤键必须一致,否则勾掉的课程仍会被导入。 */
    @Test
    fun `arrangements of one course share a selection key and are shown once`() {
        assertEquals(
            listOf("g1", "name:高等数学|张三", "name:高等数学|张三", "name:高等数学|李四"),
            listOf(
                course(groupId = "g1", name = "高等数学"), course(name = " 高等数学 ", teacher = " 张三 "),
                course(name = "高等数学", teacher = "张三"), course(name = "高等数学", teacher = "李四"),
            ).map(::importCourseGroupKey),
        )
        val courses = listOf(
            course(groupId = "g1", name = "英语", room = "A102"),
            course(groupId = "g2", name = "体育"),
            course(groupId = "g1", name = "英语", room = " A101 ", day = 2),
        )
        val groups = groupCoursesForImportSelection(courses).associateBy { it.id }
        assertEquals(setOf("g1", "g2"), groups.keys)
        assertEquals(listOf(courses[0], courses[2]), groups.getValue("g1").rows)
        assertEquals(listOf("A101", "A102"), groups.getValue("g1").rooms)
        assertEquals(emptyList<String>(), groups.getValue("g2").rooms)
    }
}
