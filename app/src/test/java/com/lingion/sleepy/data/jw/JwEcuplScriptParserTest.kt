package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 时间脚本页：HHmm 时间对、十进制周次位图、起始日期换算。合成向量依据 WakeUp 6.6.2 的 o00000O0。 */
class JwEcuplScriptParserTest {
    private val sample = javaClass.classLoader!!.getResource("jw/ecupl_script_sample.html")!!.readText()
    private val sampleCourses = listOf(
        JwCourse("民法(总则)", "明法楼A101", "张教授", 1, 1, 2, 1, 16, startTime="08:00", endTime="09:40"),
        JwCourse("民法(总则)", "明法楼A101", "张教授", 4, 3, 4, 1, 16, startTime="10:00", endTime="11:40"),
        JwCourse("刑法", "明法楼A102", "李教授", 2, 3, 4, 1, 16, startTime="10:00", endTime="11:40"),
        JwCourse("法理学", "明法楼A103", "王老师", 3, 5, 5, 1, 16, startTime="11:50", endTime="12:35"),
    )

    private fun page(date: String = "2026-09-07", bitmap: String = "42", metadata: String = "") = """
        $metadata<script language="JavaScript">
        new CourseTable('2026-09-07',[[800,845],[900,945],[1900,1945],[1955,2040]]);
        var activity=newActivity("T1","甲老师","C01","法学(实验)(C01)","R1","A101","$date",$bitmap);
        addActivityByTime(activity,2,1900,2040);
        addActivityByTime(activity,5,800,945);
        </script>
    """.trimIndent()

    private fun lessons(lastWeek: Int, name: String = "法学(实验)", room: String = "A101", teacher: String = "甲老师", credit: Float = 0f) = listOf(
        JwCourse(name, room, teacher, 2, 3, 4, 1, lastWeek, 1, startTime="19:00", endTime="20:40", credit=credit),
        JwCourse(name, room, teacher, 5, 1, 2, 1, lastWeek, 1, startTime="08:00", endTime="09:45", credit=credit),
    )

    private fun parse(source: String) = JwEcuplScriptParser(source).generateCourseList()

    @Test fun `sample page keeps every activity slot`() {
        val parser = JwEcuplScriptParser(sample)
        assertEquals(sampleCourses, parser.generateCourseList())
        assertEquals(95, parser.confidence())
        assertEquals(listOf("ecupl-script:r5-newCourseTable", "ecupl-script:r6-timePairs(12)", "ecupl-script:r7-newActivity",
            "ecupl-script:script-language-javascript"), parser.matchedFeatures())
        val other = JwEcuplScriptParser("<html><body><script>alert('hello');</script></body></html>")
        assertEquals(emptyList<JwCourse>(), other.generateCourseList())
        assertEquals(0, other.confidence())
        assertEquals(listOf("guard:no-ecupl-script-markers"), other.matchedFeatures())
    }

    @Test fun `every import route agrees on evening times weeks and object methods`() {
        for ((message, source, courses) in listOf(
            Triple("位图从零开始计周", page(), lessons(5)),
            Triple("日期早一天时按周向下取整", page("2026-09-06", "20"), lessons(3)),
            Triple("对象方法且脚本没有语言属性", page().replace(" language=\"JavaScript\"", "")
                .replace("var activity=newActivity", "var activity=table0.newActivity")
                .replace("addActivityByTime(", "table0.addActivityByTime("), lessons(5)),
        )) {
            assertEquals(message, courses, parse(source))
            assertEquals(message, courses, JwClassicEamsParser(source).generateCourseList())
            assertEquals(message, courses, JwParserRegistry.selectBest(source).first)
            for (type in listOf(JwProtocol.TYPE_CLASSIC_EAMS, JwProtocol.TYPE_ECUPL))
                assertEquals("$message $type", courses, JwImportViewModel.parseHtmlStatic(source, type).first)
        }
    }

    @Test fun `metadata headers preserve name credit teacher and location note`() {
        val metadata = """<table class="listTable"><tr><td>学分</td><td>备注</td><td>课程序号</td><td>教师</td><td>课程名称</td></tr>
            <tr><td>2.5</td><td>地点调整为B楼</td><td>C01</td><td>乙老师</td><td>法学实训</td></tr></table>"""
        assertEquals(lessons(5, "法学实训", "A101 (地点调整为B楼)", "甲老师 (乙老师)", 2.5f), parse(page(metadata=metadata)))
    }

    @Test fun `renamed or unassigned activity binds only its own slots`() {
        val renamed = sample.replace(Regex("""\bactivity\b"""), "教学活动").replace("addActivityByTime(教学活动,1,800,940);",
            "addActivityByTime(历史教学活动,7,800,940);addActivityByTime(教学活动,1,800,940);")
        assertEquals("改名后只认自己的时段", sampleCourses, parse(renamed))
        val declared = sample.replace("var activity;", "let 当前活动;").replace("addActivityByTime(activity,", "addActivityByTime(当前活动,")
        assertEquals("只有声明的中文变量名", sampleCourses, parse(declared))
        val unrelated = "<script language=\"JavaScript\">newActivity(\"bad\",\"bad\",\"x\",\"bad\",\"x\",\"bad\",\"2024-02-26\",131070);addActivityByTime(activity,7,480,525);</script>"
        assertEquals("另一脚本的活动不串入", sampleCourses, parse(unrelated + sample))
    }

    @Test fun `classic routing keeps an activity whose room is empty`() {
        val source = sample.replace("\"明法楼A101\"", "\"\"").replace("newActivity(\"C001\"", "newActivity(  \"C001\"")
        assertEquals(sampleCourses.map { if (it.name == "民法(总则)") it.copy(room="") else it },
            JwImportViewModel.parseHtmlStatic(source, JwProtocol.TYPE_CLASSIC_EAMS).first)
    }

    @Test fun `sparse bitmap keeps gaps and the date offset`() {
        val source = sample.replace("\"2024-02-26\",131070", "\"2024-03-04\",42")
        assertEquals(sampleCourses.map { it.copy(startWeek=2, endWeek=6, type=2) }, parse(source))
    }

    @Test fun `invalid minutes unknown periods and overflowing bitmaps invent no lessons`() {
        assertEquals("时段起点不在作息内", sampleCourses.drop(1), parse(sample.replace("activity,1,800,940", "activity,1,801,940")))
        for ((message, source) in listOf(
            "位图溢出" to sample.replace("131070", "18446744073709551616"),
            "分钟非法" to page().replace("845", "899"),
        )) assertEquals(message, emptyList<JwCourse>(), parse(source))
        val unbound = page().replace("[[800,845],[900,945],[1900,1945],[1955,2040]]", "[]")
        assertEquals("作息为空", emptyList<JwCourse>(), JwClassicEamsParser(unbound).generateCourseList())
    }
}
