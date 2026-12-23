package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 复旦大学：本科 studentTableVms、研究生 results 两种接口，以及旧版 HTML 列表。 */
class JwFduParserTest {
    @Test fun `undergraduate units weeks and Sunday shift keep each arrangement`() {
        for ((source, expected) in listOf(
            undergraduate(activity("startUnit" to 1, "endUnit" to 2, "weekIndexes" to listOf(7, 1, 7)),
                activity("startUnit" to 5, "endUnit" to 6, "weekIndexes" to listOf(3))) to
                listOf(course(1, 1, 2, 1), course(1, 1, 2, 7), course(1, 5, 6, 3)),
            // 该接口的周日属于下一行星期，归到前一个以周一开头的教学周；第一周的周日因此没有对应周。
            undergraduate(activity("weekday" to 7, "weekIndexes" to listOf(1, 2, 4))) to listOf(course(7, 3, 4, 1), course(7, 3, 4, 3)),
            undergraduate(activity("weekday" to 7, "weekIndexes" to listOf(1))) to emptyList(),
            undergraduate(activity("weekday" to 6, "startUnit" to 366, "endUnit" to 366, "weekIndexes" to listOf(366))) to
                listOf(course(6, 366, 366, 366)),
            undergraduate(activity("teachers" to JSONObject.NULL, "room" to JSONObject.NULL)) to
                good.map { it.copy(room = "", teacher = "") },
        )) assertImportRoutes("fdu", source, expected)
        val parser = JwFduParser(undergraduate(activity()))
        assertEquals(100, parser.confidence())
        assertEquals(listOf("fdu-undergraduate-print-data"), parser.matchedFeatures())
    }

    @Test fun `postgraduate bitmap starts at week one and each record is one node`() {
        assertImportRoutes("fdu", postgraduate(
            pg("XQ" to 7, "KSJCDM" to 5, "ZCBH" to "10101", "JSJCDM" to 9),
            pg("KSJCDM" to 366, "ZCBH" to "0".repeat(365) + "1", "JSXM" to JSONObject.NULL, "JASMC" to JSONObject.NULL),
            pg("ZCBH" to ""), pg("ZCBH" to "000"),
        ), listOf(1, 3, 5).map { pgCourse(7, 5, it) } + pgCourse(2, 366, 366).copy(room = "", teacher = ""))
        val parser = JwFduParser(postgraduate(pg()))
        assertEquals(100, parser.confidence())
        assertEquals(listOf("fdu-postgraduate-results"), parser.matchedFeatures())
    }

    @Test fun `one invalid row never removes or replaces an independent good row`() {
        for (fields in listOf(
            "weekday" to 0, "weekday" to 8, "weekday" to "1", "weekday" to true, "weekday" to null,
            "startUnit" to 0, "startUnit" to 5, "startUnit" to 1.5, "startUnit" to null,
            "endUnit" to 367, "endUnit" to 2147483648L, "endUnit" to JSONObject.NULL, "endUnit" to "4", "endUnit" to null,
            "weekIndexes" to listOf(0, 3), "weekIndexes" to listOf(1, 367), "weekIndexes" to "1-3", "weekIndexes" to JSONObject.NULL,
            "weekIndexes" to listOf(1, "3"), "weekIndexes" to listOf(1, 2.5), "weekIndexes" to emptyList<Int>(), "weekIndexes" to null,
            "courseName" to " ", "courseName" to JSONObject(), "teachers" to "张老师", "teachers" to listOf(JSONObject()),
            "room" to JSONObject(),
        )) assertEquals(fields.toString(), good, parse(undergraduate(activity(fields), activity())))
        for (fields in listOf(
            "XQ" to 0, "XQ" to "2", "KSJCDM" to 0, "KSJCDM" to 367, "KSJCDM" to 1.5, "KSJCDM" to 2147483648L,
            "ZCBH" to "10x01", "ZCBH" to "1".repeat(367), "ZCBH" to 101, "ZCBH" to JSONObject.NULL,
            "JSXM" to listOf<String>(), "JASMC" to JSONObject(),
        )) assertEquals(fields.toString(), pgGood, parse(postgraduate(pg(fields), pg())))
        assertEquals(good, parse("""{"studentTableVms":[{"activities":[null,42,"invalid",${activity()}]}]}"""))
        assertEquals(pgGood, parse("""{"results":[null,42,"invalid",${pg()}]}"""))
    }

