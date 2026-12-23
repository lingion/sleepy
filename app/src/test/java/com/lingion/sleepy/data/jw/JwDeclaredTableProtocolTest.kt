package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus
import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import com.lingion.sleepy.ui.screen.imports.FrameSnapshotList
import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 只能由学校声明选中的表格课表:每种协议一份最小页面,完整字段走解析、裁决、导入三个入口。
 * 能按结构识别的协议另外验证容器改名、周围有无关表格、重复布局和歧义布局。
 */
class JwDeclaredTableProtocolTest {

    private class Page(val type: String, val html: String, val expected: List<JwCourse>)

    private fun row(vararg cells: String) = cells.joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
    private val week = arrayOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
    private fun blanks(count: Int) = Array(count) { "" }

    private val sduHeader = row(*Array(12) { "表头" })
    private val jxauTitle = "<tr><th>课表</th></tr>"
    private val jxau = Page("jxau", "<table id='KebiaoTable1'>$jxauTitle<tr><th>星期</th></tr>" +
        "<tr><td class='left1'>星期三</td><td><dl><a>农业</a><dd>李</dd><dd>3-4(周)</dd><b>B</b></dl></td></tr>" +
        "<tr><td class='left1'>星期一</td></tr>".repeat(6) + "</table>",
        listOf(JwCourse("农业", "B", "李", 3, 1, 2, 3, 4)))
    private val sdu = Page("sdu", "<table id='ysjddDataTableId'>$sduHeader" +
        row("序号", "代码", "专题", "类别", "学分", "院系", "班级", "甲", "1,3周", "3", "1", "A") + "</table>",
        listOf(1, 3).map { JwCourse("专题", "A", "甲", 3, 1, 1, it, it) })

    /** 没有固定标识也能按表头和单元格结构识别的协议。 */
    private val structural = listOf(
        Page("bfa", "<table id='studentRecordTable'>" + row("课程", "教师", "周次", "星期", "节次", "教室") +
            row("专题", "甲", "1,3周", "3", "1,3", "A") + "</table>",
            listOf(1, 3).flatMap { node -> listOf(1, 3).map { JwCourse("专题", "A", "甲", 3, node, node, it, it) } }),
        sdu,
        jxau,
        Page("gdei", "<table>" + row("第1,3节",
            "<div><span>专题</span><div><span>第1,3周</span></div><i>类别</i><span>A</span><span>甲</span></div>") + "</table>",
            listOf(1, 3).flatMap { node -> listOf(1, 3).map { JwCourse("专题", "A", "甲", 1, node, node, it, it) } }),
        Page("nua", "<table><tr><th>表头</th></tr>" + row("专题", "甲", "学分", "1,3周 周三1,3", "A") + "</table>",
            listOf(1, 3).flatMap { node -> listOf(1, 3).map { JwCourse("专题", "A", "甲", 3, node, node, it, it) } }),
        Page("dhu", "<table>" + row("节次", *week) + row("一节", "专题 1,3周 甲 A", *blanks(6)) + "</table>",
            listOf(JwCourse("专题", "A", "甲", 1, 1, 1, 1, 3, 1))),
    )

    private val declaredOnly = listOf(
        Page("cdut", "<table class='tab1'><tr><td class='td1'>01周</td>" +
            "<td colspan='2'>地质学<span class='roomcss'>A101</span></td></tr></table>",
            listOf(JwCourse("地质学", "A101", "", 1, 1, 2, 1, 1))),
        Page("gzhuyjs", "<table class='tab_0'><tbody>" + row("表头").repeat(4) +
            row("上午", "<div>方法论<br>代码<br>培养环节<br>王<br>1-2周 1到2小节<br>研教楼</div>") + "</tbody></table>",
            listOf(JwCourse("方法论", "研教楼", "王", 1, 1, 2, 1, 2))),
        Page("ecjtu", "<table class='table_border'>" + row("节次", *week) +
            row("上午", "物理<br>李@B<br>3-4 1,2<br>", *blanks(6)) + "</table>",
            listOf(JwCourse("物理", "B", "李", 1, 1, 2, 3, 4))),
        Page("zptc", "<table id='kb'><tr><th>时间</th><th>周日</th></tr>" +
            row("", "<div class='pbtd' id='x1_1'>网络/每周/第1-2节[教学班][3-4]【张】【A】</div>") + "</table>",
            listOf(JwCourse("网络", "A", "张", 7, 1, 2, 3, 4))),
        Page("ctgu", "<table id='ctl00_MainContentPlaceHolder_GridScore'><tr><th>节次</th><th>周一</th></tr>" +
            row("一二节", "水利<br>A<br>第3-4周<br>每周<br>张") + "</table>",
            listOf(JwCourse("水利", "A", "张", 1, 1, 2, 3, 4))),
        Page("nyist", "<div class='course-content'><div class='name'>网络</div><div class='course-item-list'>" +
            "<div class='teacher'><p class='content'>张</p></div><div class='address'><p class='content'>A</p></div>" +
            "<div class='time'><p class='content'>第[3-4]周 周一 1-2节 08:00~09:30</p></div></div></div>",
            listOf(JwCourse("网络", "A", "张", 1, 1, 2, 3, 4, startTime = "08:00", endTime = "09:30"))),
        // 青果新版(佳木斯大学):离散单双周、超过常见上限的节次;倒置周次的块整条丢弃。
        Page("kingo_new", "<table id='mytable'>" + row("",
            "<div>实验课<br>张老师<br>1-5周(单),10-12周(双)[31-32节]<br>实训楼A101</div>" +
                "<div>坏课<br>教师<br>3-1周[1-2节]<br>未知地点</div>") + "</table>",
            listOf(JwCourse("实验课", "实训楼A101", "张老师", 2, 31, 32, 1, 5, 1),
                JwCourse("实验课", "实训楼A101", "张老师", 2, 31, 32, 10, 12, 2))),
    )

