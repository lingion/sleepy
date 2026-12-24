package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.BreakOption
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.DurationOption
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.ui.component.TimeSlot
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Collections
import java.util.TreeMap

/** 作息字符串就是版本键；编辑后自然失效。限制条数和键长度，避免导入数据撑大常驻内存。 */
private class ParsedTimetableCache<T : Any> {
    private val entries = object : LinkedHashMap<String, T>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>): Boolean = size > 16
    }

    fun getOrParse(json: String, parse: (String) -> T): T {
        synchronized(entries) { entries[json]?.let { return it } }
        val parsed = parse(json)
        if (json.length > 32_768) return parsed
        return synchronized(entries) { entries.getOrPut(json) { parsed } }
    }
}

/**
 * 时间表 (timeJson) 解析与查询工具。
 *
 * TimeTableEntity.timeJson 格式:
 *   [{"node":1,"start":"08:00","end":"08:45"}, {"node":2,...}, ...]
 *
 * UI 渲染时用 [timeSlotsFor] 把 JSON 转为每节独立的 TimeSlot；
 * 与 WakeUp 默认 12 节制对应，若用户改 nodesPerDay，会按节点列表拆段。
 */
object TimeTableUtils {

    private val nodeCache = ParsedTimetableCache<List<NodeTime>>()
    private val rowCache = ParsedTimetableCache<List<TimeSlotRow>>()
    private val slotCache = ParsedTimetableCache<List<TimeSlot>>()
    private val validationCache = ParsedTimetableCache<PeriodValidationResult>()
    private val displayCache = ParsedTimetableCache<String>()

    /**
     * 默认节次时间表（12 节 / 45-50 分钟）。
     *
     * 这是 timeJson 的**唯一权威默认值**；
     * TimeTableEntity 默认构造、TimeTableUtils 解析、UI 渲染都从这里走。
     */
    val DEFAULT_TIME_JSON: String = """[
            {"node":1,"start":"08:00","end":"08:45"},
            {"node":2,"start":"08:55","end":"09:40"},
            {"node":3,"start":"10:00","end":"10:45"},
            {"node":4,"start":"10:55","end":"11:40"},
            {"node":5,"start":"14:00","end":"14:45"},
            {"node":6,"start":"14:55","end":"15:40"},
            {"node":7,"start":"16:00","end":"16:45"},
            {"node":8,"start":"16:55","end":"17:40"},
            {"node":9,"start":"19:00","end":"19:45"},
            {"node":10,"start":"19:55","end":"20:40"},
            {"node":11,"start":"20:50","end":"21:35"},
            {"node":12,"start":"21:45","end":"22:30"}
        ]"""

    internal data class NodeTime(val node: Int, val start: LocalTime, val end: LocalTime)

    private val minuteClock = Regex("(?:[01]\\d|2[0-3]):[0-5]\\d")

    /** Shared minute-only clock contract for validation and persisted schedule readers. */
    private fun parsePeriodClock(raw: String): LocalTime? {
        val value = raw.trim()
        if (!minuteClock.matches(value)) return null
        return runCatching { LocalTime.parse(value) }.getOrNull()
    }

    /** 解析 timeJson -> 按 node 排序的 list。
     *  兼容无 "node" 键的旧格式([{start,end},...]) — 节点号按数组序号补(1 起)。
     *  issue#40 预览读旧格式 timeJson(如迁移生成的 period_tables 行)时不再整体解析失败。 */
    internal fun parseNodes(timeJson: String): List<NodeTime> =
        nodeCache.getOrParse(timeJson) { Collections.unmodifiableList(parseNodesUncached(it)) }

    private fun parseNodesUncached(timeJson: String): List<NodeTime> = try {
        val arr = JSONArray(timeJson)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            NodeTime(
                node = if (!o.has("node")) i + 1 else o.opt("node")?.toString()?.toIntOrNull() ?: error("Invalid period identity"),
                start = parsePeriodClock(o.getString("start")) ?: error("Invalid period start"),
                end = parsePeriodClock(o.getString("end")) ?: error("Invalid period end")
            )
        }.sortedBy { it.node }.takeIf { nodes -> nodes.map { it.node }.distinct().size == nodes.size } ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * 把节点时间表转为每节独立的 TimeSlot。
     * 每个节点变成一行：第1节, 第2节, ...
     */
    fun timeSlotsFor(timeJson: String): List<TimeSlot> =
        slotCache.getOrParse(timeJson) { Collections.unmodifiableList(timeSlotsForUncached(it)) }

    private fun timeSlotsForUncached(timeJson: String): List<TimeSlot> {
        val nodes = parseNodes(timeJson)
        if (nodes.isEmpty()) return emptyList()

        return nodes.map { n ->
            TimeSlot(
                label = "${n.node}",
                start = n.start,
                end = n.end,
                displayStart = formatTime(n.start),
                displayEnd = formatTime(n.end),
                nodeStart = n.node,
                nodeEnd = n.node
            )
        }
    }

    /** 课程的开始节-结束节对应的"开始时间-结束时间"。
     *  直接用节点的 start/end 拼接，不依赖外层 TimeSlot。
     *  找不到节点则返回 null。
     */
    fun courseTimeString(courseStartNode: Int, courseStep: Int, timeJson: String, ownTime: Boolean = false, startTime: String = "", endTime: String = ""): String? {
        val parts = courseTimeParts(courseStartNode, courseStep, timeJson, ownTime, startTime, endTime)
        return parts?.let { "${it.first}-${it.second}" }
    }

    /** 课程的 (开始时间, 结束时间)，用于需要分行渲染的场景。
     *  逻辑同 [courseTimeString]，但返回拆分后的两部分，避免外层再 split。 */
    fun courseTimeParts(courseStartNode: Int, courseStep: Int, timeJson: String, ownTime: Boolean = false, startTime: String = "", endTime: String = ""): Pair<String, String>? {
        if (ownTime && startTime.isNotBlank() && endTime.isNotBlank()) {
            return Pair(startTime, endTime)
        }
        val nodes = parseNodes(timeJson)
        if (nodes.isEmpty()) return null
        val endNode = courseStartNode + courseStep - 1
        val first = nodes.find { it.node == courseStartNode } ?: return null
        val last = nodes.find { it.node == endNode } ?: return null
        return Pair(formatTime(first.start), formatTime(last.end))
    }

    private fun formatTime(t: LocalTime): String =
        "${t.hour / 10}${t.hour % 10}:${t.minute / 10}${t.minute % 10}"

    /**
     * 根据课程的 startTime/endTime 反算等效的 (startNode, step)。
     * 用于把 ownTime=true 的课映射到节次网格上。
     *
     * 规则：
     * - startNode = 时间表中 start ≤ courseStart 的最大节点（向下取）
     * - endNode   = 从 startNode 起沿节点序连续延伸的最后一节 — 课程在节次空隙内
     *   结束时停在空隙前的那一节, 绝不跨过空隙吸附到下一节 (用户 2026-09-09:
     *   12:30 结束跨午间空隙被吸进 14:00 节 = 报障本体; 旧行为 "end ≥ courseEnd
     *   的最小节点" 会跨空隙撑大 step, 已否决)
     * - step      = endNode - startNode + 1
     * - 若 StartTime 早于第一节，用第1节；endTime 晚于最后一节，用最后一节
     * 返回 null 表示无法映射（时间格式错误或时间表为空）。
     */
    fun timeToNode(startTime: String, endTime: String, timeJson: String): Pair<Int, Int>? {
        val nodes = parseNodes(timeJson)
        if (nodes.isEmpty()) return null
        val st = runCatching { LocalTime.parse(startTime) }.getOrNull() ?: return null
        val et = runCatching { LocalTime.parse(endTime) }.getOrNull() ?: return null

        val startIdx = nodes.indexOfLast { it.start <= st }
        val sIdx = if (startIdx >= 0) startIdx else 0
        var endIdx = sIdx
        var i = sIdx + 1
        while (i < nodes.size && nodes[i].start < et) {
            endIdx = i
            i++
        }

        val startNode = nodes[sIdx].node
        val endNode = nodes[endIdx].node
        if (endNode < startNode) return null
        return Pair(startNode, endNode - startNode + 1)
    }

