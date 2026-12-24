package com.lingion.sleepy.console

import com.lingion.sleepy.console.handlers.CatalogDeps
import com.lingion.sleepy.console.handlers.ConsoleDataStore
import com.lingion.sleepy.console.handlers.CourseDeps
import com.lingion.sleepy.console.handlers.DataOpsHandlers
import com.lingion.sleepy.console.handlers.PrefsStore
import com.lingion.sleepy.console.handlers.handleCatalog
import com.lingion.sleepy.console.handlers.handleCourse
import com.lingion.sleepy.console.handlers.resolveImportFile
import com.lingion.sleepy.console.handlers.handlePrefsGet
import com.lingion.sleepy.console.handlers.handlePrefsPut
import com.lingion.sleepy.console.handlers.handleTableOp
import com.lingion.sleepy.console.handlers.handleTables
import com.lingion.sleepy.console.handlers.handleTimeSetting
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.util.AppClock
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 六个数据端点的处理逻辑：参数校验一律返回错误应答且不落库，成功路径写入正确内容。 */
class DataOpsHandlerUnitTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun setUp() {
        DebugGate.reset()
        TokenStore.reset()
        CommandRouter.reset()
        CatalogOverrideStore.resetForTest()
    }

    @After
    fun tearDown() {
        val sys = { System.currentTimeMillis() }
        DebugGate.reset(forTestNow = sys)
        TokenStore.reset(passphrase = "", forTestNow = sys)
        CommandRouter.reset()
        CatalogOverrideStore.resetForTest()
    }

    private fun school(name: String) = JwSchoolInfo(
        sortKey = "#", name = name, url = "https://$name.example.edu", type = "qz", status = JwSchoolInfo.STATUS_SUPPORTED,
    )

    private fun catalogDeps(debug: Boolean) =
        CatalogDeps(base = { listOf(school("A"), school("B"), school("D")) }, debugBuild = { debug }, releaseUnlocked = { !debug })

    private fun courseDeps(clipboard: String? = null) = CourseDeps(
        readFile = { path -> File(path).takeIf { it.exists() }?.readText() },
        readClipboard = { clipboard },
        today = { "2026-09-01" },
    )

    private fun ok(body: String): JSONObject {
        val o = JSONObject(body)
        assertTrue(body, o.getBoolean("ok"))
        return o.optJSONObject("data") ?: JSONObject()
    }

    /** 逐条确认请求被拒，失败信息带上请求体。 */
    private fun assertCode(code: Int, vararg bodies: String, call: suspend (String) -> String) = bodies.forEach {
        val o = JSONObject(runBlocking { call(it) })
        assertFalse(it, o.getBoolean("ok"))
        assertEquals(it, code, o.getInt("code"))
    }

    // ---- 学校目录 ----

    @Test
    fun catalog_override_is_visible_persisted_and_survives_restart() = runBlocking {
        val f = File(tmp.root, "overrides.json")
        CatalogOverrideStore.initForTest(f)
        val deps = catalogDeps(debug = true)
        assertEquals("https://A.example.edu", ok(handleCatalog(deps, """{"op":"get","name":"A"}""")).getString("url"))
        val set = ok(handleCatalog(deps, """{"op":"set","name":"A","status":"pending","url":"https://new.example"}"""))
        assertTrue(set.getBoolean("persisted"))
        assertEquals("A", set.getString("name"))
        val row = ok(handleCatalog(deps, """{"op":"get","name":"A"}"""))
        assertEquals("https://new.example", row.getString("url"))
        assertTrue(row.getBoolean("overridden"))
        ok(handleCatalog(deps, """{"op":"set","name":"B","type":"zf"}"""))
        ok(handleCatalog(deps, """{"op":"set","name":"D","status":"pending"}"""))
        CatalogOverrideStore.put("C", status = null, type = null, url = "https://memory-only.example", persist = false)
        assertEquals("https://memory-only.example", CatalogOverrideStore.get("C")?.url)

        CatalogOverrideStore.clearMemoryForTest()
        assertNull(CatalogOverrideStore.get("A"))
        CatalogOverrideStore.reload()
        val (a, b, c, d) = CatalogOverrideStore.applyTo(listOf(school("A"), school("B"), school("C"), school("D")))
        assertEquals(JwSchoolInfo.STATUS_PENDING to "https://new.example", a.status to a.url)
        assertEquals("未覆盖字段保持原值", "qz", a.type)
        assertEquals(school("B").copy(type = "zf"), b)
        assertEquals("只改状态也要落盘", school("D").copy(status = JwSchoolInfo.STATUS_PENDING), d)
        assertEquals("未落盘的覆盖重启后消失，行原样透传", school("C"), c)
        assertEquals(
            "只改网址也接受", "https://only-url.example",
            ok(handleCatalog(deps, """{"op":"set","name":"D","url":"https://only-url.example"}""")).getString("url"),
        )
    }

    @Test
    fun catalog_rejects_writes_in_release_and_malformed_requests() {
        val f = File(tmp.root, "overrides.json")
        CatalogOverrideStore.initForTest(f)
        assertCode(403, """{"op":"set","name":"A","url":"https://evil.example"}""") { handleCatalog(catalogDeps(debug = false), it) }
        val debug = catalogDeps(debug = true)
        assertCode(404, """{"op":"get","name":"Nope"}""") { handleCatalog(debug, it) }
        assertCode(400, """{"name":"A"}""", """{"op":"get"}""", """{"op":"frobnicate","name":"A"}""", "not-json",
            """{"op":"set","name":"A"}""") { handleCatalog(debug, it) }
        assertNull("被拒的写入不能落内存", CatalogOverrideStore.get("A"))
        assertFalse("被拒的写入不能落盘", f.exists())
    }

    // ---- 偏好 ----

    @Test
    fun prefs_export_keeps_types_and_hides_console_keys() {
        val values = ok(handlePrefsGet(FakePrefs(linkedMapOf(
            "dark_mode" to false, "theme_key" to "ocean", "minutes" to 10,
            "target_id" to 1234567890123L, "grid_scale" to 1.15f, "console_internal" to "secret",
        )))).getJSONObject("values")
        assertFalse(values.getBoolean("dark_mode"))
        assertEquals("ocean", values.getString("theme_key"))
        assertEquals(10, values.getInt("minutes"))
        assertEquals(1234567890123L, values.getLong("target_id"))
        assertEquals("四类之外按字符串导出", "1.15", values.getString("grid_scale"))
        assertFalse(values.has("console_internal"))
    }

    @Test
    fun prefs_put_updates_only_given_keys_and_rejects_batches_atomically() {
        val prefs = FakePrefs(linkedMapOf("a" to "1", "b" to 2))
        assertEquals(4, ok(handlePrefsPut(prefs, """{"a":"9","on":true,"n":7,"big":9000000000000}""")).getInt("applied"))
        val expected = mapOf("a" to "9", "b" to 2, "on" to true, "n" to 7, "big" to 9000000000000L)
        assertEquals(expected, prefs.map)
        assertCode(400, """{"ok_key":"y","console_token":"x"}""", "", "[]", "{}") { handlePrefsPut(prefs, it) }
        assertEquals("被拒的批次一个键都不能写", expected, prefs.map)
    }

    @Test
    fun prefs_put_keeps_float_keys_float_and_rejects_type_mismatch() {
        val prefs = FakePrefs(linkedMapOf("grid_scale" to 1.15f, "undo_depth" to 5, "custom_ratio" to 0.5f))
        ok(handlePrefsPut(prefs, """{"grid_scale":1,"week_scale":"0.8","custom_ratio":2.5,"new_ratio":1.5}"""))
        assertEquals(1f, prefs.map["grid_scale"])
        assertEquals(0.8f, prefs.map["week_scale"])
        assertEquals(2.5f, prefs.map["custom_ratio"])
        assertEquals(1.5f, prefs.map["new_ratio"])
        val before = LinkedHashMap(prefs.map)
        assertCode(400,
            """{"grid_scale":true}""", """{"grid_scale":"big"}""", """{"undo_depth":"3"}""",
            """{"undo_depth":2.5}""", """{"dark_mode":"true"}""", """{"language":1}""",
            """{"new_ratio":2,"undo_depth":false}""",
            """{"theme_key":true}""", """{"holiday_transfer_3":1}""", """{"holiday_entries_2026_loaded":"true"}""",
        ) { handlePrefsPut(prefs, it) }
        assertEquals("类型不符的批次一个键都不能写", before, prefs.map)
    }

    // ---- 课表 ----

    @Test
    fun table_create_update_set_default_and_delete() = runBlocking {
        val store = FakeDataStore()
        val id = ok(handleTableOp(store, """{"op":"create","name":"X","startDate":"2026-09-01"}""")).getLong("id")
        assertEquals("X", store.tables.getValue(id).name)
        ok(handleTableOp(store, """{"op":"update","id":$id,"name":"Renamed","maxWeek":22}"""))
        val t = store.tables.getValue(id)
        assertEquals(Triple("Renamed", 22, "2026-09-01"), Triple(t.name, t.maxWeek, t.startDate))
        val second = store.insertTable(TimeTableEntity(name = "T2", startDate = "2026-09-01"))
        assertEquals(second, ok(handleTableOp(store, """{"op":"setDefault","id":$second}""")).getLong("defaultTableId"))
        assertEquals(second, store.defaultId)
        ok(handleTableOp(store, """{"op":"delete","id":$second}"""))
        assertEquals(setOf(id), store.tables.keys)
    }

    @Test
    fun table_rejects_invalid_requests() {
        val store = FakeDataStore()
        assertCode(400,
            "garbage", "{}", """{"op":"frobnicate"}""",
            """{"op":"create"}""", """{"op":"create","name":"X"}""",
            """{"op":"create","name":"X","startDate":"2026-09-01","maxWeek":0}""",
            """{"op":"create","name":"X","startDate":"2026-09-01","nodesPerDay":-1}""",
            """{"op":"update","name":"N"}""", """{"op":"delete","id":999}""", """{"op":"setDefault","id":999}""",
        ) { handleTableOp(store, it) }
        assertTrue(store.tables.isEmpty())
    }

    @Test
    fun tables_lists_courses_period_and_the_effective_default_reminder() = runBlocking {
        val store = FakeDataStore()
        store.insertTable(TimeTableEntity(name = "First", startDate = "2026-09-07"))
        val period = store.insertPeriodTable(PeriodTableEntity(name = "作息A", nodesPerDay = 11))
        val selected = store.insertTable(TimeTableEntity(name = "Selected", startDate = "2026-09-07", periodTableId = period))
        store.setDefault(selected)
        store.insertCourses(listOf(CourseEntity(groupId = "g1", tableId = selected, courseName = "高数",
            day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF000000")))
        val data = ok(handleTables(store))
        assertEquals(selected, data.getLong("defaultTableId"))
        val (first, second) = data.getJSONArray("tables").let { it.getJSONObject(0) to it.getJSONObject(1) }
        assertFalse(first.getBoolean("reminderEnabled"))
        assertTrue(second.getBoolean("reminderEnabled"))
        assertEquals("Selected", second.getString("name"))
        assertEquals("作息A", second.getJSONObject("periodTable").getString("name"))
        val course = second.getJSONArray("courses").getJSONObject(0)
        assertEquals("高数" to 2, course.getString("courseName") to course.getInt("step"))
    }

    // ---- 课程 ----

    @Test
    fun course_entities_are_inserted_with_defaults() = runBlocking {
        val store = FakeDataStore()
        val id = store.insertTable(TimeTableEntity(name = "T", startDate = "2026-09-01"))
        val body = """{"tableId":$id,"courses":[
            {"courseName":"高等数学","teacher":"张三","room":"A101","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16,"type":0,"color":"#FF112233"},
            {"courseName":"大学英语","day":2,"startNode":3,"step":1,"startWeek":1,"endWeek":10}]}"""
        assertEquals(2, ok(handleCourse(store, courseDeps(), body)).getInt("inserted"))
        val (math, english) = store.getCourses(id)
        assertEquals("高等数学" to "#FF112233", math.courseName to math.color)
        assertEquals("缺颜色用默认", "#FF6750A4", english.color)
        assertTrue("缺分组自动生成", math.groupId.isNotBlank())
    }

    @Test
    fun course_text_from_every_source_creates_a_new_table() = runBlocking {
        val math = "高等数学\t张三\tA101\t1\t1-2\t1-16\t0"
        val english = "大学英语\t李四\tB202\t2\t3-4\t1-16\t0"
        val file = File(tmp.root, "sched.txt").apply { writeText(math) }
        val b64 = java.util.Base64.getEncoder().encodeToString(math.toByteArray())
        listOf(
            JSONObject().put("text", "$math\n$english") to listOf("高等数学", "大学英语"),
            JSONObject().put("b64", b64) to listOf("高等数学"),
            JSONObject().put("path", file.absolutePath) to listOf("高等数学"),
            JSONObject().put("path", "clipboard") to listOf("大学英语"),
        ).forEach { (body, names) ->
            val store = FakeDataStore()
            val data = ok(handleCourse(store, courseDeps(clipboard = english), body.toString()))
            val tableId = data.getLong("tableId")
            assertEquals("$body", names.size, data.getInt("inserted"))
            assertEquals("$body", names, store.getCourses(tableId).map { it.courseName })
            assertTrue(store.tables.getValue(tableId).name.startsWith("console: "))
        }
    }

    @Test
    fun import_path_is_confined_to_the_import_directory() {
        val root = tmp.newFolder("console-import")
        val inside = File(root, "a.txt").apply { writeText("x") }
        val outside = tmp.newFile("secret.xml")
        val roots = listOf(root)
        assertEquals(inside.canonicalFile, resolveImportFile(roots, "a.txt"))
        assertEquals(inside.canonicalFile, resolveImportFile(roots, inside.absolutePath))
        listOf(outside.absolutePath, "../secret.xml", "missing.txt", "", ".").forEach {
            assertNull(it, resolveImportFile(roots, it))
        }
    }

    @Test
    fun course_text_table_covers_the_parsed_courses() = runBlocking {
        val store = FakeDataStore()
        val late = "晚课\t张三\tA101\t1\t13-14\t1-24\t0"
        val data = ok(handleCourse(store, courseDeps(), JSONObject().put("text", late).put("name", "mine").toString()))
        val t = store.tables.getValue(data.getLong("tableId"))
        assertEquals(Triple("mine", 24, 14), Triple(t.name, t.maxWeek, t.nodesPerDay))
        // 文本没有日期时, 解析器按应用时钟填当天, 建表再归到当周周一
        val monday = LocalDate.now(AppClock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        assertEquals(monday.toString(), t.startDate)
    }

    @Test
    fun table_fields_are_validated_on_create_and_update() = runBlocking {
        val store = FakeDataStore()
        val a = ok(handleTableOp(store, """{"op":"create","name":"A","startDate":"2026-09-07"}""")).getLong("id")
        ok(handleTableOp(store, """{"op":"create","name":"B","startDate":"2026-09-07"}"""))
        ok(handleTableOp(store, """{"op":"update","id":$a,"name":"A","maxWeek":60}"""))
        val before = LinkedHashMap(store.tables)
        assertCode(400,
            """{"op":"create","name":"A","startDate":"2026-09-07"}""",
            """{"op":"create","name":"C","startDate":"tomorrow"}""",
            """{"op":"create","name":"C","startDate":"2026-09-07","maxWeek":61}""",
            """{"op":"update","id":$a,"name":"B"}""", """{"op":"update","id":$a,"name":" "}""",
            """{"op":"update","id":$a,"startDate":"2026-13-01"}""",
            """{"op":"update","id":$a,"maxWeek":-3}""", """{"op":"update","id":$a,"nodesPerDay":99}""",
        ) { handleTableOp(store, it) }
        assertEquals(before, store.tables)
    }

    @Test
    fun course_rejects_invalid_requests_without_writing() = runBlocking {
        val store = FakeDataStore()
        val id = store.insertTable(TimeTableEntity(name = "T", startDate = "2026-09-01"))
        fun one(day: Int, weeks: IntRange) = """{"tableId":$id,"courses":[{"courseName":"X","day":$day,""" +
            """"startNode":1,"step":1,"startWeek":${weeks.first},"endWeek":${weeks.last}}]}"""
        assertCode(400,
            "{{", "{}", """{"tableId":999,"courses":[]}""", """{"tableId":$id}""", """{"tableId":$id,"courses":[]}""",
            one(day = 8, weeks = 1..2), one(day = 1, weeks = 5..2),
            """{"b64":"!!!not base64!!!"}""", """{"path":"/nope/missing.txt"}""", """{"text":"   "}""",
        ) { handleCourse(store, courseDeps(), it) }
        assertCode(400, """{"path":"clipboard"}""") {
            handleCourse(store, CourseDeps(readFile = { null }, readClipboard = null), it)
        }
        val badDay = JSONObject(handleCourse(store, courseDeps(), one(day = 8, weeks = 1..2)))
        assertTrue("错误信息必须指出坏字段", badDay.getString("error").contains("day"))
        assertTrue(store.courses.isEmpty())
        assertEquals(setOf(id), store.tables.keys)
    }

    // ---- 作息 ----

    @Test
    fun time_setting_create_update_delete_and_rejections() = runBlocking {
        val store = FakeDataStore()
        val id = ok(handleTimeSetting(store, """{"op":"create","name":"春季作息","nodesPerDay":10}""")).getLong("id")
        val time = """[{"node":1,"start":"08:20","end":"09:05"}]"""
        ok(handleTimeSetting(store, """{"op":"update","id":$id,"timeJson":${JSONObject.quote(time)}}"""))
        val saved = store.periods.getValue(id)
        assertEquals(Triple("春季作息", 10, time), Triple(saved.name, saved.nodesPerDay, saved.timeJson))
        assertCode(400, "junk", """{"op":"nope"}""", """{"op":"create"}""",
            """{"op":"update","id":999,"nodesPerDay":8}""", """{"op":"delete","id":999}""") { handleTimeSetting(store, it) }
        assertEquals(mapOf(id to saved), store.periods)
        ok(handleTimeSetting(store, """{"op":"delete","id":$id}"""))
        assertTrue(store.periods.isEmpty())
    }

    @Test
    fun every_data_endpoint_is_mounted_and_requires_a_token() {
        DataOpsHandlers.registerAll(
            store = { FakeDataStore() },
            prefs = { FakePrefs(linkedMapOf()) },
            catalog = { catalogDeps(debug = true) },
            course = { courseDeps() },
        )
        listOf("tables" to "GET", "table" to "POST", "course" to "POST", "timesetting" to "POST",
            "prefs" to "GET", "prefs" to "POST", "catalog" to "POST").forEach { (name, method) ->
            assertTrue("$method $name", CommandRouter.hasRoute("/v1/data/$name", method))
            assertTrue("$method $name", CommandRouter.requiresTokenFor("/v1/data/$name", method))
        }
        assertTrue(ok(runBlocking { CommandRouter.dispatch("/v1/data/tables", "GET", ConsoleRequest()) }).has("tables"))
    }

    // ---- 假实现 ----

    private class FakePrefs(initial: LinkedHashMap<String, Any?>) : PrefsStore {
        val map: LinkedHashMap<String, Any?> = initial
        override fun snapshot(): Map<String, Any?> = LinkedHashMap(map)
        override fun put(key: String, value: Any?) {
            map[key] = value
        }
    }

    private class FakeDataStore : ConsoleDataStore {
        val tables = LinkedHashMap<Long, TimeTableEntity>()
        val courses = mutableListOf<CourseEntity>()
        val periods = LinkedHashMap<Long, PeriodTableEntity>()
        var defaultId: Long? = null
        private var seq = 0L

        override suspend fun getAllTables(): List<TimeTableEntity> = tables.values.toList()
        override suspend fun getReminderTables() = com.lingion.sleepy.data.repository.resolveReminderTableScope(getAllTables(), defaultId)
        override suspend fun getTable(id: Long): TimeTableEntity? = tables[id]
        override suspend fun getDefaultTable(): TimeTableEntity? = tables[defaultId]
        override suspend fun importNewTable(table: TimeTableEntity, courses: List<CourseEntity>, keepGroups: Boolean): Long {
            val id = insertTable(table)
            val rows = courses.map { it.copy(id = 0, tableId = id) }
            if (keepGroups) insertCoursesKeepingGroups(rows) else insertCourses(rows)
            return id
        }

        override suspend fun insertTable(table: TimeTableEntity): Long {
            val id = ++seq
            tables[id] = table.copy(id = id)
            if (table.isDefault || tables.size == 1) defaultId = id
            return id
        }

        override suspend fun updateTable(table: TimeTableEntity) {
            tables[table.id] = table
        }

        override suspend fun deleteTable(id: Long) {
            tables.remove(id)
            courses.removeAll { it.tableId == id }
            if (defaultId == id) defaultId = tables.keys.lastOrNull()
        }

        override suspend fun setDefault(id: Long) {
            defaultId = id
        }

        override suspend fun setTableReminderEnabled(id: Long, enabled: Boolean) {
            val table = tables[id] ?: return
            tables[id] = table.copy(reminderEnabled = enabled, reminderOverride = enabled)
        }

        override suspend fun getCourses(tableId: Long): List<CourseEntity> =
            courses.filter { it.tableId == tableId }

        override suspend fun insertCourses(courses: List<CourseEntity>): List<Long> =
            courses.map { val id = ++seq; this.courses.add(it.copy(id = id)); id }

        override suspend fun insertCoursesKeepingGroups(courses: List<CourseEntity>): List<Long> =
            insertCourses(courses)

        override suspend fun getPeriodTable(id: Long): PeriodTableEntity? = periods[id]
        override suspend fun getAllPeriodTables(): List<PeriodTableEntity> = periods.values.toList()
        override suspend fun insertPeriodTable(period: PeriodTableEntity): Long {
            val id = ++seq
            periods[id] = period.copy(id = id)
            return id
        }

        override suspend fun savePeriodTable(period: PeriodTableEntity): Int {
            if (!periods.containsKey(period.id)) return -1
            periods[period.id] = period
            return 0
        }

        override suspend fun deletePeriodTable(id: Long): Boolean = periods.remove(id) != null

        override suspend fun effectivePeriodTable(tableId: Long): PeriodTableEntity? =
            tables[tableId]?.periodTableId?.let { periods[it] }
    }
}
