package com.lingion.sleepy.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.resolveReminderTableScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 哪些课表会发提醒,以及手动开关只改目标课表。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReminderTableScopeTest {
    private val a = TimeTableEntity(id = 1, name = "A", startDate = "2026-09-07", isDefault = true)
    private val b = a.copy(id = 2, name = "B", isDefault = false)

    private fun enabled(tables: List<TimeTableEntity>, selected: Long?) =
        resolveReminderTableScope(tables, selected).filter { it.reminderEnabled }.map { it.id }

    @Test
    fun automaticScopeFollowsSelectionUntilTheUserChoosesTables() {
        val cases = listOf(
            Triple("当前课表", listOf(a, b) to 2L, listOf(2L)),
            Triple("选中项已不存在时用默认", listOf(b, a) to 99L, listOf(1L)),
            Triple("没有默认时用第一张", listOf(b, a.copy(isDefault = false)) to null, listOf(2L)),
            Triple("没有课表", emptyList<TimeTableEntity>() to null, emptyList()),
            Triple("旧版关闭保持关闭", listOf(a.copy(reminderEnabled = false), b) to 1L, emptyList()),
            Triple("未选中课表的旧开关无影响", listOf(a, b.copy(reminderEnabled = false)) to 1L, listOf(1L)),
            Triple("手动全关后不回到自动", listOf(a.copy(reminderOverride = false), b) to 2L, emptyList()),
            Triple("手动选择优先于当前课表", listOf(a.copy(reminderOverride = true), b) to 2L, listOf(1L)),
        )
        cases.forEach { (name, input, expected) -> assertEquals(name, expected, enabled(input.first, input.second)) }
    }

    @Test
    fun toggleTouchesOnlyTheTargetTableAndNeverRecreatesOne() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = database.timeTableDao()
            dao.insertAll(listOf(a, b.copy(reminderEnabled = false)))
            assertEquals(1, dao.setReminderEnabled(1, false))
            assertEquals(0, dao.setReminderEnabled(99, true))
            assertEquals(
                listOf(a.copy(reminderEnabled = false, reminderOverride = false), b.copy(reminderEnabled = false)),
                dao.getAll().sortedBy { it.id },
            )
        } finally {
            database.close()
        }
    }
}
