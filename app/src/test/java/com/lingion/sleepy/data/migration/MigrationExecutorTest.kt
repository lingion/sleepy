package com.lingion.sleepy.data.migration

import android.content.SharedPreferences
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 文件名→SharedPreferences 的内存版 PrefsStore; 未预置文件名按 Android 语义返回空 prefs。 */
internal class FakePrefsStore(vararg fileNames: String) : MigrationExecutor.PrefsStore {
    val prefsByName = LinkedHashMap(fileNames.associate { it to FakePrefs() })
    override fun open(fileName: String): SharedPreferences =
        prefsByName.getOrPut(fileName) { FakePrefs() }
}

/** 换机包的导出与导入:选择范围、覆盖、合并与损坏包。 */
class MigrationExecutorTest {
    private class Daos {
        val courses = FakeCourseDao()
        val tables = FakeTimeTableDao()
        val periods = FakePeriodTableDao()
        val drafts = FakeImportDraftDao()

        suspend fun export(store: FakePrefsStore, vararg modules: MigrationModule) =
            MigrationExecutor.export(modules.toSet(), store, courses, tables, periods, drafts)
        suspend fun import(bytes: ByteArray, mode: MigrationExecutor.ImportMode, store: FakePrefsStore) =
            MigrationExecutor.import(bytes, mode, store, courses, tables, periods, drafts)
    }

    private val course = CourseEntity(
        id = 101, groupId = "g", tableId = 5, courseName = "课", day = 1, startNode = 1, step = 1, startWeek = 1, endWeek = 1, color = "#FF6750A4",
    )

    @Test
    fun databasePackageCarriesItsDependencyAndRestoresOriginalIds() = runBlocking {
        val source = Daos()
        source.periods.insert(PeriodTableEntity(id = 9, name = "p", timeJson = "[]", createdAt = 1, updatedAt = 1))
        source.tables.insert(TimeTableEntity(id = 5, name = "t", startDate = "", timeJson = "[]", createdAt = 1, periodTableId = 9))
        source.courses.insert(course)
        val exported = source.export(FakePrefsStore("sleepy_prefs"), MigrationModule.DATABASE)
        assertEquals("数据库依赖的状态模块自动带上,未选的偏好不带", listOf("database", "persisted_state"), exported.manifest.modules)

        val target = Daos().apply { courses.insert(course.copy(id = 999, courseName = "脏数据")) }
        val report = target.import(exported.bytes, MigrationExecutor.ImportMode.OVERWRITE, FakePrefsStore("sleepy_prefs"))
        assertEquals(source.periods.getAll(), target.periods.getAll())
        assertEquals(source.tables.getAll(), target.tables.getAll())
        assertEquals(source.courses.getAll(), target.courses.getAll())
        assertEquals(1, report.counts.courses)
    }

    @Test
    fun preferenceFilesAreReplacedOrMergedAndAbsentFilesStay() = runBlocking {
        val source = FakePrefsStore("sleepy_prefs", "widget_scroll_prefs")
        source.open("sleepy_prefs").edit().putString("shared", "from-package").commit()
        source.open("widget_scroll_prefs").edit().putBoolean("scrollOn", true).commit()
        val exported = Daos().export(source, MigrationModule.PREFERENCES, MigrationModule.WIDGETS)
        for (mode in MigrationExecutor.ImportMode.entries) {
            val store = FakePrefsStore("sleepy_prefs", "widget_bindings")
            store.open("sleepy_prefs").edit().putString("shared", "local").putString("localOnly", "mine").commit()
            store.open("widget_bindings").edit().putString("localBinding", "keep-me").commit()
            val report = Daos().import(exported.bytes, mode, store)
            val prefs = store.open("sleepy_prefs")
            assertEquals("$mode", "from-package", prefs.getString("shared", ""))
            assertEquals("$mode", if (mode == MigrationExecutor.ImportMode.MERGE) "mine" else null, prefs.getString("localOnly", null))
            assertEquals("$mode 包内没有的文件不动", "keep-me", store.open("widget_bindings").getString("localBinding", ""))
            assertTrue("$mode", store.open("widget_scroll_prefs").getBoolean("scrollOn", false))
            assertEquals(mode, report.mode)
            assertEquals(listOf(MigrationModule.PREFERENCES, MigrationModule.WIDGETS), report.appliedModules)
            assertEquals(listOf(2, 2), listOf(report.counts.prefFiles, report.counts.prefKeys))
        }
    }

