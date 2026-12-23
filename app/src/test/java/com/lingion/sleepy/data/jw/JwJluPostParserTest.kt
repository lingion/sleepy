package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 吉林大学 2022 研究生系统：排课写在一段文本里。 */
class JwJluPostParserTest {
    private fun row(name: String, teacher: String?, schedule: String?) = JSONObject().put("KCMC", name)
        .put("RKJS", teacher ?: JSONObject.NULL).put("PKSJDD", schedule ?: JSONObject.NULL)
    private fun source(vararg rows: JSONObject) = JSONObject().put("datas", JSONObject().put("xsjxrwcx",
        JSONObject().put("rows", JSONArray(rows.toList())))).toString()

    @Test fun `schedule text variants keep rooms parity and separate week and node lists`() {
        assertDeclaredOnly("jlu_post", source(row("课程甲", "张", "[1-5单周,8-10双周 星期一 1-2节]A楼;[12周 星期日 9节]B楼"),
            row("课程甲", "李", "[6周 星期三 5-6节]C楼"), row("无安排", null, null),
            row("括号甲", "张", "1-3周 星期一[1,3节]A"), row("括号乙", "张", "[1-3周] 星期一 [1,3节]A")),
            meetings("课程甲", "A楼", "张", listOf(1, 3, 5, 8, 10), 1, 1..2), meetings("课程甲", "B楼", "张", 12..12, 7, 9..9),
            meetings("课程甲", "C楼", "李", 6..6, 3, 5..6),
            meetings("括号甲", "A", "张", 1..3, 1, listOf(1, 3)), meetings("括号乙", "A", "张", 1..3, 1, listOf(1, 3)))
    }

    @Test fun `signed reversed or partial text is not matched as a valid range`() {
        assertDeclaredOnly("jlu_post", source(row("坏课", "张", "[-1-4周 星期一 1-2节]A;[1-4周,待定 星期一 1-2节]B;" +
            "[1-4周 星期一 -1-2节]C;[4-1周 星期一 1-2节]D"), row("好课", null, "[9周 星期七 3节]")),
            meetings("好课", "", "", 9..9, 7, 3..3))
    }
}
