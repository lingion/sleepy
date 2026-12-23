// THU (清华大学 zhjwxk.cic.tsinghua.edu.cn) parser test — wakeup-parity-thu-2026-10-06 SOP v1.11
package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus
import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import com.lingion.sleepy.ui.screen.imports.FrameSnapshotList
import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 清华大学整体课表脚本。学期日历的采集与信封见 JwThuCalendarCaptureTest。
 * fixture 为按固定 Starrah 脚本形态人工构造；非登录后真实回包。
 */
class JwThuparserTest {
    private val none = emptyList<JwCourse>()
    private val sample = javaClass.classLoader!!.getResource("jw_fixtures/thu/zhkbcx-courses.sample.html")!!.readText()
    private val sampleCourses = listOf(
        JwCourse("高等数学", "六教6A201", "张三", 1, 1, 2, 1, 8),
        JwCourse("大学物理", "主楼401", "李四", 3, 3, 5, 1, 16),
        JwCourse("英语", "三教305", "王五", 5, 10, 11, 1, 16, 1),
        JwCourse("体育", "操场", "赵六", 2, 6, 7, 2, 16, 2),
        JwCourse("数据结构", "主楼510", "孙七", 4, 6, 7, 3, 15, 1),
    )

    private fun normal(name: String, weeks: String, big: Int = 2, day: Int = 3, id: String = "ABCDEFG1", room: String = "A", teacher: String = "王") = """
        strHTML += "<a class='mainHref' href='page?x=1234567890;$id'>";
        strHTML += "<b>$name</b>";
        strHTML1 += "；$teacher"; strHTML1 += "；必修"; strHTML1 += "；$weeks"; strHTML1 += "；$room";
        document.getElementById('a${big}_$day').innerHTML += strHTML;
    """
    private fun special(name: String, detail: String, big: Int = 1, day: Int = 7) = """
        strHTML = "<a class='blue_red_none' href='/x?p_id=ABCDEFG1'><b><font color='blue'>$name</font></b></a><font color='blue'>$detail</font>";
        document.getElementById('a${big}_$day').innerHTML += strHTML;
    """
    private fun metadata(vararg rows: String) = """var gridColumns=["课程名","任课教师","选课文字说明"]; var gridData=[${rows.joinToString(",")}];"""
    private fun html(body: String, metadata: String = "") = "<script>$metadata\nfunction setInitValue() {\n$body\n}\nEvent.observe(window,'load',setInitValue);</script>"
    private fun parse(body: String, metadata: String = "") = JwThuparser(html(body, metadata)).generateCourseList()
    private fun renamed(source: String) = source.replace("setInitValue", "renderSchedule").replace("strHTML1", "details").replace("strHTML", "courseMarkup")
        .replace("gridColumns", "headings").replace("gridData", "records").replace("var ", "const ")
    private fun assertCourses(label: String, courses: List<JwCourse>, skipped: Int, source: String) {
        val parser = JwThuparser(source)
        assertEquals(label, courses, parser.generateCourseList())
        assertEquals("$label 重复读取", courses, parser.generateCourseList())
        assertEquals("$label 跳过计数", skipped, parser.skippedCourseCount)
    }

    @Test fun `directory entry captures the frame and imports every fixture course`() {
        val school = JwImportViewModel.parseSchoolsJson(java.io.File("src/main/assets/schools.json").readText()).single { it.name == "清华大学" }
        assertEquals(JwProtocol.TYPE_THU to "https://zhjwxk.cic.tsinghua.edu.cn/", school.type to school.url)
        assertEquals(JwProtocol.TYPE_THU, JwImportViewModel.detectProtocolFromUrlForTest(school.url))
        val selected = FrameTraversalTree.selectBestFrame(FrameSnapshotList(school.url, 8, listOf(FrameSnapshot("(top)", school.url, 0, emptyList(), sample, null))))
        assertEquals(FrameCaptureStatus.OK, selected.status)
        assertTrue("thu-setInitValue-course-grid" in selected.matchedAnchors)
        assertEquals(sampleCourses, assertUndergradAJsonImportRoutes(school.type!!, selected.html))
        val parser = JwThuparser(sample)
        assertEquals(95, parser.confidence())
        assertEquals(listOf("thu:coordinate-schema", "thu:p_xnxq-form", "thu:setInitValue-block", "thu:strHTML-course-link", "thu:aN_M-innerHTML",
            "thu:xktype-必修/限选/任选", "thu:week-text-grammar").toSet(), parser.matchedFeatures().toSet() - "thu:login-or-sso-marker")
    }

