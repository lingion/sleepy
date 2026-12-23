package com.lingion.sleepy.ui.screen.schedule

import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TableSelectionTest {
    private fun table(id: Long, default: Boolean = false) = TimeTableEntity(
        id = id, name = "Table $id", startDate = "2026-09-07", isDefault = default,
    )

    private fun check(name: String, expected: Long?, tables: List<TimeTableEntity>, current: Long?, persisted: Long?, initialized: Boolean) =
        assertEquals(name, expected, resolveSelectedTableId(tables, current, persisted, initialized))

    @Test fun selectionFollowsNewDefaultButKeepsManualChoiceAndSurvivesDeletion() {
        val old = table(2)
        val oldDefault = table(1, default = true)
        check("导入出的新默认表盖过之前选中的备份", 3L, listOf(table(3, true), old, table(1)), 2, 2, true)
        check("导入到已有课表", 1L, listOf(table(3), old, oldDefault), 2, 2, true)
        check("更新的备份不抢走导入目标", 1L, listOf(old, oldDefault), 1, 1, true)
        check("手动选择后, 默认标记还没写完", 2L, listOf(table(3), old, oldDefault), 2, 1, true)
        check("手动选择后, 默认标记已写完", 2L, listOf(table(3), table(2, true), table(1)), 2, 1, true)
        check("选中的课表被删, 回到默认表", 1L, listOf(table(3), oldDefault), 2, 1, true)
        check("没有课表", null, emptyList(), 2, 1, true)
        check("重启后用默认表而不是最新的备份", 1L, listOf(old, oldDefault), null, null, false)
    }
}
