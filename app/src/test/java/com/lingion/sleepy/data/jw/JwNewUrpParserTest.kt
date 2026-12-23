package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新版 URP：dateList 嵌套形态与 skzc 位图扁平数组形态（含二维分组、网页脚本内嵌）。 */
class JwNewUrpParserTest {
    private fun nested(name: String = "实验", day: Int = 2, node: Int = 3, length: Int = 2, bits: String = "10101") =
        """{"courseName":"$name","attendClassTeacher":"张/李","timeAndPlaceList":[{"classDay":$day,"classSessions":$node,"continuingSession":$length,"classWeek":"$bits","campusName":"东校区","teachingBuildingName":"A楼","classroomName":"301"}]}"""

    private fun flat(name: String, day: Int, node: Int, bits: String) =
        """{"kcm":"$name","jsm":"张/李","jxlm":"A楼","jasm":"301","cxjc":2,"id":{"skxq":$day,"skjc":$node,"skzc":"$bits"}}"""

    private fun root(vararg groups: String) = """{"dateList":[${groups.joinToString(",") { "{\"selectCourseList\":[$it]}" }}]}"""

    private fun assertRoutes(source: String, expected: List<JwCourse>) {
        assertEquals("direct", expected, JwNewUrpParser(source).generateCourseList())
        assertEquals("declared", expected, JwParserRegistry.selectBest(source, "urp_new").first)
        assertEquals("screen", expected, JwImportViewModel.parseHtmlStatic(source, "urp_new").first)
        assertEquals("automatic", expected, JwParserRegistry.selectBest(source).first)
    }

    private fun flatMath(bits: String) = """[{"kcm":"A","cxjc":1,"id":{"skxq":1,"skjc":1,"skzc":"$bits"}}]"""

    @Test fun `all dateList groups preserve their own course coordinates and fields`() {
        val source = root(nested(), nested("周日讨论", 7, 7, 3, "01010"))
        assertRoutes(source, listOf(
            JwCourse("实验", "东校区A楼301", "张/李", 2, 3, 4, 1, 5, 1),
            JwCourse("周日讨论", "东校区A楼301", "张/李", 7, 7, 9, 2, 4, 2),
        ))
    }

    @Test fun `empty and malformed groups cannot hide later valid groups`() {
        val valid = root(nested()).substringAfter("\"dateList\":[").dropLast(2)
        val source = """{"dateList":[null,{},"",{"selectCourseList":[null]},$valid]}"""
        assertRoutes(source, listOf(JwCourse("实验", "东校区A楼301", "张/李", 2, 3, 4, 1, 5, 1)))
    }

    @Test fun `invalid coordinates are rejected in both variants`() {
        for (value in listOf(null, "bad", "0", "-1", "2147483647", "1.5")) {
            for (field in listOf("classDay", "classSessions", "continuingSession")) {
                val course = JSONObject(nested())
                val time = course.getJSONArray("timeAndPlaceList").getJSONObject(0)
                if (value == null) time.remove(field) else time.put(field, value)
                assertEquals("$field=$value", emptyList<JwCourse>(), JwNewUrpParser(root(course.toString())).generateCourseList())
            }
            for (field in listOf("skxq", "skjc", "cxjc")) {
                val row = JSONObject(flat("实验", 2, 3, "10101"))
                val target = if (field == "cxjc") row else row.getJSONObject("id")
                if (value == null) target.remove(field) else target.put(field, value)
                assertEquals("$field=$value", emptyList<JwCourse>(), JwNewUrpSuperParser("[[$row]]").generateCourseList())
            }
        }
        assertRoutes(root(nested(name = "")), emptyList())
    }

    @Test fun `real two dimensional URP array retains every inner group`() {
        val source = "[[],[${flat("实验", 2, 3, "10101")}],[],[${flat("周日讨论", 7, 7, "01010")}]]"
        val expected = listOf(
            JwCourse("实验", "A楼301", "张/李", 2, 3, 4, 1, 5, 1),
            JwCourse("周日讨论", "A楼301", "张/李", 7, 7, 8, 2, 4, 2),
        )
        assertRoutes(source, expected)
        assertEquals(expected, JwNewUrpSuperParser(source).generateCourseList())
        assertEquals(expected, JwNewUrpSuperParser("<script>window.table=$source;</script>").generateCourseList())
        assertEquals(JSONArray(source).toString(), JSONArray(JwNewUrpSuperParser(source).extractJsonArrayForTest(source)).toString())
    }