    @Test
    fun corruptPackageIsRejectedBeforeTouchingLocalData() = runBlocking {
        val store = FakePrefsStore("sleepy_prefs")
        store.open("sleepy_prefs").edit().putString("safe", "untouched").commit()
        val local = Daos().apply { courses.insert(course) }
        val error = runCatching { local.import("not a zip".toByteArray(), MigrationExecutor.ImportMode.OVERWRITE, store) }.exceptionOrNull()
        assertTrue("$error", error is MigrationPackageException)
        assertEquals("untouched", store.open("sleepy_prefs").getString("safe", ""))
        assertEquals(listOf(course), local.courses.getAll())
    }

    private fun databasePayload() = MigrationDatabaseCodec.encode(
        MigrationDatabaseCodec.DatabaseSnapshot(
            timeTables = listOf(
                MigrationDatabaseCodec.TimeTableRow(id = 5, name = "包内表", startDate = "2026-09-07", timeJson = "[]", createdAt = 1),
            ),
            courses = with(MigrationDatabaseCodec) { listOf(course.toRow(), course.copy(id = 102, tableId = 77).toRow()) },
        ),
    )

    @Test
    fun badPreferencePayloadLeavesDatabaseUntouched() = runBlocking {
        val bytes = MigrationPackageCodec.write(
            linkedMapOf(MigrationModule.DATABASE to databasePayload(), MigrationModule.PREFERENCES to "{broken"),
            1L,
        )
        val local = Daos().apply { courses.insert(course.copy(courseName = "本机课")) }
        val result = runCatching { local.import(bytes, MigrationExecutor.ImportMode.OVERWRITE, FakePrefsStore()) }
        assertTrue(result.isFailure)
        assertEquals(listOf("本机课"), local.courses.getAll().map { it.courseName })
    }

    @Test
    fun overwriteSkipsCoursesWithoutATable() = runBlocking {
        val bytes = MigrationPackageCodec.write(linkedMapOf(MigrationModule.DATABASE to databasePayload()), 1L)
        val target = Daos()
        val report = target.import(bytes, MigrationExecutor.ImportMode.OVERWRITE, FakePrefsStore())
        assertEquals(listOf(5L), target.courses.getAll().map { it.tableId })
        assertEquals(1, report.counts.courses)
    }

    @Test
    fun mergeRemapsTableReferencesAndKeepsLocalChoices() = runBlocking {
        val source = FakePrefsStore("sleepy_prefs", "widget_bindings")
        source.open("sleepy_prefs").edit().putLong("current_selected_table_id", 5L)
            .putString("holiday_transfer_5", "moved").putString("holiday_transfer_77", "orphan").commit()
        source.open("widget_bindings").edit().putLong("app_widget_1", 5L).putLong("app_widget_2", 5L).commit()
        val prefsBytes = Daos().export(source, MigrationModule.PREFERENCES, MigrationModule.WIDGETS)
        val modules = LinkedHashMap(MigrationPackageCodec.read(prefsBytes.bytes).modules)
        modules[MigrationModule.DATABASE] = databasePayload()

        val target = Daos().apply {
            tables.insert(TimeTableEntity(id = 0, name = "本机表", startDate = "", timeJson = "[]", createdAt = 1))
        }
        val store = FakePrefsStore("sleepy_prefs", "widget_bindings")
        store.open("sleepy_prefs").edit().putLong("current_selected_table_id", 1L).commit()
        store.open("widget_bindings").edit().putLong("app_widget_1", 1L).commit()
        target.import(MigrationPackageCodec.write(modules, 1L), MigrationExecutor.ImportMode.MERGE, store)

        val newId = target.tables.getAll().single { it.name == "包内表" }.id
        val prefs = store.open("sleepy_prefs")
        assertEquals(1L, prefs.getLong("current_selected_table_id", 0L))
        assertEquals("moved", prefs.getString("holiday_transfer_$newId", null))
        assertEquals(null, prefs.getString("holiday_transfer_77", null))
        assertEquals(1L, store.open("widget_bindings").getLong("app_widget_1", 0L))
        assertEquals(newId, store.open("widget_bindings").getLong("app_widget_2", 0L))
    }
}
