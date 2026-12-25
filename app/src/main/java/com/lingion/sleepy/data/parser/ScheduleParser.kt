package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.decodeSelectedWeeks
import com.lingion.sleepy.data.entity.encodeSelectedWeeks
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.LocalTime
import java.util.TreeMap
import com.lingion.sleepy.util.AppClock

/**
 * 课程表文本解析器 — 支持：
 *
 * 1. **WakeUp 课程表分享 JSON**（来自 WakeUp app 的导出）
 *    格式: {"name":"...","startDate":"2024-09-02","courses":[{"name":"高数","teacher":"张三","position":"A101","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16,"type":0,"color":"#FF6750A4"}, ...]}
 *
 * 2. **简化的纯文本格式** (一行一课，制表符或空格分隔):
 *    ```
 *    高等数学	张三	A101	1	1-2	1-16	0
 *    大学英语	李四	B202	2	3-4	1-16	0
 *    ```
 *    字段: 课程名\t老师\t教室\t星期\t节次(1-2)\t周次(1-16)\t类型(0/1/2)
 */
object ScheduleParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** AI 输出隔离标识 — 标识之间的才是课表数据, 标识外(AI 开场白/结尾废话)全部丢弃 */
    private const val BEGIN_MARKER = "<<<SLEEPY-BEGIN>>>"
    private const val END_MARKER = "<<<SLEEPY-END>>>"

    /**
     * 节次时间表行 — "时间表 1 08:00 09:35" / "第1节 08:00-09:35" / "1 08:00~09:35"。
     * 课程行不含冒号, 所以"带两个 HH:mm 的行"必是时间表行, 无歧义。
     * 2026-08-26: 作息块有专用标识符后(见 [extractTimeBlock]), 本正则只负责逐行判定,
     * 块边界不再靠猜。
     */
    private val timeTableRegex = Regex(
        // 作息行。AI 常输出「第1-2节 08:20-10:00」(连上两节), 也可能「第1节 08:00-09:35」(单节)
        // 捕获起始和结束节点；解析时将区间展开为每个节点各一条相同时间
        """^\s*(?:时间表|节次|第)?\s*(\d{1,2})(?:\s*[-–]\s*(\d{1,2}))?\s*节?\s*[\s:：]*\s*(\d{1,2}):(\d{2})\s*[-–~～至\s]+\s*(\d{1,2}):(\d{2})\s*$"""
    )

    /**
     * 作息表专用标识 — <<<SLEEPY-TIME-BEGIN>>> / <<<SLEEPY-TIME-END>>> 之间只放作息行。
     * 与 BEGIN/END 同规格的宽松匹配: 大小写、2-4 个任意括号、-/_/空格变体。
     * 注意不能被 markerRegex("begin"/"end") 误吞: SLEEPY 后面跟的是 -TIME-, 主标识正则匹配不上。
     */
    private fun timeMarkerRegex(kind: String): Regex {
        val k = kind.lowercase()
        // Android java.util.regex 对转义花括号分支兼容性差；字符类写法更稳定。
        // 支持 <<<...>>>、{{{...}}}、(((...))) 等 2-4 个括号变体。
        return Regex("(?i)[<{(]{2,4}\\s*SLEEPY\\s*[-_ ]?\\s*TIME\\s*[-_ ]?\\s*$k\\s*[>})]{2,4}")
    }

    /**
     * 切出作息块。返回 (剩余文本, 作息块文本)。
     * - 双标识: TIME-BEGIN..TIME-END 之间 = 作息块(严格: 块内垃圾行由调用方计入 dropped)
     * - 只有 TIME-BEGIN: 从标识后连续吞 timeTableRegex 能吃的行(含空行), 首个不匹配行起归还正文
     *   — 自愈"AI 忘写 TIME-END"的场景, 课程行不会被吃进作息块
     * - 没有 TIME 标识: 返回原文 + 空块(走老的裸行兼容路径)
     */
    private fun extractTimeBlock(text: String): Pair<String, String> {
        val beginM = timeMarkerRegex("begin").find(text) ?: return text to ""
        val afterBegin = text.substring(beginM.range.last + 1)
        val endM = timeMarkerRegex("end").find(afterBegin)
        if (endM != null) {
            val block = afterBegin.substring(0, endM.range.first)
            val rest = afterBegin.substring(endM.range.last + 1)
            return rest to block
        }
        // TIME-END 缺失: 吞连续作息行, 碰到首个非作息行停
        val lines = afterBegin.lines()
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            if (l.isBlank() || timeTableRegex.matches(l.trim())) i++ else break
        }
        return lines.drop(i).joinToString("\n") to lines.take(i).filter { it.isNotBlank() }.joinToString("\n")
    }

    /** "08:00-09:35" / "08:00~09:35" / "08:00 09:35" → LocalTime 对; 非法返回 null */
    private fun parseTimeRange(s: String): Pair<LocalTime, LocalTime>? {
        val m = Regex("""(\d{1,2}):(\d{2})\s*[-–~～至\s]+\s*(\d{1,2}):(\d{2})""").find(s) ?: return null
        val st = runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull() ?: return null
        val et = runCatching { LocalTime.of(m.groupValues[3].toInt(), m.groupValues[4].toInt()) }.getOrNull() ?: return null
        return if (st.isBefore(et)) st to et else null
    }

    /**
     * 解析课表文本。返回 Result.success(list) 或 Result.failure。
     */
    fun parse(text: String, defaultTableId: Long, defaultColor: String = "#FF6750A4"): Result<ParseResult> {
        val raw = text.trim()
        if (raw.isEmpty()) return Result.failure(IllegalArgumentException("空内容"))
        // 防呆: 先统一全角字符(AI 常输出 １－２ / ～), 再提取标识, 再分派
        val trimmed = extractMarkedBody(normalizeFullWidth(raw))
        // Source metadata is an opaque record, including URLs and entry identifiers.
        // Keep its original characters while retaining existing course-field normalization.
        val original = extractMarkedBody(raw)
        val originalBody = if (!original.startsWith("{") && original.contains("{")) {
            original.substring(original.indexOf("{"))
        } else original

        // 兼容性：导出端常在 JSON 前加 "【来自Sleepy】\n课程分享：\n\n" 前缀。
        // 如果 trimmed 不以 { 开头但包含 {，剥掉前缀再判别。
        val body = if (!trimmed.startsWith("{") && trimmed.contains("{")) {
            trimmed.substring(trimmed.indexOf("{"))
        } else trimmed

        return runCatching {
            when {
                // sleepy-v1 原生格式 (§6.2: 分派链最顶 — magic 行首锚定, 与其他 5 路判别子串零交集)
                // 显式拒绝 v2: 用户的 "丢 v2 专有字段" 应有升级决策依据, 不静默尽力导入
                SleepyNativeFormat.detectVersion(trimmed) > 1 ->
                    throw IllegalArgumentException("文件由新版 Sleepy 导出(v${SleepyNativeFormat.detectVersion(trimmed)}),请升级 Sleepy 后导入")
                SleepyNativeFormat.detectVersion(trimmed) == 1 ->
                    SleepyNativeParser.parse(trimmed, defaultTableId, defaultColor, original)
                // Excel "另存为网页" 的 Frameset HTML (issue #6): 顶层只有 <frame> 引用,
                // 真课表在 xxx.files/sheet001.html 附属文件里, OpenDocument 拿不到 → 给出明确指引
                isExcelFrameset(trimmed) -> throw IllegalArgumentException(excelFramesetError(trimmed))
                body.contains("\"courseDetailJson\"") -> parseWakeUpShareText(body, defaultTableId, originalBody)
                body.startsWith("{") && (body.contains("\"courses\"") || body.contains("\"tableInfo\"")) -> parseWakeUpJson(body, defaultTableId, defaultColor, originalBody)
                body.startsWith("BEGIN:VCALENDAR") || body.startsWith("BEGIN:VEVENT") -> parseIcs(body, defaultTableId, defaultColor)
                // HTML: 必须以 <!DOCTYPE / <html / <table / <body / <div 开头（先 trim 掉 BOM）
                startsWithAnyTag(trimmed, "html", "body", "table", "div", "section", "article") -> parseHtml(trimmed, defaultTableId, defaultColor)
                // CSV: 含有 CSV 表头 (课程名/名称/course/name + 教师/teacher 等)，并且至少 1 个换行
                isLikelyCsv(trimmed) -> parseCsv(trimmed, defaultTableId, defaultColor)
                else -> parseSimpleText(trimmed, defaultTableId, defaultColor)
            }
        }
    }

    private fun startsWithAnyTag(s: String, vararg tags: String): Boolean {
        // BOM 已在 normalizeFullWidth 里转成空格, 再 trim 一次防 Windows 编辑器带 BOM 的 HTML
        val t = s.trim().lowercase()
        if (t.startsWith("<!doctype") || t.startsWith("<?xml")) return true
        return tags.any { tag -> t.startsWith("<$tag") }
    }

    /**
     * 识别 Excel "另存为网页" 导出的 Frameset HTML (issue #6)。
     * 判据: <frameset> 存在 且 (Excel Workbook Frameset meta 或 .files/sheet00N.html 引用)。
     * 只认 frameset 不认 meta: 普通 HTML 页也可能带 Office meta 但内容可解析。
     */
    fun isExcelFrameset(html: String): Boolean {
        val lower = html.lowercase()
        if (!lower.contains("<frameset")) return false
        return lower.contains("excel workbook frameset") ||
            Regex("""\.files/sheet\d+\.html""").containsMatchIn(lower)
    }

    /** 提取 frameset 里 <link id="shLink"> / <frame src> 指向的 sheet 文件引用; 无 → 空串 */
    fun excelSheetRef(html: String): String {
        val shLink = Regex("""(?i)<link[^>]*id\s*=\s*"?shLink"?[^>]*>""").find(html) ?: Regex("""(?i)<frame[^>]*src\s*=\s*"?([^">]*)"?"?[^>]*>""").find(html)
        val m = shLink?.value?.let { Regex("""(?i)href\s*=\s*"?([^">\s]+)"?""").find(it) }
            ?: shLink?.value?.let { Regex("""(?i)src\s*=\s*"?([^">\s]+)"?""").find(it) }
        return m?.groupValues?.get(1)?.trim().orEmpty()
    }

    /** Frameset 识别后的用户指引报错 — 点名 Excel 结构和可行出路, 不用泛泛的"未找到表格" */
    private fun excelFramesetError(html: String): String {
        val ref = excelSheetRef(html)
        val extra = if (ref.isNotBlank()) "（课表在附属文件 $ref 里，本应用无法读取）" else ""
        return "这是 Excel 导出的网页$extra，无法直接解析。请在 Excel 中另存为 CSV 文件或普通网页（不要选「单个文件网页/网页-筛选」格式）后重新导入"
    }

    /**
     * 提取 <<<SLEEPY-BEGIN>>> 和 <<<SLEEPY-END>>> 之间的内容(纯文本导入的 AI 输出隔离)。
     * - 容忍标识写歪: 少/多横线、大小写、不同括号、首尾空白
     * - 只有 BEGIN: 取 BEGIN 之后全部(END 缺失容错)
     * - 只有 END: 取 END 之前全部
     * - 都没有: 原样返回(手工输入不带标识, 走原有路径)
     */
    private fun extractMarkedBody(text: String): String {
        // 匹配 <<< / {{ / (( 等 2-4 个任意括号 + SLEEPY[- ]?(BEGIN|END) + 对应右括号, 大小写不敏感
        fun markerRegex(kind: String): Regex {
            val k = kind.lowercase()
            return Regex("(?i)[<{(]{2,4}\\s*SLEEPY\\s*[-_ ]?\\s*$k\\s*[>})]{2,4}")
        }
        val beginM = markerRegex("begin").find(text)
        val endM = markerRegex("end").find(text)
        return when {
            beginM != null && endM != null && endM.range.first > beginM.range.last ->
                text.substring(beginM.range.last + 1, endM.range.first)
            beginM != null -> text.substring(beginM.range.last + 1)
            endM != null -> text.substring(0, endM.range.first)
            else -> text
        }.trim()
    }

    /** 全角→半角归一: 数字/字母/横线/波浪线/空格。AI 常输出 １－２ 或 1～16, 不归一就静默丢行。 */
    private fun normalizeFullWidth(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    in '０'..'９' -> ('0' + (c - '０'))
                    in 'ａ'..'ｚ' -> ('a' + (c - 'ａ'))
                    in 'Ａ'..'Ｚ' -> ('A' + (c - 'Ａ'))
                    '－', '—', '―', '﹣' -> '-'
                    '～', '～' -> '~'
                    '　' -> ' '
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    /**
     * 判断是否为 CSV：
     * 1) 第一行包含逗号，且第二行也存在
     * 2) 包含常见表头：课程/课程名/名称/course/name + (教师/老师/teacher 或 周次/星期)
     *    — 教师列不再硬性要求: 教务导出常无教师列, 靠 课程+星期/周次 就足够定位 CSV
     */
    private fun isLikelyCsv(s: String): Boolean {
        if (s.count { it == '\n' } < 1) return false
        val firstLine = s.lineSequence().firstOrNull()?.lowercase() ?: return false
        if (!firstLine.contains(',')) return false
        val hasCourse = firstLine.contains("课程") || firstLine.contains("course") || firstLine.contains("name")
        val hasTeacher = firstLine.contains("教师") || firstLine.contains("老师") || firstLine.contains("teacher")
        val hasDay = firstLine.contains("星期") || firstLine.contains("周几") || firstLine.contains("day") || firstLine.contains("周次")
        return hasCourse && (hasTeacher || hasDay)
    }

    /**
     * 解析 WakeUp 分享文本格式:
     * ```
     * 【来自WakeUp课程表】
     * 课程分享:
     *
     * {"name":"...","startDate":"...","courseDetailJson":"<URL-encoded JSON>"}
     * ```
     * 或简化版:
     * ```
     * 课程分享:
     * {"name":"...","startDate":"...","courses":[...]}
     * ```
     */
    private fun parseWakeUpShareText(text: String, defaultTableId: Long, sourceText: String = text): ParseResult {
        // 找到 JSON 部分
        val jsonStart = text.indexOf("{")
        if (jsonStart < 0) throw IllegalArgumentException("找不到 JSON")
        val jsonStr = text.substring(jsonStart)

        val root = json.parseToJsonElement(jsonStr).jsonObject
        val name = root["name"]?.jsonPrimitive?.contentOrNull ?: "导入的课表"
        val declaredStart = root["startDate"]?.jsonPrimitive?.contentOrNull
            ?: root["tableInfo"]?.jsonObject?.get("startDate")?.jsonPrimitive?.contentOrNull
        val startDate = declaredStart ?: java.time.LocalDate.now(AppClock).toString()

        val courseDetailJsonStr = root["courseDetailJson"]?.jsonPrimitive?.contentOrNull
        val arr = if (courseDetailJsonStr != null) {
            // courseDetailJson 是 URL-encoded JSON 字符串
            json.parseToJsonElement(java.net.URLDecoder.decode(courseDetailJsonStr, "UTF-8")).jsonArray
        } else {
            root["courses"]?.jsonArray
                ?: root["tableInfo"]?.jsonObject?.get("courses")?.jsonArray
                ?: throw IllegalArgumentException("找不到 courses 字段")
        }

        // 节次时间表: Sleepy 自家导出把 timeJson 放在 tableInfo.time — 之前丢弃, 现在往返保真
        // v1.0.56 T10: 同时收割独立作息表(混合导入自动建表+绑定)
        val harvested = harvestTimeFromTableInfo(root, name)
        val (courses, dropped) = coursesFromJson(arr, defaultTableId, "#FF6750A4", harvested.timeJson)

        return lossless(name, startDate, courses, harvested.timeJson, harvested.nodesPerDay, harvested.periodTable)
            .copy(
                undeclared = undeclaredFields(root["name"]?.jsonPrimitive?.contentOrNull, declaredStart),
                maxWeek = root["tableInfo"]?.jsonObject?.get("maxWeek")?.jsonPrimitive?.intOrNull ?: 0,
                importSourceJson = originalImportSource(sourceText),
                jwSchoolSourceJson = originalJwSchoolSource(sourceText),
                droppedLines = dropped,
            )
    }

    /**
     * v7.10.16k 无损收尾 — 全格式路径统一: 节次数 = max(作息声明, 课程到达)。
     * 用户 2026-09-03 实测 WakeUp 分享(补实验, startNode=11 step=3 → 13 节)
     * 没带 tableInfo → 旧代码报 0 → 落库被老表钳成 10 = 丢节次。
     * 没有时间 ≠ 没有节次; timeJson 原样保留(不伪造)。
     */
    private fun lossless(
        tableName: String,
        startDate: String,
        courses: List<CourseEntity>,
        timeJson: String,
        declaredNodes: Int,
        // v1.0.56 T10: 混合导入自动建作息表 — 非 null 时 ParseResult 携带独立作息表,
        // 落库端(ImportAsNew)自动建同名作息表并绑定
        periodTable: ParsedPeriodTable? = null
    ): ParseResult {
        val courseReach = courses.maxOfOrNull { it.startNode + it.step - 1 } ?: 0
        return ParseResult(
            tableName = tableName,
            startDate = startDate,
            courses = courses,
            timeJson = timeJson,
            nodesPerDay = maxOf(declaredNodes, courseReach),
            droppedLines = emptyList(),
            periodTable = periodTable
        )
    }

    /**
     * 从 WakeUp JSON / Sleepy 导出的 tableInfo 里收割节次时间表。
     * Sleepy 导出: tableInfo.time = 我们的 timeJson 原文, 直接用。
     * WakeUp 原生: tableInfo.timeList = [{node, startTime, endTime}...] 逐条转。
     *
     * v1.0.56 T10: 收割结果同时产出 [ParsedPeriodTable] — 混合导入(课程+节次)时
     * 自动建一张同名作息表并绑定, 不再只填课表兼容列。sourceId=0(无既有表可指)。
     */
    private data class HarvestedTime(
        val timeJson: String,
        val nodesPerDay: Int,
        val periodTable: ParsedPeriodTable?
    )

    private fun harvestTimeFromTableInfo(root: kotlinx.serialization.json.JsonObject, tableName: String): HarvestedTime {
        val tableInfo = root["tableInfo"]?.jsonObject ?: return HarvestedTime("", 0, null)
        // 声明节次数(tableInfo.nodesPerDay): Sleepy 导出必带 — 作息行数可能少于声明
        // (稀疏 timeJson 只存改动行), 导入不得把声明压掉(v7.10.16k 无损闭环)
        val declared = tableInfo["nodesPerDay"]?.jsonPrimitive?.intOrNull ?: 0
        // Sleepy 自家格式: time 字段就是 timeJson
        tableInfo["time"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
            val nodes = TimeTableUtils.parseNodes(it)
            if (nodes.isNotEmpty()) {
                val nodesPerDay = maxOf(nodes.last().node, declared)
                return HarvestedTime(
                    it, nodesPerDay,
                    ParsedPeriodTable(sourceId = 0, name = tableName, nodesPerDay = nodesPerDay, timeJson = it)
                )
            }
        }
        // WakeUp 原生: timeList 数组
        val timeList = tableInfo["timeList"]?.jsonArray ?: return HarvestedTime("", declared, null)
        val nodeTimes = TreeMap<Int, Pair<LocalTime, LocalTime>>()
        for (el in timeList) {
            val o = el.jsonObject
            val node = o["node"]?.jsonPrimitive?.intOrZero() ?: continue
            val st = o["startTime"]?.jsonPrimitive?.content?.let { parseHmLenient(it) } ?: continue
            val et = o["endTime"]?.jsonPrimitive?.content?.let { parseHmLenient(it) } ?: continue
            if (node >= 1 && st.isBefore(et)) nodeTimes[node] = st to et
        }
        if (nodeTimes.isEmpty()) return HarvestedTime("", declared, null)
        val builtJson = buildTimeJson(nodeTimes)
        val nodesPerDay = maxOf(nodeTimes.lastKey(), declared)
        return HarvestedTime(
            builtJson, nodesPerDay,
            ParsedPeriodTable(sourceId = 0, name = tableName, nodesPerDay = nodesPerDay, timeJson = builtJson)
        )
    }

    /** "08:00" / "8:00" / "0800" → LocalTime; 非法 null */
    private fun parseHmLenient(s: String): LocalTime? {
        val m = Regex("""(\d{1,2}):?(\d{2})""").find(s.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val mi = m.groupValues[2].toIntOrNull() ?: return null
        return if (h in 0..23 && mi in 0..59) LocalTime.of(h, mi) else null
    }

    private fun originalImportSource(text: String): String = runCatching {
        json.parseToJsonElement(text).jsonObject["tableInfo"]?.jsonObject
            ?.get("importSourceJson")?.jsonPrimitive?.contentOrNull.orEmpty()
    }.getOrDefault("")

    private fun originalJwSchoolSource(text: String): String = runCatching {
        val root = json.parseToJsonElement(text).jsonObject
        root["tableInfo"]?.jsonObject?.get("jwSchoolSourceJson")?.jsonPrimitive?.contentOrNull
            ?: root["jwSchoolSourceJson"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }.getOrDefault("")

    private fun parseWakeUpJson(text: String, defaultTableId: Long, defaultColor: String, sourceText: String = text): ParseResult {
        val root = json.parseToJsonElement(text).jsonObject
        val name = root["name"]?.jsonPrimitive?.contentOrNull ?: "导入的课表"
        val declaredStart = root["startDate"]?.jsonPrimitive?.contentOrNull
        val startDate = declaredStart ?: java.time.LocalDate.now(AppClock).toString()
        // v1.0.56 T11: 纯作息 JSON(只有 tableInfo.timeList, 无 courses)是合法形态 —
        // 空课程 + periodTable 非空 → 导入端 T9 纯作息路径只建作息表
        val arr = root["courses"]?.jsonArray
            ?: if (root["tableInfo"]?.jsonObject?.get("timeList")?.jsonArray?.isNotEmpty() == true) {
                kotlinx.serialization.json.JsonArray(emptyList())
            } else {
                throw IllegalArgumentException("找不到 courses 数组")
            }

        // 节次时间表: tableInfo.time(Sleepy 导出) / timeList(WakeUp 原生)
        // v1.0.56 T10: 同时收割独立作息表(混合导入自动建表+绑定)
        val harvested = harvestTimeFromTableInfo(root, name)
        val (courses, dropped) = coursesFromJson(arr, defaultTableId, defaultColor, harvested.timeJson)
        return lossless(name, startDate, courses, harvested.timeJson, harvested.nodesPerDay, harvested.periodTable)
            .copy(
                undeclared = undeclaredFields(root["name"]?.jsonPrimitive?.contentOrNull, declaredStart),
                maxWeek = root["tableInfo"]?.jsonObject?.get("maxWeek")?.jsonPrimitive?.intOrNull ?: 0,
                importSourceJson = originalImportSource(sourceText),
                jwSchoolSourceJson = originalJwSchoolSource(sourceText),
                droppedLines = dropped,
            )
    }

    /**
     * JSON 课程数组 → 课程与未导入条目。JSON 的 null 按缺省处理;
     * 星期须在 1..7、步长须为正; 节次小于 1 只接受边缘节次(带标记、自定义时间或作息表里声明过)。
     */
    private fun coursesFromJson(
        arr: kotlinx.serialization.json.JsonArray,
        tableId: Long,
        defaultColor: String,
        timeJson: String,
    ): Pair<List<CourseEntity>, List<String>> {
        val declaredNodes = TimeTableUtils.parseNodes(timeJson).map { it.node }.toSet()
        val courses = mutableListOf<CourseEntity>()
        val dropped = mutableListOf<String>()
        for (el in arr) {
            val obj = el.jsonObject
            fun text(key: String): String? = obj[key]?.jsonPrimitive?.contentOrNull
            fun number(key: String, default: Int): Int = text(key)?.let { it.toIntOrNull() ?: 0 } ?: default

            // issue#55: Sleepy 导出的非标准时间课程带 startTime/endTime — 读完恢复 ownTime,
            // 缺字段(原生 WakeUp 分享常态)保持 ownTime=false 兼容
            val ownStart = text("startTime")
            val ownEnd = text("endTime")
            val ownTime = !ownStart.isNullOrBlank() && !ownEnd.isNullOrBlank()
            val irregularNode = text("isIrregularNode") == "true"
            val day = number("day", 1)
            val startNode = number("startNode", 1)
            val step = number("step", 1)
            val nodeOk = startNode >= 1 || irregularNode || ownTime || startNode in declaredNodes
            if (day !in 1..7 || step < 1 || !nodeOk) {
                dropped += obj.toString()
                continue
            }
            courses += CourseEntity(
                id = 0,
                groupId = "",
                tableId = tableId,
                courseName = text("name") ?: text("courseName") ?: "未命名",
                fixedDate = text("fixedDate")?.let { value ->
                    runCatching { java.time.LocalDate.parse(value).toString() }.getOrNull()
                },
                teacher = text("teacher") ?: "",
                room = text("position") ?: text("room") ?: "",
                note = text("note") ?: "",
                alias = text("alias") ?: "",
                day = day,
                startNode = startNode,
                step = step,
                startWeek = number("startWeek", 1),
                endWeek = number("endWeek", 16),
                type = number("type", 0),
                selectedWeeks = encodeSelectedWeeks(decodeSelectedWeeks(text("selectedWeeks") ?: "") ?: emptySet()),
                color = text("color") ?: defaultColor,
                colorMode = number("colorMode", 0).takeIf { it in 0..2 } ?: 0,
                isIrregularNode = irregularNode,
                ownTime = ownTime,
                startTime = if (ownTime) ownStart.orEmpty() else "",
                endTime = if (ownTime) ownEnd.orEmpty() else ""
            )
        }
        return courses to dropped
    }

    /**
     * 解析 ICS 日历文件 (RFC 5545)。
     *
     * 支持两类来源:
     * 1. WakeUp 课程表导出 — SUMMARY=课名, DESCRIPTION="第X - Y节\n教室\n教师"(字面 \n 转义),
     *    每个实际上课时段一条 VEVENT(双周课拆成 N 条 INTERVAL=1 的短事件),
     *    UNTIL 日期为最后一次发生的日历日(可能比该次晚 6 天,按同星期几对齐回推)。
     * 2. Sleepy 自家导出 — DESCRIPTION="第X - Y节\n教室\n教师[\n时间]", 单双周用 INTERVAL=2 表达,
     *    指定周次逐周写单次事件并带 X-SLEEPY-WEEKS; 教师/备注/固定日期等另有 X-SLEEPY-* 字段。
     *
     * 语义:
     * - 学期锚点 = 最早 DTSTART 所在周的周一 → startDate(周数编号基准)
     * - 周区间 = [DTSTART 周, UNTIL 对齐星期几后的最后一次发生周]
     * - 节次优先读 DESCRIPTION "第X - Y节", 无则按 55min/节估算
     * - 同(课名,星期,节次,教师)的多个 VEVENT 按周序列合并:
     *   连续拼合→type=0; 全同奇偶且间距2→单/双周; 否则(散周)保持独立行
     */
    private fun parseIcs(text: String, defaultTableId: Long, defaultColor: String): ParseResult {
        data class Event(
            val name: String, val day: Int, val startNode: Int, val step: Int,
            val teacher: String, val room: String,
            val firstDate: java.time.LocalDate, val lastDate: java.time.LocalDate, val interval: Int,
            val ownStart: String = "", val ownEnd: String = "",
            val note: String = "", val fixedDate: String? = null, val weeksMarker: String = ""
        )

        // 先归一换行并展开折行(RFC 5545 §3.1), 后续按单行读取
        val unfolded = text.replace("\r\n", "\n").replace('\r', '\n').replace(Regex("\n[ \t]"), "")
        val header = unfolded.substringBefore("BEGIN:VEVENT")
        val isSleepyIcs = Regex("(?m)^PRODID:-//Sleepy//").containsMatchIn(header)
        fun textField(block: String, name: String): String? = extractIcsField(block, name)?.let(::unescapeIcs)

        val events = mutableListOf<Event>()
        val isNeuIcs = Regex("(?im)^PRODID:.*NEU_Wisedu2Wakeup").containsMatchIn(unfolded)
        // NEU 导出把真实时间块作为若干逻辑教学时段，块间午休/晚间间隔不占节次。
        // issue #28: 改教学块模型整表重建 — 原子块(起止之间不含其他块起点)给出
        // 节次行, 连排事件映射为跨块节次区间; 不再走逐事件收割。旧法两个缺陷:
        // 同一时刻"最长事件步数"套给该时刻所有事件(08:00-09:40 被拉成 1-4 节),
        // 以及长事件 start 写进共享 endNode.start(第4节 08:00-11:40 时间倒挂)。
        val neuBlocks = if (isNeuIcs) analyzeNeuBlocks(unfolded) else emptyList()
        // 全校作息收割: 节次 → (start,end)。每个 VEVENT 直接给出
        // node[首节].start=DTSTART, node[末节].end=DTEND, 中间节次按边界推导。
        val nodeTimes = TreeMap<Int, Pair<LocalTime, LocalTime>>()
        for (raw in unfolded.split("BEGIN:VEVENT").drop(1)) {
            val end = raw.indexOf("END:VEVENT")
            val block = if (end > 0) raw.substring(0, end) else raw

            val summary = textField(block, "SUMMARY") ?: continue
            val location = textField(block, "LOCATION") ?: ""
            val description = textField(block, "DESCRIPTION") ?: ""
            val descLines = description.split("\n")
            val xTeacher = textField(block, "X-SLEEPY-TEACHER")
            val timeLine = Regex("^(\\d{1,2}:\\d{2})-(\\d{1,2}:\\d{2})$")
            // 旧版 Sleepy 导出省略空的教室/教师行, 不能按行号读, 改按内容识别
            val legacyRest = if (isSleepyIcs && xTeacher == null && extractIcsNode(description) != null) {
                descLines.drop(1).map { it.trim() }.filter { it.isNotEmpty() }
            } else null

            // WakeUp: DESCRIPTION="第X - Y节\n教室\n教师", LOCATION="教室 教师"
            val teacher = xTeacher ?: when {
                legacyRest != null -> {
                    val others = legacyRest.filterNot { timeLine.matches(it) }.toMutableList()
                    if (location.isNotBlank()) others.remove(location.trim())
                    others.firstOrNull() ?: ""
                }
                descLines.size >= 3 -> descLines[2].trim()
                description.startsWith("老师：") -> description.substringAfter("老师：").trim()
                description.startsWith("老师:") -> description.substringAfter("老师:").trim()
                else -> ""
            }
            val room = when {
                isSleepyIcs && (xTeacher != null || legacyRest != null) -> location
                descLines.size >= 2 && descLines[1].isNotBlank() -> descLines[1].trim()
                location.isNotBlank() && teacher.isNotBlank() && location.endsWith(teacher) ->
                    location.removeSuffix(teacher).trim()
                else -> location
            }

            // issue#55: 自定义时间 — 新版看 X-SLEEPY-OWN-TIME(取 DTSTART/DTEND),
            // 旧版看 DESCRIPTION 里的 "HH:mm-HH:mm" 行
            val ownFlag = textField(block, "X-SLEEPY-OWN-TIME") == "TRUE"
            fun clock(field: String): String = extractIcsField(block, field)?.substringAfter("T")?.take(4)
                ?.takeIf { Regex("([01]\\d|2[0-3])[0-5]\\d").matches(it) }
                ?.let { "${it.take(2)}:${it.drop(2)}" }.orEmpty()
            val ownTimeMatch = (legacyRest ?: descLines.drop(3).map { it.trim() })
                .firstNotNullOfOrNull { timeLine.find(it) }
            val ownStart = if (ownFlag) clock("DTSTART") else ownTimeMatch?.groupValues?.get(1).orEmpty()
            val ownEnd = if (ownFlag) clock("DTEND") else ownTimeMatch?.groupValues?.get(2).orEmpty()

            val day = extractIcsDayOfWeek(block) ?: continue
            val dtstart = extractIcsDate(block) ?: continue
            val explicitNode = extractIcsNode(description)
            val inferredNode = explicitNode
                ?: (if (isNeuIcs) neuSpanFor(neuBlocks, block)
                else extractIcsTime(block))
                ?: continue
            val (startNode, step) = inferredNode

            // 作息收割: NEU 走块模型整表重建(buildNeuTimetable), 不逐事件合并;
            // 非 NEU (如 WakeUp 导出带 DESCRIPTION 第X-Y节) 保留逐事件收割。
            if (!isNeuIcs && !ownFlag && textField(block, "X-SLEEPY-NO-TIME") != "TRUE") {
                harvestNodeTimes(block, startNode, step, nodeTimes)
            }

            val rrule = extractIcsField(block, "RRULE") ?: ""
            val interval = if (rrule.contains("INTERVAL=2")) 2 else 1
            val untilDate = Regex("UNTIL=(\\d{8})").find(rrule)?.groupValues?.get(1)
                ?.let { parseIcsDate(it) } ?: dtstart
            // UNTIL 是最后一次发生的日历日(可能晚于该次 0-6 天) → 对齐回同星期几
            val deltaDays = java.time.temporal.ChronoUnit.DAYS.between(dtstart, untilDate).toInt()
            val lastOccurrence = dtstart.plusDays((deltaDays - deltaDays % 7).toLong())

            events += Event(summary, day, startNode, step, teacher, room, dtstart, lastOccurrence, interval,
                ownStart = ownStart,
                ownEnd = ownEnd,
                note = textField(block, "X-SLEEPY-NOTE") ?: "",
                fixedDate = textField(block, "X-SLEEPY-FIXED-DATE")
                    ?.let { runCatching { java.time.LocalDate.parse(it.trim()).toString() }.getOrNull() },
                weeksMarker = textField(block, "X-SLEEPY-WEEKS") ?: "")
        }

        if (events.isEmpty()) {
            return ParseResult("导入的 ICS 课表", java.time.LocalDate.now(AppClock).toString(), emptyList())
        }

        // 锚点: 优先用导出时写下的开学日期, 否则最早 DTSTART, 取所在周周一 → 周数编号基准
        val declaredStart = textField(header, "X-SLEEPY-START-DATE")
            ?.let { runCatching { java.time.LocalDate.parse(it.trim()) }.getOrNull() }
        val anchor = (declaredStart ?: events.minOf { it.firstDate }).with(java.time.DayOfWeek.MONDAY)

        fun weekOf(d: java.time.LocalDate): Int =
            Math.floorDiv(java.time.temporal.ChronoUnit.DAYS.between(anchor, d), 7L).toInt() + 1

        // 按 (课名,星期,节次,教师) 聚合各周区间 — room 不进键:
        // WakeUp 会把"每周换教室的同一门课"拆成多条 VEVENT,若 room 进键会把同一时段拆成
        // 两组各自"同奇偶间距2"的散周 → 被误判成两个假单双周(实证: 24sp 管理心理学)。
        // room 变化交给散周 room-run 合并处理。
        // 隔周事件与每周事件、备注/固定日期/指定周集合不同的事件各自成组;
        // 带周集合标记的组另按教室区分
        data class SlotKey(
            val name: String, val day: Int, val node: Int, val step: Int, val teacher: String,
            val interval: Int, val note: String, val fixedDate: String?, val weeksMarker: String,
            val markedRoom: String
        )

        val groups = LinkedHashMap<SlotKey, MutableList<Triple<Int, Int, String>>>() // (startW, endW, room)
        // issue#55: 同组事件来自同一课程实体, ownTime 时间恒一致 — 取首个非空即可
        val groupOwnTime = HashMap<SlotKey, Pair<String, String>>()
        for (e in events) {
            val key = SlotKey(e.name, e.day, e.startNode, e.step, e.teacher, e.interval, e.note,
                e.fixedDate, e.weeksMarker, if (e.weeksMarker.isEmpty()) "" else e.room)
            groups.getOrPut(key) { mutableListOf() }.add(Triple(weekOf(e.firstDate), weekOf(e.lastDate), e.room))
            if (e.ownStart.isNotBlank() && e.ownEnd.isNotBlank()) {
                groupOwnTime.putIfAbsent(key, e.ownStart to e.ownEnd)
            }
        }

        val courses = mutableListOf<CourseEntity>()
        for ((key, chunks) in groups) {
            val sorted = chunks.sortedWith(compareBy({ it.first }, { it.second }, { it.third }))
            fun emit(startWeek: Int, endWeek: Int, type: Int, room: String, selectedWeeks: String = "") {
                val own = groupOwnTime[key]
                courses += CourseEntity(
                    id = 0,
                    groupId = "",
                    tableId = defaultTableId,
                    courseName = key.name,
                    teacher = key.teacher,
                    room = room,
                    note = key.note,
                    fixedDate = key.fixedDate,
                    day = key.day,
                    startNode = key.node,
                    step = key.step,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    type = type,
                    color = defaultColor,
                    ownTime = own != null,
                    startTime = own?.first ?: "",
                    endTime = own?.second ?: "",
                    selectedWeeks = selectedWeeks
                )
            }

            val spans = sorted.map { it.first to it.second }

            fun contiguous() = spans.zipWithNext().all { (a, b) -> b.first - a.second == 1 }
            fun allSingleSameParitySpaced2(): Boolean {
                if (spans.any { it.first != it.second }) return false
                val starts = spans.map { it.first }
                if (starts.map { it % 2 }.toSet().size != 1) return false
                return starts.zipWithNext().all { (a, b) -> b - a == 2 }
            }

            val marked = if (key.weeksMarker.isEmpty()) emptyList() else
                sorted.map { it.first }.filter { it > 0 }.distinct()

            when {
                // 指定周次: 以实际存在的事件周还原
                marked.isNotEmpty() ->
                    emit(marked.first(), marked.last(), 3, sorted[0].third, encodeSelectedWeeks(marked))
                key.fixedDate != null ->
                    emit(spans.first().first, spans.last().second, 0, sorted[0].third)
                // 隔周事件(INTERVAL=2, 含只有一条事件的情况): 按起始周奇偶定单/双周;
                // 同教室且正好隔两周衔接的段合并, 中间有空档的保持独立行
                key.interval == 2 -> {
                    var cur = sorted.first()
                    fun flush() = emit(cur.first, cur.second, if (cur.first % 2 != 0) 1 else 2, cur.third)
                    for (next in sorted.drop(1)) {
                        val gap = next.first - cur.second
                        if (next.third == cur.third && next.first % 2 == cur.first % 2 && gap <= 2) {
                            cur = Triple(cur.first, maxOf(cur.second, next.second), cur.third)
                        } else {
                            flush()
                            cur = next
                        }
                    }
                    flush()
                }
                spans.size == 1 ->
                    emit(spans[0].first, spans[0].second, 0, sorted[0].third)
                // 1) 逐周连续 → 合并为每周区间(room 取首个 chunk)
                contiguous() ->
                    emit(spans.first().first, spans.last().second, 0, sorted[0].third)
                // 2) 全部单周且同奇偶且间距 2 → 单/双周序列
                allSingleSameParitySpaced2() -> {
                    val startW = spans.first().first
                    emit(startW, spans.last().first, if (startW % 2 == 1) 1 else 2, sorted[0].third)
                }
                // 3) 散周: 按教室分段合并连续段,每段一行(换教室课程按实际分段输出)
                else -> {
                    var curRoom: String? = null
                    var curStart = 0; var curEnd = 0
                    for ((a, b, r) in sorted) {
                        if (r == curRoom && a <= curEnd + 1) {
                            curEnd = maxOf(curEnd, b)
                        } else {
                            if (curRoom != null) emit(curStart, curEnd, 0, curRoom)
                            curRoom = r; curStart = a; curEnd = b
                        }
                    }
                    if (curRoom != null) emit(curStart, curEnd, 0, curRoom)
                }
            }
        }

        // NEU: 整表由块模型重建(与事件写入顺序无关); 非 NEU: 逐事件收割结果。
        val timeMap = if (isNeuIcs) buildNeuTimetable(neuBlocks) else nodeTimes
        val calendarName = textField(header, "X-WR-CALNAME")?.trim()?.takeIf { it.isNotEmpty() }
        val result = lossless(
            calendarName ?: "导入的 ICS 课表",
            anchor.toString(),
            courses,
            buildTimeJson(timeMap),
            if (timeMap.isEmpty()) 0 else timeMap.lastKey()
        ).copy(undeclared = undeclaredFields(calendarName, anchor.toString())) // 周次以 anchor 起算, 日期不能换
        val declaredWeeks = textField(header, "X-SLEEPY-MAX-WEEK")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        return if (declaredWeeks == null) result
        else result.copy(maxWeek = maxOf(declaredWeeks, courses.maxOfOrNull { it.endWeek } ?: 0))
    }

    private fun unescapeIcs(value: String): String =
        Regex("\\\\([nN,;\\\\])").replace(value) { m ->
            val ch = m.groupValues[1]
            if (ch == "n" || ch == "N") "\n" else ch
        }

    /**
     * 从单个 VEVENT 收割节次边界: 事件占 [startNode, startNode+step-1] 节,
     * DTSTART=首节start, DTEND=末节end, 中间节次边界从相邻块推导(块内均匀)。
     * 冲突时后写覆盖 — 同校作息一致,不同事件只是补充对方缺的节次。
     */
    private fun harvestNodeTimes(
        block: String, startNode: Int, step: Int,
        out: TreeMap<Int, Pair<LocalTime, LocalTime>>
    ) {
        val dtstart = extractIcsField(block, "DTSTART") ?: return
        val dtend = extractIcsField(block, "DTEND") ?: return
        val start = runCatching { parseIcsTimeOfDay(dtstart.substringAfter("T").take(6)) }.getOrNull() ?: return
        val end = runCatching { parseIcsTimeOfDay(dtend.substringAfter("T").take(6)) }.getOrNull() ?: return
        if (!start.isBefore(end)) return

        val endNode = startNode + step - 1
        // 跨 lunch/晚上的多节块(如 1-4 @ 08:20-12:00)不能均匀切 — 只锚定两端,
        // 中间节次交给其他恰好落界的块(如 1-2/3-4)去补,补不上就保持 gap。
        if (step <= 2) {
            for (n in startNode..endNode) {
                val s = if (n == startNode) start else null
                val e = if (n == endNode) end else null
                val prev = out[n]
                out[n] = (s ?: prev?.first ?: start) to (e ?: prev?.second ?: end)
            }
        } else {
            val prevFirst = out[startNode]
            val prevLast = out[endNode]
            out[startNode] = start to (prevFirst?.second ?: end)
            out[endNode] = (prevLast?.first ?: start) to end
        }
    }

    /** nodeTimes → timeJson。空 → 空串(调用方用默认)。非连续节次照样输出存在的那些。 */
    private fun buildTimeJson(nodeTimes: TreeMap<Int, Pair<LocalTime, LocalTime>>): String {
        if (nodeTimes.isEmpty()) return ""
        val sb = StringBuilder("[")
        for ((n, t) in nodeTimes) {
            if (sb.length > 1) sb.append(',')
            sb.append("""{"node":$n,"start":"${t.first}","end":"${t.second}"}""")
        }
        sb.append(']')
        return sb.toString()
    }

    private fun parseIcsDate(s: String): java.time.LocalDate? = try {
        java.time.LocalDate.of(s.substring(0, 4).toInt(), s.substring(4, 6).toInt(), s.substring(6, 8).toInt())
    } catch (_: Exception) { null }

    /** 从 DTSTART 值提取日期部分(形如 20260831T082000 / 20260831) */
    private fun extractIcsDate(block: String): java.time.LocalDate? {
        val dtstart = extractIcsField(block, "DTSTART") ?: return null
        return parseIcsDate(dtstart.substringBefore("T").take(8))
    }

    /** 从 DESCRIPTION "第X - Y节" 提取节次; 兼容 Sleepy 自家导出(无此行,返回 null 走时间估算) */
    private fun extractIcsNode(description: String): Pair<Int, Int>? {
        val m = Regex("第\\s*(\\d+)\\s*[-–]\\s*(\\d+)\\s*节").find(description) ?: return null
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toInt()
        if (a < 1 || b < a) return null
        return a to (b - a + 1)
    }

    private fun extractIcsField(block: String, name: String): String? {
        // ICS 字段可能折行 (下一行以空格开头)
        val regex = Regex("(?m)^$name(?:;[^:]*)?:(.*(?:\\n .*)*)")
        return regex.find(block)?.groupValues?.get(1)
            ?.replace(Regex("\\n "), "")
            ?.trim()
    }

    /** NEU 教学块: [start,end] 时钟区间 → [firstNode, firstNode+nodeCount-1] 节次区间 */
    private data class NeuBlock(
        val start: LocalTime,
        val end: LocalTime,
        val nodeCount: Int,
        val firstNode: Int
    ) {
        val lastNode: Int get() = firstNode + nodeCount - 1
    }

    /**
     * issue #28: NEU ICS 节次重建的块模型。
     *
     * 从全部 VEVENT 的 (DTSTART, DTEND) 形态推导教学块: **原子块** = 起止之间
     * 不含其他事件开始时刻的形态(如 08:00-09:40; 08:00-11:40 中间含 10:00 →
     * 是跨块连排, 不是块)。块宽按 50min/节(45课+5间)从块自身时长四舍五入,
     * 节次编号从 1 跨块累加; 块间空档(午休/晚休)不占节次。
     */
    private fun analyzeNeuBlocks(text: String): List<NeuBlock> {
        val shapes = text.split("BEGIN:VEVENT").drop(1).mapNotNull { raw ->
            val endIdx = raw.indexOf("END:VEVENT")
            val block = if (endIdx > 0) raw.substring(0, endIdx) else raw
            val start = extractIcsField(block, "DTSTART")?.substringAfter("T")?.take(6)
                ?.let { runCatching { parseIcsTimeOfDay(it) }.getOrNull() }
            val finish = extractIcsField(block, "DTEND")?.substringAfter("T")?.take(6)
                ?.let { runCatching { parseIcsTimeOfDay(it) }.getOrNull() }
            if (start == null || finish == null || !start.isBefore(finish)) null else start to finish
        }
        val startTimes = shapes.map { it.first }.distinct().sorted()
        var acc = 1
        return startTimes.mapIndexed { i, s ->
            // 原子块终点 = 该开始时刻所有事件里最早的结束时刻(连排事件的终点属于后面的块)
            val end = shapes.filter { it.first == s }.minOf { it.second }
            val nodeCount = Math.round(java.time.Duration.between(s, end).toMinutes() / 50.0)
                .toInt().coerceAtLeast(1)
            NeuBlock(s, end, nodeCount, acc).also { acc += nodeCount }
        }
    }

    /**
     * 事件 → 节次区间。终点恰好是某块终点 → 精确跨块(块 i 到块 j);
     * 否则按起点块的每节分钟数折算步数。
     * 显式 DESCRIPTION 节次在调用方优先, 本函数只处理 NEU 的无描述导出。
     */
    private fun neuSpanFor(blocks: List<NeuBlock>, block: String): Pair<Int, Int>? {
        val dtstart = extractIcsField(block, "DTSTART") ?: return null
        val dtend = extractIcsField(block, "DTEND") ?: return null
        val start = runCatching {
            parseIcsTimeOfDay(dtstart.substringAfter("T").take(6))
        }.getOrNull() ?: return null
        val end = runCatching {
            parseIcsTimeOfDay(dtend.substringAfter("T").take(6))
        }.getOrNull() ?: return null
        val i = blocks.indexOfFirst { it.start == start }
        if (i < 0) return null
        val b = blocks[i]
        val j = blocks.indexOfFirst { it.end == end }
        if (j > i) return b.firstNode to (blocks[j].lastNode - b.firstNode + 1)
        val perNode = java.time.Duration.between(b.start, b.end).toMinutes().toDouble() / b.nodeCount
        val step = Math.round(java.time.Duration.between(start, end).toMinutes() / perNode)
            .toInt().coerceAtLeast(1)
        return b.firstNode to step
    }

    /**
     * 块模型 → 节次时间表: 块内均匀插值(块首节 start=块起点, 块末节 end=块终点),
     * 块间空档不产生行。与事件写入顺序无关。
     */
    private fun buildNeuTimetable(blocks: List<NeuBlock>): TreeMap<Int, Pair<LocalTime, LocalTime>> {
        val out = TreeMap<Int, Pair<LocalTime, LocalTime>>()
        for (b in blocks) {
            val startSec = b.start.toSecondOfDay()
            val endSec = b.end.toSecondOfDay()
            val perNodeSec = (endSec - startSec).toDouble() / b.nodeCount
            for (k in 0 until b.nodeCount) {
                val s = LocalTime.ofSecondOfDay(Math.round(startSec + k * perNodeSec))
                    .truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                val e = LocalTime.ofSecondOfDay(Math.round(startSec + (k + 1) * perNodeSec))
                    .truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                out[b.firstNode + k] = s to e
            }
        }
        return out
    }

    /** 从 DTSTART/DTEND 提取节次（按 45min课+5min课间≈50min/节估算；DESCRIPTION 无"第X-Y节"时的兜底） */
    private fun extractIcsTime(block: String): Pair<Int, Int>? {
        val dtstart = extractIcsField(block, "DTSTART") ?: return null
        val dtend = extractIcsField(block, "DTEND") ?: return null
        // 解析 HHmmss
        return try {
            val start = parseIcsTimeOfDay(dtstart.substringAfter("T").take(6))
            val end = parseIcsTimeOfDay(dtend.substringAfter("T").take(6))
            val startMin = start.hour * 60 + start.minute
            val endMin = end.hour * 60 + end.minute
            val duration = endMin - startMin
            // 8:00 = 第 1 节; 节边界按 50min 周期近似(45课+5课间), +10min 防边界抖动
            val startNode = ((startMin - 480 + 10) / 50) + 1
            val step = Math.round(duration / 50.0).toInt().coerceAtLeast(1)
            Pair(startNode.coerceAtLeast(1), step)
        } catch (e: Exception) { null }
    }

    private fun parseIcsTimeOfDay(s: String): java.time.LocalTime =
        java.time.LocalTime.of(s.substring(0, 2).toInt(), s.substring(2, 4).toInt())

    /** 从 DTSTART 或 BYDAY 提取星期几。优先从 DTSTART 推算（最可靠） */
    private fun extractIcsDayOfWeek(block: String): Int? {
        // 1) 优先从 DTSTART 的日期推算星期几
        val dtstart = extractIcsField(block, "DTSTART")
        if (dtstart != null) {
            val dateStr = dtstart.substringBefore("T").take(8)  // yyyyMMdd
            if (dateStr.length == 8) {
                try {
                    val date = java.time.LocalDate.of(
                        dateStr.substring(0, 4).toInt(),
                        dateStr.substring(4, 6).toInt(),
                        dateStr.substring(6, 8).toInt()
                    )
                    val dow = date.dayOfWeek.value  // 1=Mon..7=Sun
                    if (dow in 1..7) return dow
                } catch (_: Exception) {}
            }
        }
        // 2) 退而求其次：找 RRULE.BYDAY
        val rrule = extractIcsField(block, "RRULE") ?: return null
        val match = Regex("BYDAY=([A-Z]{2})").find(rrule) ?: return null
        return when (match.groupValues[1]) {
            "MO" -> 1; "TU" -> 2; "WE" -> 3; "TH" -> 4
            "FR" -> 5; "SA" -> 6; "SU" -> 7
            else -> null
        }
    }

    /**
     * 解析简化的纯文本格式：
     * 一行一课，字段间用制表符或全角逗号分隔。
     *
     * 时间表(2026-08-26): 课前可混排节次时间行 — "时间表 1 08:00 09:35" / "第1节 08:00-09:35",
     * 课表带时间的场景 AI 直接照抄, 导入即拥有真实作息。课程行不含冒号, 无冲突。
     *
     * 防呆(AI 输出不可信, 2026-08-26):
     *  - Markdown 表格行(| a | b |)和 |---| 分隔行先剥管道再解析
     *  - 星号加粗 **高数** → 高数
     *  - 星期列接受 周一/Monday/mon
     *  - 区间反写 16-1 自动排序
     *  - day 越界(0/8)钳到 1..7
     *  - 解析失败的非空行计入 droppedLines, UI 提示用户
     */
    private fun parseSimpleText(text: String, defaultTableId: Long, defaultColor: String): ParseResult {
        val courses = mutableListOf<CourseEntity>()
        val dropped = mutableListOf<String>()
        val nodeTimes = TreeMap<Int, Pair<LocalTime, LocalTime>>()

        // 作息块: <<<SLEEPY-TIME-BEGIN>>>..<<<SLEEPY-TIME-END>>> 优先切出。
        // 块内行全部走作息正则, 不匹配的计入 dropped(不静默丢)。
        // 没有标识时兼容老的裸作息行(混排在课程行前面)。
        val (courseText, timeBlock) = extractTimeBlock(text)
        val timeBlockDropped = mutableListOf<String>()
        for (tl in timeBlock.lines()) {
            if (tl.isBlank()) continue
            val tt = timeTableRegex.find(tl) ?: run { timeBlockDropped += tl.trim().take(40); continue }
            val startNode = tt.groupValues[1].toIntOrNull()
            val endNode = tt.groupValues[2].toIntOrNull() ?: startNode
            val st = runCatching { LocalTime.of(tt.groupValues[3].toInt(), tt.groupValues[4].toInt()) }.getOrNull()
            val et = runCatching { LocalTime.of(tt.groupValues[5].toInt(), tt.groupValues[6].toInt()) }.getOrNull()
            if (startNode != null && endNode != null && endNode >= startNode && st != null && et != null && st.isBefore(et)) {
                for (node in startNode..endNode) nodeTimes[node] = st to et
            } else {
                timeBlockDropped += tl.trim().take(40)
            }
        }

        val lines = courseText.lines().filter { it.isNotBlank() && !it.startsWith("#") }

        for (raw in lines) {
            // 裸作息行兼容: 没写 TIME 标识的输入, "带两个 HH:mm 的行"必是时间表行
            val tt = timeTableRegex.find(raw)
            if (tt != null) {
                val startNode = tt.groupValues[1].toIntOrNull() ?: continue
                val endNode = tt.groupValues[2].toIntOrNull() ?: startNode
                val st = runCatching { LocalTime.of(tt.groupValues[3].toInt(), tt.groupValues[4].toInt()) }.getOrNull()
                val et = runCatching { LocalTime.of(tt.groupValues[5].toInt(), tt.groupValues[6].toInt()) }.getOrNull()
                if (endNode >= startNode && st != null && et != null && st.isBefore(et)) {
                    for (node in startNode..endNode) nodeTimes[node] = st to et
                }
                continue
            }
            // 剥 Markdown: 管道表格行 + 表头分隔行 + 星号加粗 + 反引号
            var line = raw.trim()
            if (Regex("^\\|?[\\s|:-]+\\|?$").matches(line)) continue  // |---|---| 或整行管道
            if (line.startsWith("|") || line.endsWith("|")) {
                line = line.trim('|').replace(Regex("\\s*\\|\\s*"), "\t")
            }
            line = line.replace("**", "").replace("`", "").trim()

            val parts = line
                .split(Regex("\\s+|，"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (parts.size < 6) {
                if (line.isNotEmpty()) dropped += line.take(40)
                continue
            }

            val name = parts[0]
            val teacher = parts[1]
            val room = parts[2]
            // 纯数字 0/8 越界也收(钳到 1..7), 其余走 parseDay(周一/Monday)
            val day = (parts[3].trim().toIntOrNull() ?: parseDay(parts[3]))
                ?.coerceIn(1, 7) ?: run {
                dropped += line.take(40); continue
            }
            // 节次列是 start-end 格式 (e.g. "1-2"), 转为 (startNode, step=end-start+1); 反写自动排序
            val (nodeStart, nodeEnd) = parseRange(parts[4])?.let { sortRange(it) } ?: run {
                dropped += line.take(40); continue
            }
            val step = (nodeEnd - nodeStart + 1).coerceAtLeast(1)
            val (startWeek, endWeek) = parseRange(parts[5])?.let { sortRange(it) } ?: run {
                dropped += line.take(40); continue
            }
            val type = parts.getOrNull(6)?.let { parseType(it) } ?: 3
            // issue#55: 类型之后再跟钟点 → 该行是非标准时间课程, 起止为课程私有。
            // 两种写法都认: "20:50 22:00"(两列) / "20:50-22:00"(一列)。
            // 课程行本身不含冒号(作息行在上方已被 timeTableRegex 截走), 无歧义。
            val extra7 = parts.getOrNull(7) ?: ""
            val extra8 = parts.getOrNull(8) ?: ""
            val ownPair = when {
                extra8.isNotBlank() && parseTimeRange("$extra7-$extra8") != null ->
                    parseTimeRange("$extra7-$extra8")!!
                extra7.contains(':') -> parseTimeRange(extra7)
                else -> null
            }
            val rowOwnTime = ownPair != null
            val ownStart = ownPair?.let { fmtOwnTime(it.first) } ?: ""
            val ownEnd = ownPair?.let { fmtOwnTime(it.second) } ?: ""

            courses += CourseEntity(
                id = 0,
                groupId = "",
                tableId = defaultTableId,
                courseName = name,
                teacher = teacher,
                room = room,
                day = day,
                startNode = nodeStart,
                step = step,
                startWeek = startWeek,
                endWeek = endWeek,
                type = type,
                color = defaultColor,
                ownTime = rowOwnTime,
                startTime = if (rowOwnTime) ownStart else "",
                endTime = if (rowOwnTime) ownEnd else ""
            )
        }

        if (courses.isEmpty()) throw IllegalArgumentException("未能解析任何课程")

        // v7.10.16k: 无损收尾走统一 lossless() — 节次数 = max(作息声明, 课程到达)
        val result = lossless(
            "导入的课表",
            java.time.LocalDate.now(AppClock).toString(),
            courses,
            buildTimeJson(TreeMap(nodeTimes)),
            if (nodeTimes.isEmpty()) 0 else nodeTimes.lastKey()
        )
        return result.copy(droppedLines = dropped + timeBlockDropped, undeclared = undeclaredFields(null, null))
    }

    /** 区间反写(16-1)自动排序为 (1,16) */
    private fun sortRange(p: Pair<Int, Int>): Pair<Int, Int> =
        if (p.first <= p.second) p else p.second to p.first

    /** LocalTime → "HH:mm" (ownTime 列存储统一两位补零) */
    private fun fmtOwnTime(t: java.time.LocalTime): String =
        String.format("%02d:%02d", t.hour, t.minute)

    private fun parseRange(s: String): Pair<Int, Int>? {
        val parts = s.split('-', '~', '至')
        if (parts.size == 1) {
            // 单个数字: e.g. "5" → (5, 5)
            val n = parts[0].trim().toIntOrNull() ?: return null
            return n to n
        }
        if (parts.size != 2) return null
        val start = parts[0].toIntOrNull() ?: return null
        val end = parts[1].toIntOrNull() ?: return null
        return start to end
    }

    /**
     * 解析 CSV 格式课表。
     * 自动识别表头，常见列名（中文/英文）都可以：
     *   课程名 / 课程 / 名称 / course / name
     *   教师 / 老师 / teacher
     *   教室 / 位置 / 地点 / room / position
     *   星期 / 周几 / day
     *   节次（单列 1-2 格式） / 节点 / node / 节 / class
     *   开始节数 + 结束节数（两列）  — 教务处常见导出
     *   周次 / 周数 / weeks / week — 支持多区间 "2-5,7-9,11-14" / 离散周 "11,13,15" / 单周 "5"
     *   类型 / type
     *   备注 / note
     *
     * 多区间的周数会被展开成多条 CourseEntity（同一课程名在不同周上可以是不同教师/教室，
     * 实际是分多行表示的，展开后保持原始行数）
     *
     * 支持带引号的字段（"" 转义 "）
     */
    private fun parseCsv(text: String, defaultTableId: Long, defaultColor: String): ParseResult {
        val rows = parseCsvRows(text)
        if (rows.size < 2) throw IllegalArgumentException("CSV 至少需要表头 + 1 行数据")

        val header = rows[0].map { it.trim().lowercase() }

        // 查找列索引
        fun findCol(vararg keys: String): Int? {
            for (k in keys) {
                val idx = header.indexOfFirst { it.contains(k.lowercase()) }
                if (idx >= 0) return idx
            }
            return null
        }

        val nameIdx = findCol("课程名", "课程", "名称", "course", "name")
            ?: throw IllegalArgumentException("找不到课程名列")
        val teacherIdx = findCol("教师", "老师", "teacher")
        val roomIdx = findCol("教室", "位置", "地点", "room", "position")
        // 时间列(可选): "开始时间"+"结束时间" 成对出现 → 每行收割该节次的真实作息
        // (繁体/日文汉字/西语别名与内置说明文案的表头对齐: 開始時間/hora inicio)
        val timeStartIdx = findCol("开始时间", "上课时间", "開始時間", "start time", "starttime", "hora inicio")
        val timeEndIdx = findCol("结束时间", "下课时间", "結束時間", "end time", "endtime", "hora fin")
        // issue#55: 自定义时间标记列(可选, Sleepy 自家 CSV 才有) — "是/true/yes/1" → 该行 ownTime,
        // 时间列值即课程私有起止而非作息收割源
        // 别名与 6 语说明文案对齐: 简中/繁中/日文汉字/英文 "own time|custom time"
        val ownTimeIdx = findCol(
            "自定义时间", "非标准时间", "自訂時間", "非標準時間", "自定義時間", "own time", "owntime", "custom time"
        )
        val dayIdx = findCol("星期", "周几", "day")
            ?: throw IllegalArgumentException("找不到星期列")
        // 节次列三种兼容模式
        val nodeStartIdx = findCol("开始节数", "开始节次", "起节", "节次起", "start node")
        val nodeEndIdx = findCol("结束节数", "结束节次", "止节", "节次止", "end node")
        val nodeIdx = if (nodeStartIdx == null && nodeEndIdx == null) {
            findCol("节次", "节点", "上课节次", "node", "节", "class")
        } else null
        val weekIdx = findCol("周次", "周数", "weeks", "week")
            ?: throw IllegalArgumentException("找不到周次列")
        val typeIdx = findCol("类型", "type", "周类型")
        val noteIdx = findCol("备注", "note", "remark")

        if (nodeStartIdx == null && nodeEndIdx == null && nodeIdx == null) {
            throw IllegalArgumentException("找不到节次列（需要 '节次' 或 '开始节数'+'结束节数'）")
        }

        val courses = mutableListOf<CourseEntity>()
        val dropped = mutableListOf<String>()
        val nodeTimes = TreeMap<Int, Pair<LocalTime, LocalTime>>()
        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.isEmpty() || row.all { it.isBlank() }) continue

            fun cell(idx: Int?): String = idx?.let { row.getOrNull(it)?.trim() ?: "" } ?: ""

            val name = cell(nameIdx)
            fun drop() { dropped += row.joinToString(",") }
            if (name.isBlank()) { drop(); continue }

            val dayRaw = cell(dayIdx)
            val day = parseDay(dayRaw) ?: run { drop(); null } ?: continue

            // 解析节次 (start, end)
            val (nodeStart, nodeEnd) = if (nodeStartIdx != null && nodeEndIdx != null) {
                val s = cell(nodeStartIdx).toIntOrNull()
                val e = cell(nodeEndIdx).toIntOrNull()
                if (s == null || e == null) { drop(); continue }
                Pair(s, e)
            } else {
                parseRange(cell(nodeIdx)) ?: run { drop(); null } ?: continue
            }
            val step = (nodeEnd - nodeStart + 1).coerceAtLeast(1)

            // 时间列收割: 该行带真实起止钟点 → 记录首末节的边界作息(中间节交给恰好落界的行补)
            // issue#55: ownTime 行的起止是课程私有时间, 不入公共作息收割
            val ownTimeRow = ownTimeIdx != null &&
                cell(ownTimeIdx).let { it == "是" || it.equals("true", true) || it.equals("yes", true) || it == "1" }
            if (!ownTimeRow && timeStartIdx != null && timeEndIdx != null) {
                parseTimeRange(cell(timeStartIdx) + "-" + cell(timeEndIdx))?.let { (st, et) ->
                    nodeTimes[nodeStart] = (nodeTimes[nodeStart]?.first ?: st) to
                        if (nodeEnd == nodeStart) et else (nodeTimes[nodeStart]?.second ?: et)
                    if (nodeEnd != nodeStart) {
                        nodeTimes[nodeEnd] = (nodeTimes[nodeEnd]?.first ?: st) to et
                    }
                }
            }

            // 解析周次——支持多区间 "2-5,7-9,11-14" / 离散 "11,13,15" / 单周 "5" / 区间 "2-16"
            val weekRanges = parseWeekRanges(cell(weekIdx))
            if (weekRanges.isEmpty()) { drop(); continue }

            val teacher = cell(teacherIdx)
            val room = cell(roomIdx)
            val note = cell(noteIdx)
            val type = cell(typeIdx).let { parseType(it) }
            // issue#55: ownTime 行恢复课程私有起止(与导出端 buildCsv 列对齐)
            val ownStartRaw = cell(timeStartIdx)
            val ownEndRaw = cell(timeEndIdx)
            val ownPair = if (ownTimeRow) parseTimeRange("$ownStartRaw-$ownEndRaw") else null
            val rowOwnTime = ownPair != null

            // 每个区间展开为一条 CourseEntity
            for ((startWeek, endWeek) in weekRanges) {
                courses += CourseEntity(
                    id = 0,
                    groupId = "",
                    tableId = defaultTableId,
                    courseName = name,
                    teacher = teacher,
                    room = room,
                    note = note,
                    day = day,
                    startNode = nodeStart,
                    step = step,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    type = type,
                    color = defaultColor,
                    ownTime = rowOwnTime,
                    startTime = ownPair?.let { fmtOwnTime(it.first) } ?: "",
                    endTime = ownPair?.let { fmtOwnTime(it.second) } ?: ""
                )
            }
        }

        if (courses.isEmpty()) throw IllegalArgumentException("未能解析任何课程")

        return lossless(
            "导入的 CSV 课表",
            java.time.LocalDate.now(AppClock).toString(),
            courses,
            buildTimeJson(nodeTimes),
            if (nodeTimes.isEmpty()) 0 else nodeTimes.lastKey()
        ).copy(droppedLines = dropped, undeclared = undeclaredFields(null, null))
    }

    /**
     * 解析周数字段，支持:
     *   "5"              → [(5, 5)]
     *   "2-16"           → [(2, 16)]
     *   "2-5,7-9,11-14"  → [(2, 5), (7, 9), (11, 14)]
     *   "11,13,15,17"    → [(11, 11), (13, 13), (15, 15), (17, 17)]
     *   "2-5,11"         → [(2, 5), (11, 11)]
     */
    private fun parseWeekRanges(s: String): List<Pair<Int, Int>> {
        if (s.isBlank()) return emptyList()
        val result = mutableListOf<Pair<Int, Int>>()
        s.split(',', '，', ';', '；').forEach { part ->
            val t = part.trim()
            if (t.isEmpty()) return@forEach
            val pair = parseRange(t) ?: return@forEach
            result += pair
        }
        return result
    }

    /** 解析 CSV 文本为二维字符串数组，支持引号转义 */
    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var cur = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < n && text[i + 1] == '"' -> { sb.append('"'); i += 2; continue }
                    c == '"' -> { inQuotes = false; i++; continue }
                    else -> { sb.append(c); i++ }
                }
            } else {
                when (c) {
                    '"' -> { inQuotes = true; i++ }
                    ',' -> { cur.add(sb.toString()); sb.setLength(0); i++ }
                    '\n' -> { cur.add(sb.toString()); sb.setLength(0); rows.add(cur); cur = mutableListOf(); i++ }
                    '\r' -> { i++; continue }
                    else -> { sb.append(c); i++ }
                }
            }
        }
        if (sb.isNotEmpty() || cur.isNotEmpty()) {
            cur.add(sb.toString())
            rows.add(cur)
        }
        return rows
    }

    /** 解析 "星期" 列：支持 "周一" "1" "Monday" "mon" */
    private fun parseDay(s: String): Int? {
        val t = s.trim().lowercase()
        if (t.isEmpty()) return null
        // 纯数字
        t.toIntOrNull()?.let { if (it in 1..7) return it }
        // "周一" "星期一" "礼拜一" 及繁体写法
        if (listOf("周", "週", "星期", "礼拜", "禮拜").any { t.contains(it) }) {
            val map = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
            for ((k, v) in map) if (t.contains(k)) return v
        }
        // 英文
        val enMap = mapOf("mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7)
        for ((k, v) in enMap) if (t.startsWith(k)) return v
        return null
    }

    /**
     * 解析 "类型" 列：0=每周 1=单周 2=双周 3=按周次列实际指定的周
     * 空串/未知 → 3（不再回退到 0=每周，避免把"周次=6 单次实验"误标成"每周都上"）
     */
    private fun parseType(s: String): Int {
        val t = s.trim().lowercase()
        if (t.isEmpty()) return 3
        if (t == "0" || t == "每周" || t == "每周都上") return 0
        if (t.contains("单") || t == "1" || t == "odd") return 1
        if (t.contains("双") || t == "2" || t == "even") return 2
        if (t == "3" || t.contains("自定义") || t.contains("按周次")) return 3
        // 未知值（包含负数、4+ 等）按"按周次"处理而非"每周"，保护用户数据
        return 3
    }

    /**
     * 解析 HTML 课表。
     * 处理两种常见格式：
     * 1) WakeUp HTML 导出：含课程名称+老师+教室+节次+周次的 <table>
     * 2) 简单 HTML 表格：<table> 包含 <tr><td>...</td></tr>
     *
     * 策略：抽取所有 <table>，逐行解析，尝试按列匹配。
     */
    private fun parseHtml(text: String, defaultTableId: Long, defaultColor: String): ParseResult {
        // 去掉 HTML 标签得到纯文本，再按 <table> 分段解析
        val tables = extractHtmlTables(text)
        if (tables.isEmpty()) throw IllegalArgumentException("HTML 中未找到表格")

        val courses = mutableListOf<CourseEntity>()
        val dropped = mutableListOf<String>()
        for (rows in tables) {
            if (rows.isEmpty()) continue
            // 尝试按"表头识别"方式解析
            courses += parseHtmlTableRows(rows, defaultTableId, defaultColor, dropped)
        }

        if (courses.isEmpty()) throw IllegalArgumentException("HTML 中未能解析出任何课程")

        return lossless("导入的 HTML 课表", java.time.LocalDate.now(AppClock).toString(), courses, "", 0)
            .copy(droppedLines = dropped, undeclared = undeclaredFields(null, null))
    }

    /** 抽取所有 <table>...</table> 转为 List<List<String>> (按 <td>/<th>) */
    private fun extractHtmlTables(html: String): List<List<List<String>>> {
        val tables = mutableListOf<List<List<String>>>()
        val tableRegex = Regex("(?is)<table[^>]*>(.*?)</table>")
        val trRegex = Regex("(?is)<tr[^>]*>(.*?)</tr>")
        val cellRegex = Regex("(?is)<(td|th)[^>]*>(.*?)</\\1>")
        val tagRegex = Regex("(?is)<[^>]+>")

        for (tMatch in tableRegex.findAll(html)) {
            val tableBody = tMatch.groupValues[1]
            val rows = mutableListOf<List<String>>()
            for (trMatch in trRegex.findAll(tableBody)) {
                val trBody = trMatch.groupValues[1]
                val cells = cellRegex.findAll(trBody).map { cell ->
                    // 解码 HTML 实体
                    tagRegex.replace(cell.groupValues[2], "")
                        .replace("&nbsp;", " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .trim()
                }.toList()
                if (cells.isNotEmpty()) rows.add(cells)
            }
            if (rows.isNotEmpty()) tables.add(rows)
        }
        return tables
    }

    /**
     * 解析一个表格的所有行。
     * 先尝试识别表头行（含 "课程"/"教师"/"星期"/"节次" 等关键字），
     * 找到的话按列解析；找不到就把每行作为非结构化文本走 parseSimpleText 逻辑。
     */
    private fun parseHtmlTableRows(
        rows: List<List<String>>,
        defaultTableId: Long,
        defaultColor: String,
        dropped: MutableList<String>,
    ): List<CourseEntity> {
        // 找表头行
        val headerIdx = rows.indexOfFirst { row ->
            val t = row.joinToString(" ").lowercase()
            t.contains("课程") || t.contains("course") || t.contains("name")
        }
        if (headerIdx < 0) {
            // 退化：按文本行处理
            val text = rows.flatten().joinToString("\n")
            return runCatching { parseSimpleText(text, defaultTableId, defaultColor) }
                .map { dropped += it.droppedLines; it.courses }
                .getOrElse { emptyList() }
        }
        val header = rows[headerIdx].map { it.trim().lowercase() }
        fun findCol(vararg keys: String): Int? {
            for (k in keys) {
                val idx = header.indexOfFirst { it.contains(k.lowercase()) }
                if (idx >= 0) return idx
            }
            return null
        }
        val nameIdx = findCol("课程", "course", "name") ?: return emptyList()
        val teacherIdx = findCol("教师", "老师", "teacher")
        val roomIdx = findCol("教室", "位置", "room", "position", "地点")
        val dayIdx = findCol("星期", "周几", "day")
        val nodeStartIdx = findCol("开始节数", "开始节次", "起节", "节次起", "start node")
        val nodeEndIdx = findCol("结束节数", "结束节次", "止节", "节次止", "end node")
        val nodeIdx = if (nodeStartIdx == null && nodeEndIdx == null) {
            findCol("节次", "节点", "node", "上课节次")
        } else null
        val weekIdx = findCol("周次", "周数", "weeks", "week")
        val typeIdx = findCol("类型", "type")
        val noteIdx = findCol("备注", "note")
        // issue#55: Sleepy 自家 HTML 才有的列 — 自定义时间标记 + 起止时间
        val ownTimeIdx = findCol(
            "自定义时间", "非标准时间", "自訂時間", "非標準時間", "自定義時間", "own time", "owntime", "custom time"
        )
        val timeStartIdx = findCol("开始时间", "上课时间", "開始時間", "start time", "starttime", "hora inicio")
        val timeEndIdx = findCol("结束时间", "下课时间", "結束時間", "end time", "endtime", "hora fin")

        if (nodeStartIdx == null && nodeEndIdx == null && nodeIdx == null) {
            return emptyList()
        }
        if (weekIdx == null) {
            return emptyList()
        }

        val courses = mutableListOf<CourseEntity>()
        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            if (row.isEmpty() || row.all { it.isBlank() }) continue
            fun cell(idx: Int?): String = idx?.let { row.getOrNull(it)?.trim() ?: "" } ?: ""

            val name = cell(nameIdx)
            fun drop() { dropped += row.joinToString(" | ") }
            if (name.isBlank()) { drop(); continue }

            val day = parseDay(cell(dayIdx))
            if (day == null) { drop(); continue }
            // 节点：开始/结束两列 或 单列 range
            val (nodeStart, nodeEnd) = if (nodeStartIdx != null && nodeEndIdx != null) {
                val s = cell(nodeStartIdx).toIntOrNull()
                val e = cell(nodeEndIdx).toIntOrNull()
                if (s == null || e == null) { drop(); continue }
                Pair(s, e)
            } else {
                parseRange(cell(nodeIdx)) ?: run { drop(); null } ?: continue
            }
            val step = (nodeEnd - nodeStart + 1).coerceAtLeast(1)
            val weekRanges = parseWeekRanges(cell(weekIdx))
            if (weekRanges.isEmpty()) { drop(); continue }
            val type = parseType(cell(typeIdx))

            val teacher = cell(teacherIdx)
            val room = cell(roomIdx)
            val note = cell(noteIdx)
            // issue#55: ownTime 行恢复课程私有起止(钟点归一两位补零, 与 sleepy-v1 同规)
            val ownStartRaw = cell(timeStartIdx)
            val ownEndRaw = cell(timeEndIdx)
            val ownPair = if (ownTimeIdx != null &&
                cell(ownTimeIdx).let { it == "是" || it.equals("true", true) || it.equals("yes", true) || it == "1" }) {
                parseTimeRange("$ownStartRaw-$ownEndRaw")
            } else null
            val rowOwnTime = ownPair != null
            for ((startWeek, endWeek) in weekRanges) {
                courses += CourseEntity(
                    id = 0,
                    groupId = "",
                    tableId = defaultTableId,
                    courseName = name,
                    teacher = teacher,
                    room = room,
                    note = note,
                    day = day,
                    startNode = nodeStart,
                    step = step,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    type = type,
                    color = defaultColor,
                    ownTime = rowOwnTime,
                    startTime = ownPair?.let { fmtOwnTime(it.first) } ?: "",
                    endTime = ownPair?.let { fmtOwnTime(it.second) } ?: ""
                )
            }
        }
        return courses
    }


    private fun kotlinx.serialization.json.JsonPrimitive.intOrZero(): Int =
        content.toIntOrNull() ?: 0

    private fun kotlinx.serialization.json.JsonPrimitive.longOrZero(): Long =
        content.toLongOrNull() ?: 0L

    data class ParseResult(
        val tableName: String,
        val startDate: String,
        val courses: List<CourseEntity>,
        /** ICS 事件里收割出的节次时间表 JSON; 非ICS/收割不到 → 空串(用默认) */
        val timeJson: String = "",
        /** timeJson 覆盖的最大节次; 无 → 0 */
        val nodesPerDay: Int = 0,
        /** 防呆: 输入里非空但没解析成功的行(前 40 字符), UI 拿去提示用户 "这几行没进去" */
        val droppedLines: List<String> = emptyList(),
        /** 表级提示(T行钳制/节点抬升/chk不符/n=不符/二次表头); 行级问题走 droppedLines (sleepy-v1 §7.3) */
        val warnings: List<String> = emptyList(),
        /** sleepy-v1: 总周数由解析端声明(修 P2 "maxWeek 写不读"); 0 = 旧路径未声明 */
        val maxWeek: Int = 0,
        /** sleepy-v1: groupId 已由解析端权威生成, 落库必须绕过 assignGroupIds (§3.4 契约一) */
        val groupIdsAuthoritative: Boolean = false,
        /**
         * issue#40 §6: sleepy-v1 P 区块解析出的独立时间节次表。
         * null = 旧格式/未携带 — 导入流程须为每张课表各建一张(不误共享)。
         */
        val periodTable: ParsedPeriodTable? = null,
        val importSourceJson: String = "",
        /** Optional source-provided date-aware timetable combination. */
        val comboScheduleJson: String = "",
        val jwSchoolSourceJson: String = "",
        /** 输入没写、由解析端填了占位值的字段; 新建课表照用占位值, 覆盖已有课表时沿用原值 */
        val undeclared: Set<TableField> = emptySet(),
    )

    enum class TableField { NAME, START_DATE, MAX_WEEK }

    private fun undeclaredFields(name: String?, startDate: String?): Set<TableField> = buildSet {
        if (name.isNullOrBlank()) add(TableField.NAME)
        if (startDate.isNullOrBlank()) add(TableField.START_DATE)
    }

    /** P 区块解析产物: sourceId = 导出时的 period_tables.id(恢复共享关系的键) */
    data class ParsedPeriodTable(
        val sourceId: Long,
        val name: String,
        val nodesPerDay: Int,
        val timeJson: String
    )
}
