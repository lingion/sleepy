package com.lingion.sleepy.data.migration

import com.lingion.sleepy.data.dao.CourseDao
import com.lingion.sleepy.data.dao.ImportDraftDao
import com.lingion.sleepy.data.dao.PeriodTableDao
import com.lingion.sleepy.data.dao.TimeTableDao
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.ImportDraftEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwSchoolInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import com.lingion.sleepy.data.repository.resolveReminderTableScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 模拟 Room autoGenerate 语义: id==0 走自增, id!=0 保留显式 id (REPLACE)。 */
internal class FakeCourseDao : CourseDao {
    val rows = LinkedHashMap<Long, CourseEntity>()
    private var nextId = 1L

    override suspend fun insert(course: CourseEntity): Long {
        val id = if (course.id == 0L) nextId++ else course.id
        rows[id] = course.copy(id = id)
        return id
    }

    override suspend fun insertAll(courses: List<CourseEntity>): List<Long> = courses.map { insert(it) }

    override suspend fun update(course: CourseEntity) {
        rows[course.id] = course
    }

    override suspend fun updateAll(courses: List<CourseEntity>) = courses.forEach { update(it) }

    override suspend fun insertKeepId(course: CourseEntity): Long {
        rows[course.id] = course
        return course.id
    }

    override suspend fun deleteByIds(ids: List<Long>) = ids.forEach { rows.remove(it) }
    override suspend fun deleteById(id: Long) { rows.remove(id) }
    override suspend fun deleteByTableId(tableId: Long) { rows.values.removeAll { it.tableId == tableId } }
    override suspend fun deleteByGroupId(tableId: Long, groupId: String) {
        rows.values.removeAll { it.tableId == tableId && it.groupId == groupId }
    }

    override suspend fun deleteAll() = rows.clear()
    override suspend fun getAll(): List<CourseEntity> = rows.values.toList()
    override suspend fun getById(id: Long): CourseEntity? = rows[id]
    override fun observeByTable(tableId: Long): Flow<List<CourseEntity>> = flowOf(emptyList())
    override suspend fun getByTableAndDayOnce(tableId: Long, day: Int): List<CourseEntity> = emptyList()
    override suspend fun getByTable(tableId: Long): List<CourseEntity> = rows.values.filter { it.tableId == tableId }
    override suspend fun getByGroupId(tableId: Long, groupId: String): List<CourseEntity> =
        rows.values.filter { it.tableId == tableId && it.groupId == groupId }

    override suspend fun countByTable(tableId: Long): Int = getByTable(tableId).size
    override suspend fun totalCount(): Int = rows.size
}

internal class FakeTimeTableDao : TimeTableDao {
    override suspend fun setReminderEnabled(id: Long, enabled: Boolean): Int {
        val current = rows[id] ?: return 0
        rows[id] = current.copy(reminderEnabled = enabled, reminderOverride = enabled)
        return 1
    }

    val rows = LinkedHashMap<Long, TimeTableEntity>()
    private var nextId = 1L
    var defaultId: Long? = null

    override suspend fun insert(table: TimeTableEntity): Long {
        val id = if (table.id == 0L) nextId++ else table.id
        rows[id] = table.copy(id = id)
        return id
    }

    override suspend fun insertAll(tables: List<TimeTableEntity>) = tables.forEach { insert(it) }
    override suspend fun update(table: TimeTableEntity) {
        rows[table.id] = table
    }

    override suspend fun deleteById(id: Long) { rows.remove(id) }
    override suspend fun deleteAll() {
        rows.clear()
        defaultId = null
    }

    override suspend fun getById(id: Long): TimeTableEntity? = rows[id]
    override fun observeById(id: Long): Flow<TimeTableEntity?> = flowOf(null)
    override fun observeAll(): Flow<List<TimeTableEntity>> = flowOf(emptyList())
    override suspend fun getAll(): List<TimeTableEntity> = rows.values.toList()
    override suspend fun count(): Int = rows.size
    override suspend fun setDefault(id: Long) {
        defaultId = id
    }

    override suspend fun getDefault(): TimeTableEntity? = defaultId?.let { rows[it] }
    override suspend fun getAllBoundTo(periodTableId: Long): List<TimeTableEntity> =
        rows.values.filter { it.periodTableId == periodTableId }
}

internal class FakePeriodTableDao : PeriodTableDao {
    val rows = LinkedHashMap<Long, PeriodTableEntity>()
    private var nextId = 1L

    override suspend fun insert(table: PeriodTableEntity): Long {
        val id = if (table.id == 0L) nextId++ else table.id
        rows[id] = table.copy(id = id)
        return id
    }

