package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 福州职业技术学院系：每条记录是一次具体周次的上课。 */
class JwFstvcParserTest {
    private fun row(name: String, week: Any, day: Any, nodes: Any, teacher: Any = "李", room: Any = "实训楼") =
        JSONObject().put("skbjmc", "软件技术一班").put("kcmc", name).put("skjsxm", teacher).put("zc", week)
            .put("skrq", "2026-09-02").put("jcshow", nodes).put("skcdmc", room).put("sknl", "实验内容")
            .put("xq", 1).put("xqs", day).put("xn", "2026-2027")
    private fun source(vararg rows: JSONObject) = JSONArray(rows.toList()).toString()

    @Test fun `single week meetings keep teaching content notes and null fields empty`() {
        assertDeclaredOnly("fstvc", source(row("网络", 1, 3, "1-2"), row("网络", 4, 5, "11-12", "王", "B"),
            row("实践", 8, 7, "7", JSONObject.NULL, JSONObject.NULL)),
            meetings("网络", "实训楼", "李", 1..1, 3, 1..2, note = "实验内容"), meetings("网络", "B", "王", 4..4, 5, 11..12, note = "实验内容"),
            meetings("实践", "", "", 8..8, 7, 7..7, note = "实验内容"))
    }

    @Test fun `injected cached nodes are ignored and invalid coordinates are rejected`() {
        assertDeclaredOnly("fstvc", source(row("有效课", 7, 2, "3-4").put("_nodesLi", JSONArray(listOf(11, 12))), row("坏周", 0, 1, "1-2"),
            row("坏日", 7, 0, "1-2"), row("小数", 7.5, 1, "1-2"), row("倒序", 1, 1, "4-2"), row("负节", 1, 1, "-1-2")),
            meetings("有效课", "实训楼", "李", 7..7, 2, 3..4, note = "实验内容"))
    }
}
