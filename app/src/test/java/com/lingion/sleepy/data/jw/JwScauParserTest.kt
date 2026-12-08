// SCAU (华南农业大学 jwxt.scau.edu.cn) parser test — wakeup-parity-scau-2026-10-06 SOP v1.11
package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 华南农业大学课表解析、协议识别及采集样本回归。 */
class JwScauParserTest {
    @Test
    fun `pinned greyovo Element UI shape parses sparse schedule`() {
        val course = "<div style='position: relative'><div></div><div></div><div style='display:none'>课程</div>" +
            "<div>* 编译原理(理论)</div><div>方凤美</div><div>班级</div>" +
            "<div>(2-3,5-14周)</div><div>3212</div></div>"
        val html = "<div class='el-table__body-wrapper'><table class='el-table__body'>" +
            "<tbody><tr><td>1-2节</td><td>$course</td>" + "<td></td>".repeat(6) +
            "</tr></tbody></table></div>"
        val directory = java.io.File("src/main/assets/schools.json").readText()
        val schools = org.json.JSONArray(directory)
        val school = (0 until schools.length()).map { schools.getJSONObject(it) }
            .single { it.getString("name") == "华南农业大学" }
        val courses = JwImportViewModel.parseHtmlStatic(html, school.getString("type")).first
        val detectedType = JwImportViewModel.detectProtocolFromUrlForTest(school.getString("url"))!!
        assertEquals(courses, JwImportViewModel.parseHtmlStatic(html, detectedType).first)
        assertEquals(2, courses.size)
        assertEquals(2, courses[0].startWeek)
        assertEquals(3, courses[0].endWeek)
        assertEquals(5, courses[1].startWeek)
        assertEquals(14, courses[1].endWeek)
        assertEquals(1, courses[0].day)
        assertEquals(1, courses[0].startNode)
        assertEquals(2, courses[0].endNode)
    }
    @Test
    fun `sparse weeks preserve gaps and invalid weeks create no course`() {
        val parser = JwScauParser(sample())
        assertEquals(listOf(Triple(1, 4, 0), Triple(6, 8, 0)), parser.parseWeekRuns("1-4,6-8周"))
        assertEquals(emptyList<Triple<Int, Int, Int>>(), parser.parseWeekRuns("待定"))
        assertEquals(0 to 0, parser.parseWeekRange(listOf("", "", "待定"), 2))
        assertEquals(
            listOf(Triple(1, 7, 1), Triple(10, 16, 2)),
            parser.parseWeekRuns("1-8单周,10-16双周")
        )
    }

    @Test
    fun `explicit malformed Element UI sections do not invent row defaults`() {
        val base = "<div style='position:relative'><div></div><div></div><div></div>" +
            "<div>课</div><div></div><div>班</div><div>366-367节(1-8周)</div><div>室</div></div>"
        val html = "<div class='el-table__body-wrapper'><table class='el-table__body'><tbody>" +
            "<tr><td>1-2节</td><td>$base</td>" + "<td></td>".repeat(6) + "</tr>" +
            "</tbody></table></div>"
        assertTrue(JwScauParser(html).generateCourseList().isEmpty())
    }

    @Test
    fun `seventh Element UI row accepts explicit section`() {
        val course = "<div style='position: relative'><div></div><div></div><div></div>" +
            "<div>夜课</div><div></div><div>班</div><div>16-17节(1-8周)</div><div>室</div></div>"
        val blank = "<tr><td>1-2节</td>" + "<td></td>".repeat(7) + "</tr>"
        val html = "<div class='el-table__body-wrapper'><table class='el-table__body'><tbody>" +
            blank.repeat(6) + "<tr><td>16-17节</td><td>$course</td>" +
            "<td></td>".repeat(6) + "</tr></tbody></table></div>"
        val parsed = JwScauParser(html).generateCourseList()
        assertEquals(1, parsed.size)
        assertEquals(16, parsed.single().startNode)
        assertEquals(17, parsed.single().endNode)
    }

    @Test
    fun `headers and empty cells preserve weekday and node`() {
        val html = "<table border=1><tr><th>节次</th><th>周一</th></tr>" +
            "<tr><td></td><td valign=top>单片机<br>老师<br>1-4,6-8周<br>实验室<br>1节)</td>" +
            "<td></td><td valign=top>物理<br>老师<br>2-4周<br>实验室<br>1节)</td></tr></table>"
        val courses = JwScauParser(html).generateCourseList()
        assertEquals(3, courses.size)
        assertEquals(0, courses.first().type)
        assertEquals(1, courses.first().startNode)
        assertEquals(1, courses.first().day)
        assertEquals(3, courses.last().day)
    }

    @Test
    fun `old bordercolor table uses fallback field order`() {
        val html = "<table border=1 bordercolor=\"#000000\"><tr><td valign=top>1节)</td></tr>" +
            "<tr><td valign=top>数学：李老师<br>1-3,5周<br>A101</td></tr></table>"
        val courses = JwScauParser(html).generateCourseList()
        assertEquals(2, courses.size)
        assertEquals("数学", courses.first().name)
        assertEquals("李老师", courses.first().teacher)
        assertEquals(5, courses.last().startWeek)
    }

    private fun sample(): String =
        javaClass.classLoader!!.getResourceAsStream("jw/scau_sample.html")!!
            .bufferedReader().use { it.readText() }

    // ---- INV-1: 节次 regex (\d+节) ----

