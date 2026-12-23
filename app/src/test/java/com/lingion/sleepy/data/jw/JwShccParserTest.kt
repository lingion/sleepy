package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** 上海海关学院：课表是页面脚本中的 ypData 数组，周次附在教师名后。 */
class JwShccParserTest {
    private fun row(name: String, teacherWeeks: String, first: String, length: String) = JSONObject()
        .put("kcS", name).put("js", teacherWeeks).put("jsmc", "A101").put("xqj", "3").put("djj", first).put("skcd", length)
    private fun page(vararg rows: JSONObject) =
        "<script>var ypData = " + JSONArray(rows.toList()) + "; $(document).ready(function() {});</script>"

    @Test fun `array is read without cutting at semicolons inside names`() {
        assertDeclaredOnly("shcc", page(row("课程;甲", "张老师(1-5(单),8-10(双))", "3", "2"), row("课程乙", "李老师(12)", "9", "1")),
            meetings("课程;甲", "A101", "张老师", listOf(1, 3, 5, 8, 10), 3, 3..4), meetings("课程乙", "A101", "李老师", 12..12, 3, 9..9))
    }

    @Test fun `missing week suffix signed weeks or fractional length create no course`() {
        assertDeclaredOnly("shcc", page(row("缺周", "张老师", "1", "2"), row("坏周", "张老师(-1-4)", "1", "2"), row("坏长度", "张老师(1-4)", "1", "2.5")))
    }
}