    // ------------------------------------------------------------------
    // issue#23 §5 渲染: 非常规时间胶囊按真实分钟在网格内按比例定位
    // ------------------------------------------------------------------

    /**
     * 把课程起止时间映射到「槽位行坐标」: 1.0 = 一整行, 小数部分 = 该槽位内按时间的比例。
     * 返回 (startFrac, endFrac); 时间不可解析 / 结束≤开始 / 映射退化返回 null,
     * 调用方应退回整格吸附(timeToNode)。
     *
     * 规则:
     * - 时间落在某槽位 [start, end] 内 → 行下标 + 槽内比例
     * - 落在两槽位空隙 → 归属下一行顶端
     * - 早于首槽位 → 0.0; 晚于末槽位 → 槽位总数(网格底边)
     */
    fun timeToFractionalRows(startTime: String, endTime: String, slots: List<TimeSlot>): Pair<Float, Float>? {
        if (slots.isEmpty()) return null
        val st = runCatching { LocalTime.parse(startTime) }.getOrNull() ?: return null
        val et = runCatching { LocalTime.parse(endTime) }.getOrNull() ?: return null
        if (et <= st) return null
        fun pos(t: LocalTime): Float = when {
            t <= slots.first().start -> 0f
            t >= slots.last().end -> slots.size.toFloat()
            else -> {
                val i = slots.indexOfFirst { t >= it.start && t <= it.end }
                if (i >= 0) {
                    val dur = ChronoUnit.MINUTES.between(slots[i].start, slots[i].end).coerceAtLeast(1)
                    i + ChronoUnit.MINUTES.between(slots[i].start, t).toFloat() / dur
                } else {
                    // 空隙: 全部归属下一行顶端
                    slots.indexOfFirst { it.start > t }.toFloat()
                }
            }
        }
        val startFrac = pos(st)
        val endFrac = pos(et)
        if (endFrac <= startFrac) return null
        return startFrac to endFrac
    }

    /** 便捷重载: 直接传 timeJson 字符串。 */
    fun timeToFractionalRows(startTime: String, endTime: String, timeJson: String): Pair<Float, Float>? =
        timeToFractionalRows(startTime, endTime, timeSlotsFor(timeJson))

    // ------------------------------------------------------------------
    // 用户反馈 2026-09-09: 非常规课跨节次空隙的渲染期占位节次合成
    // ------------------------------------------------------------------

    /** 占位行权重可见下限 — 低于它渲染层减 gap/padding 后内容高度 ≤ 0, 时间文字隐形。
     *  0.36 行 ≈ 56dp × 0.36 = 20dp, 扣 gap 4dp + cell padding 4dp 后剩 ~12dp, 容一行 micro 文字。 */
    const val PLACEHOLDER_MIN_WEIGHT = 0.36f

    /**
     * 用户反馈 2026-09-16: 占位节次**文字适配检测**(纯几何函数, 与 rowHeight/scale 联动)。
     * 行内容区高 = rowHeightDp * rowWeight − gapDp; 放不下 requiredTextHeightDp
     * (= 时间文字行高 11dp + 上下 padding 8dp) → 该占位行渲染为灰块(不显示文字),
     * 点击可展开到正好显示完文字。
     */
    fun placeholderTextFits(rowWeight: Float, rowHeightDp: Float, gapDp: Float, requiredTextHeightDp: Float): Boolean =
        rowHeightDp * rowWeight - gapDp >= requiredTextHeightDp

    /**
     * 占位行展开权重 = 正好显示完时间文字((text+gap)/rowHeight)。
     * 展开只增不减(与原权重无关, 调用方保证 max), 且恒 < 1 不占满整行。
     */
    fun placeholderExpandedWeight(rowHeightDp: Float, gapDp: Float, requiredTextHeightDp: Float): Float =
        ((requiredTextHeightDp + gapDp) / rowHeightDp).coerceAtMost(0.99f)

    /**
     * 渲染期槽位方案 — 标准槽位 + 按当前课程集合合成的**占位节次**(渲染期产物,
     * 绝不写回 timeJson; 与用户手建边缘节点 insertEdgeNode 机制严格无关)。
     *
     * @param slotWeights 每行渲染权重 = 该行分钟数 / 左邻标准行分钟数(首行对右邻取基准),
     *   全 null = 全部标准行(等高)。占位行只有真实分钟占比(如 5/45 ≈ 0.111), 渲染层
     *   按 y = rowH * 加权前缀和 定位 — 用户反馈 2026-09-09: 整行占位把时间轴拉歪,
     *   课头视觉位置明显低于真实时刻。
     */
    data class RenderSlotPlan(val slots: List<TimeSlot>, val slotWeights: List<Float>? = null)

    /**
     * 为当前可见课程合成渲染槽位表(纯函数):
     *   1. 非常规课(ownTime)的结束时间**终止在**某节次空隙内(课尾溢出进空隙、
     *      且不再延伸到下一节)时, 该空隙里合成一个占位节次, 范围 = 各溢出课
     *      与空隙交集的贪心并包: 起点 = 各课交叠起点的最小值, 终点 = 各课溢出
     *      终点的最大值(谁长听谁的);
     *   2. 课同时占据空隙两侧节点(连续跨节)时不合成 — 该空隙是常规连堂间隙,
     *      比例渲染按真实分钟表达, 合占位行只会切碎连堂卡;
     *   3. 无溢出 → 槽位表与 timeSlotsFor(timeJson) 完全一致。
     *
     * 占位节次在时间轴上低调呈现: 只显示时间不显示节号(TimeSlot.label 为空串,
     * 渲染层按 isPlaceholder 分支)。渲染期合成物, 绝不写回 timeJson —
     * 与用户手建边缘节点(insertEdgeNode)机制严格无关。
     */
    fun buildRenderSlotPlan(courses: List<com.lingion.sleepy.data.entity.CourseEntity>, timeJson: String): RenderSlotPlan =
        buildRenderSlotPlan(courses, timeJson, timeSlotsFor(timeJson))

