package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 金智系列（jz、jz_1、jz_x、wist、xmu、swjtu_post）：每种页面形态一条全字段断言。 */
class JwJinZhiParserTest {
    @Test fun `class table preserves occupied days and each course field order`() {
        val html = """
            <table class="CourseFormTable">
            <tr><td style="text-align:center">节次</td><td style="text-align:center">星期一</td></tr>
            <tr><td class="firstHiddenTd">上午</td><td style="text-align:center">一</td>
              <td rowspan="2"><div>&nbsp;实验(一)[必修]<br>1-5周(单)<br>第1-2节<br>甲老师<br>实验室A</div></td>
              <td rowspan="1"></td><td rowspan="1"><div>&nbsp;线代<br>乙老师<br>2,6周<br>第1节<br>B室</div></td>
            </tr>
            <tr><td style="text-align:center">二</td>
              <td rowspan="1"><div>&nbsp;算法<br>3-4周<br>第2节<br>丙老师<br>C室<hr>
                写作<br>丁老师<br>7周<br>第2节<br>D室</div></td>
            </tr></table>
        """.trimIndent()
        assertEquals(listOf(
            JwCourse("实验(一)", "实验室A", "甲老师", 1, 1, 2, 1, 5, 1),
            JwCourse("线代", "B室", "乙老师", 3, 1, 1, 2, 2),
            JwCourse("线代", "B室", "乙老师", 3, 1, 1, 6, 6),
            JwCourse("算法", "C室", "丙老师", 2, 2, 2, 3, 4),
            JwCourse("写作", "D室", "丁老师", 2, 2, 2, 7, 7)
        ), assertJinZhiImportRoutes(html))
    }

    @Test fun `numeric id table and nbsp delimiters keep empty teacher`() {
        val html = """<table id="1"><tr><th>星期一</th></tr><tr>
            <td style="text-align:center">一</td>
            <td rowspan="1"><div>&nbsp;自习&nbsp;2-4周(双)&nbsp;第3-4节<br><br>A101</div></td>
            </tr></table>"""
        assertEquals(listOf(JwCourse("自习", "A101", "", 1, 3, 4, 2, 4, 2)),
            assertJinZhiImportRoutes(html))
    }

