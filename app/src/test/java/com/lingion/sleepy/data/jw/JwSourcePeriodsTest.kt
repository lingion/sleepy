package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

private typealias Period = Triple<Int, String, String>

/** 来源作息:页面给出的优先,其次才是限定学校的内置作息;未被课程用到的节次也要保留。 */
class JwSourcePeriodsTest {

    private val none = emptyList<Period>()
    private fun clocks(text: String) = text.trim().split(Regex("\\s+")).mapIndexed { index, range ->
        Triple(index + 1, range.substringBefore('-'), range.substringAfter('-'))
    }

    private fun units(vararg rows: Any) = JSONObject()
        .put("timeTableLayout", JSONObject().put("courseUnitList", JSONArray(rows.toList()))).toString()
    private fun unit(index: Any?, start: Any?, end: Any?) = JSONObject()
        .put("indexNo", index).put("startTime", start).put("endTime", end)

    @Test
    fun `built-in clocks require the exact school and a captured table wins`() {
        val fzrjxy = "福州软件职业技术学院"
        fun fstvc(school: String, vararg classes: String) = JwSourcePeriods.resolve(
            classes.joinToString(",", "[", "]") { """{"skbjmc":"$it"}""" }, "fstvc", school, emptyList())
        val software = fstvc(fzrjxy, "2026软件技术一班")
        val art = fstvc(fzrjxy, "2026艺术设计一班")
        assertEquals(12, software.size)
        assertEquals(listOf(Triple(1, "08:25", "09:10"), Triple(4, "11:00", "11:45"), Triple(12, "21:15", "22:00")),
            listOf(software[0], software[3], software[11]))
        assertEquals(listOf(Triple(1, "08:45", "09:30"), Triple(4, "11:20", "12:05")), listOf(art[0], art[3]))
        assertEquals(software.drop(4), art.drop(4))
        assertEquals("同名相近学校", none, fstvc("福州职业技术学院", "软件技术一班"))
        assertEquals("没有班级", none, fstvc(fzrjxy, ""))
        assertEquals("两套作息混在一起", none, fstvc(fzrjxy, "软件技术一班", "艺术设计一班"))

        val gdbh = JwSourcePeriods.resolve("{}", "gdbh", "桂林电子科技大学北海校区", emptyList())
        assertEquals((1..10).toList(), gdbh.map { it.first })
        assertEquals(listOf(Triple(1, "08:25", "09:10"), Triple(10, "20:35", "21:20")), listOf(gdbh.first(), gdbh.last()))

        assertEquals(clocks("""08:10-08:55 09:05-09:50 10:10-10:55 11:05-11:50 12:30-13:10 13:20-14:00
            14:00-14:45 14:55-15:40 16:00-16:45 16:55-17:40 19:00-19:45 19:55-20:40"""),
            JwSourcePeriods.resolve("", "wist", "武汉船舶职业技术学院（主校区）", emptyList()))
        assertEquals(none, JwSourcePeriods.resolve("", "wist", "其他学校", emptyList()))

        val captured = clocks("09:00-09:45 10:00-10:45")
        for ((type, school) in listOf("gdbh" to "桂林电子科技大学北海校区", "fstvc" to fzrjxy, "wist" to "武汉船舶职业技术学院", "unknown" to "")) {
            assertEquals(type, captured, JwSourcePeriods.resolve("[]", type, school, captured))
        }
        assertEquals(none, JwSourcePeriods.resolve("[]", "unknown", "", emptyList()))
    }

    @Test
    fun `confirmation rows cover the larger of course and source nodes without inventing clocks`() {
        val first = Triple(1, "08:00", "08:45")
        val last = Triple(3, "10:00", "10:45")
        fun blank(node: Int) = Triple(node, "", "")
        for ((lastNode, source, expected) in listOf(
            Triple(1, listOf(last, first), listOf(first, blank(2), last)),
            Triple(3, listOf(first), listOf(first, blank(2), blank(3))),
            Triple(2, none, listOf(blank(1), blank(2))),
            Triple(0, none, none),
        )) assertEquals("$lastNode $source", expected, JwSourcePeriods.confirmationRows(lastNode, source))
    }

    @Test
    fun `AHU layout keeps explicit indices and unused tail nodes`() {
        val declared = clocks("""08:00-08:45 08:55-09:40 10:00-10:45 10:55-11:40 12:00-12:45 12:55-13:40 14:00-14:45
            14:55-15:40 16:00-16:45 16:55-17:40 19:00-19:45 20:00-20:45 21:30-22:15""")
        fun number(time: String) = time.replace(":", "").toInt()
        val source = units(*declared.map { unit(it.first, number(it.second), number(it.third)) }.toTypedArray())
        assertEquals(declared, JwSourcePeriods.resolve(source, JwProtocol.TYPE_EAMS5, "安徽大学", emptyList()))
        assertEquals(listOf(Triple(1, "08:00", "08:45"), Triple(366, "21:30", "22:15")),
            JwAhuSourcePeriods.resolve(units(unit("366", 2130, 2215), unit(1, "0800", "0845"))))
        for (empty in listOf("", "<html>登录</html>", "{}", """{"timeTableLayout":{}}""", units())) {
            assertEquals(empty, none, JwAhuSourcePeriods.resolve(empty))
        }
    }

    @Test
    fun `one bad AHU row rejects the whole layout`() {
        val badRows = listOf(JSONObject.NULL, "bad-row", JSONArray(),
            unit(null, 900, 945), unit(2, null, 945), unit(2, 900, null),
            unit(true, 900, 945), unit(2, "9:00", 945), unit(2, 900, JSONObject.NULL)) +
            listOf(960 to 1045, 2400 to 2445, -100 to 945, 900 to 900, 945 to 900).map { (start, end) -> unit(2, start, end) } +
            listOf(0, -1, 1, 367, Int.MAX_VALUE).map { unit(it, 900, 945) }
        for (row in badRows) {
            assertEquals("$row", none, JwAhuSourcePeriods.resolve(units(unit(1, 800, 845), row, unit(3, 1000, 1045))))
        }
        assertEquals("行数超过上限", none, JwAhuSourcePeriods.resolve(units(*Array(367) { unit(it + 1, 800, 845) })))
    }
}