    /**
     * Same render-plan construction, but with a caller-selected base slot list.
     * The cards view uses this to apply viewport policies (such as hiding empty
     * evening slots) before synthesising irregular-time placeholder rows.
     */
    fun buildRenderSlotPlan(
        courses: List<com.lingion.sleepy.data.entity.CourseEntity>,
        timeJson: String,
        baseSlots: List<TimeSlot>
    ): RenderSlotPlan {
        val base = baseSlots
        if (base.isEmpty()) return RenderSlotPlan(base)

        // 每个空隙 = (左节 end, 右节 start)。课的结束时间终止在空隙内 =
        // 课 end ∈ (左节 end, 右节 start] — 无论课从空隙前延伸过来还是整段落在
        // 空隙里, 都需要占位行承载(整段空隙课按比例渲染在占位行内)。
        data class Gap(val leftEnd: LocalTime, val rightStart: LocalTime)

        val gaps = (0 until base.size - 1).map { i ->
            Gap(base[i].end, base[i + 1].start)
        }
        // 空隙下标 → (占位起点, 占位终点)
        val placeholderByGap = HashMap<Int, Pair<LocalTime, LocalTime>>()
        for (c in courses) {
            if (!c.ownTime) continue
            val st = runCatching { LocalTime.parse(c.startTime) }.getOrNull() ?: continue
            val et = runCatching { LocalTime.parse(c.endTime) }.getOrNull() ?: continue
            if (et <= st) continue
            for ((gi, g) in gaps.withIndex()) {
                if (et > g.leftEnd && et <= g.rightStart) {
                    val lo = g.leftEnd
                    val cur = placeholderByGap[gi]
                    placeholderByGap[gi] = if (cur == null) lo to et
                    else minOf(cur.first, lo) to maxOf(cur.second, et)
                }
            }
        }
        if (placeholderByGap.isEmpty()) return RenderSlotPlan(base)

        val out = mutableListOf<TimeSlot>()
        val weights = mutableListOf<Float>()
        fun minutes(a: LocalTime, b: LocalTime): Long = ChronoUnit.MINUTES.between(a, b).coerceAtLeast(1)
        for ((i, slot) in base.withIndex()) {
            out.add(slot)
            weights.add(1f)
            placeholderByGap[i]?.let { (lo, hi) ->
                out.add(
                    TimeSlot(
                        label = "",
                        start = lo,
                        end = hi,
                        displayStart = formatTime(lo),
                        displayEnd = formatTime(hi),
                        nodeStart = slot.nodeEnd,
                        nodeEnd = slot.nodeEnd
                    )
                )
                // 占位行权重 = 自身分钟数 / 左邻标准行分钟数 (时间轴按分钟加权, 不占满整行)。
                // 用户报障 2026-09-10: 5 分钟占位 ≈ 0.111 行, 56dp×0.111−gapH−padding ≤ 0,
                // 时间文字挤没 = 时间轴上隐形。下限 = 够渲染一行 micro 时间文字(0.36 行),
                // 行高与 y 前缀和同源, 抬下限后时间轴仍自洽(只是该段略高于真实分钟比例)。
                weights.add(
                    (minutes(lo, hi).toFloat() / minutes(slot.start, slot.end).toFloat())
                        .coerceAtLeast(PLACEHOLDER_MIN_WEIGHT)
                )
            }
        }
        return RenderSlotPlan(out, weights)
    }

    /** 便捷: 拿 TimeTableEntity 直接出 slots */
    fun timeSlotsFor(table: TimeTableEntity?): List<TimeSlot> =
        if (table == null) emptyList() else timeSlotsFor(table.timeJson)

    // ------------------------------------------------------------------
    // 编辑用的 row 数据模型 + JSON 互转
    // 共享给 EditTableScreen + ImportScreen.ImportConfirmDialog
    // ------------------------------------------------------------------

    /**
     * 节次编辑用的行模型：node=节次编号, start/end="HH:mm"。
     * 节点编号在删除时会重新 1..N 连续编号。
     */
    data class TimeSlotRow(
        val node: Int,
        val start: String,
        val end: String,
        /** Non-null only for nodes created by the manual-course edge controls. */
        val edgeClass: EdgeClass? = null,
        /** Editor-only lifecycle; persisted schedule JSON contains clocks and edge identity only. */
        val pendingManualInsertion: Boolean = start.isBlank() || end.isBlank()
    )

    /**
     * Infer an automatic schedule configuration from manually edited standard rows.
     * Edge rows are deliberately ignored; callers can retain them in manual mode.
     */
    fun inferSmartPeriodConfig(
        rows: List<TimeSlotRow>,
        previous: SmartPeriodConfig? = null
    ): SmartPeriodConfig? {
        val standard = rows.filter { it.edgeClass == null }.sortedBy { it.node }
        if (standard.isEmpty() || standard.first().node != 1 ||
            standard.map { it.node } != (1..standard.size).toList()
        ) return null

        data class ParsedRow(val row: TimeSlotRow, val start: LocalTime, val end: LocalTime, val duration: Int)
        val parsed = standard.map { row ->
            val start = runCatching { LocalTime.parse(row.start.trim()) }.getOrNull() ?: return null
            val end = runCatching { LocalTime.parse(row.end.trim()) }.getOrNull() ?: return null
            if (end <= start) return null
            ParsedRow(row, start, end, ChronoUnit.MINUTES.between(start, end).toInt())
        }
        for (i in 1 until parsed.size) {
            if (parsed[i].start < parsed[i - 1].end) return null
        }

        fun <T> mode(values: List<T>): T = values
            .groupingBy { it }.eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<T, Int>> { it.value }
                .thenBy { values.indexOf(it.key) })
            .first().key

        val primaryMinutes = mode(parsed.map { it.duration })
        val durationMinutes = parsed.map { it.duration }.distinct().filter { it != primaryMinutes }
        val previousDurationByMinutes = previous?.durations.orEmpty().associateBy { it.minutes }
        val durations = durationMinutes.map { minutes ->
            previousDurationByMinutes[minutes] ?: DurationOption(
                minutes = minutes,
                isLong = minutes > primaryMinutes
            )
        }
        val durationIndex = durations.withIndex().associate { it.value.minutes to it.index }
        val periodAssignments = parsed.map { row -> durationIndex[row.duration] }

        val transitionMinutes = (1 until parsed.size).map { i ->
            ChronoUnit.MINUTES.between(parsed[i - 1].end, parsed[i].start).toInt()
        }
        val breakMinutes = transitionMinutes.filter { it > 0 }.distinct()
        val previousBreakByMinutes = previous?.breaks.orEmpty().associateBy { it.minutes }
        val breaks = breakMinutes.map { minutes ->
            previousBreakByMinutes[minutes] ?: BreakOption(
                minutes = minutes,
                isLong = minutes > (breakMinutes.minOrNull() ?: minutes)
            )
        }
        val breakIndex = breaks.withIndex().associate { it.value.minutes to it.index }
        val transitionAssignments = transitionMinutes.map { breakIndex[it] }