    @Test fun `login page and unrelated scripts are not a timetable`() {
        val login = JwThuparser("<html><form action='/login'>TUNET CAS 登录</form></html>")
        assertEquals(none, login.generateCourseList())
        assertEquals(0, login.confidence())
        assertEquals(listOf("guard:login-only-no-setInitValue"), login.matchedFeatures())
        for (page in listOf("<form action='/login'>Please sign in</form>", sample.replace("mainHref", "otherHref")))
            assertFalse("thu-setInitValue-course-grid" in FrameTraversalTree.findAnchors(page))
    }

    @Test fun `function and buffers can be renamed with coordinate whitespace`() {
        val variant = renamed(sample).replace("getElementById(", "getElementById ( ").replace(").innerHTML", " ) . innerHTML")
        assertEquals(95, JwThuparser(variant).confidence())
        assertEquals(sampleCourses, JwParserRegistry.selectBest(variant, "thu").first)
        val noisy = renamed(html(normal("数学", "第1,3周"))).replace("details += \"；A\";", "noise += \"；无关地点\"; details += \"；A\";")
        assertEquals(listOf(1, 3).map { JwCourse("数学", "A", "王", 3, 3, 5, it, it) }, JwThuparser(noisy).generateCourseList())
    }

    @Test fun `every grid row maps to its lesson span and week markers cover the captured semester`() {
        val spans = listOf(1..2, 3..5, 6..7, 8..9, 10..11, 12..14)
        val body = spans.indices.joinToString("") { normal("全学期", "全周", it + 1, it + 1, "ABCDEFG$it") } +
            normal("后半", "后八周", 1, 7, "HALF0001") + normal("单周课", "单周", 2, 7, "ODD00001") + normal("双周课", "双周", 3, 7, "EVEN0001")
        assertEquals(spans.mapIndexed { index, span -> JwCourse("全学期", "A", "王", index + 1, span.first, span.last, 1, 18) } + listOf(
            JwCourse("后半", "A", "王", 7, 1, 2, 9, 18), JwCourse("单周课", "A", "王", 7, 3, 5, 1, 18, 1), JwCourse("双周课", "A", "王", 7, 6, 7, 2, 18, 2),
        ), JwThuScriptParser(html(body), """{"weekCount":18}""").generateCourseList())
    }

    @Test fun `later grid of the same course id reuses all fields`() {
        val source = html(normal("数学", "第1-3周") + "strHTML += \"<a href='page?p_id=ABCDEFG1'>\"; getElementById('a1_4').innerHTML += strHTML;")
        val expected = listOf(JwCourse("数学", "A", "王", 3, 3, 5, 1, 3), JwCourse("数学", "A", "王", 4, 1, 2, 1, 3))
        for (page in listOf(source, renamed(source))) assertEquals(expected, JwThuparser(page).generateCourseList())
        assertEquals("重新给出详情时整体替换", listOf(JwCourse("数学", "A", "王", 3, 3, 5, 1, 3), JwCourse("数学", "B", "李", 4, 1, 2, 5, 5)),
            parse(normal("数学", "第1-3周") + normal("数学", "第5周", 1, 4, room = "B", teacher = "李")))
    }

    @Test fun `metadata supplies teacher and note by course id or by an unambiguous name`() {
        val body = special("实验", "北大(A楼；第2,5周；时间：8：05-9：40)")
        fun want(teacher: String, note: String) = listOf(2, 5).map { JwCourse("实验", "A楼(北大)", teacher, 7, 1, 2, it, it, startTime = "08:05", endTime = "09:40", note = note) }
        fun linked(id: String) = "<a href='/x?p_id=$id'>实验</a>"
        val menu = """const menuHeadings=["编号","课程名"]; const menuRows=[["课程列表","无关"]];"""
        for ((label, meta, expected) in listOf(
            Triple("名称唯一", metadata("""["实验","李, 陈","必选, 甲[班]"]"""), want("李, 陈", "必选, 甲[班]")),
            Triple("同名两行无法区分", metadata("""["实验","甲","甲班"]""", """["实验","乙","乙班"]"""), want("", "")),
            Triple("同名但有课程号", metadata("""["${linked("ABCDEFG1")}","甲","甲班"]""", """["${linked("ABCDEFG2")}","乙","乙班"]"""), want("甲", "甲班")),
            Triple("前有无关数组", """const unrelated=[["菜单","无关教师","无关说明"]];""" + metadata("""["实验","李","必选"]"""), want("李", "必选")),
            Triple("列顺序不同且另有菜单表头", menu + """const headings=["任课教师","选课文字说明","课程名"]; const records=[["李","必选","实验"]];""", want("李", "必选")),
        )) {
            assertEquals(label, expected, parse(body, meta))
            assertEquals("$label 改名", expected, JwThuparser(renamed(html(body, meta))).generateCourseList())
        }
        assertEquals("脚本自带教师优先，说明仍取元数据", listOf(JwCourse("分析2", "A", "王", 3, 3, 5, 1, 1, note = "限选, 实验[甲]"), JwCourse("分析2", "A", "王", 3, 3, 5, 3, 4, note = "限选, 实验[甲]")),
            parse(normal("分析2", "第1,3-4周"), metadata("""["分析2","备选教师","限选, 实验[甲]"]""")))
    }

