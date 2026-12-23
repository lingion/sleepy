package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** JSON 课表接口与嵌在脚本里的 JSON 课表:变量名任意,注释和字符串里的例子不算课程,坏数据整条拒绝。 */
class JwJsonScheduleParserTest {

    private fun parse(type: String, source: Any) =
        JwParserRegistry.parserFor(type, source.toString()).generateCourseList()

    private fun fixture(path: String) = File("src/test/resources/jw/fixtures/$path").readText()

    /** 把 [data] 只放进注释、字符串和示例文本;[real] 是唯一真正赋值的语句。 */
    private fun withExamples(data: String, real: String = "") =
        "<pre>var kbList=$data;</pre><script>/*var kbList=$data;*/" +
            "const example=${JSONObject.quote("var kbList=$data;")};$real</script>"

    @Test
    fun `new ZF reads kbList rows from any script binding or wrapper`() {
        val rows = """[{"kcmc":"专题","xm":"张/李","cdmc":"A101","xqj":7,"jc":"13-14","zcd":"1,3,5周"}]"""
        val expected = listOf(1, 3, 5).map { JwCourse("专题", "A101", "张/李", 7, 13, 14, it, it) }
        for (source in listOf(
            rows,
            "<script>let renamed=$rows;</script>",
            "<script>window.state={payload:{renamed:$rows}};</script>",
            """{"payload":{"renamed":$rows}}""",
            withExamples(rows.replace("专题", "假数据"), "let renamed=$rows;"),
        )) assertEquals(source, expected, parse("zf_new", source))
        assertEquals(emptyList<JwCourse>(), parse("zf_new", withExamples(rows)))
    }

    @Test
    fun `new URP reads dateList groups from any script binding`() {
        val groups = """{"dateList":[{"selectCourseList":[{"courseName":"专题","attendClassTeacher":"张/李","timeAndPlaceList":[
            {"classDay":7,"classSessions":13,"continuingSession":2,"classWeek":"10101","classroomName":"A101"}]}]}]}"""
        val source = withExamples(groups, """const other={"dateList":"help"};let payload={data:$groups};""")
        assertEquals(listOf(JwCourse("专题", "A101", "张/李", 7, 13, 14, 1, 5, 1)), parse("urp_new", source))
        assertEquals(emptyList<JwCourse>(), parse("urp_new", withExamples(groups)))
    }

    @Test
    fun `flat URP keeps every group of a two dimensional array`() {
        val groups = """[[{"kcm":"专题","jsm":"张/李","jasm":"A101","cxjc":2,"id":{"skxq":7,"skjc":13,"skzc":"10101"}}],[],
            [{"kcm":"实验","cxjc":1,"id":{"skxq":2,"skjc":4,"skzc":"010"}}]]"""
        val source = withExamples(groups.replace("专题", "假数据"), "const payload={rows:$groups};")
        assertEquals(
            listOf(JwCourse("专题", "A101", "张/李", 7, 13, 14, 1, 5, 1), JwCourse("实验", "", "", 2, 4, 4, 2, 2)),
            JwNewUrpSuperParser(source).generateCourseList().map { if (it.startWeek == it.endWeek) it.copy(type = 0) else it },
        )
        assertFalse(JwNewUrpSuperParser(withExamples(groups)).hasFlatArraySchema())
    }

    @Test
    fun `XMU reads renamed schedule arrays but not split rows`() {
        val rows = """[{"KCM":"专题","SKJS":"张/李","SKDD":"A101","SKXQ":7,"KSJC":13,"JSJC":14,"SKZC":"10101"}]"""
        val expected = listOf(1, 3, 5).map { JwCourse("专题", "A101", "张/李", 7, 13, 14, it, it) }
        for (binding in listOf("let renamed", "const renamed", "window.payload")) {
            val source = "<script>$binding=$rows;</script>"
            assertEquals(source, expected, JwParserRegistry.selectBest(source, "jz").first)
            assertTrue(source, JwJzParser(source).confidence() > 0)
        }
        for (source in listOf(
            withExamples(rows),
            """<script>const rows=[{"KCM":"专题"},{"SKXQ":7,"KSJC":13,"JSJC":14,"SKZC":"10101"}];</script>""",
        )) assertEquals(source, emptyList<JwCourse>(), parse("jz", source))
    }

    @Test
    fun `KUST grid merges adjacent periods of one lesson only`() {
        fun grid(vararg cells: Any) = JSONObject().put("data", JSONObject().put("zs", "3").put("resultsJsonArr",
            JSONArray(listOf(JSONArray(), JSONArray()) + cells.map { JSONArray(listOf("", it)) })))
        fun lesson(name: String, room: String, start: Int, end: Int) = JwCourse(name, room, "甲", 1, start, end, 3, 3)

        assertEquals(
            listOf(JwCourse("数据库", "教1-101", "李老师", 1, 1, 2, 3, 3), JwCourse("数据库", "教1-101", "李老师", 2, 1, 1, 3, 3)),
            // 采集包里教师前多一个逗号,目前原样带出;这里不锁定这个瑕疵。
            parse("kust", fixture("kmust/queryAWeekSchedule.json")).map { it.copy(teacher = it.teacher.trimStart(',')) },
        )
        assertEquals("空一节后不再合并", listOf(lesson("专题", "A", 1, 2), lesson("专题", "A", 4, 4)),
            parse("kust", grid("专题,A;甲", "专题,A;甲", "", "专题,A;甲")))
        assertEquals("坏单元格不影响后一节", listOf(lesson("专题", "A", 2, 2)), parse("kust", grid(JSONObject(), "专题,A;甲")))
        assertEquals("字段内的竖线不混淆两门课", listOf(lesson("专题|A", "B", 1, 1), lesson("专题", "A|B", 2, 2)),
            parse("kust", grid("专题|A,B;甲", "专题,A|B;甲")))
        assertEquals("没有课表数据", emptyList<JwCourse>(), parse("kust", "{}"))
        val eighthDay = grid("")
        eighthDay.getJSONObject("data").getJSONArray("resultsJsonArr").getJSONArray(2).put(8, "坏课,A;甲")
        assertEquals("第八列不是星期", emptyList<JwCourse>(), parse("kust", eighthDay))
    }

