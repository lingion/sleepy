package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Entities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 乘方新版：逐周采集的 NTSS 信封，以及页面 lay-tips 悬浮提示。 */
class JwCfNewParserTest {
    private fun row(vararg fields: Pair<String, String>): JSONObject = JSONObject().apply {
        put("kcmc", "实验"); put("teaxms", "张/李"); put("jxcdmc", "A & B")
        put("xq", "3"); put("ps", "01"); put("pe", "02"); put("zc", "1,3,5")
        fields.forEach { (key, value) -> put(key, value) }
    }

    private fun source(rows: List<JSONObject>, periods: JSONArray = JSONArray(), bucket: Int = 0): String = JSONObject()
        .put("sleepyCfNtss", true).put("periods", periods)
        .put("weeks", JSONArray().put(JSONObject().put("week", bucket).put("rows", JSONArray(rows)))).toString()

    private fun tooltip(name: String, day: String = "3", nodes: String = "第3-5节", weeks: String = "第1-7单周,第10-12双周", teacher: String = "张老师", room: String = "A & B") =
        "<span lay-tips=\"" + Entities.escape("""<h3>上课任务[123]</h3><table>
            <tr><th>课程：</th><td>[C001]$name</td></tr><tr><th>星期：</th><td>$day</td></tr>
            <tr><th>节次：</th><td>$nodes</td></tr><tr><th>上课周次：</th><td>$weeks</td></tr>
            <tr><th>教学场地：</th><td>$room</td></tr><tr><th>授课教师：</th><td>$teacher</td></tr>
            </table>""") + "\">课表块</span>"

    @Test fun `fixture folds weeks infers periods and falls back to the requested week`() {
        val source = jwClasspathText("jw_fixtures/cf-new/ntss_mixed.synthetic.json")
        assertImportRoutes("cf_new", source, listOf(
            JwCourse("高等数学", "A101", "张老师", 1, 1, 2, 1, 3, 0, "08:30", "10:10"),
            JwCourse("操作系统", "B202", "李老师", 2, 1, 2, 1, 3, 0, "08:30", "10:10"),
            JwCourse("操作系统", "B202", "李老师", 2, 1, 2, 5, 5, 0, "08:30", "10:10"),
            JwCourse("体育", "不用场地", "王老师", 3, 3, 3, 2, 2, 0, "10:30", "11:15"),
            JwCourse("逐周回退", "D404", "赵老师", 5, 4, 4, 4, 4, 0, "11:25", "12:10"),
        ))
        val parser = JwCfNewParser(source)
        assertEquals(100, parser.confidence())
        assertTrue(parser.matchedFeatures().containsAll(listOf("sleepyCfNtss", "weeks", "字段=kcmc", "字段=ps/pe")))
        for (unrelated in listOf("not json", "{}", "{\"weeks\":[]}")) {
            assertEquals(unrelated, emptyList<JwCourse>(), JwCfNewParser(unrelated).generateCourseList())
            assertEquals(unrelated, 0, JwCfNewParser(unrelated).confidence())
        }
    }

    /** 采集器列出了每个请求过的周；缺一周、重复一周或结构不完整都要整体拒绝，不能冒充完整课表。 */
    @Test fun `incomplete week envelope rejects the entire capture`() {
        fun envelope() = JSONObject().put("sleepyCfNtss", true).put("requestedWeeks", JSONArray(listOf(1, 25)))
            .put("weeks", JSONArray(listOf(JSONObject().put("week", 1).put("rows", JSONArray(listOf(row("zc" to "1")))),
                JSONObject().put("week", 25).put("rows", JSONArray()))))
        fun last(change: JSONObject.() -> Unit) = envelope().apply { getJSONArray("weeks").getJSONObject(1).change() }
        assertEquals(listOf(JwCourse("实验", "A & B", "张/李", 3, 1, 2, 1, 1)),
            JwCfNewParser(envelope().toString()).generateCourseList())
        for (source in listOf(
            envelope().apply { getJSONArray("weeks").remove(1) },
            last { put("week", 1) }, last { put("week", 24) }, last { put("week", 25.5) },
            last { remove("rows") }, last { put("rows", JSONObject()) },
            envelope().put("requestedWeeks", JSONArray(listOf(1, 1, 25))),
            envelope().put("requestedWeeks", JSONArray(listOf(1, 25.5))),
            envelope().put("requestedWeeks", JSONArray(listOf(1, 367))),
        ).map { it.toString() }) {
            assertTrue(source, runCatching { JwCfNewParser(source).generateCourseList() }.isFailure)
            assertEquals(source, emptyList<JwCourse>(), JwParserRegistry.selectBest(source, "cf_new").first)
        }
    }