    /** 只认第一张学生课表；第一张为空时不能借用后一张，信封有歧义时整体拒绝。 */
    @Test fun `ambiguous unrelated and malformed envelopes are never timetables`() {
        val table = """{"activities":[${activity()}]}"""
        val valid = undergraduate(activity())
        assertEquals(good, parse("""{"studentTableVms":[$table,{"activities":[${activity("courseName" to "其他课表")}]}]}"""))
        assertEquals(emptyList<JwCourse>(), parse("""{"studentTableVms":[{"activities":[]},$table]}"""))
        for (source in listOf("{}", "[]", "null", "{broken}", """{"results":[]}""", """{"results":[{"KCMC":"成绩","XF":3,"CJ":"A"}]}""",
            table, """{"studentTableVm":$table}""", """{"data":{"studentTableVms":[$table]}}""",
            """{"studentTableVms":{},"results":[${pg()}]}""", """{"studentTableVms":[$table],"results":[${pg()}]}""",
            JSONObject().put("message", html("")).toString(),
            """{"studentTableVms":null}""", """{"studentTableVms":[]}""", """{"studentTableVms":[null]}""", """{"studentTableVms":[{},$table]}""",
            """{"studentTableVms":[{"activities":null}]}""", """{"studentTableVms":[{"activities":{}}]}""",
            "$valid trailing", valid.replace("\"studentTableVms\"", "studentTableVms"), valid.replace("\"courseName\"", "'courseName'"))) {
            val parser = JwFduParser(source)
            assertEquals(source, emptyList<JwCourse>(), parser.generateCourseList())
            assertEquals(source, 0, parser.confidence())
            assertEquals(source, emptyList<String>(), parser.matchedFeatures())
        }
    }

    @Test fun `legacy continuation rows keep their own room and never inherit across errors or tables`() {
        val source = html("<tr><td>1</td><td>旧课程</td><td>A</td><td>星期一 第1-2节</td><td>第1,3周</td><td>备注</td></tr>" +
            "<tr><td>B</td><td>星期日 第5-6节</td><td>第8-10双周</td><td>备注</td></tr>" +
            "二三四五六".mapIndexed { i, day -> "<tr><td>C$i</td><td>星期$day 第1节</td><td>4周</td><td>备注</td></tr>" }.joinToString(""))
        assertImportRoutes("fdu", source, listOf(
            JwCourse("旧课程", "A", "", 1, 1, 2, 1, 1), JwCourse("旧课程", "A", "", 1, 1, 2, 3, 3),
            JwCourse("旧课程", "B", "", 7, 5, 6, 8, 10, 2),
        ) + (0..4).map { JwCourse("旧课程", "C$it", "", it + 2, 1, 1, 4, 4) })
        assertEquals(100, JwFduParser(source).confidence())
        assertEquals(listOf("declared-fdu-list"), JwFduParser(source).matchedFeatures())
        assertFalse(JwParserRegistry.allCandidates(source).any { it.first == "fdu" })
        val orphan = "<tr><td>A</td><td>星期一 第1节</td><td>1周</td><td>备注</td></tr>"
        assertImportRoutes("fdu", html(orphan +
            "<tr><td>1</td><td>坏课程</td><td>B</td><td>星期一 第1节</td><td>第1-3,未知周</td><td>备注</td></tr>" +
            "<tr><td>2</td><td></td><td>C</td><td>星期一 第1节</td><td>1周</td><td>备注</td></tr>" + orphan) + html(orphan), emptyList())
    }

    private val good = listOf(course(1, 3, 4, 1), course(1, 3, 4, 3))
    private val pgGood = listOf(pgCourse(2, 2, 1), pgCourse(2, 2, 3))

    private fun parse(source: String) = JwFduParser(source).generateCourseList()

    /** 值为 null 表示删掉该字段。 */
    private fun JSONObject.with(fields: Array<out Pair<String, Any?>>) = apply {
        for ((key, value) in fields) if (value == null) remove(key) else put(key, if (value is List<*>) JSONArray(value) else value)
    }

    private fun activity(vararg fields: Pair<String, Any?>) = JSONObject(
        """{"courseName":" 课程甲 ","teachers":["张老师","王老师"],"room":" H6203 ","weekday":1,"startUnit":3,"endUnit":4,"weekIndexes":[1,3]}""").with(fields)

    private fun pg(vararg fields: Pair<String, Any?>) = JSONObject(
        """{"KCMC":" 研究生课程 ","JSXM":" 赵老师 ","JASMC":" H3101 ","ZCBH":"101","XQ":2,"KSJCDM":2}""").with(fields)

    private fun undergraduate(vararg rows: JSONObject) = """{"studentTableVms":[{"activities":[${rows.joinToString(",")}]}]}"""

    private fun postgraduate(vararg rows: JSONObject) = """{"results":[${rows.joinToString(",")}]}"""

    private fun course(day: Int, first: Int, last: Int, week: Int) = JwCourse("课程甲", "H6203", "张老师/王老师", day, first, last, week, week)

    private fun pgCourse(day: Int, node: Int, week: Int) = JwCourse("研究生课程", "H3101", "赵老师", day, node, node, week, week)

    private fun html(rows: String) = "<table class='table table-hover'><tbody>$rows</tbody></table>"
}
