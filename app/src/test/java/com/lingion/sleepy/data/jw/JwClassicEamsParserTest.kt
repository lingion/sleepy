package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 经典树维 EAMS：课程写在页面脚本的 TaskActivity 与 index 赋值里，表格本身是空壳。
 * 位图下标就是周次，index 等于（星期减一）乘 unitCount 再加（节次减一），unitCount 必须读页面。
 */
class JwClassicEamsParserTest {
    private fun page(bitmap: String = "0111", unitCount: Int = 12, index: String = "index=0*unitCount+0;",
                     name: String = "\"数学\"", teacher: String = "\"甲\"", room: String = "\"A101\"", before: String = "") = """
        <script>var unitCount=$unitCount; $before
        activity=new TaskActivity("T1",$teacher,"C1",$name,"R1",$room,"$bitmap",null);
        $index table0.marshalTable(2,1,20);</script>"""

    private fun parse(source: String) = JwClassicEamsParser(source).generateCourseList()

    private val anchors = listOf("table#manualArrangeCourseTable", "new TaskActivity(...)", "var unitCount = N",
        "table0.marshalTable", "courseTableForStd")

    @Test fun `nbcc fixture resolves joined teachers literal teachers and numeric index`() {
        val source = nbccFixture("nbcc-course-table-action.html")
        fun expected(mathNode: Int) = listOf(5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16, 17).map {
            JwCourse("体育健康-1(020D01G35)", "体育馆-201乒乓球馆", "赵老师/钱老师", 4, 3, 4, it, it)
        } + listOf(1, 3, 5, 7, 9).map { JwCourse("毛泽东思想和中国特色社会主义理论体系概论(032A04C02)", "教学楼-101", "孙老师", 1, 10, 11, it, it) } +
            listOf(2, 4, 6, 8).map { JwCourse("高等数学(下)(032A04C03)", "教学楼-202", "李老师", 4, mathNode, mathNode, it, it) }
        assertImportRoutes(JwProtocol.TYPE_CLASSIC_EAMS, source, expected(7))
        val parser = JwClassicEamsParser(source)
        assertEquals(95, parser.confidence())
        assertEquals(anchors, parser.matchedFeatures())
        // 纯数字 index 四十二，在每天十三节的页面上是周四第四节。
        assertEquals(expected(4), parse(source.replace("var unitCount = 12;", "var unitCount = 13;")))
    }

    @Test fun `nankai fixture keeps two weekdays assigned to one activity`() {
        val parser = JwClassicEamsParser(nbccFixture("nankai-course-table-action.html"))
        val expected = buildList {
            for (week in listOf(5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16, 17)) {
                add(JwCourse("数学分析A(100101G1)", "伯苓楼-101", "李老师/王老师", 1, 2, 2, week, week))
                add(JwCourse("数学分析A(100101G1)", "伯苓楼-101", "李老师/王老师", 4, 10, 10, week, week))
            }
            for (week in 1..10) add(JwCourse("高等代数B(100202G2)", "省身楼-205", "张老师", 2, 5, 5, week, week))
            add(JwCourse("形势与政策(100303G3)", "主楼-报告厅", "陈老师", 4, 7, 7, 20, 20))
        }
        val courses = parser.generateCourseList()
        assertEquals(expected.size, courses.size)
        assertEquals(expected.toSet(), courses.toSet())
        assertEquals(95, parser.confidence())
        assertEquals(anchors, parser.matchedFeatures())
    }

    @Test fun `index assignments keep gaps drop duplicates and read numeric multipliers`() {
        fun courses(vararg slots: Triple<Int, Int, Int>) = (1..3).flatMap { week ->
            slots.map { (day, start, end) -> JwCourse("数学", "A101", "甲", day, start, end, week, week) }
        }.toSet()
        for ((index, expected) in listOf(
            "index=0*unitCount+0;index=0*unitCount+1;index=0*unitCount+4;index=2*unitCount+2;" to
                courses(Triple(1, 1, 2), Triple(1, 5, 5), Triple(3, 3, 3)),
            "index=25;index=25;index=28;" to courses(Triple(3, 2, 2), Triple(3, 5, 5)),
            "index=1*14+0;" to courses(Triple(2, 3, 3)),
        )) {
            val parsed = parse(page(index = index))
            assertEquals(index, expected.size, parsed.size)
            assertEquals(index, expected, parsed.toSet())
        }
    }

