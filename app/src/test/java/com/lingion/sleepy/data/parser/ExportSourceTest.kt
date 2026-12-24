package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 绑定独立作息表的课表, 各导出路径都要用同一份生效作息。 */
class ExportSourceTest {
    private val stale = """[{"node":1,"start":"08:00","end":"08:45"}]"""
    private val current = """[{"node":1,"start":"08:30","end":"09:15"}]"""
    private val table = TimeTableEntity(
        id = 1, name = "课表", startDate = "2026-03-02", nodesPerDay = 1, timeJson = stale, periodTableId = 7,
    )
    private val bound = PeriodTableEntity(id = 7, name = "夏季作息", nodesPerDay = 1, timeJson = current)

    @Test
    fun boundTableExportsCurrentScheduleWithPeriodBlock() {
        val source = ExportSource.of(table, bound)
        assertEquals(current, source.table.timeJson)
        assertEquals(current, source.periodTable?.timeJson)

        val text = SleepyNativeExporter.exportShareText(
            source.table.name, source.table.startDate, source.table.maxWeek, source.table.nodesPerDay,
            source.table.timeJson, emptyList(), periodTable = source.periodTable,
        )
        assertTrue(text.contains("夏季作息"))
        assertFalse(text.contains("08:00") || text.contains("0800"))
    }

    @Test
    fun unboundTableIsExportedAsStored() {
        val source = ExportSource.of(table.copy(periodTableId = null), null)
        assertEquals(stale, source.table.timeJson)
        assertNull(source.periodTable)
    }

    @Test
    fun exportScreensDoNotPassUnhydratedSchedule() {
        listOf(
            "src/main/java/com/lingion/sleepy/ui/screen/mine/ExportScreen.kt",
            "src/main/java/com/lingion/sleepy/ui/component/ShareScheduleSheet.kt",
        ).forEach { path ->
            val code = sequenceOf(File(path), File("app/$path")).first { it.isFile }.readText()
            assertFalse(path, Regex("""\btable\.timeJson\b""").containsMatchIn(code.replace("source.table.timeJson", "")))
        }
    }
}
