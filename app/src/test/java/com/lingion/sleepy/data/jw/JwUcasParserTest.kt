package com.lingion.sleepy.data.jw

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 国科大：个人课表网格只给节次，周次必须来自课程详情页；另支持 courseTimeList 位图 JSON。 */
class JwUcasParserTest {
    private val sampleGrid = jwClasspathText("jw/fixtures/ucas/person-schedule.sample.html")
    private fun url(id: Any) = JwUcasParser.DETAIL_HOST + "/course/coursetime/$id"
    private fun parse(source: String) = JwUcasParser(source).generateCourseList()

    private fun block(nodes: String, room: String, weeks: String, day: String = "一") =
        "<tr><th>上课时间</th><td>星期$day： 第${nodes}节。</td></tr>" +
            "<tr><th>上课地点</th><td>$room</td></tr><tr><th>上课周次</th><td>$weeks</td></tr>"

    private fun detail(name: String, blocks: String) = "<div class=\"mc-body\"><p>课程名称：$name</p><table>$blocks</table></div>"

    private fun grid(vararg rows: Pair<Int, List<Pair<Int, String>>>): String =
        "<title>个人课表</title><table><thead><tr><th>节次/星期</th></tr></thead><tbody>" + rows.joinToString("") { (node, lessons) ->
            "<tr><th>$node</th><td>" + lessons.joinToString("") { (id, name) ->
                "<a href=\"https://xkcts.ucas.ac.cn:8443/course/coursetime/$id\">$name</a>"
            } + "</td></tr>"
        } + "</tbody></table>"

    private fun occurrences(rows: List<JwCourse>) = rows.flatMap { r ->
        (r.startWeek..r.endWeek).filter { r.type == 0 || it % 2 == r.type % 2 }.flatMap { week ->
            (r.startNode..r.endNode).map { node -> "${r.name}|${r.teacher}|${r.room}|${r.day}|$node|$week" }
        }
    }.sorted()

    /** issue 18：0908 采集包的网格加十一份真实详情页，单独与合并解析都要逐次上课一致。 */
    @Test fun `all eleven captured UCAS detail pages match complete independent occurrences`() {
        data class Expected(val id: String, val name: String, val room: String, val nodes: IntRange, val days: List<Pair<Int, List<Int>>>)
        val expected = listOf(
            Expected("313613", "Web安全技术", "教一楼009", 3..4, listOf(2 to (listOf(2,3,4,5)+(7..12)), 4 to (listOf(2,3,4)+(6..11)), 7 to listOf(3))),
            Expected("313853", "操作系统高级教程", "教一楼107", 7..8, listOf(1 to (2..18).toList(), 3 to (listOf(2,3,4,5)+(7..18)), 6 to listOf(6))),
            Expected("314215", "计算机体系结构", "教一楼107", 10..12, listOf(1 to (2..20).toList())),
            Expected("315574", "学术道德与学术写作规范-分论", "教一楼002", 10..11, listOf(5 to listOf(2,3,6,7,8))),
            Expected("315601", "婚姻与继承法", "教一楼417", 10..12, listOf(3 to (listOf(2,3,4,5)+(7..12)))),
            Expected("315625", "学术道德与学术写作规范-通论", "教一楼208", 5..6, listOf(2 to (13..17).toList())),
            Expected("315663", "羽毛球", "运动场东区体育馆-篮球", 1..2, listOf(5 to (2..16).toList())),
            Expected("315751", "新时代中国特色社会主义理论与实践", "教一楼002", 1..4, listOf(1 to (2..10).toList())),
            Expected("315821", "自然辩证法概论", "教一楼002", 10..13, listOf(4 to (2..11).toList())),
            Expected("316019", "机器学习", "教一楼207", 5..7, listOf(5 to (2..20).toList())),
            Expected("319037", "生成式模型与科学智能应用", "教二楼204", 7..8, listOf(2 to (listOf(2,3,4,5)+(7..12)), 4 to (listOf(2,3,4)+(6..11)), 7 to listOf(3))),
        )
        val allExpected = mutableListOf<String>()
        val detailPages = mutableListOf<Pair<String, String>>()
        for (e in expected) {
            val html = javaClass.getResource("/jw/fixtures/ucas/real-detail-0908/coursetime_${e.id}.html")!!.readText()
            val rows = e.days.flatMap { (day, weeks) -> weeks.flatMap { week -> e.nodes.map { node -> "${e.name}||${e.room}|$day|$node|$week" } } }.sorted()
            assertEquals(e.id, rows, occurrences(JwUcasParser(html).generateCourseList()))
            allExpected += rows
            detailPages += "https://xkcts.ucas.ac.cn:8443/course/coursetime/${e.id}" to html
        }
        val grid = javaClass.getResource("/jw/fixtures/ucas/person-schedule.real-0908.html")!!.readText()
        assertEquals(allExpected.sorted(), occurrences(JwUcasParser(UcasDetailFetch.combine(grid, detailPages)).generateCourseList()))
    }