    @Test fun `invalid coordinates and corrupt bitmaps never enter the draft`() {
        for (source in listOf("01x1", "01 1", "1-16", "111111111111111111111118").map { page(bitmap = it) } + listOf(
            page(unitCount = 0, index = "index=1;"), page(index = "index=7*unitCount+0; index=0*unitCount+12;"),
            page(room = "\"停课\""), page(room = "\"\\u505c\\u8bfe\""), page(teacher = "\"-1\"", name = "\"停课数据\"", room = "\"\""),
        )) assertEquals(source, emptyList<JwCourse>(), parse(source))
    }

    @Test fun `teacher arrays resolve at any distance and may be absent`() {
        val joined = page(teacher = "actTeacherName.join(',')",
            before = "var actTeachers=[{'id':1,'name':'\\u7532'},{\"name\":\"乙\\\\师\"}];\n/*" + "注".repeat(2600) + "*/\n")
        for ((source, teacher) in listOf(joined to "甲/乙\\师", page(teacher = "\"\"") to ""))
            assertEquals((1..3).map { JwCourse("数学", "A101", teacher, 1, 1, 1, it, it) }, parse(source))
    }

    @Test fun `quoted fields decode escapes once and keep commas brackets and codes`() {
        for ((literal, expected) in listOf(
            "'概率论,下(实验)'" to "概率论,下(实验)",
            "\"大学物理Ⅱ(D1200440.18)\"" to "大学物理Ⅱ(D1200440.18)",
            "\"《红楼梦》导读\"" to "《红楼梦》导读",
            """"\u6570\u5b66,\"实验\"\\一"""" to "数学,\"实验\"\\一",
            """"\\u6570"""" to "\\u6570",
        )) assertEquals(literal, listOf(JwCourse(expected, "A\\B教室", "O'Neil", 1, 1, 1, 1, 1)),
            parse(page(bitmap = "01", name = literal, teacher = "'O\\'Neil'", room = "\"A\\\\B\\u6559室\"")))
    }

    @Test fun `each course name expression uses its own preceding declaration`() {
        val source = """<script>var unitCount = 12;
            var courseNameLessonNo = "课程甲";
            activity = new TaskActivity("1","教师甲","C1",this.courseNameLessonNo,"R1","教室甲","01",null);
            index = 0*unitCount+0;
            var courseNameLessonNo = "课程乙";
            activity = new TaskActivity("2","教师乙","C2",this.courseNameLessonNo,"R2","教室乙","001",null);
            index = 1*unitCount+2;
            table0.marshalTable(2,1,20);</script>"""
        assertEquals(listOf(
            JwCourse("课程甲", "教室甲", "教师甲", 1, 1, 1, 1, 1),
            JwCourse("课程乙", "教室乙", "教师乙", 2, 3, 3, 2, 2)
        ), JwClassicEamsParser(source).generateCourseList())
    }

    /** 上海财经把课程名变量声明在活动之后，且名称里可能带转义引号。 */
    @Test fun `course name expression also resolves a later declaration`() {
        val source = page(bitmap = "01", name = "this.courseNameLessonNo",
            index = "index=4*unitCount+0;index=4*unitCount+1;\nvar courseNameLessonNo = '\\u4f1a计\\'学\\'(ACCT1001)';")
        assertEquals(listOf(JwCourse("会计'学'(ACCT1001)", "A101", "甲", 5, 1, 2, 1, 1)), parse(source))
    }

