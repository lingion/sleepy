package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 汕头大学：逐周响应，单元格是嵌套的 JSON 字符串，晚间节次用字母表示。 */
class JwStumParserTest {
    private fun item(name: String, teacher: String, room: String) = JSONObject().put("f1", 1).put("f2", name)
        .put("f3", teacher).put("f4", room).put("f5", 0).put("f6", JSONArray()).put("f7", "")
    private fun row(node: String, day: String, vararg items: JSONObject) = JSONObject().put("name", node)
        .put(day, JSONArray(items.toList()).toString()).put("start_time", "18:30").put("end_time", "19:15")
    private fun week(week: Any, vararg rows: JSONObject) = JSONObject().put("code", 0).put("msg", "")
        .put("data", JSONObject().put("week", week).put("data", JSONArray(rows.toList())).put("weekdays", JSONArray()))
    private fun once(name: String, room: String, teacher: String, week: Int, day: Int, node: Int) =
        meetings(name, room, teacher, week..week, day, node..node, start = "18:30", end = "19:15")

    @Test fun `nested cells letter periods and high periods keep their actual clock and week`() {
        assertDeclaredOnly("stum", JSONArray(listOf(
            week(1, row("A", "monday", item("课甲", "张", "A"), item("课乙", "李", "B")), row("B", "monday", item("课甲", "张", "A")),
                row("C", "sunday", item("课丙", "王", "C"))),
            week(3, row("A", "monday", item("课甲", "赵", "D")), row("366", "wednesday", item("课丁", "钱", "E"))))).toString(),
            once("课甲", "A", "张", 1, 1, 11), once("课乙", "B", "李", 1, 1, 11), once("课甲", "A", "张", 1, 1, 12),
            once("课丙", "C", "王", 1, 7, 13), once("课甲", "D", "赵", 3, 1, 11), once("课丁", "E", "钱", 3, 3, 366))
    }

    @Test fun `invalid nodes weeks and cell payload never default to period one`() {
        val invalidNodes = listOf("0", "-1", "367", "2147483648", "待定", "").map { row(it, "monday", item("坏节", "T", "A")) }
        assertDeclaredOnly("stum", JSONArray(listOf(week(1, *invalidNodes.toTypedArray(),
            row("1", "tuesday", item("正常", "U", "B")).put("monday", JSONObject.NULL).put("start_time", "bad"),
            row("2", "monday", item("坏JSON", "T", "A")).put("monday", "not-json")),
            week(1.5, row("1", "monday", item("小数周", "T", "A"))), week(0, row("1", "monday", item("零周", "T", "A"))))).toString(),
            meetings("正常", "B", "U", 1..1, 2, 1..1))
    }
}