        return SmartPeriodConfig(
            startTime = parsed.first().start.toString().substring(0, 5),
            periodMinutes = primaryMinutes,
            totalPeriods = parsed.size,
            breaks = breaks,
            transitionAssignments = transitionAssignments,
            durations = durations,
            periodAssignments = periodAssignments
        )
    }

    /** timeJson -> 编辑 rows (按数组顺序) */
    fun parseTimeSlotRows(timeJson: String): List<TimeSlotRow> =
        rowCache.getOrParse(timeJson) { Collections.unmodifiableList(parseTimeSlotRowsUncached(it)) }

    private fun parseTimeSlotRowsUncached(timeJson: String): List<TimeSlotRow> = try {
        val arr = JSONArray(timeJson)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TimeSlotRow(
                node = o.optInt("node", i + 1),
                start = o.optString("start", smartStartDefault(i + 1)),
                end = o.optString("end", smartEndDefault(i + 1)),
                edgeClass = parseEdgeClass(o.optString("edge", ""))
            )
        }
    } catch (_: Exception) {
        (1..12).map { node -> TimeSlotRow(node, smartStartDefault(node), smartEndDefault(node)) }
    }

    /** rows -> timeJson */
    fun buildTimeJsonFromRows(rows: List<TimeSlotRow>): String {
        val arr = JSONArray()
        rows.forEach { row ->
            val obj = JSONObject()
            obj.put("node", row.node)
            obj.put("start", row.start.trim())
            obj.put("end", row.end.trim())
            if (row.edgeClass != null) {
                obj.put("edge", row.edgeClass.name.lowercase())
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseEdgeClass(s: String): EdgeClass? = when (s.lowercase()) {
        "before" -> EdgeClass.Before
        "after" -> EdgeClass.After
        else -> null
    }

    /**
     * 删除某 node 后重排标准节次为 1..N，保留 Before 身份并顺延 After 节次。
     */
    fun removeAndRenumber(rows: List<TimeSlotRow>, node: Int): List<TimeSlotRow> =
        renumberManualRows(rows.filter { it.node != node })

    /**
     * 追加导入扩展 timeJson — 把 incomingJson 中 node > currentMaxNode 的节次复制进来,
     * 时间从 incoming 拿, node 重新连续编号避免冲突。
     * 用于"追加课程时, 课表自动延伸到新最大节次"场景。
     */
    fun extendTimeJsonWith(currentJson: String, incomingJson: String): String {
        val currentRows = parseTimeSlotRows(currentJson)
        val incomingRows = parseTimeSlotRows(incomingJson)
        val currentMaxNode = currentRows.maxOfOrNull { it.node } ?: 0
        val newRows = incomingRows.filter { it.node > currentMaxNode }
        if (newRows.isEmpty()) return currentJson
        // node 重新连续编号(避免原 incoming 跳号, 保持 1..N 连续)
        val merged = currentRows + newRows.mapIndexed { idx, r -> r.copy(node = currentMaxNode + idx + 1) }
        return buildTimeJsonFromRows(merged)
    }

    /**
     * v7.10.16k 无损合并 — "哪个大用哪个"(用户 2026-09-03):
     * 双方作息逐节合并, 结果 = max(两边节次数, requiredNodeCount), 任何一方不得把另一方压小。
     * 同一节次: 导入源非空时间优先(空串视为没声明), 否则原表。
     * 缺失节次优先用逐节默认时间；有冲突或超出默认表时按前节顺延，且不得撞上后续源时间。
     * 缺省时间仅供导入确认页编辑，当天排不下时留空，不回绕或重叠。
     * 保证课程到达 13 节时课表就是 13 节 — 源数据识别到多少节, 结果就多少节。
     */
    fun mergeMostComplete(currentJson: String, incomingJson: String, requiredNodeCount: Int = 0): String {
        // 空串 = 没声明 — 不能进 parseTimeSlotRows(它会 catch 出 12 行 smart 伪声明,
        // 反过来把有真实作息的一方当"缺省"盖掉)
        val currentRows = currentJson.takeIf { it.isNotBlank() }?.let { parseTimeSlotRows(it) } ?: emptyList()
        val incomingRows = incomingJson.takeIf { it.isNotBlank() }?.let { parseTimeSlotRows(it) } ?: emptyList()
        val cur = currentRows.associateBy { it.node }
        val inc = incomingRows.associateBy { it.node }
        val declared = maxOf(
            currentRows.maxOfOrNull { it.node } ?: 0,
            incomingRows.maxOfOrNull { it.node } ?: 0
        )
        if (declared == 0 && requiredNodeCount <= 0) return DEFAULT_TIME_JSON
        val count = maxOf(declared, requiredNodeCount).coerceAtLeast(1)
        val defaultRows = parseTimeSlotRows(DEFAULT_TIME_JSON).associateBy { it.node }
        val sourceStarts = TreeMap<Int, LocalTime>()
        (cur.keys + inc.keys).forEach { node ->
            val raw = inc[node]?.start?.takeIf { it.isNotBlank() } ?: cur[node]?.start.orEmpty()
            parsePeriodClock(raw)?.let { sourceStarts[node] = it }
        }
        val rows = mutableListOf<TimeSlotRow>()
        // 课前时段(节号 <=0)不在 1..count 内, 原样带过来, 否则导入确认页会丢掉它们
        (cur.keys + inc.keys).filter { it < 1 }.sorted().forEach { node ->
            val row = inc[node]?.takeIf { it.start.isNotBlank() && it.end.isNotBlank() }
                ?: cur[node] ?: inc.getValue(node)
            rows += TimeSlotRow(node, row.start, row.end, row.edgeClass)
        }
        for (node in 1..count) {
            val i = inc[node]
            val c = cur[node]
            val start = i?.start?.takeIf { it.isNotBlank() } ?: c?.start?.takeIf { it.isNotBlank() }
            val end = i?.end?.takeIf { it.isNotBlank() } ?: c?.end?.takeIf { it.isNotBlank() }
            val previous = rows.lastOrNull { it.node >= 1 }
            val nextStart = sourceStarts.higherEntry(node)?.value
            val fallback = importedDefault(node, previous, defaultRows[node], nextStart)
            val candidate = TimeSlotRow(
                node = node,
                start = start ?: fallback.start,
                end = end ?: fallback.end,
                edgeClass = i?.edgeClass ?: c?.edgeClass
            )
            // Preserve explicit source clocks, including errors for the confirmation validator.
            // A generated field must not turn a partial source row into an impossible interval.
            rows += if ((start != null && end != null) || fitsImportedGap(candidate, previous, nextStart)) {
                candidate
            } else TimeSlotRow(node, start.orEmpty(), end.orEmpty(), candidate.edgeClass)
        }
        return buildTimeJsonFromRows(rows)
    }

    private fun importedDefault(
        node: Int, previous: TimeSlotRow?, standard: TimeSlotRow?, nextStart: LocalTime?
    ): TimeSlotRow {
        val blank = TimeSlotRow(node, "", "")
        if (standard != null && fitsImportedGap(standard, previous, nextStart)) return standard
        val previousEnd = previous?.end?.let(::parsePeriodClock) ?: return blank
        val startMinute = previousEnd.toSecondOfDay() / 60 + 10
        val endMinute = startMinute + 45
        if (endMinute >= 24 * 60) return blank
        val generated = TimeSlotRow(
            node,
            LocalTime.ofSecondOfDay(startMinute * 60L).toString(),
            LocalTime.ofSecondOfDay(endMinute * 60L).toString()
        )
        return generated.takeIf { fitsImportedGap(it, previous, nextStart) } ?: blank
    }

    private fun fitsImportedGap(row: TimeSlotRow, previous: TimeSlotRow?, nextStart: LocalTime?): Boolean {
        val start = parsePeriodClock(row.start) ?: return false
        val end = parsePeriodClock(row.end) ?: return false
        if (end <= start || (nextStart != null && end > nextStart)) return false
        if (previous == null) return true
        val previousEnd = parsePeriodClock(previous.end) ?: return false
        return start >= previousEnd
    }

    /**
     * issue#28 P3: 作息表变更后的课程节次自适应。
     *
     * 节次编号只是旧表绝对时间窗的载体: 取课程首节在旧表的 start 与末节在旧表的
     * end, 在新表上找与之重叠的节点区间 — 首节 = 第一个 end 晚于课程起点的节,
     * 末节 = 最后一个 start 早于课程终点的节。旧表缺行(课程锚的节次不存在)或
     * 新表无任何重叠 → 返回原值(孤儿课保持原节次, 不猜不丢)。
     */
    fun remapCourseNodes(
        startNode: Int,
        step: Int,
        oldTimeJson: String,
        newTimeJson: String
    ): Pair<Int, Int> {
        if (startNode < 1 || step < 1) return startNode to step
        val oldRows = parseTimeSlotRows(oldTimeJson).sortedBy { it.node }
        val newRows = parseTimeSlotRows(newTimeJson).sortedBy { it.node }
        val oldStart = oldRows.firstOrNull { it.node == startNode }?.start.orEmpty()
        val oldEnd = oldRows.firstOrNull { it.node == startNode + step - 1 }?.end.orEmpty()
        if (oldStart.isBlank() || oldEnd.isBlank()) return startNode to step
        val firstIdx = newRows.indexOfFirst { it.end > oldStart }
        if (firstIdx < 0) return startNode to step
        val lastIdx = newRows.indexOfLast { it.start < oldEnd }
        if (lastIdx < firstIdx) return startNode to step
        val firstNode = newRows[firstIdx].node
        val lastNode = newRows[lastIdx].node
        return firstNode to (lastNode - firstNode + 1).coerceAtLeast(1)
    }

    /**
     * 追加标准节次，时间留空让用户填；后置边缘节次随标准上界顺延。
     */
    fun appendEmptyRow(rows: List<TimeSlotRow>): List<TimeSlotRow> {
        val nextNode = rows.count { it.edgeClass == null } + 1
        val numbered = renumberManualRows(rows + TimeSlotRow(nextNode, "", ""))
        // The user starts editing the empty card at the visual tail, even when edge rows exist.
        val added = numbered.single { it.edgeClass == null && it.node == nextNode }
        return numbered.filterNot { it === added } + added
    }

    private fun renumberManualRows(rows: List<TimeSlotRow>): List<TimeSlotRow> {
        val standard = rows.filter { it.edgeClass == null }.mapIndexed { index, row -> row.copy(node = index + 1) }
        val before = rows.filter { it.edgeClass == EdgeClass.Before }.sortedBy { it.node }
        val after = rows.filter { it.edgeClass == EdgeClass.After }.sortedBy { it.node }
            .mapIndexed { index, row -> row.copy(node = standard.size + index + 1) }
        // An unfinished card stays where the user is filling it, after established
        // cards and edges, even when another blank is appended or completed first.
        val (established, unfinished) = standard.partition { !it.pendingManualInsertion }
        return before + established + after + unfinished
    }

    private fun completeManualStart(row: TimeSlotRow): LocalTime? {
        val first = parsePeriodClock(row.start) ?: return null
        val last = parsePeriodClock(row.end) ?: return null
        return first.takeIf { last > first }
    }

    /**
     * A newly completed manual card joins the clock order as soon as both clocks are valid.
     * Partial or reversed input stays in place so setting the first clock cannot move the
     * card under the user's second picker. Editing an already complete card keeps its node.
     * Standard identities remain 1..N; After edges follow that range and retain their metadata.
     * Persistence uses each editor's existing course-remapping / shared-table policy.
     */
    fun updateManualRowTime(
        rows: List<TimeSlotRow>,
        node: Int,
        start: String? = null,
        end: String? = null
    ): List<TimeSlotRow> {
        val previous = rows.firstOrNull { it.node == node } ?: return rows
        val updated = previous.copy(start = start ?: previous.start, end = end ?: previous.end)
        val completedStart = if (previous.edgeClass == null && previous.pendingManualInsertion) {
            completeManualStart(updated)
        } else null
        val completed = if (completedStart != null) updated.copy(pendingManualInsertion = false) else updated
        val edited = rows.map { if (it.node == node) completed else it }
        if (completedStart == null) return edited

        val (established, unfinished) = edited.filter { it.edgeClass == null && it.node != node }
            .partition { !it.pendingManualInsertion }
        // Insert only the newly completed card. Another established card may currently
        // have invalid clocks, and equal starts keep existing cards ahead of the new one.
        val insertionIndex = established.indexOfFirst {
            parsePeriodClock(it.start)?.let { start -> start > completedStart } == true
        }.takeIf { it >= 0 } ?: established.size
        val ordered = established.toMutableList().apply { add(insertionIndex, completed) } + unfinished
        return renumberManualRows(edited.filter { it.edgeClass != null } + ordered)
    }

    /**
     * 节次行重排 — 拖拽排序的唯一变换出口。
     *
     * 不变量(必须保持, 否则存盘即丢排序): 返回值第 i 行的 node == i+1。
     * 下游 remapCourseNodes / updateTableRemappingCourses 全部 sortedBy { it.node }
     * 定位节次, JSON 又原样写 node — 只挪列表不重编号的话, 重新 parse+sort 后
     * 顺序回到老样子, 拖了等于没拖。
     */
    fun reorderTimeSlotRows(rows: List<TimeSlotRow>, fromIndex: Int, toIndex: Int): List<TimeSlotRow> {
        if (fromIndex !in rows.indices || toIndex !in rows.indices || fromIndex == toIndex) return rows
        val moved = rows.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        return moved.mapIndexed { i, row -> row.copy(node = i + 1) }
    }

    sealed class PeriodValidationResult {
        object Valid : PeriodValidationResult()
        data class Empty(val message: String = "节次列表不能为空") : PeriodValidationResult()
        data class InvalidFormat(val node: Int, val rawStart: String, val rawEnd: String) : PeriodValidationResult()
        data class EndBeforeStart(val node: Int, val start: String, val end: String) : PeriodValidationResult()
        object InvalidData : PeriodValidationResult()
        data class DuplicateNode(val node: Int) : PeriodValidationResult()
        data class Overlap(val prevNode: Int, val prevEnd: String, val nextNode: Int, val nextStart: String) : PeriodValidationResult()

        fun errorMessage(context: android.content.Context? = null): String {
            return when (this) {
                is Valid -> ""
                is Empty -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_empty) else message
                is InvalidFormat -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_invalid_format, node)
                    else "第 ${node} 节时间格式不正确，需为 HH:mm"
                is EndBeforeStart -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_end_before_start, node, start, end)
                    else "第 ${node} 节结束时间需晚于开始时间（当前为 $start–$end）"
                is InvalidData -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_invalid_data)
                    else "作息表数据不完整或无法解析，请检查节次编号和起止时间"
                is DuplicateNode -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_duplicate_node, node)
                    else "节次编号 $node 重复，请先修正作息表"
                is Overlap -> if (context != null) context.getString(com.lingion.sleepy.R.string.period_validation_overlap, prevNode, prevEnd, nextNode, nextStart)
                    else "第 ${prevNode} 节与第 ${nextNode} 节时间冲突：第 ${prevNode} 节于 $prevEnd 结束，晚于第 ${nextNode} 节开始时间 $nextStart"
            }
        }
    }

    /** Validate identity, minute clocks and chronological order without guessing teaching hours. */
    fun validatePeriodRows(rows: List<TimeSlotRow>): PeriodValidationResult {
        if (rows.isEmpty()) return PeriodValidationResult.Empty()
        val seenNodes = HashSet<Int>()
        val parsedRows = ArrayList<Triple<TimeSlotRow, LocalTime, LocalTime>>(rows.size)
        for (row in rows) {
            if (!seenNodes.add(row.node)) return PeriodValidationResult.DuplicateNode(row.node)
            val start = parsePeriodClock(row.start)
            val end = parsePeriodClock(row.end)
            if (start == null || end == null) {
                return PeriodValidationResult.InvalidFormat(row.node, row.start, row.end)
            }
            if (end <= start) return PeriodValidationResult.EndBeforeStart(row.node, row.start, row.end)
            parsedRows.add(Triple(row, start, end))
        }
        val sorted = parsedRows.sortedBy { it.first.node }
        for (i in 0 until sorted.size - 1) {
            val previous = sorted[i]
            val next = sorted[i + 1]
            if (next.second < previous.third) {
                return PeriodValidationResult.Overlap(previous.first.node, previous.first.end, next.first.node, next.first.start)
            }
        }
        return PeriodValidationResult.Valid
    }

    /** Persisted data is validated without the editor parser's invented missing-field defaults. */
    fun validateTimeJson(timeJson: String): PeriodValidationResult =
        validationCache.getOrParse(timeJson, ::validateTimeJsonUncached)

    private fun validateTimeJsonUncached(timeJson: String): PeriodValidationResult {
        if (timeJson.isBlank()) return PeriodValidationResult.Empty()
        val array = runCatching { JSONArray(timeJson) }.getOrNull() ?: return PeriodValidationResult.InvalidData
        val rows = ArrayList<TimeSlotRow>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: return PeriodValidationResult.InvalidData
            val node = if (!item.has("node")) index + 1
                else item.opt("node")?.toString()?.toIntOrNull() ?: return PeriodValidationResult.InvalidData
            val start = item.opt("start") as? String ?: return PeriodValidationResult.InvalidData
            val end = item.opt("end") as? String ?: return PeriodValidationResult.InvalidData
            rows.add(TimeSlotRow(node, start, end))
        }
        return validatePeriodRows(rows)
    }

    fun isPeriodTableValid(timeJson: String): Boolean =
        validateTimeJson(timeJson) is PeriodValidationResult.Valid

    /**
     * Format-only display normalization. Real clocks, identities and metadata never change.
     * Invalid values remain diagnosable; callers retain courses and omit unavailable clock labels.
     * This function never repairs overlaps, guesses AM/PM, invents durations or writes storage.
     */
    fun sanitizeTimeJsonForDisplay(timeJson: String): String =
        displayCache.getOrParse(timeJson, ::sanitizeTimeJsonForDisplayUncached)

    private fun sanitizeTimeJsonForDisplayUncached(timeJson: String): String {
        val array = runCatching { JSONArray(timeJson) }.getOrNull() ?: return timeJson
        var changed = false
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            for (key in listOf("start", "end")) {
                val raw = item.opt(key) as? String ?: continue
                if (parsePeriodClock(raw) != null && raw != raw.trim()) {
                    item.put(key, raw.trim())
                    changed = true
                }
            }
        }
        return if (changed) array.toString() else timeJson
    }

    /**
     * 检测指定行的节次时间是否与已有其它行发生冲突（供单个节次编辑时实时标红/警告）
     */
    fun findConflictForSlot(rows: List<TimeSlotRow>, targetNode: Int): PeriodValidationResult? {
        val target = rows.find { it.node == targetNode } ?: return null
        if (target.start.isBlank() && target.end.isBlank()) return null
        if (rows.count { it.node == targetNode } > 1) return PeriodValidationResult.DuplicateNode(targetNode)
        val start = parsePeriodClock(target.start)
        val end = parsePeriodClock(target.end)
        if (start == null || end == null) {
            return PeriodValidationResult.InvalidFormat(target.node, target.start, target.end)
        }
        if (end <= start) {
            return PeriodValidationResult.EndBeforeStart(target.node, target.start, target.end)
        }
        val others = rows.filter { it.node != targetNode && it.start.isNotBlank() && it.end.isNotBlank() }
        val prev = others.filter { it.node < targetNode }.maxByOrNull { it.node }
        if (prev != null) {
            val pEnd = parsePeriodClock(prev.end)
            if (pEnd != null && start < pEnd) {
                return PeriodValidationResult.Overlap(prev.node, prev.end, target.node, target.start)
            }
        }
        val next = others.filter { it.node > targetNode }.minByOrNull { it.node }
        if (next != null) {
            val nStart = parsePeriodClock(next.start)
            if (nStart != null && nStart < end) {
                return PeriodValidationResult.Overlap(target.node, target.end, next.node, next.start)
            }
        }
        return null
    }

    fun isTimeSlotOrderValid(rows: List<TimeSlotRow>): Boolean {
        if (rows.map { it.node }.distinct().size != rows.size) return false
        var previousEnd: LocalTime? = null
        rows.forEach { row ->
            if (row.start.isBlank() && row.end.isBlank()) return@forEach
            val start = parsePeriodClock(row.start) ?: return false
            val end = parsePeriodClock(row.end) ?: return false
            if (start >= end || (previousEnd != null && start < previousEnd)) return false
            previousEnd = end
        }
        return true
    }

    /**
     * 拖拽落点是否合法。两层防呆:
     *  1) 时间序 — 填了起止的行按 start 非降序; 空白行豁免(所以新建未填的节能拖到任意位);
     *  2) 多节次课连续性 — 跨 step 节的课不能因为节次被打乱而被拆散。
     *
     * 显式排列表而非复用 reorderTimeSlotRows 的输出: 后者已按新位序重编号,
     * 拿它自映射会得到恒等置换, 连续性校验静默变成永真。课程的 startNode 说的是
     * **旧** node 号, 必须经"旧 node → 新 node"的置换后再判连续。
     */
    fun canReorderTimeSlot(rows: List<TimeSlotRow>, fromIndex: Int, toIndex: Int, courses: List<CourseEntity> = emptyList()): Boolean {
        if (fromIndex !in rows.indices || toIndex !in rows.indices) return false
        if (!isTimeSlotOrderValid(reorderTimeSlotRows(rows, fromIndex, toIndex))) return false
        if (fromIndex == toIndex) return true
        val permutation = (rows.indices).toList().let { order ->
            order.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
        // permutation[旧索引] = 新索引; 旧 node = 旧索引+1 → 新 node = 新索引+1
        // map key 用 1-based node 号, 跟 CourseEntity.startNode 同一坐标系
        val oldNodeToNewNode = rows.indices.associate { (it + 1) to (permutation[it] + 1) }
        return courses.none { course ->
            if (course.ownTime || course.step <= 1) return@none false
            val mapped = (course.startNode until (course.startNode + course.step)).mapNotNull { oldNodeToNewNode[it] }
            val minMapped = mapped.minOrNull()
            val maxMapped = mapped.maxOrNull()
            mapped.size == course.step && minMapped != null && maxMapped != null &&
                mapped.toSet() != (minMapped..maxMapped).toSet()
        }
    }

    /**
     * 确认导入时真正生效的节次行(v1.0.56 T6 绑表/自动建表语义落地)：
     *
     * 用户在确认对话框选了「作息表」Tab → bindId 即绑定的作息表 id：
     *  - bindId > 0 (绑了既有表) → 该表的 timeJson 解析出的 rows 是真源, 手动 rows 仅供参考;
     *  - bindId == -1 (本次导入自动建表, 合成项) → 用手动 rows, 落库即建;
     *  - bindId == null (未绑 / 用本表内置) → 用手动 rows。
     *
     * 历史上只把 bindId 记下, 校验/落库却无条件走手动 rows, 教务协议没回节次时间时
     * 手动 rows 全是空 → 误报「第 X 节时间不能为空」(用户反馈 2026-09-20,
     * P大一上 13 节作息分享导入复现)。此函数是确认流的**唯一真源**,
     * 校验和落库 timeJson 都从这里拿。
     */
    fun effectiveRowsForConfirm(
        manualRows: List<TimeSlotRow>,
        bindId: Long?,
        tables: List<Pair<Long, String>>
    ): List<TimeSlotRow> {
        val id = bindId ?: return manualRows
        if (id <= 0) return manualRows
        val json = tables.firstOrNull { it.first == id }?.second ?: return manualRows
        return parseTimeSlotRows(json)
    }

    /** First unavailable node used by a period-based course; actual-time courses need no bell slot. */
    fun firstMissingCourseNode(courses: List<CourseEntity>, rows: List<TimeSlotRow>): Long? {
        val nodes = rows.map { it.node.toLong() }.distinct().sorted()
        for (course in courses) {
            if (course.ownTime || course.isIrregularTime || course.step <= 0) continue
            var expected = course.startNode.toLong()
            val last = expected + course.step - 1L
            // Walk declared nodes, not the course range: malformed huge spans stay bounded.
            for (node in nodes) {
                if (node < expected) continue
                if (node > expected) break
                expected++
                if (expected > last) break
            }
            if (expected <= last) return expected
        }
        return null
    }

    // ------------------------------------------------------------------
    // 课表外节次 (issue #23 / 用户 2026-09-06 手动课程"非常规"开关)
    //
    // 标准节次 = 1..maxContiguousFromOne(timeJson) 的连续节点;
    // 前置边缘节次 = node < 1 (用户加第 0 节 / 第 -1 节 / ...);
    // 后置边缘节次 = node > maxContiguousFromOne (用户加第 N+1 节 / 第 N+2 节 / ...)。
    //
    // 这些节点是 timeJson 的**真实结构**, 不是 UI 标签: 删除某边缘节点上最后
    // 一门课时, timeJson 必须回收该节点(用户明示: 课程表恢复到之前的状态)。
    // ------------------------------------------------------------------

    /** 边缘节次的方向: 前置 (< 1) / 后置 (> maxContiguous) */
    enum class EdgeClass { Before, After }

    /**
     * timeJson 中 1..N 的最大连续 N — 标准节次的上界。
     * 节点的 `edgeClass=Before/After` 永远**不是**标准节点; 标准节点的 edgeClass 必须为 null。
     * 默认 12 节制返回 12; 全删 / 异常返回 0。
     */
    private fun maxContiguousFromOne(rows: List<TimeSlotRow>): Int {
        val standardNodes = rows.filter { it.edgeClass == null }.map { it.node }.toHashSet()
        if (1 !in standardNodes) return 0
        var n = 1
        while ((n + 1) in standardNodes) n++
        return n
    }

    /**
     * 在 timeJson 中新增一个边缘节次节点:
     *   - Before: 无前置时 = 0, 否则 = (现有前置最小值) - 1
     *   - After:  无后置时 = maxContiguousFromOne + 1, 否则 = (现有后置最大值) + 1
     *
     * 新节点带 `edge=<direction>` 元数据, 与标准节点严格区分 — 后续 [maxContiguousFromOne]
     * / [edgeNodesOf] 都靠此字段判断归属。
     */
    fun insertEdgeNode(timeJson: String, edgeClass: EdgeClass, start: String, end: String): String {
        val rows = parseTimeSlotRows(timeJson)
        val newNode = when (edgeClass) {
            EdgeClass.Before -> {
                val existingBefore = rows.filter { it.edgeClass == EdgeClass.Before }
                if (existingBefore.isEmpty()) 0 else (existingBefore.minOf { it.node }) - 1
            }
            EdgeClass.After -> {
                val maxStd = maxContiguousFromOne(rows)
                val existingAfter = rows.filter { it.edgeClass == EdgeClass.After }
                if (existingAfter.isEmpty()) maxStd + 1 else (existingAfter.maxOf { it.node }) + 1
            }
        }
        return buildTimeJsonFromRows(rows + TimeSlotRow(newNode, start, end, edgeClass))
    }

    /**
     * 删除某边缘节次节点 — 仅当 (a) 节点确实是边缘 (edgeClass != null)
     * 且 (b) 当前没有任何课程使用它 (usedNodes 不含 edgeNode) 时, 才从 timeJson 移除。
     * 上述任一条件不满足, 原样返回 (用户删课 → 仍有其他课引用 → 不能回收)。
     */
    fun removeEdgeNodeIfUnused(timeJson: String, edgeNode: Int, usedNodes: Set<Int>): String {
        val rows = parseTimeSlotRows(timeJson)
        val target = rows.firstOrNull { it.node == edgeNode } ?: return timeJson
        if (target.edgeClass == null) return timeJson          // 标准节点不回收
        if (edgeNode in usedNodes) return timeJson             // 还有课程引用
        return buildTimeJsonFromRows(rows.filter { it.node != edgeNode })
    }

    /**
     * 扫描全部边缘节次节点, 逐个回收未被引用的 — 从 before + after 两个方向.
     * 被引用的判定: 某门课的 startNode..startNode+step-1 区间包含该节点号.
     * 标准节点(1..N) 绝不回收(removeEdgeNodeIfUnused 内部有 edgeClass!=null 硬闸).
     * 未接线历史清理: 删课/删组后应把本函数的结果回写课表 timeJson, 否则节点残留在表里.
     */
    fun reclaimUnusedEdgeNodes(timeJson: String, usedNodes: Set<Int>): String {
        var json = timeJson
        edgeNodesOf(json, EdgeClass.Before).forEach { n ->
            json = removeEdgeNodeIfUnused(json, n, usedNodes)
        }
        edgeNodesOf(json, EdgeClass.After).forEach { n ->
            json = removeEdgeNodeIfUnused(json, n, usedNodes)
        }
        return json
    }

    /**
     * 列出某方向的边缘节次节点号, 按节点号排序:
     *   - Before: 降序 (0, -1, -2, ...) — 最近插入的在前, 与用户加节习惯一致
     *   - After:  升序 (13, 14, 15, ...) — 最近插入的在前
     */
    fun edgeNodesOf(timeJson: String, edgeClass: EdgeClass): List<Int> {
        val nodes = parseTimeSlotRows(timeJson)
            .filter { it.edgeClass == edgeClass }
            .map { it.node }
        return when (edgeClass) {
            EdgeClass.Before -> nodes.sortedDescending()
            EdgeClass.After -> nodes.sorted()
        }
    }

    // ------------------------------------------------------------------
    // issue#23 §2.2 候选集合 + §2.1 槽位默认时间编辑 + §3.3 effective 解析
    // ------------------------------------------------------------------

    /**
     * issue#23 §3.3 逐卡 effective 时间解析 — validateCourseDraft / buildCourseEntity /
     * blockRangeMinutes 共用契约, 四处解析必须一致:
     *   1. isIrregularTime=true → 课程自带覆盖起止直接生效 (不受槽位默认时间窗口约束, §2.3)
     *   2. startNode 为边缘槽位 (edgeClass != null) → 槽位默认时间
     *   3. 否则 → 标准 1..N 节次时间 (startNode..startNode+step-1)
     * 无法解析 (时间无效 / 节次不存在) → null, 由调用方校验报错, 不静默给值。
     */
    fun effectiveCourseTime(
        isIrregularTime: Boolean,
        startTime: String,
        endTime: String,
        startNode: Int,
        step: Int,
        timeJson: String
    ): Pair<String, String>? {
        if (isIrregularTime) {
            val s = parseFlexibleLocalTime(startTime) ?: return null
            val e = parseFlexibleLocalTime(endTime) ?: return null
            return s.toString() to e.toString()
        }
        if (step <= 0) return null
        val endNode = startNode.toLong() + step.toLong() - 1L
        if (endNode !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) return null
        val nodes = parseNodes(timeJson)
        val first = nodes.firstOrNull { it.node == startNode } ?: return null
        val last = nodes.firstOrNull { it.node == endNode.toInt() } ?: return null
        return formatTime(first.start) to formatTime(last.end)
    }

    private fun parseFlexibleLocalTime(raw: String): LocalTime? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        if (parts.size < 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        val second = parts.getOrNull(2)?.toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return LocalTime.of(hour, minute, second)
    }

    /** 标准 1..N 连续节次上界 (edge 行不参与) — 逐卡重构后标准卡片只允许 1..maxStd */
    fun maxStandardNode(timeJson: String): Int = maxContiguousFromOne(parseTimeSlotRows(timeJson))


    /** 候选节次: exists=true = 复用已有槽位(带默认时间); exists=false = 新建(时间待用户填) */
    data class EdgeCandidate(
        val node: Int,
        val start: String,
        val end: String,
        val exists: Boolean
    ) {
        /** 候选归属: Before 组节点 <= 0, After 组节点 > 0 (edgeCandidates 构造保证) */
        val edgeClass: EdgeClass
            get() = if (node <= 0) EdgeClass.Before else EdgeClass.After
    }

    /**
     * 候选节次集合 (§2.2): Before 组升序(-2,-1,0...) + After 组升序(N+1,N+2...)。
     * 每组 = 该方向全部已有边缘槽位 + 紧贴边界的一个「新建」候选;
     * 无任何槽位时新建候选 = 0 / maxContiguous+1。禁止跳号。
     */
    fun edgeCandidates(timeJson: String): List<EdgeCandidate> {
        val rows = parseTimeSlotRows(timeJson)
        val beforeSlots = rows.filter { it.edgeClass == EdgeClass.Before }.sortedBy { it.node }
        val afterSlots = rows.filter { it.edgeClass == EdgeClass.After }.sortedBy { it.node }
        val maxStd = maxContiguousFromOne(rows)
        val newBefore = (beforeSlots.minOfOrNull { it.node } ?: 1) - 1
        val newAfter = (afterSlots.maxOfOrNull { it.node } ?: maxStd) + 1
        val beforeGroup = listOf(EdgeCandidate(newBefore, "", "", false)) +
            beforeSlots.map { EdgeCandidate(it.node, it.start, it.end, true) }
        val afterGroup = afterSlots.map { EdgeCandidate(it.node, it.start, it.end, true) } +
            EdgeCandidate(newAfter, "", "", false)
        return beforeGroup + afterGroup
    }

    /**
     * 修改某边缘槽位的默认时间 — 仅 edgeClass != null 的行可改;
     * 节点不存在或为标准行时原样返回入参 (调用方无需预检)。
     */
    fun updateEdgeNodeTimes(timeJson: String, node: Int, start: String, end: String): String {
        val rows = parseTimeSlotRows(timeJson)
        val target = rows.firstOrNull { it.node == node } ?: return timeJson
        if (target.edgeClass == null) return timeJson
        return buildTimeJsonFromRows(
            rows.map { if (it.node == node) it.copy(start = start, end = end) else it }
        )
    }

    // ------------------------------------------------------------------
    // issue#40 §5.2/§5.3 保存前预览(纯函数) — 新旧两份 timeJson 对同一批节次
    // 编号解析出 旧时间→新时间; 课程行零改动(§9.1 节次绑定不重算);
    // 自定义时间(ownTime)课程不参与解释(§2-7), 既不算变化也不算无变化。
    // ------------------------------------------------------------------

    /** 预览里单门课程的时间变化行 */
    data class CourseTimeChange(
        val courseId: Long,
        val courseName: String,
        val startNode: Int,
        val step: Int,
        /** 旧表解释的 "HH:mm-HH:mm"; 旧表缺该节次行 = null(无法解释) */
        val oldTime: String?,
        /** 新表解释的 "HH:mm-HH:mm"; 新表缺该节次行 = null */
        val newTime: String?,
        /** 2026-09-16: 逐节对比 — 真正变化了的节次列表(空 = 首尾对变了但节次没变, 理论不出现) */
        val changedNodes: List<Int> = emptyList()
    )

    /** 预览结果: 有时间变化的课程 + 无变化课程数(供"共 N 门, M 门受影响"文案) */
    data class PeriodTablePreview(
        val changedCourses: List<CourseTimeChange>,
        val unchangedCount: Int
    )

    /**
     * 对一批课程, 用 oldTimeJson/newTimeJson 各自解释节次编号(§5.2:
     * "按新旧两份 timeJson 对同一批节次编号解析"), 产出逐课时间变化。
     *
     * 2026-09-16 逐节对比修复: 旧实现只比 (首节.start, 末节.end) 一对 — 连堂课
     * (如 1-2 节)改了第 1 节结束时间(早八持续时长)时, 首尾对不变 → 误判"不变",
     * 用户实测 41 门早八全报 0 变化。现在逐节次 (start,end) 对比, 任一节变了即变。
     *
     * 纯函数 — 不触库不写库; 取消保存时丢弃结果即可, 数据库零改动。
     */
    fun previewPeriodTableChange(
        oldTimeJson: String,
        newTimeJson: String,
        courses: List<com.lingion.sleepy.data.entity.CourseEntity>
    ): PeriodTablePreview {
        val changed = mutableListOf<CourseTimeChange>()
        var unchanged = 0
        val oldNodes = parseNodes(oldTimeJson)
        val newNodes = parseNodes(newTimeJson)
        fun nodeTime(nodes: List<NodeTime>, n: Int): Pair<String, String>? =
            nodes.find { it.node == n }?.let { Pair(formatTime(it.start), formatTime(it.end)) }
        for (c in courses) {
            if (c.ownTime || c.isIrregularTime) continue  // 自定义时间: 起止照旧, 不参与解释
            val endNode = c.startNode + c.step - 1
            val changedNodes = (c.startNode..endNode).mapNotNull { n ->
                val o = nodeTime(oldNodes, n)
                val w = nodeTime(newNodes, n)
                if (o != w) n else null
            }
            val oldParts = courseTimeParts(c.startNode, c.step, oldTimeJson)
            val newParts = courseTimeParts(c.startNode, c.step, newTimeJson)
            if (changedNodes.isEmpty()) {
                unchanged++
            } else {
                changed.add(
                    CourseTimeChange(
                        courseId = c.id,
                        courseName = c.courseName,
                        startNode = c.startNode,
                        step = c.step,
                        oldTime = oldParts?.let { "${it.first}-${it.second}" },
                        newTime = newParts?.let { "${it.first}-${it.second}" },
                        changedNodes = changedNodes
                    )
                )
            }
        }
        return PeriodTablePreview(changed, unchanged)
    }

    private fun smartStartDefault(node: Int): String = when {
        node <= 2 -> "08:00"
        node <= 4 -> "10:00"
        node <= 6 -> "14:00"
        node <= 8 -> "16:00"
        node <= 10 -> "19:00"
        else -> "20:50"
    }

    private fun smartEndDefault(node: Int): String = when {
        node <= 2 -> "09:40"
        node <= 4 -> "11:40"
        node <= 6 -> "15:40"
        node <= 8 -> "17:40"
        node <= 10 -> "20:40"
        else -> "22:30"
    }

    // ========== v1.0.56 全局唯一名(课表∪作息表全域, T2) ==========

    /**
     * 名称是否已被占用 — 课表与作息表全域互斥(用户 2026-09-16: 整个系统不能有任何相同名称)。
     * exclude*Id + *NamesById 用于编辑场景排除自己(自己占自己的名字不算撞);
     * 其余场景(新建/复制/导入确认)传名单即可。
     * 纯函数 — DAO 全名列表由调用方查好传入, 本函数零库访问。
     */
    fun isTableNameTaken(
        name: String,
        courseTableNames: List<String>,
        periodTableNames: List<String>,
        excludeCourseTableId: Long? = null,
        courseTableNamesById: Map<Long, String> = emptyMap(),
        excludePeriodTableId: Long? = null,
        periodTableNamesById: Map<Long, String> = emptyMap()
    ): Boolean {
        if (name.isBlank()) return false
        val courseHit = if (excludeCourseTableId != null) {
            // 名单本身无 id, 用 byId 映射剔除"自己那一份"后判撞: 总出现次数 > 自己出现次数
            courseTableNames.count { it == name } >
                (if (courseTableNamesById[excludeCourseTableId] == name) 1 else 0)
        } else courseTableNames.contains(name)
        val periodHit = if (excludePeriodTableId != null) {
            periodTableNames.count { it == name } >
                (if (periodTableNamesById[excludePeriodTableId] == name) 1 else 0)
        } else periodTableNames.contains(name)
        return courseHit || periodHit
    }

    /**
     * 撞名自动顺延: 原名 → 原名2 → 原名3…(导入自动建表/复制预填用)。
     * 兼容历史 "名字(2)" 形态, 顺延跳过 plain 与 paren 两种占用。
     * 空名回退 defaultName 参与顺延(与 uniqueImportedTableName 语义一致)。
     */
    fun suggestUniqueName(
        base: String,
        courseTableNames: List<String>,
        periodTableNames: List<String>,
        defaultName: String = ""
    ): String {
        val effective = base.ifBlank { defaultName }
        if (!isTableNameTaken(effective, courseTableNames, periodTableNames)) return effective
        var index = 2
        while (isTableNameTaken("$effective$index", courseTableNames, periodTableNames) ||
            isTableNameTaken("$effective($index)", courseTableNames, periodTableNames)
        ) index++
        return "$effective$index"
    }
}
