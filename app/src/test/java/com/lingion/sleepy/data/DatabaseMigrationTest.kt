package com.lingion.sleepy.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CalendarImportRecordEntity
import com.lingion.sleepy.data.entity.CourseColorEntity
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 旧版数据库升级不丢数据:用 Room 真正打开旧库,由 Room 自己校验迁移后的结构,
 * 再逐字段核对旧行与新列默认值。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun schema(version: Int): JSONObject {
        val root = requireNotNull(System.getProperty("sleepy.test.root"))
        return JSONObject(File(root, "app/schemas/com.lingion.sleepy.data.AppDatabase/$version.json").readText())
            .getJSONObject("database")
    }

    private fun <T> JSONObject.each(array: String, block: (JSONObject) -> T): List<T> =
        optJSONArray(array)?.let { rows -> (0 until rows.length()).map { block(rows.getJSONObject(it)) } }.orEmpty()

    /** 建好旧库,用当前版本打开,结束时删除。 */
    private fun migrate(version: Int, create: (SQLiteDatabase) -> Unit, check: suspend (AppDatabase) -> Unit) {
        val name = "migration-$version.db"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            context.openOrCreateDatabase(name, 0, null).use {
                create(it)
                it.version = version
            }
            // 第二次打开确认升级已经落盘。
            repeat(2) {
                val database = open()
                try {
                    runBlocking { check(database) }
                } finally {
                    database.close()
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun oldestSupportedDatabaseKeepsEveryRow() = migrate(3, { db ->
        db.execSQL(
            "CREATE TABLE time_tables (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, startDate TEXT NOT NULL, " +
                "maxWeek INTEGER NOT NULL, nodesPerDay INTEGER NOT NULL, timeJson TEXT NOT NULL, color TEXT NOT NULL, " +
                "isDefault INTEGER NOT NULL, smartConfigJson TEXT NOT NULL, createdAt INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, groupId TEXT NOT NULL, tableId INTEGER NOT NULL, " +
                "courseName TEXT NOT NULL, teacher TEXT NOT NULL, room TEXT NOT NULL, note TEXT NOT NULL, day INTEGER NOT NULL, " +
                "startNode INTEGER NOT NULL, step INTEGER NOT NULL, startWeek INTEGER NOT NULL, endWeek INTEGER NOT NULL, " +
                "type INTEGER NOT NULL, color TEXT NOT NULL, ownTime INTEGER NOT NULL, startTime TEXT NOT NULL, endTime TEXT NOT NULL, " +
                "credit REAL NOT NULL, level INTEGER NOT NULL, " +
                "FOREIGN KEY(tableId) REFERENCES time_tables(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX index_courses_tableId ON courses (tableId)")
        db.execSQL("CREATE INDEX index_courses_day ON courses (day)")
        db.execSQL("CREATE INDEX index_courses_startWeek_endWeek ON courses (startWeek, endWeek)")
        db.execSQL(
            """INSERT INTO time_tables VALUES
                (7, '春季课表', '2026-02-23', 20, 12, '{"1":["08:00","08:45"]}', '#111111', 1, '{"mode":"smart"}', 1000),
                (12, '考试周''课表', '2026-02-23', 4, 8, '', '#222222', 0, '', 2000)""",
        )
        db.execSQL(
            """INSERT INTO courses VALUES
                (1, 'g1', 7, '高等数学', '张老师', 'A101', '备注', 1, 1, 2, 1, 16, 0, '#6750A4', 0, '', '', 4.5, 1),
                (2, 'g2', 12, '晚课', '李四', 'B202', '', 5, 9, 1, 2, 8, 2, '#386A20', 1, '19:00', '20:30', 0, 0)""",
        )
    }) { db ->
        val spring = TimeTableEntity(
            id = 7, name = "春季课表", startDate = "2026-02-23", maxWeek = 20, nodesPerDay = 12,
            timeJson = """{"1":["08:00","08:45"]}""", color = "#111111", isDefault = true,
            smartConfigJson = """{"mode":"smart"}""", createdAt = 1000,
        )
        val exam = TimeTableEntity(
            id = 12, name = "考试周'课表", startDate = "2026-02-23", maxWeek = 4, nodesPerDay = 8,
            timeJson = "", color = "#222222", isDefault = false, smartConfigJson = "", createdAt = 2000,
        )
        // 每张课表各得一份同编号的作息表,并绑定到它;提醒默认开、手动选择与教务来源为空。
        assertEquals(
            listOf(spring.copy(periodTableId = 7), exam.copy(periodTableId = 12)),
            db.timeTableDao().getAll().sortedBy { it.id },
        )
        assertEquals(
            listOf(spring, exam).map { listOf(it.id, it.name, it.nodesPerDay, it.timeJson, it.smartConfigJson, it.createdAt, it.createdAt, "") },
            db.periodTableDao().getAll().sortedBy { it.id }
                .map { listOf(it.id, it.name, it.nodesPerDay, it.timeJson, it.smartConfigJson, it.createdAt, it.updatedAt, it.comboScheduleJson) },
        )
        assertEquals(
            listOf(
                CourseEntity(
                    id = 1, groupId = "g1", tableId = 7, courseName = "高等数学", teacher = "张老师", room = "A101", note = "备注",
                    day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, type = 0, color = "#6750A4", credit = 4.5f, level = 1,
                ),
                // 旧版的自定义时间课程升级后标记为非标准时间。
                CourseEntity(
                    id = 2, groupId = "g2", tableId = 12, courseName = "晚课", teacher = "李四", room = "B202",
                    day = 5, startNode = 9, step = 1, startWeek = 2, endWeek = 8, type = 2, color = "#386A20",
                    ownTime = true, isIrregularTime = true, startTime = "19:00", endTime = "20:30",
                ),
            ),
            db.courseDao().getAll().sortedBy { it.id },
        )

        // 升级新增的表可用,且同键写入覆盖而不是重复。
        for (hue in listOf(123.5f, 200f)) db.courseColorDao().upsert(CourseColorEntity("__global__", "g1", hue))
        db.courseColorDao().upsert(CourseColorEntity("t2", "g1", 5f))
        assertEquals(200f, db.courseColorDao().getHue("__global__", "g1")!!, 0f)
        for (event in listOf(4L, 5L)) db.calendarImportRecordDao().upsert(
            CalendarImportRecordEntity(
                tableId = 7, courseId = 1, eventDate = "2026-09-23", calendarId = 3, eventId = event, batchId = "b", fingerprint = "f",
                alarmRequested = false, createdAt = 1,
            ),
        )
        assertEquals("同一课表、课程、日期、日历只留一条", listOf(5L), db.calendarImportRecordDao().forTable(7).map { it.eventId })
    }

    /** 每个已导出的历史版本都能直接升级,旧库中的开关与教务来源不被改写。 */
    @Test
    fun everyExportedVersionUpgradesWithoutChangingExistingValues() {
        for (version in 10 until APP_DATABASE_VERSION) {
            val exported = schema(version)
            val columns = exported.each("entities") { it }.single { it.getString("tableName") == "time_tables" }
                .each("fields") { it.getString("columnName") }.toSet()
            val source = """{"adapterId":"UJS_02"}"""
            migrate(version, { db ->
                exported.each("entities") { entity ->
                    val table = entity.getString("tableName")
                    fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                    run(entity.getString("createSql"))
                    entity.each("indices") { run(it.getString("createSql")) }
                }
                val extra = buildMap {
                    if ("reminderEnabled" in columns) put("reminderEnabled", "0")
                    if ("importSourceJson" in columns) put("importSourceJson", "'$source'")
                    if ("jwSchoolSourceJson" in columns) put("jwSchoolSourceJson", "'$source'")
                }
                db.execSQL(
                    "INSERT INTO time_tables (id,name,startDate,maxWeek,nodesPerDay,timeJson,color,isDefault,smartConfigJson,createdAt," +
                        "preBindSnapshotJson${extra.keys.joinToString("") { ",$it" }}) VALUES " +
                        "(5,'Existing','2026-09-07',24,12,'[]','#FF6750A4',1,'',1,''${extra.values.joinToString("") { ",$it" }})",
                )
            }) { db ->
                val row = db.timeTableDao().getAll().single()
                val label = "v$version"
                assertEquals(label, listOf(5L, "Existing", 24, true), listOf(row.id, row.name, row.maxWeek, row.isDefault))
                assertEquals(label, "reminderEnabled" !in columns, row.reminderEnabled)
                assertNull("$label 手动选择保持未设置", row.reminderOverride)
                assertEquals(label, if ("importSourceJson" in columns) source else "", row.importSourceJson)
                assertEquals(label, if ("jwSchoolSourceJson" in columns) source else "", row.jwSchoolSourceJson)
                assertEquals("$label 旧来源不能被当作已验证", false, row.jwSchoolSourceVerified)
            }
        }
    }

    @Test
    fun migrationChainReachesTheExportedSchema() {
        assertEquals((3 until APP_DATABASE_VERSION).map { it to it + 1 }, ALL_MIGRATIONS.map { it.startVersion to it.endVersion })
        val current = schema(APP_DATABASE_VERSION)
        assertEquals(APP_DATABASE_VERSION, current.getInt("version"))
        assertEquals(
            setOf("courses", "time_tables", "period_tables", "import_drafts", "calendar_import_records", "course_colors"),
            current.each("entities") { it.getString("tableName") }.toSet(),
        )
    }
}
