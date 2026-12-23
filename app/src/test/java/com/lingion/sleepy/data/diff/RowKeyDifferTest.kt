package com.lingion.sleepy.data.diff

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** 编辑课程时的行级差异:只动真正变了的行。 */
class RowKeyDifferTest {
    private fun row(id: Long, room: String, group: String = "g1") = CourseEntity(
        id = id, groupId = group, tableId = 1, courseName = "x", room = room,
        day = 1, startNode = 1, step = 1, startWeek = 1, endWeek = 16, color = "#FF111111",
    )

    private val server = listOf(row(1, "A"), row(2, "B").copy(alias = "别名"), row(3, "A", group = "g2"))

    @Test
    fun rowsAreInsertedDeletedAndReplacedWithoutTouchingOthers() {
        val added = row(0, "D")
        val moved = row(0, "A2")
        val cases = mapOf(
            "未改动" to (server to (emptyList<CourseEntity>() to emptyList<Long>())),
            "增一行" to (server + added to (listOf(added) to emptyList())),
            "删一行" to (server - server[1] to (emptyList<CourseEntity>() to listOf(2L))),
            "改地点等于换行" to (listOf(moved) + server.drop(1) to (listOf(moved) to listOf(1L))),
        )
        for ((name, case) in cases) {
            val diff = RowKeyDiffer.diff(case.first, server)
            assertEquals(name, case.second, diff.toInsert to diff.toDelete)
            assertEquals(name, emptyList<CourseEntity>(), diff.toUpdate)
        }
    }

    @Test
    fun displayFieldsUpdateTheSameRow() {
        // 别名改了、别名清空都必须落库;颜色与备注同样不改变行身份。
        for (edited in listOf(
            server[0].copy(alias = "高数(强化)"),
            server[1].copy(alias = ""),
            server[0].copy(colorMode = 1, color = "", note = "新"),
        )) {
            val diff = RowKeyDiffer.diff(server.map { if (it.id == edited.id) edited else it }, server)
            assertEquals(listOf(edited), diff.toUpdate)
            assertEquals(0, diff.toInsert.size + diff.toDelete.size)
        }
    }
}
