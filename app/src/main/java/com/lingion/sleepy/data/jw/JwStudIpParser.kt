package com.lingion.sleepy.data.jw

import org.json.JSONObject

/**
 * Stud.IP（德语区高校教务，德国/奥地利常用）「我的课表」解析器。
 *
 * ## 协议来源与证据链（2026-12-26 海外适配调研第二阶段）
 *
 * Stud.IP 本身是开源系统（核心 GPL-2.0-or-later，Sleepy 的 GPL-3.0 可合规调用其
 * 公开协议/接口，不涉及复制其 PHP 代码）。本解析器消费的是 Stud.IP **核心内置**
 * REST API（`RESTAPI\Routes\Schedule::getSchedule()`，路径
 * `GET /api.php/user/:user_id/schedule[/:semester_id]`），不是本轮调研第一阶段
 * 日志里提到的、已归档/已废弃的第三方 `studip/studip-rest.ip` 插件（2017 年末次
 * 提交，GPL-2.0，其 PHP 源码里根本没有 schedule 路由实现）。核心 REST API 的真实
 * 存在与字段语义，是直接从 Stud.IP 自家 trunk 镜像仓库
 * `tleilax/studip-trunk`（GPL-2.0-or-later，非 fork，作者 `tleilax` 本人即
 * Stud.IP 核心开发者/`studip-plugin-generator` 作者）逐段核实的，而不是转抄某个
 * 第三方客户端的猜测：
 *   - `app/routes/Schedule.php`：确认路由存在、鉴权规则（`user_id` 必须等于当前
 *     登录用户，否则 401）、输出字段固定为 `[start,end,content,title,color,type]`
 *     （`start`/`end`强制转 `int`）。
 *   - `lib/classes/restapi/consumer/Studip.php`：**鉴权方式是 Stud.IP 自家会话**
 *     （`$GLOBALS['auth']->is_authenticated()`），KDoc 写明 `@since Stud.IP 3.0`——
 *     即只要 WebView 完成一次真实登录（本校 Shibboleth/SAML SSO 或 Stud.IP 本地
 *     账号登录均可，走用户本人凭据，不涉及绕过认证），拿到的 `Seminar_Session`
 *     Cookie 就能直接访问这两个 REST 接口，不需要另外申请 OAuth consumer key，
 *     也不需要 HTTP Basic（多数联邦 SSO 学校的本地密码登录本就是关闭的，Basic
 *     Auth 在那些学校会直接 401——这也是本解析器不走 Basic/OAuth 的原因）。
 *   - `app/models/calendar/schedule.php`（`getSeminarEntry()` / `entryToJson()`）：
 *     确认 `content` 固定格式为 `"<课程编号> <课程名> (<授课教师, ...>)"`，
 *     `title` 固定格式为 `"<课型描述>(<教室>)"`（教室可能是 0~N 个用 `, ` 分隔的
 *     括号组），`start`/`end` 是 `HHMM` 形式的整数（如 `1000` = 10:00，不是
 *     Unix 时间戳），`type` 字段是 `"sem"`（已选课）或 `"virtual"`（仅收藏/
 *     预加入, 未实际选课）。
 *   - Stud.IP 官方社区翻译文档镜像 `nod3zer0/studip-docs-translated`
 *     （`restapi/index.md`）原文："This route does not return a "collection"
 *     list, but a JSON object that has the attributes 1-7."——与上面读到的源码
 *     交叉印证这是一个按星期分桶、**压平成「典型一周」的视图**，不是完整的
 *     学期日历。
 *   - 三份第三方 Stud.IP 客户端交叉印证了上述核心 REST API 真实存在且被实际
 *     使用：`tareksander/Stud.IP-App`（GPL-3.0，活跃，2022 年后仍有提交）的
 *     `api/routes/User.java` 与 `api/rest/StudipScheduleEntry.java`；
 *     `elan-ev/StudIPAndroidApp`（GPL-3.0，已归档，2018）有完整的
 *     `planner`/`courses.presentation.*Schedule*` 模块；`RedstoneMedia/
 *     stud-ip-scraper`（GPL-3.0，调研第一阶段已引用）虽未覆盖课表，但其
 *     `Shibboleth.sso/Login` 登录流程与本解析器假设的 WebView SSO 登录完全一致。
 *     GPL-3.0 与 GPL-2.0-or-later 均可并入 Sleepy 自身的 GPL-3.0；本解析器的
 *     Kotlin 代码是独立实现，没有从任何被引用项目转抄源码。
 *
 * ## 已知限制（合并前必读，诚实对待，不装作已完工）
 *
 * 1. **已接入 `JwWebViewLoginScreen.kt`（2026-12-26 本轮）。** 按 `school.type ==
 *    JwProtocol.TYPE_STUDIP` 分支（而非页面特征嗅探——`schools.json` 已显式声明
 *    协议，不需要再猜）注入 `STUDIP_FETCH_JS`：同源 `fetch('/api.php/user',
 *    {credentials:'include'})` 取自己的 `user_id`/`id`，再
 *    `fetch('/api.php/user/'+id+'/schedule',{credentials:'include'})` 取课表 JSON，
 *    按 [CAPTURE_SCRIPT_CONTRACT] 包装后经通用 `__sleepyBridge.onWiseduResult`
 *    桥回调（与 NUIT/KUST 等纯 JSON API 学校共用同一座桥，命名是历史遗留，语义
 *    是通用的 `{ok,data,err}`，不是 wisedu 专属）。**仍未纳入抓取契约、因此也未
 *    实现的：** `semesterBegin`/`semesterEnd`（需要额外一次
 *    `/api.php/semester/:id` 往返）——缺省时退回 [FALLBACK_TOTAL_WEEKS] 占位周数，
 *    见下方第 3 条。**仍未做的：** 没有用任何真实 Stud.IP 账号/页面验证过这两段
 *    fetch 本身能走通（即 `/api.php/user` 返回体里 id 字段到底叫 `user_id` 还是
 *    `id`，本解析器两者都尝试，但没有真实响应核对过）；`schools.json` 里新增的
 *    候选学校条目因此也都标 `unverified`。
 * 2. **REST 接口本身会把「每周」和「隔周」压平成同一种「典型一周」展示**（见上面
 *    证据链第 3 条）：`entryToJson()` 只保留 `start/end/content/title/color/type`
 *    六个字段，服务端用来区分单双周的 `cycle`（0=每周/1=隔周...）与
 *    `week_offset`（起始教学周）字段**完全没有**出现在这个 JSON 里；本仓库核实过
 *    的另外两个核心 REST 路由（`/course/:id` 的 `courseToJSON()`）也不暴露这些
 *    字段——即没有任何官方 REST 接口能拿到单双周信息。本解析器因此**把所有
 *    课节一律当「每周」（[JwCourse.type] = 0）导入**；如果用户的课表里有隔周课，
 *    导入后会被错误地显示成每周都有课。这是数据源本身的限制，不是本解析器的
 *    疏漏，目前没有已知的 REST 端点能绕开它。
 * 3. **没有任何官方接口给出单条课节自己的开始/结束日期**（不同于 Banner 还有
 *    「实际起止日期」可用）。本解析器只能退到学期整体起止日期：如果调用方在
 *    [source] 里提供了可选的 `semesterBegin`/`semesterEnd`（Unix 秒，对应
 *    Stud.IP `Semester` 模型的 `beginn`/`ende`，需要额外调一次
 *    `/api.php/semester/:id`，本轮未纳入抓取契约），就用学期起止日换算出真实
 *    周数；**如果调用方没有提供**，会退回 [FALLBACK_TOTAL_WEEKS] 周的占位值
 *    （从当前日期所在周的周一起算），这是一个没有依据的猜测值，导入后必须让
 *    用户自己核对并修正整张课表的起止日期/总周数。
 * 4. **星期键的编号规则（0~6 还是 1~7，哪一个是周一）在官方文档与本仓库读到的
 *    当前 trunk 源码之间不完全一致**：官方翻译文档说是"attributes 1-7"，但
 *    `CalendarScheduleModel::getDisplayedDays()` 的回退逻辑 `($value+6)%7`
 *    算出来的键域是 **0~6**（0=周一）。本解析器对两种键域都做了兼容（判断
 *    payload 里是否出现过字面键 `"0"` 来决定用哪种映射），但没有拿任何真实
 *    Stud.IP 实例的真实响应验证过到底是哪一种——合并前强烈建议找一所真实用
 *    Stud.IP 的学校（如汉诺威莱布尼茨大学）登录后用浏览器直接访问
 *    `/api.php/user/<自己的id>/schedule` 把真实 JSON 回传核对。
 * 5. 只导入 `type == "sem"`（已选课）的课节，跳过 `type == "virtual"`
 *    （仅收藏/预加入、未实际选课的条目），与 Banner 只导入 `Registered`、
 *    跳过候补/退课状态是同样的原则。
 */
