package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 用脚本写入单元格或变量的课表页:西建大研究生、清华、国科大。 */
class JwScriptAssignedPageTest {

    @Test
    fun `XAUAT lessons follow the cell that receives the write`() {
        val detail = "课程:结构2<br>编号:A1<br>教师：陈（主讲）<br>地点-主楼(第2-6周 双周)"
        fun write(cell: String, text: String = detail) = "$cell.innerHTML += ${JSONObject.quote(text)};"
        val get = "document.getElementById('td_3_47')"
        val lesson = JwCourse("结构2", "主楼", "陈", 3, 7, 7, 2, 6, 2)
        for ((script, expected) in listOf(
            "const banner='欢迎';</script><script>const cell=$get;${write("cell")}" to listOf(lesson),
            "var menu=document.getElementById('td_1_41'); var tip='td_2_42'; var td=$get;${write("td")}" to listOf(lesson),
            "let cell=$get; /* td_1_41 */ ${write("cell ")}${write("cell", detail.replace("结构2", "另一课"))}" to
                listOf(lesson, lesson.copy(name = "另一课")),
            "view . cell=$get;const alias=view.cell;${write("alias ")}" to listOf(lesson),
            "let cell=$get;cell=null;${write("cell")}" to emptyList(),
        )) assertEquals(script, expected, JwParserRegistry.parserFor("xauat_post", "<script>$script</script>").generateCourseList())
    }

    @Test
    fun `THU courses do not depend on the output buffer name`() {
        val source = javaClass.classLoader!!.getResource("jw_fixtures/thu/zhkbcx-courses.sample.html")!!.readText()
        val expected = JwThuparser(source).generateCourseList()
        assertEquals(5, expected.size)
        for (buffer in listOf("课程内容", "markup$", "re\u0301sultat")) {
            val changed = source.replace("strHTML1", "课程详情").replace("strHTML", buffer)
            assertEquals(buffer, expected, JwParserRegistry.selectBest(changed, "thu").first)
        }
    }

    @Test
    fun `UCAS finds its course time list inside other objects`() {
        val list = """courseTimeList:[{"courseName":"专题","coursePlace":"A","courseWeek":5,"courseTime":8193}]"""
        val expected = JwUcasParser("{\"courseTimeList\":${list.substringAfter(':')}}").generateCourseList()
        assertEquals(listOf("专题", "A"), expected.first().run { listOf(name, room) })
        for (script in listOf("const menu={unrelated:true};const payload={$list};", "const payload={nested:{$list}};")) {
            assertEquals(script, expected, JwUcasParser("<script>$script</script>").generateCourseList())
        }
    }
}