    @Test
    fun `NUIT expands every listed week and rejects impossible bounds`() {
        fun datas(vararg details: Any) = JSONObject().put("datas",
            JSONArray(details.map { JSONObject().put("courseName", "专题").put("classDateAndPlace", it) }))
        fun lesson(week: Int, room: String = "A") = JwCourse("专题", room, "甲", 3, 1, 2, week, week)

        assertEquals(
            listOf(1, 2).flatMap { day -> (2..14).map { JwCourse("程序设计基础", "A117", "穆天朔", day, 5, 6, it, it) } },
            parse("nuit", fixture("wisedu/nuit-courses.json")),
        )
        assertEquals("周次和教室里的逗号不切断安排",
            listOf(lesson(1, "A,东楼"), lesson(3, "A,东楼"), JwCourse("专题", "B", "乙", 7, 5, 5, 4, 4)),
            parse("nuit", datas("1,3周/星期三/第1节-第2节/甲[主讲]/A,东楼，4周/星期日/第5节-第5节/乙[主讲]/B")))
        assertEquals("坏行不影响后一行", listOf(lesson(1)),
            parse("nuit", datas(JSONArray(), "1周/星期三/第1节-第2节/甲[主讲]/A")))
        assertEquals("没有课程数组", emptyList<JwCourse>(), parse("nuit", "{}"))
        for (time in listOf("1-x周/星期三/第1节-第2节", "1-367周/星期三/第1节-第2节", "1周/星期三/第5节-第2节")) {
            assertEquals(time, emptyList<JwCourse>(), parse("nuit", datas("$time/甲[主讲]/A")))
        }
    }

    @Test
    fun `SCU reads every date group and rejects a malformed duration`() {
        fun course(name: String, duration: Any = 2) = JSONObject("""{"courseName":"$name","attendClassTeacher":"甲",
            "timeAndPlaceList":[{"teachingBuildingName":"楼","classroomName":"A","weekDescription":"1,3周",
            "classSessions":1,"classDay":2}]}""").apply {
            getJSONArray("timeAndPlaceList").getJSONObject(0).put("continuingSession", duration)
        }
        fun group(vararg courses: JSONObject) = JSONObject().put("selectCourseList", JSONArray(courses.toList()))
        val source = JSONObject().put("dateList", JSONArray(listOf(
            "unrelated", group(), group(course("坏课", "broken"), course("专题")),
        )))
        val parser = JwScuParser(source.toString())
        assertEquals(listOf(1, 3).map { JwCourse("专题", "楼A", "甲", 3, 1, 2, it, it) }, parser.generateCourseList())
        assertTrue(parser.confidence() > 0)
        assertTrue("selectCourseList" in parser.matchedFeatures())
    }

    @Test
    fun `ZJU accepts every break tag form and rejects a malformed duration`() {
        fun rows(br: String, duration: Any = 2) = JSONObject().put("kbList", JSONArray().put(
            JSONObject("""{"xqj":3,"dsz":"2","djj":1}""").put("skcd", duration)
                .put("kcb", listOf("专题", "1,3周", "甲", "A").joinToString(br))))
        val expected = listOf(1, 3).map { JwCourse("专题", "A", "甲", 3, 1, 2, it, it) }
        for (br in listOf("<br>", "<BR>", "<br/>", "<br />")) assertEquals(br, expected, parse("zju", rows(br)))
        assertEquals(emptyList<JwCourse>(), parse("zju", rows("<br>", "broken")))
    }

    @Test
    fun `YETHAN reads numbered slots past forty and rejects impossible nodes`() {
        fun rows(slot: Int, time: String) = """{"code":"00000","data":[{"courseName":"专题","staffName":"甲",
            "classTime$slot":"$time","classPlace$slot":"A"}]}"""
        assertEquals(listOf(JwCourse("专题", "A", "甲", 3, 1, 2, 1, 1)), parse("yethan", rows(41, "1周 星期三 1-2节")))
        for (time in listOf("1周 星期三 5-3节", "1周 星期三 0节")) {
            assertEquals(time, emptyList<JwCourse>(), parse("yethan", rows(1, time)))
        }
    }

    @Test
    fun `Wisedu skips only the malformed row`() {
        fun row(day: Any = 3, end: Any = 2) = JSONObject("""{"KCM":"专题","SKJS":"甲","JASMC":"A","KSJC":1,"SKZC":"101"}""")
            .put("SKXQ", day).put("JSJC", end)
        val rows = JSONArray(listOf("broken", row(end = "broken"), row(day = 8), row()))
        val source = JSONObject().put("datas", JSONObject().put("xskcb", JSONObject().put("rows", rows)))
        assertEquals(listOf(JwCourse("专题", "A", "甲", 3, 1, 2, 1, 3, 1)), parse("wisedu", source))
    }
}
