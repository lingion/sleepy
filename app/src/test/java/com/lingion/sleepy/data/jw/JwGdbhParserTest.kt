package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 广东海洋类院校 JSON：week 是星期，seq 是大节。 */
class JwGdbhParserTest {
    private fun row(day: Any, seq: Any, from: Any, to: Any, name: String = "电子技术") = JSONObject()
        .put("cname", name).put("name", "张").put("croomno", "海教楼").put("week", day)
        .put("seq", seq).put("startweek", from).put("endweek", to).put("xf", "2.5")
    private fun envelope(vararg rows: JSONObject) = JSONObject().put("data", JSONArray(rows.toList())).toString()

    @Test fun `weekday and six period pairs are distinct from teaching weeks`() {
        assertDeclaredOnly("gdbh", envelope(*(1..6).map { row(it, it, 9, 10) }.toTypedArray(), row(7, 6, 14, 14).put("name", JSONObject.NULL)),
            *(1..6).map { meetings("电子技术", "海教楼", "张", 9..10, it, it * 2 - 1..it * 2, credit = 2.5f) }.toTypedArray(),
            meetings("电子技术", "海教楼", "", 14..14, 7, 11..12, credit = 2.5f))
    }

    @Test fun `missing weeks and malformed fields are neither defaulted nor clamped`() {
        assertDeclaredOnly("gdbh", envelope(row(1, 1, 1, 20).apply { remove("startweek") }, row(1.5, 1, 1, 20), row(1, 0, 1, 20),
            row(1, 7, 1, 20), row(1, 1, 8, 3), row(1, 1, "1.0", 4), row(2, 3, 7, 7, "有效课")),
            meetings("有效课", "海教楼", "张", 7..7, 2, 5..6, credit = 2.5f))
    }
}
