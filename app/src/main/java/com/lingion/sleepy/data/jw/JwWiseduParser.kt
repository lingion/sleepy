package com.lingion.sleepy.data.jw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 金智 Wisedu jwapp 教务平台课表 JSON 解析器。
 *
 * 适配学校：哈尔滨工程大学 (jwgl.hrbeu.edu.cn) 及其他金智微应用平台。
 * 与其它 [JwParser] 子类不同：source 不是 HTML，而是课表 API 的 JSON 响应
 * （在 WebView 内通过 fetch 拿到，见 JwWebViewLoginScreen 的 wisedu 分支）。
 *
 * 数据来源：POST /jwapp/sys/wdkb/modules/xskcb/xskcb.do  (body: XNXQDM=学年学期)
 * 返回结构：{"code":"0","datas":{"xskcb":{"rows":[{...}]}}}
 *
 * 字段映射（教务 → JwCourse）：
 *   KCM   课程名      → name
 *   SKJS  上课教师    → teacher
 *   JASMC 教室名称    → room
 *   SKXQ  星期(1=周一..7=周日) → day
 *   KSJC  开始节次    → startNode
 *   JSJC  结束节次    → endNode
 *   SKZC  周次 bitmap → startWeek/endWeek/type（SKZC 第 i 位(0-indexed)='1' 表示第 (i+1) 周上课）
 *
 * 某一周换了教师时 xskcb.do 仍写原教师，实际教师在网页课表的 getMyTimetables.do 里逐周逐节给出；
 * 抓取脚本把它放进 datas.timetables（JXBID 教学班、ZC 周次、XQ 星期、JC 节次、JSM 教师），这里按周替换教师。
 *
 * 一门课多时段 = 多行（按行展开）；不连续周次 = 拆成多个连续段，每段一个 JwCourse。
 * 整体等差 step=2 的周次（如 11,13,15,17）压缩成单周/双周（type=1/2）。
 *
 * open for WHUT: 武汉理工同属金智 jwapp 但走 kcbcxby 微应用 (cxxskcb 路径) 且
 * 节次 DM 需映射 — 子类 [JwWhutParser] 注入 rows 路径别名与节次映射。
 */