    @Test
    fun `INV-1 节次regex matches 节次 markers in primary path`() {
        assertTrue(JwScauParser.RE_SECTION.containsMatchIn(sample()))
        val match = JwScauParser.RE_SECTION.find("高等数学\n张三\n1-8周\n六教6A201\n1节)")
        assertNotNull(match)
        assertEquals("1", match?.groupValues?.get(1))
    }

    @Test
    fun `INV-1 节次regex matches multiple sections`() {
        val parser = JwScauParser(sample())
        val courses = parser.generateCourseList()
        assertEquals(12, courses.size)
        val nodeSet = courses.map { it.startNode }.toSet()
        assertTrue("startNode 1 must be present", 1 in nodeSet)
        assertTrue("startNode 3 must be present", 3 in nodeSet)
        assertTrue("startNode 5 must be present", 5 in nodeSet)
    }

    // ---- INV-2: 周次片段过滤 [\d,\-]+ ----

    @Test
    fun `INV-2 周次片段过滤 handles comma and dash segments`() {
        val parser = JwScauParser(sample())
        val (s1, e1) = parser.parseWeekRange(listOf("", "", "1-8周"), weeksLineIndex = 2)
        assertEquals(1, s1)
        assertEquals(8, e1)

        val (s2, e2) = parser.parseWeekRange(listOf("", "", "3-15周"), weeksLineIndex = 2)
        assertEquals(3, s2)
        assertEquals(15, e2)
    }

    @Test
    fun `INV-2 周次片段过滤 multi-segment boundaries`() {
        val parser = JwScauParser(sample())
        val (s, e) = parser.parseWeekRange(listOf("", "", "1-4,6-8周"), weeksLineIndex = 2)
        assertEquals(1, s)
        assertEquals(8, e)
    }

    @Test
    fun `diagnostics identify both supported table layouts and their markers`() {
        val features = JwScauParser(sample()).matchedFeatures()
        for (marker in listOf("border-primary", "bordercolor-fallback", "valign-top-td", "head-slice", "fullwidth-colon")) {
            assertTrue("missing $marker in $features", "scau:$marker" in features)
        }
    }

    // ---- INV-7: <br> split 字段分隔 ----

    @Test
    fun `INV-7 br split parses 4-line primary cell`() {
        val parser = JwScauParser(sample())
        val courses = parser.generateCourseList()
        val math = courses.single { it.name == "高等数学" }
        assertEquals("张三", math.teacher)
        assertEquals("六教6A201", math.room)
        assertEquals(1, math.day)
    }

    // ---- INV-9: 半角 (单)/(双) parity ----

    @Test
    fun `INV-9 半角 parenthesis parity detected as type 1 or 2`() {
        val src = sample()
        assertTrue("source must contain (单) or (双)", src.contains("(单)") || src.contains("(双)"))
        val parser = JwScauParser(src)
        val courses = parser.generateCourseList()
        val dsCourse = courses.firstOrNull { it.name == "数据结构" }
        assertNotNull("数据结构 course should exist", dsCourse)
        assertEquals(1, dsCourse?.type)
        val engCourse = courses.firstOrNull { it.name == "英语" }
        assertNotNull("英语 course should exist", engCourse)
        assertEquals(2, engCourse?.type)
    }

    // ---- INV-10: 全角 (单)/(双) parity ----

    @Test
    fun `INV-10 全角 parenthesis parity detected as type 1 or 2`() {
        val src = sample()
        assertTrue("source must contain （单） or （双）", src.contains("（单）") || src.contains("（双）"))
        val parser = JwScauParser(src)
        val courses = parser.generateCourseList()
        val seCourse = courses.firstOrNull { it.name == "软件工程" }
        assertNotNull("软件工程 course should exist", seCourse)
        assertEquals(2, seCourse?.type)
    }

    // ---- 端到端综合 ----

    @Test
    fun `end-to-end primary path yields 12 courses with correct day and node mapping`() {
        val parser = JwParserRegistry.parserFor("scau", sample())
        val courses = parser.generateCourseList()
        assertEquals(12, courses.size)

        val math = courses.single { it.name == "高等数学" && it.day == 1 }
        assertEquals(1, math.startNode)
        assertEquals(2, math.endNode)

        val pe = courses.single { it.name == "体育" && it.day == 1 }
        assertEquals(3, pe.startNode)
        assertEquals(4, pe.endNode)

        val cn = courses.single { it.name == "计算机网络" }
        assertEquals(3, cn.day)
        assertEquals(5, cn.startNode)
        assertEquals(6, cn.endNode)
    }

    @Test
    fun `confidence scores high when all anchors present`() {
        val parser = JwScauParser(sample())
        val conf = parser.confidence()
        assertTrue("expected high confidence (≥80), got=$conf", conf >= 80)
    }

    @Test
    fun `unrelated HTML yields low confidence`() {
        val unrelated = "<html><body><table border=\"0\"><tr><td>no courses</td></tr></table></body></html>"
        val parser = JwScauParser(unrelated)
        assertTrue(
            "unrelated HTML must yield low confidence, got=${parser.confidence()}",
            parser.confidence() < 50
        )
        assertTrue(
            "unrelated HTML must yield empty course list, got=${parser.generateCourseList().size}",
            parser.generateCourseList().isEmpty()
        )
    }

    @Test
    fun `no collision with JwQzParser selector strategy`() {
        val qzHtml = "<html><body><div id='kbtable'><table><tr><td><font title='老师'>test</font></td></tr></table></div></body></html>"
        val scauParser = JwScauParser(qzHtml)
        assertTrue(
            "SCAU on Qz HTML should yield low confidence, got=${scauParser.confidence()}",
            scauParser.confidence() < 80
        )
        assertTrue(scauParser.generateCourseList().isEmpty())
    }
}
