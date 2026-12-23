package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 华东政法大学年表：TaskActivity 给出星期、节次和位图，明细表只补课程名、教师、学分和备注。 */
class JwEcuplParserTest {
    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream("jw/$name")!!.bufferedReader().use { it.readText() }

    private fun page(year: Int, origin: Int, indices: Set<Int>) = """
        <script>var table0=new CourseTable($year,84); var unitCount=12;
        activity=new TaskActivity("T1","甲","C1","法学(一)(C1)","R1","A101","${(0..53).joinToString("") { if (it in indices) "1" else "0" }}");
        index=2*unitCount+4; index=2*unitCount+5; table0.marshalTable($origin,1,20);</script>
        <table class="listTable"><tr><td>课程序号</td><td>课程名称</td><td>教师</td><td>学分</td><td>备注</td></tr>
        <tr><td>C1</td><td>法学(一)</td><td>乙</td><td>2.5</td><td>分组教学</td></tr></table>
    """

    private fun expected(vararg weeks: Int) = weeks.map {
        JwCourse("法学(一)", "A101", "乙", 3, 5, 6, it, it, credit=2.5f, note="分组教学")
    }

    @Test fun `sample page keeps every detail field`() {
        val parser = JwEcuplParser(res("ecupl_sample.html"))
        assertEquals((1..16).map { JwCourse("民法(总则)", "明法楼A101", "张教授", 1, 1, 1, it, it, credit=3f, note="1-16每周") },
            parser.generateCourseList())
        assertEquals(100, parser.confidence())
        assertEquals(listOf("ecupl:annual-week-origin", "ecupl:r1-listTable", "ecupl:r3-courseName", "ecupl:r4-teacher",
            "ecupl:r9-weekRange", "ecupl:r10-section"), parser.matchedFeatures())
    }

    @Test fun `metadata without an activity never invents coordinates`() {
        val parser = JwEcuplParser(res("ecupl_metadata_only.html"))
        assertEquals(emptyList<JwCourse>(), parser.generateCourseList())
        assertEquals(95, parser.confidence())
        val empty = JwEcuplParser("<html><body></body></html>")
        assertEquals(emptyList<JwCourse>(), empty.generateCourseList())
        assertEquals(0, empty.confidence())
        assertEquals(listOf("guard:no-ecupl-markers"), empty.matchedFeatures())
    }

    @Test fun `annual bitmap follows the marshal origin across the year end`() {
        for ((message, source, weeks) in listOf(
            Triple("学期从当年位图起点开始", page(2024, 36, setOf(35, 37)), intArrayOf(1, 3)),
            Triple("次年位图接到本学期后面", page(2024, 50, setOf(3, 5)), intArrayOf(7, 9)),
            Triple("年末为星期六时多一个日历周", page(2022, 50, setOf(3, 5)), intArrayOf(8, 10)),
        )) assertEquals(message, expected(*weeks), JwEcuplParser(source).generateCourseList())
    }

    @Test fun `annual page wins on every import route even when another script timetable exists`() {
        val annual = page(2024, 36, setOf(35, 37))
        assertEquals(expected(1, 3), JwParserRegistry.selectBest(annual).first)
        assertEquals(expected(1, 3), JwImportViewModel.parseHtmlStatic(annual, JwProtocol.TYPE_ECUPL).first)
        val script = """<script language="JavaScript">new CourseTable('2026-09-07',[[800,845]]);
            var activity=newActivity("T1","甲","C2","另一课(02)","R1","A101","2026-09-07",2);
            addActivityByTime(activity,1,800,845);</script>"""
        assertTrue(JwEcuplScriptParser(annual + script).generateCourseList().isNotEmpty())
        assertEquals(expected(1, 3), JwEcuplSuperParser(annual + script).generateCourseList())
    }
}