    @Test fun `nested JSON marker in page text cannot hide actual script data`() {
        val source = "<p>dateList 是课表字段</p><script>window.table=${root(nested())};</script>"
        assertRoutes(source, listOf(JwCourse("实验", "东校区A楼301", "张/李", 2, 3, 4, 1, 5, 1)))
    }

    @Test fun `DEX URP ajax factory alias reaches both nested and two dimensional variants`() {
        for (source in listOf(root(nested()), "[[${flat("实验", 2, 3, "10101")}]]")) {
            val expected = JwNewUrpParser(source).generateCourseList()
            assertEquals(expected, JwParserRegistry.parserFor("urp_new_ajax", source).generateCourseList())
            assertEquals(expected, JwParserRegistry.selectBest(source, "urp_new_ajax").first)
            assertEquals(expected, JwImportViewModel.parseHtmlStatic(source, "urp_new_ajax").first)
        }
    }

    /** WenqiOfficial/SHOU-URP-AiSchedule（c0a330f3）的 parser.js：课名 coureName 写在每个时间项里，教师写在父级。 */
    @Test fun `nested coureName names each arrangement only when the top level name is blank`() {
        val source = """{"dateList":[{"selectCourseList":[
            {"attendClassTeacher":" 张／李 ","timeAndPlaceList":[
                {"coureName":" 海洋实验 ","classDay":"2","classSessions":"7","continuingSession":"2","classWeek":"10101","campusName":"临港","teachingBuildingName":"实验楼","classroomName":"301"},
                {"coureName":" 海洋讨论 ","classDay":7,"classSessions":3,"continuingSession":1,"classWeek":"0100101","campusName":"军工路","teachingBuildingName":"A楼","classroomName":"201"}
            ]},
            {"courseName":" 顶层名称 ","attendClassTeacher":"教师甲","timeAndPlaceList":[
                {"coureName":"另一名称","classDay":3,"classSessions":11,"continuingSession":3,"classWeek":"010101","campusName":"东","teachingBuildingName":"B","classroomName":"502"}
            ]},
            {"courseName":" ","attendClassTeacher":"教师乙","timeAndPlaceList":[
                {"coureName":"实验","classDay":1,"classSessions":1,"continuingSession":1,"classWeek":"1","classroomName":"A"},
                {"classDay":2,"classSessions":3,"continuingSession":1,"classWeek":"1","classroomName":"B"},
                {"coureName":" ","classDay":3,"classSessions":5,"continuingSession":1,"classWeek":"1","classroomName":"C"}
            ]}
        ]}]}"""
        assertEquals(listOf(
            JwCourse("海洋实验", "临港实验楼301", "张／李", 2, 7, 8, 1, 5, 1),
            JwCourse("海洋讨论", "军工路A楼201", "张／李", 7, 3, 3, 2, 2),
            JwCourse("海洋讨论", "军工路A楼201", "张／李", 7, 3, 3, 5, 7, 1),
            JwCourse("顶层名称", "东B502", "教师甲", 3, 11, 13, 2, 6, 2),
            JwCourse("实验", "A", "教师乙", 1, 1, 1, 1, 1),
        ), JwNewUrpParser(source).generateCourseList())
    }

