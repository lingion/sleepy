package com.lingion.sleepy.console.handlers

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.ImportDraftEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ImportDraftRepository
import com.lingion.sleepy.data.repository.RepositoryRule
import com.lingion.sleepy.data.undo.UndoManager
import kotlinx.coroutines.flow.first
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

/** 会话复位不能动用户的导入草稿和撤回栈。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class SessionResetRepositoryTest {
    @get:Rule val room = RepositoryRule()

    @Before
    fun setup() = runBlocking {
        SleepyApp::class.java.getDeclaredField("importDraftRepository\$delegate").apply { isAccessible = true }
            .set(room.app, lazyOf(ImportDraftRepository(room.db)))
        room.db.timeTableDao().insert(TimeTableEntity(name = "Mine", startDate = "2026-09-07"))
        room.db.timeTableDao().insert(TimeTableEntity(name = "console: tmp", startDate = "2026-09-07"))
        room.db.importDraftDao().insert(ImportDraftEntity(id = "d1", sourceType = "", sourceUrl = "",
            payloadJson = "{}", createdAt = 0, updatedAt = 0))
        UndoManager.clear()
    }

    private suspend fun draftCount() = room.db.importDraftDao().observeAll().first().size

    @Test
    fun reset_keeps_drafts_and_leaves_no_undo_step() = runBlocking {
        assertTrue(JSONObject(SessionHandler.handle("")).getBoolean("ok"))
        assertEquals(listOf("Mine"), room.repo.getAllTables().map { it.name })
        assertEquals(1, draftCount())
        assertFalse(UndoManager.hasSnapshot)
    }

    @Test
    fun reset_clears_drafts_only_when_asked() = runBlocking {
        SessionHandler.handle("""{"includeDrafts":true}""")
        assertEquals(0, draftCount())
    }
}