    override suspend fun insertAll(tables: List<PeriodTableEntity>) = tables.forEach { insert(it) }
    override suspend fun update(table: PeriodTableEntity) {
        rows[table.id] = table
    }

    override suspend fun deleteById(id: Long) { rows.remove(id) }
    override suspend fun deleteAll() = rows.clear()
    override suspend fun getById(id: Long): PeriodTableEntity? = rows[id]
    override fun observeById(id: Long): Flow<PeriodTableEntity?> = flowOf(null)
    override fun observeAll(): Flow<List<PeriodTableEntity>> = flowOf(emptyList())
    override suspend fun getAll(): List<PeriodTableEntity> = rows.values.toList()
    override suspend fun count(): Int = rows.size
    override suspend fun boundTableCount(id: Long): Int = 0
    override suspend fun boundTableIds(id: Long): List<Long> = emptyList()
}

internal class FakeImportDraftDao : ImportDraftDao {
    val rows = LinkedHashMap<String, ImportDraftEntity>()

    override suspend fun insert(draft: ImportDraftEntity) {
        rows[draft.id] = draft
    }

    override suspend fun update(draft: ImportDraftEntity) {
        rows[draft.id] = draft
    }

    override suspend fun upsert(draft: ImportDraftEntity) {
        rows[draft.id] = draft
    }

    override suspend fun getById(id: String): ImportDraftEntity? = rows[id]
    override fun observeById(id: String): Flow<ImportDraftEntity?> = flowOf(null)
    override fun observeAll(): Flow<List<ImportDraftEntity>> = flowOf(emptyList())
    override suspend fun getAll(): List<ImportDraftEntity> = rows.values.toList()
    override suspend fun deleteById(id: String) { rows.remove(id) }
    override suspend fun deleteAll() = rows.clear()
}

/** 备份与恢复数据库:字段不丢、关系不断、合并不覆盖本机数据。 */
class MigrationDatabaseCodecTest {
    private class Daos {
        val courses = FakeCourseDao()
        val tables = FakeTimeTableDao()
        val periods = FakePeriodTableDao()
        val drafts = FakeImportDraftDao()

        suspend fun collect() = MigrationDatabaseCodec.collect(courses, tables, periods, drafts)
        suspend fun overwrite(snapshot: MigrationDatabaseCodec.DatabaseSnapshot) =
            MigrationDatabaseCodec.applyOverwrite(snapshot, courses, tables, periods, drafts)
        suspend fun merge(snapshot: MigrationDatabaseCodec.DatabaseSnapshot) =
            MigrationDatabaseCodec.applyMerge(snapshot, courses, tables, periods, drafts)
    }

    private val period = PeriodTableEntity(
        id = 9, name = "默认作息", nodesPerDay = 11, timeJson = "[{}]", smartConfigJson = "{\"s\":1}", comboScheduleJson = "{\"c\":1}",
        createdAt = 1, updatedAt = 2,
    )
    private val table = TimeTableEntity(
        id = 5, name = "大三上", startDate = "2026-09-01", maxWeek = 19, nodesPerDay = 13, timeJson = "[]", color = "#FF112233",
        isDefault = true, smartConfigJson = "{\"s\":2}", createdAt = 3, periodTableId = 9, preBindSnapshotJson = "{\"n\":1}",
        reminderEnabled = false, reminderOverride = false, importSourceJson = "{\"i\":1}", jwSchoolSourceJson = "{\"sourceType\":\"jw\"}",
    )
    private val course = CourseEntity(
        id = 101, groupId = "g1", tableId = 5, courseName = "高数", teacher = "张三", room = "11#301", note = "备注", alias = "math",
        day = 1, startNode = 1, step = 2, startWeek = 3, endWeek = 15, type = 3, color = "#FF6750A4", colorMode = 2,
        ownTime = true, isIrregularNode = true, isIrregularTime = true, startTime = "08:00", endTime = "09:40", credit = 3.5f, level = 1,
        fixedDate = "2026-09-07", selectedWeeks = "3,15",
    )
    private val draft = ImportDraftEntity(
        id = "draft-1", sourceType = "jw", sourceUrl = "https://jw.example.edu.cn/", payloadJson = "{}", createdAt = 4, updatedAt = 5,
    )

    private val targetedDraft = draft.copy(payloadJson = JwImportDraftCodec.toJson(
        JwImportDraftSnapshot(
            school = JwSchoolInfo(sortKey = "X", name = "测试学校"),
            courses = listOf(JwCourse("高数", "A101", "张三", 1, 1, 2, 1, 16)),
            periods = emptyList(), termStartDate = "2026-09-07", tableName = "", smartConfigJson = "",
            targetTableId = 5,
        ),
    ))