internal class JwStudIpParser(source: String) : JwParser(source) {

    private val root: JSONObject? = runCatching { JSONObject(source) }.getOrNull()
    private val schedule: JSONObject? = root?.let(::extractScheduleObject)

    override fun confidence(): Int {
        val sched = schedule ?: return 0
        return if (root?.optBoolean(WRAPPER_FLAG) == true) 90
        else if (looksLikeScheduleObject(sched)) 60
        else 0
    }

    override fun matchedFeatures(): List<String> = buildList {
        if (root?.optBoolean(WRAPPER_FLAG) == true) add("studip:wrapped-schedule-json")
        else if (schedule != null && looksLikeScheduleObject(schedule)) add("studip:raw-schedule-json")
    }

    override fun generateCourseList(): List<JwCourse> {
        val sched = schedule ?: return emptyList()
        if (!looksLikeScheduleObject(sched)) return emptyList()

        val dayKeys = sched.keys().asSequence().mapNotNull { it.toIntOrNull() }.toList()
        if (dayKeys.isEmpty()) return emptyList()
        val zeroBased = dayKeys.any { it == 0 }

        val (startWeek, endWeek) = resolveWeekRange(root)

        val out = mutableListOf<JwCourse>()
        for (rawDay in dayKeys) {
            val day = if (zeroBased) rawDay + 1 else rawDay
            if (day !in 1..7) continue
            val entries = sched.optJSONObject(rawDay.toString()) ?: continue
            val entryIds = entries.keys()
            while (entryIds.hasNext()) {
                val entry = entries.optJSONObject(entryIds.next()) ?: continue
                out += parseEntry(entry, day, startWeek, endWeek) ?: continue
            }
        }
        return out
    }

