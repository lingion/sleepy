package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwChengFangParser
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwParserRegistry
import com.lingion.sleepy.data.jw.JwSchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JwGdutFrameCaptureTest {
    private val timetable = javaClass.classLoader!!
        .getResource("jw_fixtures/cf-chengfang/typical_two_courses.html")!!.readText()

    // The diagnostic capture has top -> iframe_0 -> wdkb -> list/frmlist.
    private fun snapshots(html: String = timetable) = FrameSnapshotList(
        "https://jxfw.gdut.edu.cn/", 8, listOf(
            FrameSnapshot("(top)", null, 0, emptyList(), "<html>教学管理系统</html>", null),
            FrameSnapshot("iframe_0", "xsgrkbcx!xsgrkbMain.action", 1,
                listOf("(top)"), "<html>课表查询</html>", null),
            FrameSnapshot("wdkb", "xsgrkbcx!getXsgrbkList.action", 2,
                listOf("(top)", "iframe_0"), "<html>学生个人课表</html>", null),
            FrameSnapshot("list", "xsgrkbcx!xsAllKbList.action?xnxqdm=202601", 3,
                listOf("(top)", "iframe_0", "wdkb"), html, null),
            FrameSnapshot("frmlist", "xsgrkbcx!xskbList2.action?xnxqdm=202601", 3,
                listOf("(top)", "iframe_0", "wdkb"), "<html><table class='datagrid-btable'></table></html>", null),
        )
    )

    @Test fun `explicit empty timetable is retained for the declared parser`() {
        val html = "<html><script>var kbxx = [];</script></html>"
        val result = FrameTraversalTree.selectBestFrame(snapshots(html), declaredType = "cf")
        assertEquals("list", result.selectedFramePath!!.last())
        assertTrue(JwChengFangParser(result.html).generateCourseList().isEmpty())
    }

    private val login = "<html><form action='/authserver/login'><input type=\"password\"></form></html>"
    private val array = JwChengFangParser.extractKbxxJsonForTest(timetable)!!

    private fun status(html: String, declared: String? = "cf") =
        FrameTraversalTree.selectBestFrame(snapshots(html), declaredType = declared).status

    @Test fun `script data is found by its structure whatever the variable is called`() {
        val expected = JwChengFangParser(timetable).generateCourseList()
        assertEquals(2, expected.size)
        assertTrue(FrameTraversalTree.findAnchors(timetable).contains("cf-course-schema"))
        for (script in listOf(
            "let B=$array;", "window.schedule = $array", "page.payload=$array;",
            // 空的同名变量、无关数组、包在对象里、重复声明、嵌套过深都不影响找到真正的数据。
            "var kbxx=[]; const news=[{\"title\":\"公告\"}]; const different={\"wrapper\":$array};",
            "const A=$array; const B=$array;",
            "const invalid=${"[".repeat(70)}$array${"]".repeat(70)}; const valid=$array;",
        )) {
            val html = "<script>$script</script>"
            assertEquals(script, expected, JwChengFangParser(html).generateCourseList())
            assertEquals(script, 100, JwChengFangParser(html).confidence())
            for (declared in listOf("cf", null)) {
                val selected = FrameTraversalTree.selectBestFrame(snapshots(html), declaredType = declared)
                assertEquals(script, FrameCaptureStatus.OK, selected.status)
                assertEquals(script, listOf("(top)", "iframe_0", "wdkb", "list"), selected.selectedFramePath)
                assertEquals(script, 2, selected.courseCount)
            }
        }
        for (html in listOf(array, "<script type='application/json'>$array</script>")) {
            assertEquals(expected, JwChengFangParser(html).generateCourseList())
        }
    }

    @Test fun `text comments strings and unrelated arrays are not timetable data`() {
        for (html in listOf(
            "<p>kbxx kcmc jcdm2 zcs xq</p>",
            "<pre>var kbxx=$array;</pre>",
            "<script>/* var kbxx=$array; */ const news=[];</script>",
            "<script>// var kbxx=$array;\n const news=[];</script>",
            "<script>const example=${org.json.JSONObject.quote(array)}; const news=[];</script>",
            "<script>const example='$array'; const news=[];</script>",
            "<script>const example=`$array`; const news=[];</script>",
            "<script>var kbxx = [broken];</script>",
            "<script>var kbxx = [{\"kcmc\":\"课程\"}];</script>",
            "<script>var kbxx = null; var announcements = [{\"news\":\"公告\"}];</script>",
            "<script>const invalid=${"[".repeat(70)}$array${"]".repeat(70)};</script>",
        )) {
            assertTrue(html, JwChengFangParser(html).generateCourseList().isEmpty())
            assertEquals(html, 0, JwChengFangParser(html).confidence())
            assertFalse(html, FrameTraversalTree.findAnchors(html).contains("cf-course-schema"))
            assertEquals(html, FrameCaptureStatus.WRONG_PAGE, status(html))
        }
    }

    @Test fun `RUC and SHCC share the same structural search`() {
        for ((type, name, data) in listOf(
            Triple("ruc", "data", """{"schoolHours":["08:00~08:45"],"course":[{"title":"课程甲","week":"1","start":"1","quittingTime":"1","weekly":"1周"}]}"""),
            Triple("shcc", "ypData", """[{"kcS":"课程甲","js":"张(1-2)","jsmc":"A","xqj":3,"djj":5,"skcd":2}]"""),
        )) {
            fun parse(script: String) = JwParserRegistry.parserFor(type, "<script>$script</script>").generateCourseList()
            val expected = parse("var $name=$data;")
            assertEquals(type, listOf("课程甲"), expected.map { it.name })
            assertEquals(type, emptyList<JwCourse>(), parse("/* const example=$data; */"))
            assertEquals(type, emptyList<JwCourse>(), parse("const example=${org.json.JSONObject.quote(data)};"))
            val capture = FrameTraversalTree.selectBestFrame(snapshots("<script>window.payload=$data;</script>"), declaredType = type)
            assertEquals(type, "list", capture.selectedFramePath!!.last())
            assertEquals(type, expected, JwImportViewModel.parseHtmlStatic(capture.html, type).first)
        }
    }

    @Test fun `any reachable login frame rejects cached courses and empty semesters`() {
        for (html in listOf(timetable, "<html><script>var kbxx = [];</script></html>")) {
            for (declared in listOf("cf", null)) for (name in listOf("(top)", "wdkb", "list", "frmlist")) {
                val original = snapshots(html)
                val frames = original.copy(frames = original.frames.map {
                    if (it.frameName == name) it.copy(outerHTML = login + if (name == "list") html else "") else it
                })
                assertEquals("$name $declared", FrameCaptureStatus.SESSION_EXPIRED, FrameTraversalTree.selectBestFrame(frames, declaredType = declared).status)
            }
        }
    }

    @Test fun `frames beyond the depth limit or another origin are ignored`() {
        assertEquals(FrameCaptureStatus.WRONG_PAGE, FrameTraversalTree.selectBestFrame(snapshots(), maxDepth = 2, declaredType = "cf").status)
        for (frame in listOf(
            FrameSnapshot("login", null, 4, listOf("(top)", "iframe_0", "wdkb", "list"), login, null),
            FrameSnapshot("login", "https://sso.example.edu.cn", 1, listOf("(top)"), null, "sso.example.edu.cn"),
        )) for (declared in listOf("cf", null)) {
            val frames = snapshots().let { it.copy(frames = it.frames + frame) }
            assertEquals(FrameCaptureStatus.OK, FrameTraversalTree.selectBestFrame(frames, maxDepth = 3, declaredType = declared).status)
        }
    }

    @Test fun `captured semester preserves every course field through frame selection draft and entities`() {
        val html = javaClass.classLoader!!.getResource("jw/cf-chengfang/gdut-20261116.html")!!.readText()
        // 32 source rows, split at the six gaps in their week sets. Names are
        // retained; teachers and rooms are consistently anonymized in the fixture.
        val expected = listOf(
            JwCourse("形势与政策", "教室01", "教师01", 2, 8, 9, 14, 16),
            JwCourse("大学生心理健康教育", "教室01", "教师02", 2, 8, 9, 1, 6),
            JwCourse("大学物理(2)", "教室02", "教师03", 1, 3, 4, 1, 5),
            JwCourse("大学物理(2)", "教室02", "教师03", 1, 3, 4, 7, 19),
            JwCourse("大学物理(2)", "教室02", "教师03", 3, 3, 4, 1, 14),
            JwCourse("大学物理实验(2)", "教室03,教室04,教室05,教室06,教室07", "教师04,教师05,教师06,教师07,教师08,教师09,教师10", 5, 3, 5, 1, 4),
            JwCourse("大学物理实验(2)", "教室03,教室04,教室05,教室06,教室07", "教师04,教师05,教师06,教师07,教师08,教师09,教师10", 5, 3, 5, 6, 9),
            JwCourse("电路", "教室08", "教师11", 3, 1, 2, 1, 19),
            JwCourse("电路", "教室09", "教师11", 4, 1, 2, 1, 4),
            JwCourse("电路", "教室10", "教师11", 5, 1, 2, 1, 3),
            JwCourse("电路", "教室10", "教师11", 5, 1, 2, 6, 19),
            JwCourse("电路实验", "教室11", "教师12", 2, 6, 8, 18, 18),
            JwCourse("电路实验", "教室12", "教师12", 4, 9, 10, 7, 7),
            JwCourse("电路实验", "教室12", "教师12", 4, 11, 12, 7, 7),
            JwCourse("电路实验", "教室12", "教师12", 4, 10, 12, 3, 4),
            JwCourse("电路实验", "教室12", "教师12", 4, 10, 12, 17, 17),
            JwCourse("大学美育(2)", "教室13", "教师13,教师14,教师15", 6, 6, 8, 7, 14),
            JwCourse("概率论与数理统计", "教室01", "教师16", 1, 6, 7, 7, 10),
            JwCourse("概率论与数理统计", "教室14", "教师16", 2, 6, 7, 1, 5),
            JwCourse("概率论与数理统计", "教室14", "教师16", 2, 6, 7, 7, 17),
            JwCourse("工程电磁场", "教室15", "教师17", 2, 1, 2, 1, 8),
            JwCourse("工程电磁场", "教室15", "教师17", 4, 3, 4, 1, 8),
            JwCourse("模拟电子技术", "教室16", "教师17", 1, 6, 7, 11, 12),
            JwCourse("模拟电子技术", "教室15", "教师17", 2, 1, 2, 9, 19),
            JwCourse("模拟电子技术", "教室15", "教师17", 4, 3, 4, 9, 19),
            JwCourse("模拟电子技术实验", "教室12", "教师18", 2, 10, 13, 13, 16),
            JwCourse("信号分析与处理", "教室17", "教师19", 2, 3, 4, 1, 16),
            JwCourse("工程训练", "教室01", "教师20", 2, 5, 7, 6, 6),
            JwCourse("工程训练", "", "教师20", 3, 3, 4, 15, 16),
            JwCourse("工程训练", "", "教师20", 3, 5, 6, 15, 16),
            JwCourse("工程训练", "", "教师20", 3, 7, 8, 15, 16),
            JwCourse("工程训练", "", "教师20", 5, 3, 4, 14, 15),
            JwCourse("工程训练", "", "教师20", 5, 6, 7, 14, 15),
            JwCourse("工程训练", "", "教师20", 5, 8, 9, 17, 17),
            JwCourse("纳米材料与纳米技术", "教室18", "教师21", 1, 10, 12, 1, 5),
            JwCourse("纳米材料与纳米技术", "教室18", "教师21", 1, 10, 12, 7, 9),
            JwCourse("摄影基础", "教室19", "教师22", 1, 10, 12, 11, 18),
            JwCourse("体育(3)", "", "教师23", 4, 6, 7, 1, 18),
        )
        val capture = FrameTraversalTree.selectBestFrame(snapshots(html), declaredType = "cf")
        assertEquals(FrameCaptureStatus.OK, capture.status)
        assertEquals("list", capture.selectedFramePath!!.last())
        val courses = JwImportViewModel.parseHtmlStatic(capture.html, "cf").first
        assertEquals(expected, courses)
        assertEquals(expected, JwParserRegistry.selectBest(capture.html).first)
        assertEquals(503, courses.sumOf { (it.endWeek - it.startWeek + 1) * (it.endNode - it.startNode + 1) })

        val draft = JwImportDraftSnapshot(JwSchoolInfo("G", "广东工业大学", type = "cf"), courses, emptyList())
        val restored = JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft))!!
        assertEquals(expected, restored.courses)
        val entities = JwImportViewModel(android.app.Application())
            .toCourseEntities(restored.courses, 7L, "#FF6750A4")
        assertEquals(expected.map { listOf(it.name, it.teacher, it.room, it.day, it.startNode,
            it.endNode - it.startNode + 1, it.startWeek, it.endWeek, it.type) },
            entities.map { listOf(it.courseName, it.teacher, it.room, it.day, it.startNode,
                it.step, it.startWeek, it.endWeek, it.type) })
    }
}