    @Test fun `missing optional fields stay empty and never consume the next course`() {
        assertCourses("缺地点", listOf(sampleCourses[0].copy(room = "")) + sampleCourses.drop(1), 0, sample.replace("strHTML1 += \"；六教6A201\";", ""))
        assertCourses("缺课程属性", sampleCourses, 0, sample.replaceFirst("strHTML1 += \"；必修\";", ""))
        val kept = listOf(JwCourse("保留2", "http://room", "李", 2, 1, 2, 5, 5))
        assertCourses("缺周次", kept, 1, html("strHTML += \"<a href='x;12345678'>\";strHTML += \"<b>缺周</b>\";document.getElementById('a1_1').innerHTML += strHTML;" +
            normal("保留2", "第5周", 1, 2, room = "http://room", teacher = "李")))
    }

    @Test fun `unusable records are skipped and counted once`() {
        for (week in listOf("第0-8周", "第8-3周", "第1-367周", "待定")) assertCourses(week, sampleCourses.drop(1), 1, sample.replace("前八周", week))
        assertCourses("缺坐标", sampleCourses.drop(1), 1, sample.replace("getElementById('a1_1').innerHTML += strHTML;", ""))
        assertCourses("末尾截断", sampleCourses, 1, sample.replace("Event.observe(window", "strHTML += \"<a class='mainHref' href='/syxk;ABCDEF12'>\";\nEvent.observe(window"))
        assertCourses("特殊课时间颠倒", none, 1, html(special("坏时间", "本校(A；第5周；时间：10:00-9:00)")))
        val undetailed = sample.replace("Event.observe(window", special("缺详情", "北大") + "Event.observe(window")
        assertCourses("特殊课没有详情", sampleCourses, 1, undetailed)
        assertTrue("thu:skipped-unsupported=1" in JwParserRegistry.selectBest(undetailed, "thu").second.first { it.type == "thu" }.matchedFeatures)
    }

    @Test fun `comments strings templates and other scripts cannot create courses`() {
        val body = normal("数学", "第1,3周")
        val (partial, sink) = body.substringBefore("document.") to body.substring(body.indexOf("document."))
        for (page in listOf("<script>/*$body*/</script>", "<script>${body.trim().lines().joinToString("\n") { "// $it" }}</script>",
            "<script>const example=${JSONObject.quote(body)};</script>", "<script>const example=`$body`;</script>",
            "<script>function setInitValue(){$partial}</script><script>$sink</script>"))
            assertEquals(page.take(40), none, JwThuparser(page).generateCourseList())
    }

    @Test fun `rescheduling moves the exact occurrence and suppresses the holiday replacement`() {
        val body = normal("周一课程", "第1-3周", 1, 1) + normal("周日课程", "第1-3周", 3, 7, "ABCDEFG2", "B", "李")
        assertEquals(listOf(JwCourse("周一课程", "A", "王", 1, 1, 2, 2, 2), JwCourse("周一课程", "A", "王", 7, 1, 2, 2, 2),
            JwCourse("周日课程", "B", "李", 7, 6, 7, 1, 1), JwCourse("周日课程", "B", "李", 7, 6, 7, 3, 3)),
            JwThuScriptParser(html(body), """{"weekCount":18,"reschedule":[[1,1,2,7],[3,1]]}""").generateCourseList())
        for (json in listOf("""{"weekCount":2.5}""", """{"reschedule":[[1,1,2]]}""", """{"reschedule":[[1,1,2,7],[1,1,3,7]]}"""))
            assertEquals(json, none, JwThuScriptParser(html(body), json).generateCourseList())
    }
}