    private fun parseEntry(entry: JSONObject, day: Int, startWeek: Int, endWeek: Int): JwCourse? {
        if (entry.optString("type") != "sem") return null

        val startRaw = entry.opt("start")?.toString()?.toIntOrNull() ?: return null
        val endRaw = entry.opt("end")?.toString()?.toIntOrNull() ?: return null
        val startTime = hhmmToClock(startRaw) ?: return null
        val endTime = hhmmToClock(endRaw) ?: return null
        if (!JwCourse.isValidTimeRange(startTime, endTime)) return null

        val content = entry.optString("content").trim()
        if (content.isEmpty()) return null
        val (name, teacher) = splitContent(content)
        if (name.isEmpty()) return null

        val title = entry.optString("title").trim()
        val room = extractRooms(title)

        return JwCourse(
            name = name,
            room = room,
            teacher = teacher,
            day = day,
            startNode = 1,
            endNode = 2,
            startWeek = startWeek,
            endWeek = endWeek,
            type = 0,
            startTime = startTime,
            endTime = endTime,
        )
    }

    companion object {
        /** 顶层包装标记，与 [JwSgAssetParser]/[JwThuCapturePayload] 的 sleepyXxx 约定一致。 */
        const val WRAPPER_FLAG = "sleepyStudIp"
        const val KEY_SCHEDULE = "schedule"
        const val KEY_SEMESTER_BEGIN = "semesterBegin"
        const val KEY_SEMESTER_END = "semesterEnd"

        /** 没有学期起止日期时的占位总周数（见类注释「已知限制」第 3 条）。 */
        const val FALLBACK_TOTAL_WEEKS = 16

        private val CONTENT_NUMBER_PREFIX = Regex("^([0-9][0-9.\\-]*)\\s+(.+)$")
        private val TRAILING_PAREN_GROUP = Regex("\\(([^()]*)\\)\\s*$")
        private val ANY_PAREN_GROUP = Regex("\\(([^()]*)\\)")

        private fun extractScheduleObject(root: JSONObject): JSONObject? =
            if (root.optBoolean(WRAPPER_FLAG)) root.optJSONObject(KEY_SCHEDULE) else root

        /** 结构启发式：所有 key 是 0~7 以内的数字字符串，且至少一个条目带 start/end/content/title。 */
        private fun looksLikeScheduleObject(obj: JSONObject): Boolean {
            val keys = obj.keys().asSequence().toList()
            if (keys.isEmpty()) return false
            if (!keys.all { it.toIntOrNull()?.let { n -> n in 0..7 } == true }) return false
            return keys.any { key ->
                val bucket = obj.optJSONObject(key) ?: return@any false
                bucket.keys().asSequence().any { id ->
                    val e = bucket.optJSONObject(id) ?: return@any false
                    e.has("start") && e.has("end") && e.has("content") && e.has("title")
                }
            }
        }

        private fun hhmmToClock(value: Int): String? {
            if (value < 0) return null
            val hour = value / 100
            val minute = value % 100
            if (hour !in 0..23 || minute !in 0..59) return null
            return "%02d:%02d".format(hour, minute)
        }

        /** content = "<编号> <课程名> (<教师, ...>)"；编号前缀与教师括号都可能不存在。 */
        internal fun splitContent(content: String): Pair<String, String> {
            val withoutNumber = CONTENT_NUMBER_PREFIX.find(content)?.groupValues?.get(2) ?: content
            val teacherMatch = TRAILING_PAREN_GROUP.find(withoutNumber)
            val teacher = teacherMatch?.groupValues?.get(1)?.trim().orEmpty()
            val name = if (teacherMatch != null) {
                withoutNumber.substring(0, teacherMatch.range.first).trim()
            } else withoutNumber.trim()
            return name to teacher
        }

        /** title = "<课型描述>(<教室>)[, (<教室2>)...]"；描述与教室都可能缺失。 */
        internal fun extractRooms(title: String): String =
            ANY_PAREN_GROUP.findAll(title).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }
                .joinToString("/")

