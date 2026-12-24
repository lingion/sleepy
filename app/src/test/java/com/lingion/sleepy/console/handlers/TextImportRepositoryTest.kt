package com.lingion.sleepy.console.handlers

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.repository.RepositoryRule
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 文本导入走仓库的事务化建表: 节次覆盖课程, 控制台自建表不占撤回栈。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class TextImportRepositoryTest {
    @get:Rule val room = RepositoryRule()

    @Test
    fun text_import_builds_one_complete_table() = runBlocking {
        val body = JSONObject().put("text", "晚课\t张三\tA101\t1\t13-14\t1-16\t0").toString()
        val deps = CourseDeps(readFile = { null }, today = { "2026-09-07" })
        val res = JSONObject(handleCourse(SleepyAppRepository(), deps, body))
        assertTrue(res.toString(), res.getBoolean("ok"))
        val table = room.repo.getAllTables().single()
        assertTrue(table.name.startsWith("console: "))
        assertTrue(table.isDefault)
        assertEquals(14, TimeTableUtils.parseTimeSlotRows(table.timeJson).maxOf { it.node })
        assertEquals(1, room.repo.getCourses(table.id).size)
        assertFalse(UndoManager.hasSnapshot)
    }
}
