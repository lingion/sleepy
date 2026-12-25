package com.lingion.sleepy.debug.console

import android.app.Application
import com.lingion.sleepy.console.ConsoleBootstrap
import com.lingion.sleepy.console.Envelope
import com.lingion.sleepy.console.handlers.DataOpsRuntime
import com.lingion.sleepy.console.handlers.SleepyAppRepository
import com.lingion.sleepy.console.handlers.handleCourse
import com.lingion.sleepy.debug.DebugTriggers
import com.lingion.sleepy.widget.WidgetUpdater
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * POST /v1/trigger — 事件触发端点（Task 5, SPEC §/v1/trigger）。
 *
 * 装配位置（preflight 裁决）：debug 源集。能力体 DebugTriggers 物理不存在于
 * release APK，release 解锁态调本端点 = 路由表没有该 path = 404（比 403 更强,
 * 红线 1"release 不含调试能力体"由编译期保证）。
 *
 * 语义：{type, ...payload} 分派到 DebugImportReceiver 的六能力, payload 对齐
 * 原 receiver extras 键名（courseName/room/startTime/teacher/delayMin）。
 * import_helper 走 data-ops 的文本导入通路（text/b64/path, path 可为 clipboard）。
 */
object TriggerHandler {

    private val TYPES = setOf(
        "before_class_alarm", "fluid_cloud", "live_card", "notification",
        "sync", "import_helper",
        // 六能力名直调（功能最强: 语义别名）
        "restore_and_cleanup", "delete_non_default_tables", "clear_fluid_notification",
        "test_before_class", "schedule_before_class_now", "add_soonest_course",
    )

    fun registerAll(app: Application) {
        ConsoleBootstrap.addHandler("/v1/trigger", "POST", requiresToken = true) { req ->
            handle(app, req.body)
        }
    }

    /** 纯分派（androidTest 直调, 不起 HTTP）。 */
    fun handle(app: Application, body: String): String {
        val o = try {
            JSONObject(body)
        } catch (_: Exception) {
            return Envelope.err(400, "body must be a JSON object")
        }
        val type = o.optString("type")
        if (type !in TYPES) {
            return Envelope.err(400, "type must be one of ${TYPES.sorted()}")
        }
        fun str(key: String, default: String) = o.optString(key, default)
        return try {
            val summary: Any = when (type) {
                // 语义别名层（SPEC §3 六 type）
                "before_class_alarm", "notification", "schedule_before_class_now" ->
                    runBlocking { DebugTriggers.scheduleBeforeClassNow(app) }
                // sync 只做刷新, 不改动任何课表数据
                "sync" -> runBlocking {
                    WidgetUpdater.notifyDataChanged(app)
                    ReminderRescheduler.request()
                    "widgets and reminders refreshed"
                }
                "live_card" ->
                    DebugTriggers.clearFluidNotification(app)
                "fluid_cloud", "test_before_class" ->
                    DebugTriggers.testBeforeClass(
                        app,
                        courseName = str("courseName", "高等数学"),
                        startTime = str("startTime", "14:00"),
                        room = str("room", "A101"),
                        teacher = str("teacher", "张老师"),
                    )
                "restore_and_cleanup" ->
                    runBlocking { DebugTriggers.restoreAndCleanup(app) }
                "delete_non_default_tables" -> {
                    if (!o.optBoolean("confirm", false)) {
                        throw BadRequest("delete_non_default_tables deletes user tables; pass \"confirm\": true")
                    }
                    runBlocking { DebugTriggers.deleteNonDefaultTables(app) }
                }
                "clear_fluid_notification" ->
                    DebugTriggers.clearFluidNotification(app)
                "add_soonest_course" ->
                    runBlocking {
                        DebugTriggers.addSoonestCourse(
                            app,
                            delayMin = if (o.has("delayMin")) o.getInt("delayMin") else 5,
                            courseName = str("courseName", "流体云测试课"),
                            room = str("room", "A101"),
                        )
                    }
                "import_helper" -> importViaDataOps(app, o)
                else -> error("unreachable")
            }
            Envelope.ok(JSONObject().put("type", type).put("result", summary).toString())
        } catch (e: BadRequest) {
            Envelope.err(400, e.message ?: "bad trigger payload")
        } catch (t: Throwable) {
            Envelope.err(500, "trigger $type failed: ${t.message}")
        }
    }

    /** 参数级错误（区别于 500 执行失败）。 */
    class BadRequest(message: String) : Exception(message)

    /** import_helper 与 /v1/data/course 的文本通路是同一实现, 落库结果一致。 */
    private fun importViaDataOps(app: Application, o: JSONObject): JSONObject {
        if (!o.has("text") && !o.has("b64") && !o.has("path")) {
            throw BadRequest("import_helper requires text, b64 or path")
        }
        val body = JSONObject()
        listOf("text", "b64", "path", "name").forEach { key -> if (o.has(key)) body.put(key, o.get(key)) }
        val res = JSONObject(
            runBlocking {
                handleCourse(SleepyAppRepository(), DataOpsRuntime.courseDeps(app), body.toString())
            }
        )
        if (!res.getBoolean("ok")) throw BadRequest(res.optString("error"))
        return res.getJSONObject("data")
    }
}