        private fun resolveWeekRange(root: JSONObject?): Pair<Int, Int> {
            val begin = root?.optLong(KEY_SEMESTER_BEGIN, -1L)?.takeIf { it > 0 }
            val end = root?.optLong(KEY_SEMESTER_END, -1L)?.takeIf { it > 0 }
            if (begin != null && end != null && end > begin) {
                val days = (end - begin) / 86_400L
                val weeks = (days / 7).toInt() + 1
                if (weeks in 1..EXPLICIT_SCHEDULE_RESOURCE_BOUND) return 1 to weeks
            }
            return 1 to FALLBACK_TOTAL_WEEKS
        }

        /**
         * 未来接入 [com.lingion.sleepy.ui.screen.imports.JwWebViewLoginScreen] 时，
         * 注入脚本需要产出的 JSON 契约说明（本轮不生成可执行 JS，只固定字段协议，
         * 避免下一轮凭空发明格式）。
         *
         * ```json
         * {
         *   "sleepyStudIp": true,
         *   "schedule": { "<dayKey 0~6 或 1~7>": { "<entryId>": {
         *       "start": 1000, "end": 1130,
         *       "content": "01-123 Einführung in die Informatik (Mustermann, Weber et al.)",
         *       "title": "Vorlesung(Raum 101)",
         *       "color": "#...", "type": "sem"
         *   } } },
         *   "semesterBegin": 1694000000,
         *   "semesterEnd": 1702000000
         * }
         * ```
         */
        const val CAPTURE_SCRIPT_CONTRACT = "sleepyStudIp.v1"
    }
}