open class JwWiseduParser(source: String) : JwParser(source) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** rows 所在路径 datas.<module>.rows; 子类可注入别名 (WHUT = xskcb + cxxskcb)。 */
    protected open val moduleNames: List<String> = listOf("xskcb")

    /** 节次 DM → 物理节次; 默认直通 (HEU DM 即物理节次)。 */
    protected open fun mapSection(dm: Int): Int = dm

    override fun generateCourseList(): List<JwCourse> {
        val root = runCatching { json.parseToJsonElement(source) as? JsonObject }.getOrNull() ?: return emptyList()
        val rows = (root["datas"] as? JsonObject)
            ?.let { datas ->
                moduleNames.firstNotNullOfOrNull { datas[it] as? JsonObject }
            }
            ?.get("rows") as? JsonArray
            ?: return emptyList()

        val weeklyTeachers = weeklyTeachers(root)
        val result = mutableListOf<JwCourse>()
        for (el in rows) {
            val o = el as? JsonObject ?: continue
            fun str(k: String): String = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            fun int(k: String): Int? = str(k).toIntOrNull()

            val name = str("KCM")
            if (name.isBlank()) continue
            val teacher = str("SKJS")
            val room = str("JASMC")
            val day = int("SKXQ") ?: continue
            val startNode = int("KSJC")?.let { mapSection(it) } ?: continue
            val endNode = if ("JSJC" in o) int("JSJC")?.let { mapSection(it) } ?: continue else startNode
            if (day !in 1..7 || startNode !in 1..EXPLICIT_SCHEDULE_RESOURCE_BOUND || endNode !in startNode..EXPLICIT_SCHEDULE_RESOURCE_BOUND) continue
            val skzc = str("SKZC")

            // 逐周教师用教务原始节次编号，与 KSJC、JSJC 相同，不经过 mapSection。
            val clazz = str("JXBID")
            val nodes = int("KSJC")!!..(int("JSJC") ?: int("KSJC")!!)
            val weeksByTeacher = skzc.indices.filter { skzc[it] == '1' }.groupBy { week ->
                nodes.map { weeklyTeachers[TeacherCell(clazz, week + 1, day, it)] }.distinct().singleOrNull() ?: teacher
            }
            for ((weekTeacher, weeks) in weeksByTeacher) {
                val bitmap = String(CharArray(skzc.length) { if (it in weeks) '1' else '0' })
                for ((sw, ew, type) in weekRuns(bitmap)) {
                    result += JwCourse(
                        name = name,
                        room = room,
                        teacher = weekTeacher,
                        day = day,
                        startNode = startNode,
                        endNode = endNode,
                        startWeek = sw,
                        endWeek = ew,
                        type = type
                    )
                }
            }
        }
        return result
    }

    private data class TeacherCell(val clazz: String, val week: Int, val day: Int, val node: Int)

    /** 每个教学班每周每节的教师；同一格出现两个不同教师时无从判断，不收录。 */
    private fun weeklyTeachers(root: JsonObject): Map<TeacherCell, String> {
        val cells = (root["datas"] as? JsonObject)?.get("timetables") as? JsonArray ?: return emptyMap()
        return cells.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            fun str(k: String): String = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val clazz = str("JXBID").ifEmpty { return@mapNotNull null }
            val teacher = str("JSM").ifEmpty { return@mapNotNull null }
            TeacherCell(
                clazz,
                str("ZC").toIntOrNull() ?: return@mapNotNull null,
                str("XQ").toIntOrNull() ?: return@mapNotNull null,
                str("JC").toIntOrNull() ?: return@mapNotNull null,
            ) to teacher
        }.groupBy({ it.first }, { it.second })
            .mapNotNull { (cell, teachers) -> teachers.distinct().singleOrNull()?.let { cell to it } }
            .toMap()
    }

    /**
     * SKZC 周次 bitmap → 连续段列表 [(startWeek, endWeek, type)]。
     * type: 0=每周(连续段), 1=单周, 2=双周。
     *
     * - 单个连续段 → type=0。
     * - 整体等差 step=2（全奇或全偶）→ 压缩成单周(1)/双周(2)。
     * - 其余（多段非等差）→ 拆成多个连续段，每段 type=0。
     *
     * 此逻辑已用哈工程真实数据校验：解析周次集合与教务 ZCMC 100% 一致、无损还原。
     */
    private fun weekRuns(skzc: String): List<Triple<Int, Int, Int>> {
        val weeks = skzc.mapIndexedNotNull { i, c -> if (c == '1') i + 1 else null }
        if (weeks.isEmpty()) return emptyList()

        // 拆连续段
        val runs = mutableListOf<Pair<Int, Int>>()
        var start = weeks[0]
        var prev = weeks[0]
        for (w in weeks.drop(1)) {
            if (w == prev + 1) {
                prev = w
            } else {
                runs += start to prev
                start = w
                prev = w
            }
        }
        runs += start to prev

        if (runs.size == 1) {
            return listOf(Triple(runs[0].first, runs[0].second, 0))
        }
        // 整体单/双周（等差 step=2）
        if (weeks.size >= 2 && (1 until weeks.size).all { weeks[it] - weeks[it - 1] == 2 }) {
            val type = if (weeks.first() % 2 == 1) 1 else 2
            return listOf(Triple(weeks.first(), weeks.last(), type))
        }
        return runs.map { Triple(it.first, it.second, 0) }
    }

    /** T8: /jwapp/sys/wdkb/ = 100; xskcb.do = 90; datas.xskcb = 80 */
    override fun confidence(): Int = when {
        source.contains("/jwapp/sys/wdkb/") -> 100
        source.contains("xskcb.do") -> 90
        source.contains("datas.xskcb") -> 80
        else -> 0
    }

    override fun matchedFeatures(): List<String> = buildList {
        if (source.contains("/jwapp/sys/wdkb/")) add("jwapp/sys/wdkb")
        if (source.contains("xskcb.do")) add("xskcb.do")
        if (source.contains("datas.xskcb")) add("datas.xskcb.rows")
    }
}