    @Test fun `grids are recognized but never invent weeks and list each detail link once`() {
        for ((name, links) in listOf("sample" to 4, "real-0906" to 12, "real-0908" to 11)) {
            val html = jwClasspathText("jw/fixtures/ucas/person-schedule.$name.html")
            val parser = JwUcasParser(html)
            assertTrue(name, parser.confidence() >= 90)
            assertTrue(name, parser.matchedFeatures().contains("href:/course/coursetime/"))
            assertEquals(name, emptyList<JwCourse>(), parser.generateCourseList())
            assertEquals(name, links, JwUcasParser.extractDetailUrls(html).size)
        }
        assertEquals(listOf(url(315751)), JwUcasParser.extractDetailUrls("<a href='/course/coursetime/315751'>x</a><a href=\"/course/coursetime/315751\">y</a>"))
    }

    /** 网格决定课程存在与否：详情多出的周四安排不造课，详情里没有对应格子的课也不挂上去。 */
    @Test fun `detail pages supply exact weeks and rooms only for lessons present in the grid`() {
        fun withDetail(id: Int, name: String) = parse(UcasDetailFetch.combine(sampleGrid, listOf(url(id) to jwClasspathText("jw/fixtures/ucas/$name.sample.html"))))
        val security = JwCourse("网络攻防基础", "实验楼207", "", 2, 10, 11, 2, 5)
        assertEquals(listOf(security, security.copy(startWeek = 7, endWeek = 12), security.copy(day = 7, startWeek = 3, endWeek = 3)), withDetail(313611, "coursetime-multi"))
        assertEquals(listOf(JwCourse("新时代中国特色社会主义理论与实践", "教一楼107", "", 1, 1, 2, 2, 10)), withDetail(315751, "coursetime-continuous"))
        for (page in listOf("<html><body>无标签内容</body></html>", detail("不存在的课", block("1、2", "教室A", "1、2、3")))) {
            assertEquals(page, emptyList<JwCourse>(), parse(UcasDetailFetch.combine(sampleGrid, listOf(url(999999) to page))))
        }
    }

    @Test fun `UCAS standalone native detail panels preserve names sparse nodes and repeated blocks`() {
        val source = detail("甲&amp;乙", block("1、3、4", "A", "1、3") + block("1、3、4", "B", "8、10")) +
            detail("丙", block("2", "C", "6", "日"))
        val expected = (listOf(1, 3).flatMap { w -> listOf(1, 3, 4).map { n -> "甲&乙||A|1|$n|$w" } } +
            listOf(8, 10).flatMap { w -> listOf(1, 3, 4).map { n -> "甲&乙||B|1|$n|$w" } } + "丙||C|7|2|6").sorted()
        assertEquals(expected, occurrences(JwUcasParser(source).generateCourseList()))
        assertEquals(expected, occurrences(JwImportViewModel.parseHtmlStatic(source, "ucas").first))
    }

    @Test fun `UCAS detail identity includes link id and all matching arrangements`() {
        val source = UcasDetailFetch.combine(grid(1 to listOf(1 to "同名", 2 to "同名"), 2 to listOf(1 to "同名")), listOf(
            "https://xkcts.ucas.ac.cn:8443/course/coursetime/1" to detail("同名", block("1", "A", "1") + block("1", "B", "3")),
            "https://xkcts.ucas.ac.cn:8443/course/coursetime/2" to detail("同名", block("1", "C", "5")),
        ))
        assertEquals(listOf("同名||A|1|1|1", "同名||B|1|1|3", "同名||C|1|1|5"),
            occurrences(JwUcasParser(source).generateCourseList()))
    }

    @Test fun `standalone and combined details share the node and week boundary`() {
        fun both(node: Int, nodes: String, weeks: String) = detail("专题", block(nodes, "A101", weeks)).let { page ->
            listOf(parse(page), parse(UcasDetailFetch.combine(grid(node to listOf(1 to "专题")), listOf(url(1) to page))))
        }
        fun course(node: Int) = listOf(JwCourse("专题", "A101", "", 1, node, node, 1, 3, 1))
        assertEquals(listOf(course(35) + course(37), course(35)), both(35, "35、37", "1、3"))
        assertEquals("网格缺第 36 节时不按详情范围补节", course(35) + course(37), parse(UcasDetailFetch.combine(
            grid(35 to listOf(1 to "专题"), 37 to listOf(1 to "专题")), listOf(url(1) to detail("专题", block("35-37", "A101", "1、3"))))))
        assertEquals(listOf(course(366), course(366)), both(366, "366", "1、3"))
        for ((nodes, weeks) in listOf("0", "-1、2", "367", "35-34", "2147483648", "35、待定").map { it to "1" } +
            listOf("-1、2", "2、待定", "1-367").map { "35" to it }) {
            assertEquals("$nodes / $weeks", listOf(emptyList<JwCourse>(), emptyList()), both(35, nodes, weeks))
        }
    }