    @Test fun `flat array fixture is complete through detection and every import route`() {
        val json = jwClasspathText("jw/new-urp-super/sample-flat-array.json")
        val expected = listOf(
        JwCourse("高等数学", "主教学楼A301", "张教授", 1, 1, 2, 1, 20),
        JwCourse("线性代数", "主教学楼A302", "李老师", 2, 3, 4, 1, 19, 1),
        JwCourse("数据结构", "信息楼B205", "王教授", 3, 5, 7, 1, 15),
        JwCourse("英语", "文科楼C101", "外教", 4, 11, 11, 1, 14),
        JwCourse("体育", "体育馆操场", "教练", 5, 9, 9, 1, 10),
    )
        val parser = JwNewUrpSuperParser(json)
        assertEquals(expected, parser.generateCourseList())
        assertTrue(parser.confidence() > 0)
        assertTrue(parser.matchedFeatures().containsAll(listOf("skzc", "id", "kcm")))
        assertEquals("用户选了新版 URP 时也要能读扁平数组", expected, JwImportViewModel.parseHtmlStatic(json, JwProtocol.TYPE_URP_NEW).first)
        assertEquals(expected, JwImportViewModel.tryAllParsersForTest(json))
        assertEquals(JwProtocol.TYPE_NEW_URP_SUPER, JwImportViewModel.detectProtocolForTest(json, null))
        assertEquals("空学期仍是这个协议", JwProtocol.TYPE_NEW_URP_SUPER, JwImportViewModel.detectProtocolFromHtmlForTest(flatMath("000")))
    }

    @Test fun `script payload is found behind hostile brackets and irrelevant arrays`() {
        val payload = """[{"kcm":"数学[实验]","jsm":"老师","cxjc":2,"extra":[1,2],"id":{"skxq":1,"skjc":3,"skzc":"101"}}]"""
        fun deep(depth: Int, core: String) = "[".repeat(depth) + core + "]".repeat(depth)
        for ((label, source) in linkedMapOf(
            "大量不闭合方括号" to "<div>" + "[".repeat(15000) + "</div><script>window.table=$payload;</script>",
            "属性里的引号和无关数组" to """<div data-note="odd [ quote" data-other='x'>[1,2]</div><script>const unrelated=[{"x":1}];window.table=$payload;</script>""",
            "深层无关数组" to "<script>const other=${deep(2000, "0")};window.table=$payload;</script>",
            "深层关键字数组缺少 id" to deep(10000, """{"kcm":"x","skzc":"1"}""") + payload,
            "深层关键字数组的 id 不是对象" to deep(4000, """{"kcm":"x","skzc":"1","id":0}""") + payload,
        )) assertEquals(label, listOf(JwCourse("数学[实验]", "", "老师", 1, 3, 4, 1, 3, 1)), JwNewUrpSuperParser(source).generateCourseList())
    }

    @Test
    fun `all eight-week bitmaps remain lossless in both URP variants`() {
        fun nested(bits: String) = """{"dateList":[{"selectCourseList":[{"courseName":"A","timeAndPlaceList":[{"classDay":1,"classSessions":1,"continuingSession":1,"classWeek":"$bits"}]}]}]}"""
        for (mask in 0..255) {
            val bits = (0..7).joinToString("") { if (mask and (1 shl it) != 0) "1" else "0" }
            val expected = (1..8).filter { bits[it - 1] == '1' }.toSet()
            val variants = listOf(
                JwNewUrpSuperParser(flatMath(bits)).generateCourseList(),
                JwNewUrpParser(nested(bits)).generateCourseList()
            )
            for (courses in variants) {
                val actual = courses.flatMap { course ->
                    (course.startWeek..course.endWeek).filter { week ->
                        course.type == 0 || (course.type == 1 && week % 2 == 1) ||
                            (course.type == 2 && week % 2 == 0)
                    }
                }.toSet()
                assertEquals("bitmap=$bits", expected, actual)
            }
        }
    }

    @Test fun `invalid bitmap empty text and unrelated pages produce nothing`() {
        assertEquals("超过六十周仍有效", listOf(1 to 61), JwNewUrpSuperParser(flatMath("1".repeat(61))).generateCourseList().map { it.startWeek to it.endWeek })
        for (source in listOf("", "<html><body>not json</body></html>", flatMath("10X"), flatMath("1".repeat(367)))) {
            assertEquals(source, emptyList<JwCourse>(), JwNewUrpSuperParser(source).generateCourseList())
        }
        assertRoutes(root(nested(bits = "10X")), emptyList())
    }
}