    private fun source() = runBlocking {
        Daos().apply {
            periods.insert(period)
            tables.insert(table.copy(jwSchoolSourceVerified = true))
            courses.insert(course)
            drafts.insert(draft)
        }
    }

    @Test
    fun overwriteRestoresEveryFieldAndRemovesLocalRows() = runBlocking {
        val encoded = MigrationDatabaseCodec.encode(source().collect())
        val target = Daos().apply {
            courses.insert(course.copy(id = 500))
            tables.insert(table.copy(id = 500))
        }
        target.overwrite(MigrationDatabaseCodec.decode(encoded))
        assertEquals(listOf(period), target.periods.getAll())
        assertEquals("教务来源随备份走,但已验证标记不走", listOf(table), target.tables.getAll())
        assertEquals(listOf(course), target.courses.getAll())
        assertEquals(listOf(draft), target.drafts.getAll())

        // 备份文件里伪造的已验证标记同样无效。
        val forged = encoded.replaceFirst("\"reminderEnabled\":false", "\"jwSchoolSourceVerified\":true,\"reminderEnabled\":false")
        assertNotEquals(encoded, forged)
        target.overwrite(MigrationDatabaseCodec.decode(forged))
        assertFalse(target.tables.getAll().single().jwSchoolSourceVerified)
    }

    @Test
    fun packageFromAnOlderVersionFillsMissingFieldsWithDefaults() {
        val old = MigrationDatabaseCodec.decode(
            """{"courses":[{"id":1,"groupId":"g","tableId":5,"courseName":"课","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16,"color":"#FF6750A4","removedField":1}],
            "timeTables":[{"id":5,"name":"表","startDate":"","maxWeek":20,"nodesPerDay":12,"timeJson":"[]","color":"#FF6750A4","createdAt":3}]}""",
        )
        assertEquals(
            listOf(CourseEntity(id = 1, groupId = "g", tableId = 5, courseName = "课", day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")),
            with(MigrationDatabaseCodec) { old.courses.map { it.toEntity() } },
        )
        assertEquals(
            listOf(TimeTableEntity(id = 5, name = "表", startDate = "", timeJson = "[]", createdAt = 3)),
            with(MigrationDatabaseCodec) { old.timeTables.map { it.toEntity() } },
        )
        assertEquals(0, old.periodTables.size + old.importDrafts.size)
    }

    @Test
    fun mergeAddsPackageRowsUnderNewIdsWithoutTouchingLocalRows() = runBlocking {
        val snapshot = source().collect().let { it.copy(courses = it.courses + it.courses.single().copy(id = 102, tableId = 404)) }
        val local = Daos().apply {
            periods.insert(period.copy(name = "本地作息"))
            tables.insert(table.copy(name = "本地表", reminderEnabled = true, reminderOverride = null))
            courses.insert(course.copy(courseName = "本地课"))
        }
        local.merge(
            snapshot.copy(timeTables = snapshot.timeTables.map { it.copy(reminderEnabled = true, reminderOverride = true) }),
        )
        assertEquals(listOf("本地作息", "本地表", "本地课"), listOf(local.periods.rows[9]!!.name, local.tables.rows[5]!!.name, local.courses.rows[101]!!.courseName))
        val addedPeriod = local.periods.rows.keys.single { it != 9L }
        val addedTable = local.tables.rows.values.single { it.id != 5L }
        val addedCourse = local.courses.rows.values.single { it.id != 101L }
        assertEquals(addedPeriod, addedTable.periodTableId)
        assertEquals("找不到课表的孤儿课程被跳过", listOf(addedTable.id, "高数"), listOf(addedCourse.tableId, addedCourse.courseName))
        // 默认课表与提醒范围仍由本机决定。
        assertEquals(listOf(5L), local.tables.getAll().filter { it.isDefault }.map { it.id })
        assertEquals(listOf(5L), resolveReminderTableScope(local.tables.getAll(), 5L).filter { it.reminderEnabled }.map { it.id })
    }

    /** 草稿记着要追加到哪张课表,合并时课表换了编号,草稿要跟着换,不能写进本机的同号课表。 */
    @Test
    fun mergedDraftFollowsItsRenumberedTimetable() = runBlocking {
        val snapshot = source().apply { drafts.insert(targetedDraft) }.collect()
        val local = Daos().apply { tables.insert(table.copy(name = "本地表")) }
        local.merge(snapshot)
        val added = local.tables.rows.values.single { it.name == "大三上" }
        assertNotEquals(5L, added.id)
        assertEquals(added.id, JwImportDraftCodec.fromJson(local.drafts.getAll().single().payloadJson)!!.targetTableId)

        val replaced = Daos().apply { overwrite(snapshot) }
        assertEquals(listOf(targetedDraft), replaced.drafts.getAll())
    }
}