    @Test fun `partial and empty pages stay below automatic acceptance`() {
        assertTrue(JwClassicEamsParser(page()).confidence() in 50..79)
        val shell = nbccFixture("nbcc-empty-shell.html")
        assertEquals(0, JwClassicEamsParser(shell).confidence())
        assertEquals("只有课程脚本，没有每天节数", 55, JwClassicEamsParser(page().replace("var unitCount=12;", "")).confidence())
        assertEquals(emptyList<JwCourse>(), parse(shell))
        assertEquals(emptyList<JwCourse>(), JwParserRegistry.selectBest(shell).first)
    }

    // ==================================================================
    // NBCC (批C 2026-10-26) — 双源合成成功样本 + 三型反例 (fix-design §5.1/§5.2)
    // fixture 目录 jw/fixtures/classic_eams/ (nwupl/lixin 先例同规);
    // 成功样本合成依据 = Wangxiaolu0716 Dart parser 头注真实样例 + 真实抓页结构,
    // 全部脱敏 (零真实姓名/学号, 公开通课名)。
    // ==================================================================

    private fun nbccFixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("jw/fixtures/classic_eams/$name")
        org.junit.Assert.assertNotNull("测试资源 jw/fixtures/classic_eams/$name 应存在", stream)
        return stream!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    // -------- 反例 b: 树维 JSON 混入, adjudicate 不串型 --------

    @Test
    fun `nbcc 树维混入JSON classic零锚 shuwei命中 裁决不串型`() {
        val json = nbccFixture("nbcc-shuwei-mixed.json")
        val classic = JwClassicEamsParser(json)
        assertEquals("树维 JSON 不得给 classic 任何置信度", 0, classic.confidence())
        assertTrue("classic 面对 JSON 必须 0 课不崩", classic.generateCourseList().isEmpty())

        val shuwei = JwShuweiParser(json)
        assertEquals("activities marker 必须命中 90", 90, shuwei.confidence())
        assertEquals(2, shuwei.generateCourseList().size)

        val (best, attempts) = JwParserRegistry.selectBest(json)
        val classicRow = attempts.first { it.type == JwProtocol.TYPE_CLASSIC_EAMS }
        assertEquals(0, classicRow.courseCount)
        assertEquals(0, classicRow.confidence)
        assertEquals("裁决赢家必须是树维 2 课, 不许串型", 2, best.size)
        assertTrue(best.any { it.name.startsWith("毛泽东思想") && it.type == 0 && it.startWeek == 1 && it.endWeek == 8 })
        assertTrue(best.any { it.name == "体育健康-1" && it.type == 2 && it.startWeek == 2 && it.endWeek == 8 })
    }

    // -------- 反例 c: 移动 UA SPA 壳 — 错误入口清晰失败, 钉钉时代形态不复现 --------

    @Test
    fun `nbcc 移动SPA壳 判型null 锚零命中 WRONG_PAGE`() {
        val shell = nbccFixture("nbcc-mobile-spa-shell.html")
        // 判型层: HTML 级零命中 → null 走兜底 (批A 只锚了 URL 面, HTML 面本就不该认识它)
        assertNull(JwImportViewModel.detectProtocolFromHtmlForTest(shell))
        // capture 层: 容器锚零命中 → 照 Xju 先例以 FrameSnapshot 单帧走裁决
        assertTrue(
            "SPA 壳不得命中任何容器锚",
            com.lingion.sleepy.ui.screen.imports.FrameTraversalTree.findAnchors(shell).isEmpty()
        )
        val snapshots = com.lingion.sleepy.ui.screen.imports.FrameSnapshot.fromJson(
            """{"ok":true,"url":"https://webvpn.nbcc.edu.cn/","depth":0,"frames":[{"name":"(top)","src":"https://webvpn.nbcc.edu.cn/","depth":0,"path":[],"html":${org.json.JSONObject.quote(shell)},"blocked":""}]}"""
        )
        val r = com.lingion.sleepy.ui.screen.imports.FrameTraversalTree.selectBestFrame(snapshots)
        assertEquals(
            "无锚非登录壳必须 WRONG_PAGE 清晰失败, 绝不落伪成功",
            com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus.WRONG_PAGE, r.status
        )
    }
}