    @Test fun `mtt keeps day attributes chinese sections sparse weeks and room before trailing label`() {
        val source = """<table class="wut_table"><tr><td data-week="4">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">[1] <span>电路(实验)</span></div>
            <div class="mtt_item_jxbmc">甲老师</div>
            <div class="mtt_item_room">1-5周(单),9周,星期二,第三节-第四节,A101,必修</div></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("电路(实验)", "A101", "甲老师", 4, 3, 4, 1, 5, 1),
            JwCourse("电路(实验)", "A101", "甲老师", 4, 3, 4, 9, 9)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `mtt obtains weekday from arrangement and nodes from attributes`() {
        val source = """<table class="wut_table"><tr><td data-begin-unit="7" data-end-unit="9">
            <divclass="mtt_arrange_item"><div class="mtt_item_kcmc">[2] 研讨课</div>
            <div class="mtt_item_jxbmc">乙老师</div>
            <div class="mtt_item_room">2周,6周,星期日,B202</div></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("研讨课", "B202", "乙老师", 7, 7, 9, 2, 2),
            JwCourse("研讨课", "B202", "乙老师", 7, 7, 9, 6, 6)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `HQU space separated room weeks sections preserves credits`() {
        val source = """<table class="wut_table"><tr><td data-week="2">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">[1] 高数(2.5学分)</div>
            <div class="mtt_item_jxbmc">甲老师</div>
            <div class="mtt_item_room">A101 1-5周(单) 9周 第三节-第四节</div></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("高数", "A101", "甲老师", 2, 3, 4, 1, 5, 1, credit=2.5f),
            JwCourse("高数", "A101", "甲老师", 2, 3, 4, 9, 9, credit=2.5f)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `XJTU takes name from room line and weeks and teacher from heading`() {
        val source = """<table class="wut_table"><tr><td data-week="3">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">2,6周&nbsp;乙老师[001]</div>
            <div class="mtt_item_room">[9] 材料学,星期三,第5-6节,B202</div></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("材料学", "B202", "乙老师", 3, 5, 6, 2, 2),
            JwCourse("材料学", "B202", "乙老师", 3, 5, 6, 6, 6)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `post graduate mode changes teacher source and hidden duplicate is excluded`() {
        val hidden = """<td xq="1" jc="1" style="display: none"><div class="arrage">
            <p>1-16周</p><p>隐藏重复课</p><p>甲</p><p>A</p></div></td>"""
        val source = """<table id="jsTbl_123"><tr>$hidden<td xq="5" jc="7" rowspan="3">
            <div class="arrage"><p>研</p><p>第2-6双周(丙老师)</p><p>研讨(教学班)</p><p>C303</p><p>面授讲课</p></div>
            <div class="arrage"><p>第1周、第9周</p><p>写作</p><p>丁老师</p><p>D404</p></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("研讨", "C303", "丙老师", 5, 7, 9, 2, 6, 2),
            JwCourse("写作", "D404", "丁老师", 5, 7, 9, 1, 1),
            JwCourse("写作", "D404", "丁老师", 5, 7, 9, 9, 9)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `WIST joins adjacent sections but keeps different teachers and gaps`() {
        fun cell(node: Int, teacher: String) = """<td data-role="item" data-week="2" data-begin-unit="$node" data-end-unit="$node">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">实验</div>
            <div class="mtt_item_jxbmc">$teacher</div><div class="mtt_item_room">2周,A101</div></div></td>"""
        val source = "<table><tr>" + cell(3, "甲") + cell(4, "甲") + cell(6, "甲") + cell(5, "乙") + "</tr></table>"
        assertEquals(setOf(
            JwCourse("实验", "A101", "甲", 2, 3, 4, 2, 2),
            JwCourse("实验", "A101", "甲", 2, 6, 6, 2, 2),
            JwCourse("实验", "A101", "乙", 2, 5, 5, 2, 2)
        ), assertJinZhiImportRoutes(source).toSet())
    }

    @Test fun `WIST maps noon labels without changing course name to class name`() {
        val source = """<table><tr><td data-role="item" data-week="2">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">船舶实验</div>
            <div class="mtt_item_jxbmc">甲老师</div><div class="mtt_item_bjmc">船舶一班</div>
            <div class="mtt_item_room">1-5单周，9周，中1-中2，备注，船舶实验室</div></div>
            </td></tr></table>"""
        assertEquals(listOf(1,3,5,9).map {
            JwCourse("船舶实验", "船舶实验室", "甲老师", 2, 5, 6, it, it)
        }, assertJinZhiImportRoutes(source))
    }

    @Test fun `WIST attributes override numeric room line section token`() {
        val source = """<table><tr><td data-role="item" data-week="6" data-begin-unit="7" data-end-unit="8">
            <div class="mtt_arrange_item"><div class="mtt_item_kcmc">训练</div>
            <div class="mtt_item_jxbmc">乙老师</div><div class="mtt_item_room">2周,6周,3-4,B202</div></div>
            </td></tr></table>"""
        assertEquals(listOf(2,6).map {
            JwCourse("训练", "B202", "乙老师", 6, 7, 8, it, it)
        }, assertJinZhiImportRoutes(source))
    }

    @Test fun `XMU embedded schedule bitmap starts at week one and keeps alternate location`() {
        val source = """<script>var scheduleList = [
            {"KCM":"高数","SKJS":"丙老师","SKDD":"","YPSJDD":"A303",
             "SKZC":"10101","KSJC":3,"JSJC":4,"SKXQ":7},
            {"KCM":"无课周","SKZC":"00000","KSJC":1,"JSJC":2,"SKXQ":1}
            ];
            var notArrangedList = [{"KCM":"未安排课","SKZC":"11111"}];</script>"""
        assertEquals(listOf(1,3,5).map {
            JwCourse("高数", "A303", "丙老师", 7, 3, 4, it, it)
        }, assertJinZhiImportRoutes(source))
    }

    @Test fun `wut table x keeps both nbsp field layouts and every week token`() {
        val source = """<table class="wut_tablex"><tr><td data-role="course" data-week="4">
            <div><i></i><b>《材料(实验)》</b><p>&nbsp;甲老师&nbsp;1-5周(单),9周&nbsp;第3-4节&nbsp;A&nbsp;<b>201</b></p></div>
            <div><i></i><b>《写作》</b><p>乙老师&nbsp;2,6周&nbsp;第5节&nbsp;B202</p></div>
            </td></tr></table>"""
        assertEquals(listOf(
            JwCourse("材料(实验)", "A201", "甲老师", 4, 3, 4, 1, 5, 1),
            JwCourse("材料(实验)", "A201", "甲老师", 4, 3, 4, 9, 9),
            JwCourse("写作", "B202", "乙老师", 4, 5, 5, 2, 2),
            JwCourse("写作", "B202", "乙老师", 4, 5, 5, 6, 6)
        ), assertJinZhiImportRoutes(source))
    }

    @Test fun `x table uses explicit weekday and section with multiple courses`() {
        val source = """<table class="x-table"><tr><td><div>
            ,数学(一)[必修]<br>甲老师<br>第1-3周,第7周，星期日，第2节-第3节，A101<br>
            ,物理<br>乙老师<br>第2-6双周，星期二，第5节，B202
            </div></td></tr></table>"""
        assertEquals(listOf(
            JwCourse("数学(一)", "A101", "甲老师", 7, 2, 3, 1, 3),
            JwCourse("数学(一)", "A101", "甲老师", 7, 2, 3, 7, 7),
            JwCourse("物理", "B202", "乙老师", 2, 5, 5, 2, 6, 2)
        ), assertJinZhiImportRoutes(source))
    }

    /** 声明为某个子协议时只读该协议的表，不能顺手读出别的布局。 */
    @Test fun `declared aliases read only their own layout`() {
        val form = "<table id='CourseFormTable'><tr><td>数学<br>1-3周<br>第3-4节<br>王老师<br>A</td></tr></table>"
        val x = "<table class='wut_tablex'><tr><td data-role='course' data-week='4'><div><i></i><b>《材料》</b><p>王老师&nbsp;2,6周&nbsp;第5节&nbsp;A</p></div></td></tr></table>"
        val post = "<table id='jsTbl_123'><tr><td xq='5' jc='7' rowspan='3'><div class='arrage'><p>研</p><p>第2-6双周(王老师)</p><p>研讨(教学班)</p><p>A</p><p>面授讲课</p></div></td></tr></table>"
        val wist = wist("第1-5单周,8-10双周,13周")
        for ((type, other, source, expected) in listOf(
            Alias("jz_1", "jz_x", form, listOf(JwCourse("数学", "A", "王老师", 1, 3, 4, 1, 3))),
            Alias("jz_x", "jz_1", x, listOf(2, 6).map { JwCourse("材料", "A", "王老师", 4, 5, 5, it, it) }),
            Alias("wist", "xmu", wist, listOf(1, 3, 5, 8, 10, 13).map { JwCourse("船舶实验", "船舶实验室", "甲老师", 2, 5, 6, it, it) }),
            Alias("xmu", "wist", XMU, xmuCourses),
            Alias("swjtu_post", "jz_1", post, listOf(JwCourse("研讨", "A", "王老师", 5, 7, 9, 2, 6, 2))),
            Alias("swjtu_post", "jz_1", mtt("1-5周(单),9周"), listOf(
                JwCourse("研讨课2", "A201", "李", 5, 31, 32, 1, 5, 1), JwCourse("研讨课2", "A201", "李", 5, 31, 32, 9, 9))),
        )) {
            verify(type, source, expected)
            verify(other, source, emptyList())
        }
    }

    /** 页面可能同时残留另一种布局，按 comma、WIST、空格、标题的先后只取一种。 */
    @Test fun `one mixed page yields a single layout by precedence`() {
        fun cell(day: Int, name: String, teacher: String?, room: String) =
            """<td data-role="item" data-week="$day" data-begin-unit="${day * 2 - 1}" data-end-unit="${day * 2}"><div class="mtt_arrange_item">
            <div class="mtt_item_kcmc">$name</div>${teacher?.let { "<div class=\"mtt_item_jxbmc\">$it</div>" }.orEmpty()}<div class="mtt_item_room">$room</div></div></td>"""
        fun table(vararg cells: String) = """<table class="wut_table"><tr>${cells.joinToString("").replace("""data-role="item" """, "")}</tr></table>"""
        val comma = cell(1, "标准课", "甲老师", "1-3周,星期一,1-2,A101")
        val hqu = cell(2, "空格课(2.5学分)", "乙老师", "B202 1-3周 3-4")
        val xjtu = cell(3, "2,6周&nbsp;丙老师[001]", null, "[9] 标题课,星期三,5-6,C303")
        val wist = "<table><tr>${cell(4, "WIST课", "丁老师", "2周,W201教室")}</tr></table>"
        val wistCourse = JwCourse("WIST课", "W201教室", "丁老师", 4, 7, 8, 2, 2)
        for ((source, expected) in listOf(
            table(hqu) + wist to wistCourse,
            table(xjtu) + wist to wistCourse,
            table(comma, hqu) to JwCourse("标准课", "A101", "甲老师", 1, 1, 2, 1, 3),
            table(hqu, xjtu) to JwCourse("空格课", "B202", "乙老师", 2, 3, 4, 1, 3, credit = 2.5f),
        )) for (type in listOf("jz", "swjtu_post")) {
            assertEquals("$type ${expected.name}", listOf(expected), JwParserRegistry.parserFor(type, source).generateCourseList())
        }
    }

    /** 前一种布局解析抛错不能挡住后面的有效课表；全部失败时要保留原始异常。 */
    @Test fun `early native failure keeps later schedule or its diagnostic`() {
        val broken = """<table id="jsTbl_bad"><tr><td xq="5" jc="7" rowspan="3"><div class="arrage"><p>研</p><p>第999999999999999999999周(甲老师)</p><p>坏安排(教学班)</p><p>A</p><p>面授讲课</p></div></td></tr></table>"""
        for (type in listOf("jz", "swjtu_post")) {
            verify(type, broken + XMU, xmuCourses)
            val error = assertThrows(IllegalStateException::class.java) { JwParserRegistry.parserFor(type, broken).generateCourseList() }
            assertTrue(error.message.orEmpty(), error.message.orEmpty().contains("JinZhiPost"))
            assertTrue(error.suppressed.any { it is NumberFormatException })
        }
    }

    @Test fun `missing or invalid day section and weeks never invent a course`() {
        val noDay = mtt("1-16周").replace(Regex(" data-[a-z-]+=\"\\d+\""), "")
        for (source in listOf("""<table id="CourseFormTable"><tr><td>缺节次课程<br>1-16周<br>教师<br>地点</td></tr></table>""", noDay) +
            listOf("1-3周,第x周", "1-3周,4-2周", "1-3周,2147483648周").map { mtt("$it,星期五,第31节-第32节") } +
            listOf("", "\"KSJC\":3,", "\"JSJC\":4,", "\"KSJC\":1.5,\"JSJC\":2,", "\"KSJC\":0,\"JSJC\":2,").map {
                XMU.replace("\"KSJC\":3,\"JSJC\":4,", it)
            }) assertEquals(source, emptyList<JwCourse>(), assertJinZhiImportRoutes(source))
        for (weeks in listOf("bad5周", "5-2周", "0周", "367周", "1-367周", "999999999999999999999周")) verify("wist", wist("1周,$weeks"), emptyList())
    }

    private data class Alias(val type: String, val other: String, val source: String, val expected: List<JwCourse>)

    private fun verify(type: String, source: String, expected: List<JwCourse>) {
        assertImportRoutes(type, source, expected)
        assertDeclaredHtmlFrame(type, source, expected)
    }

    private fun wist(weeks: String) = """<table><tr><td data-role="item" data-week="2" data-begin-unit="5" data-end-unit="6"><div class="mtt_arrange_item"><div class="mtt_item_kcmc">船舶实验</div><div class="mtt_item_jxbmc">甲老师</div><div class="mtt_item_room">$weeks,船舶实验室</div></div></td></tr></table>"""

    private fun mtt(weeks: String) = """<table class="wut_table"><tr><td data-week="5" data-begin-unit="31" data-end-unit="32">
        <div class="mtt_arrange_item"><div class="mtt_item_kcmc">研讨课2</div><div class="mtt_item_jxbmc">李</div><div class="mtt_item_room">$weeks,A201</div></div></td></tr></table>"""

    private val xmuCourses = listOf(1, 3, 5).map { JwCourse("材料力学", "B202", "乙老师", 7, 3, 4, it, it) }

    /** 直接解析、声明协议、导入页和自动识别四条入口结果一致，且原生页面有自己的识别依据。 */
    private fun assertJinZhiImportRoutes(source: String): List<JwCourse> {
        val parser = JwJzParser(source)
        val direct = parser.generateCourseList()
        verify(JwProtocol.TYPE_JZ, source, direct)
        assertEquals("automatic registry", direct, JwParserRegistry.selectBest(source).first)
        if (direct.isNotEmpty()) {
            assertTrue(parser.confidence() >= 90)
            assertTrue(parser.matchedFeatures().isNotEmpty())
        }
        return direct
    }

    private companion object {
        const val XMU = """<script>var scheduleList=[{"KCM":"材料力学","SKJS":"乙老师","SKDD":"B202","SKZC":"10101","KSJC":3,"JSJC":4,"SKXQ":7}];var notArrangedList=[];</script>"""
    }
}