    @Test fun `courseTimeList fixture keeps parity and skips zero bitmaps`() {
        val parser = JwUcasParser(jwClasspathText("jw/fixtures/ucas/course-time-list.sample.json"))
        assertEquals(95, parser.confidence())
        assertTrue(parser.matchedFeatures().containsAll(listOf("json:courseTimeList", "json:selectedCourse")))
        val courses = parser.generateCourseList()
        assertEquals(listOf(
            JwCourse("新时代中国特色社会主义理论与实践", "教学楼A101", "", 1, 1, 2, 1, 16),
            JwCourse("计算机体系结构", "教学楼B205", "", 3, 10, 11, 1, 15, 1),
            JwCourse("羽毛球", "体育馆", "", 5, 5, 5, 2, 16, 2),
        ), courses)
    }

    /** ldiex 协议：courseTime 高位是星期字典，不是连续编号。 */
    @Test fun `weekday bits follow the captured dictionary`() {
        for ((index, bits) in listOf("10", "100", "110", "1000", "1010", "1100", "1110").withIndex()) {
            assertEquals(bits, listOf(JwCourse("x", "", "", index + 1, 1, 1, 1, 1)), parse(
                """{"courseTimeList":[{"courseName":"x","coursePlace":"","courseWeek":1,"courseTime":${(bits + "000000000001").toInt(2)}}]}"""))
        }
    }

    @Test fun `UCAS JSON preserves every sparse node and week combination`() {
        val source = """{"selectedCourse":{},"courseTimeList":[{"courseName":"甲","coursePlace":"A","courseWeek":5,"courseTime":8205}]}"""
        val expected = listOf(1, 3).flatMap { w -> listOf(1, 3, 4).map { n -> "甲||A|1|$n|$w" } }.sorted()
        assertEquals(expected, occurrences(JwUcasParser(source).generateCourseList()))
        assertEquals(expected, occurrences(JwParserRegistry.selectBest(source, "ucas").first))
    }

    @Test fun `UCAS bitmaps require integers and standalone JSON arrays keep every item`() {
        val valid = """{"courseName":"甲","coursePlace":"A","courseWeek":1,"courseTime":8193}"""
        assertEquals(listOf("甲||A|1|1|1"), occurrences(JwUcasParser("[$valid]").generateCourseList()))
        for (bad in listOf(valid.replace("8193", "8193.5"), valid.replace("8193", "4294975489"))) {
            assertEquals(bad, emptyList<JwCourse>(), JwUcasParser("{\"courseTimeList\":[$bad]}").generateCourseList())
        }
    }

    @Test fun `unrelated text and malformed list yield nothing`() {
        assertEquals(0, JwUcasParser("nothing relevant").confidence())
        for (source in listOf("nothing relevant", """{"selectedCourse":{"list":[]},"courseTimeList":"not-an-array"}""")) {
            assertEquals(source, emptyList<JwCourse>(), parse(source))
        }
    }

    @Test fun `week runs split at gaps and keep parity while number lists accept each separator`() {
        for ((weeks, expected) in listOf(
            listOf(2, 3, 4, 5, 7, 8, 9) to listOf(Triple(2, 5, 0), Triple(7, 9, 0)),
            listOf(2, 4, 8) to listOf(Triple(2, 4, 2), Triple(8, 8, 0)),
            listOf(1, 3, 5) to listOf(Triple(1, 5, 1)),
            listOf(2, 3, 5, 6) to listOf(Triple(2, 3, 0), Triple(5, 6, 0)),
        )) assertEquals("$weeks", expected, JwUcasParser.splitWeekRuns(weeks).map { Triple(it.startWeek, it.endWeek, it.type) })
        for ((text, expected) in listOf("2、3、4" to 2..4, "1，2" to 1..2, "1-16" to 1..16, "1~16" to 1..16, "无周次" to IntRange.EMPTY)) {
            assertEquals(text, expected.toList(), JwUcasParser.parseNumberList(text))
        }
    }

    private fun links(count: Int) = (1..count).joinToString("") { "<a href=\"${url(it)}\">甲</a>" }
    private val page = detail("甲", block("1", "A", "1、3"))

    @Test fun `details are combined only when every page succeeds`() = runBlocking {
        assertEquals(2, JwUcasParser.detailSections(UcasDetailFetch.enrichWith(links(2)) { page }).size)
        val login = "<html><form>登录</form></html>"
        val empty = "<div class=\"mc-body\"><p>课程名称：甲</p></div>"
        for ((label, second) in linkedMapOf<String, () -> String>("断网" to { throw IOException("offline") }, "登录页" to { login }, "空详情" to { empty })) {
            val failure = runCatching { UcasDetailFetch.enrichWith(links(2)) { if (it.endsWith("/2")) second() else page } }.exceptionOrNull()
            assertTrue("$label：$failure", failure is IOException)
        }
    }

    @Test fun `too many details and cancellation stop without further requests`() = runBlocking {
        var requests = 0
        assertTrue(runCatching { UcasDetailFetch.enrichWith(links(51)) { requests++; page } }.exceptionOrNull() is IOException)
        assertEquals("超过五十门时不能静默截断", 0, requests)
        val cancelled = runCatching { UcasDetailFetch.enrichWith(links(2)) { requests++; throw CancellationException("cancelled") } }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        assertEquals(1, requests)
    }
}