    private fun parse(type: String, html: String) = JwParserRegistry.parserFor(type, html).generateCourseList()

    @Test
    fun `each declared page keeps every field through parse, selection and import`() {
        val otherProtocol = """[{"courseName":"其他协议","weekday":1,"beginSection":1,"weeks":[1]}]"""
        for (page in structural + declaredOnly) {
            assertEquals(page.type, page.expected, parse(page.type, page.html))
            assertEquals(page.type, page.expected, JwParserRegistry.selectBest(page.html, page.type).first)
            assertEquals(page.type, page.expected, JwImportViewModel.parseHtmlStatic(page.html, page.type).first)
            // 青果新版允许通用裁决接手,其余协议不允许。
            if (page.type != JwProtocol.TYPE_KINGO_NEW) assertEquals("${page.type} 不得改用别的协议", emptyList<JwCourse>(),
                JwParserRegistry.selectBest(otherProtocol, page.type).first)
        }
    }

    @Test
    fun `structural tables survive renamed containers and surrounding tables`() {
        val menu = "<table id='menu'>" + row("菜单", "公告") + "</table>"
        for (page in structural) {
            val renamed = page.html.replace(Regex("table id='\\w+'"), "table id='renamed'")
            val other = renamed.replace("专题", "另一课").replace("农业", "另一课")
            for (html in listOf(renamed, menu + renamed, "<section>$renamed$menu</section>")) {
                assertEquals("${page.type} $html", page.expected, parse(page.type, html))
            }
            assertEquals("${page.type} 无课表", emptyList<JwCourse>(), parse(page.type, menu))
            assertEquals("${page.type} 相同布局只取一次", page.expected, parse(page.type, renamed + renamed))
            assertEquals("${page.type} 不同布局无法取舍", emptyList<JwCourse>(), parse(page.type, renamed + other))
            if (renamed != page.html) {
                assertEquals("${page.type} 固定标识优先", page.expected, parse(page.type, other + page.html))
            }
        }
        assertEquals(sdu.expected, parse("sdu", sdu.html.replace(sduHeader, "")))
        assertEquals(jxau.expected, parse("jxau", jxau.html.replace(" class='left1'", "")))
        assertEquals(jxau.expected, parse("jxau", jxau.html.replace(jxauTitle, jxauTitle.repeat(8))))
    }

    @Test
    fun `declared type selects its frame and an expired sibling frame blocks the import`() {
        val page = declaredOnly.first()
        val snapshots = FrameSnapshotList("https://example.edu.cn", 8, listOf(
            FrameSnapshot("(top)", null, 0, emptyList(), "<table id='kbtable'><tr><td>菜单</td></tr></table>", null),
            FrameSnapshot("courses", "/courses", 2, listOf("(top)", "main"), page.html, null),
        ))
        val frame = FrameTraversalTree.selectBestFrame(snapshots, declaredType = page.type)
        assertEquals(FrameCaptureStatus.OK, frame.status)
        assertEquals(listOf("(top)", "main", "courses"), frame.selectedFramePath)
        assertEquals(page.expected, parse(page.type, frame.html))
        val login = FrameSnapshot("login", "/login", 1, listOf("(top)"),
            "<script>window.parent.location.href='logout.aspx'</script>", null)
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED,
            FrameTraversalTree.selectBestFrame(snapshots.copy(frames = snapshots.frames + login), declaredType = page.type).status)
    }
}
