package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 安徽医科大学 JSON：起始节次加长度。 */
class JwAhmuParserTest {
    private fun row(name: Any, teacher: Any, day: Int, first: Any, length: Any, from: Any, to: Any, room: String = "A") =
        JSONObject().put("kcmc", name).put("xm", teacher).put("jsmc", room).put("xqj", day)
            .put("sjd", first).put("skcd", length).put("qsz", from).put("jsz", to)
    private fun source(vararg rows: JSONObject) = JSONArray(rows.toList()).toString()

    @Test fun `repeated meetings high periods and null record keep declared weeks and lengths`() {
        assertDeclaredOnly("ahmu", source(row("课程甲", "张", 1, 3, 2, 1, 3), row("课程甲", "张", 1, 3, 2, 7, 9),
            row("课程甲", "李", 7, 11, 3, 4, 4, "B"), row("集中实践", "张", 3, 2, 31, 2, 3), row("边界", JSONObject.NULL, 3, 366, 1, 6, 6),
            row(JSONObject.NULL, JSONObject.NULL, 0, 0, 0, 0, 0, "")),
            meetings("课程甲", "A", "张", listOf(1, 2, 3, 7, 8, 9), 1, 3..4), meetings("课程甲", "B", "李", 4..4, 7, 11..13),
            meetings("集中实践", "A", "张", 2..3, 3, 2..32), meetings("边界", "A", "", 6..6, 3, 366..366))
    }

    @Test fun `fractional negative reversed and overflowing coordinates create no course`() {
        assertDeclaredOnly("ahmu", source(row("小数周", "T", 1, 1, 2, 1.5, 2), row("反周", "T", 1, 1, 2, 4, 2), row("坏日", "T", 0, 1, 2, 1, 2),
            row("负节次", "T", 3, -1, 2, 2, 3), row("零长度", "T", 3, 1, 0, 2, 3), row("负长度", "T", 3, 1, -1, 2, 3),
            row("小数节", "T", 3, 1.5, 2, 2, 3), row("小数长度", "T", 3, 1, 2.5, 2, 3), row("溢出起点", "T", 3, Int.MAX_VALUE, 2, 2, 3),
            row("溢出长度", "T", 1, 1, Int.MAX_VALUE, 1, 2), row("超界起点", "T", 3, 367, 1, 2, 3), row("超界终点", "T", 3, 366, 2, 2, 3),
            row("超界长度", "T", 3, 1, 367, 2, 3), row("好课", "T", 3, 5, 1, 9, 9)),
            meetings("好课", "A", "T", 9..9, 3, 5..5))
    }
}
