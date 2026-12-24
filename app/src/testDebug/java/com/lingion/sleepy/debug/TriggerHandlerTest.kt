package com.lingion.sleepy.debug

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.RepositoryRule
import com.lingion.sleepy.debug.console.TriggerHandler
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 调试触发接口不能按名称关键词删用户课表。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class TriggerHandlerTest {
    @get:Rule val room = RepositoryRule()

    private val userTables = listOf("期末测试安排", "流体力学流体")

    @Before
    fun setup() = runBlocking {
        (userTables + "console: tmp").forEach {
            room.db.timeTableDao().insert(TimeTableEntity(name = it, startDate = "2026-09-07"))
        }
    }

    private fun names() = runBlocking { room.repo.getAllTables().map { it.name }.toSet() }

    private fun call(body: String) = JSONObject(TriggerHandler.handle(room.app, body))

    @Test
    fun sync_deletes_nothing() {
        val before = names()
        assertTrue(call("""{"type":"sync"}""").getBoolean("ok"))
        assertEquals(before, names())
    }

    @Test
    fun cleanup_only_removes_console_tables() {
        assertTrue(call("""{"type":"restore_and_cleanup"}""").getBoolean("ok"))
        assertEquals(userTables.toSet(), names())
    }

    @Test
    fun deleting_non_default_tables_requires_confirm() {
        val before = names()
        assertFalse(call("""{"type":"delete_non_default_tables"}""").getBoolean("ok"))
        assertEquals(before, names())
    }
}