    @Test fun `different actual time ranges stay separate across weeks`() {
        assertImportRoutes("cf_new", source(listOf(
            row("qssj" to "8:30:00", "jssj" to "10:10:00"),
            row("qssj" to "09:00", "jssj" to "10:40", "zc" to "2,4"),
            row("qssj" to "8:30:00", "jssj" to "10:10:00"),
        )), listOf(
            JwCourse("实验", "A & B", "张/李", 3, 1, 2, 1, 5, 1, "08:30", "10:10"),
            JwCourse("实验", "A & B", "张/李", 3, 1, 2, 2, 4, 2, "09:00", "10:40"),
        ))
    }

    @Test fun `invalid explicit coordinates never use time or bucket to hide errors`() {
        for (field in listOf("xq" to "0", "xq" to "8", "ps" to "0", "ps" to "-1", "ps" to "bad", "pe" to "0", "pe" to "bad",
            "zc" to "0", "zc" to "bad", "zc" to "1,bad", "zc" to "3-1", "zc" to "1,0", "zc" to "1-2147483647",
            "qssj" to "25:00", "jssj" to "08:20", "jssj" to "10:70")) {
            assertImportRoutes("cf_new", source(listOf(row("qssj" to "08:30", "jssj" to "10:10", field)), bucket = 4), emptyList())
        }
        assertImportRoutes("cf_new", source(listOf(row("ps" to "4", "pe" to "2"), row("pe" to ""))), emptyList())
    }

    @Test fun `clock inference needs exactly one matching period range`() {
        val clock = arrayOf("qssj" to "08:30:00", "jssj" to "10:10:00")
        val anchor = row(*clock)
        val inferred = row("kcmc" to "推导课程", *clock, "ps" to "", "pe" to "", "zc" to "")
        fun result(rows: List<JSONObject>, periods: JSONArray = JSONArray()) =
            JwCfNewParser(source(rows + inferred, periods, bucket = 7)).generateCourseList().filter { it.name == "推导课程" }
        assertEquals(listOf(JwCourse("推导课程", "A & B", "张/李", 3, 1, 2, 7, 7, 0, "08:30", "10:10")), result(listOf(anchor)))
        assertEquals("两种节次对应同一时刻", emptyList<JwCourse>(), result(listOf(anchor, row(*clock, "ps" to "3", "pe" to "4"))))
        assertEquals("作息表与课程行冲突", emptyList<JwCourse>(), result(listOf(anchor),
            JSONArray("""[{"node":3,"start":"08:30","end":"09:15"},{"node":4,"start":"09:25","end":"10:10"}]""")))
    }

    @Test fun `lay tips keep local parity and separate course blocks`() {
        val lab = listOf(JwCourse("实验", "A & B", "张老师", 3, 3, 5, 1, 7, 1), JwCourse("实验", "A & B", "张老师", 3, 3, 5, 10, 12, 2))
        val source = tooltip("实验") + tooltip("讨论", "5", "第8节", "第3周,第9周", "李老师", "线上")
        val expected = lab + listOf(3, 9).map { JwCourse("讨论", "线上", "李老师", 5, 8, 8, it, it) }
        assertImportRoutes("cf_new", source, expected)
        assertEquals(expected, JwParserRegistry.selectBest(source).first)
        for (weeks in listOf("第1-7周(单周),第10-12周(双周)", "第1-7周（单周），第10-12周（双周）"))
            assertImportRoutes("cf_new", tooltip("实验", weeks = weeks), lab)
    }

    @Test fun `incomplete lay tips do not manufacture first week or first period`() {
        for (source in listOf(
            tooltip("错误", day = "0"), tooltip("错误", nodes = ""), tooltip("错误", nodes = "第5-3节"),
            tooltip("错误", weeks = ""), tooltip("错误", weeks = "第0-4周"), tooltip("错误", weeks = "第1-3周,garbage"),
            tooltip("错误").replace("&lt;th&gt;星期：&lt;/th&gt;", ""),
        )) assertImportRoutes("cf_new", source, emptyList())
    }

    @Test fun `parseWeekList supports single range mixed values and invalid tokens`() {
        for ((text, expected) in listOf("3" to listOf(3), "1-2,4,bad,6~7" to listOf(1, 2, 4, 6, 7), "3-1,0,-2" to emptyList()))
            assertEquals(text, expected, JwCfNewParser.parseWeekList(text))
    }

    @Test fun `requested weeks give the semester length only when every week is valid`() {
        fun count(weeks: String, type: String = "cf_new") = JwSourceCalendar.resolveWeekCount(
            """{"sleepyCfNtss":true,"requestedWeeks":$weeks,"weeks":[{"week":1,"rows":[]}]}""", type)
        assertEquals(30, count("[1,3,25,30]"))
        for (weeks in listOf("[]", "[0]", "[-1]", "[1.5]", "[1,367]", "[1,null]", "[1,\"bad\"]")) assertEquals(weeks, 0, count(weeks))
        assertEquals(0, JwSourceCalendar.resolveWeekCount("{}", "cf_new"))
        assertEquals(0, count("[30]", "unknown"))
    }
}
