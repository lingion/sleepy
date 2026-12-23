package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 武汉理工大学（金智变体）：节次是缺 6、7、13 的大节代码，需换算到物理节次 1 至 13。 */
class JwWhutParserTest {
    @Test fun `section codes map to physical nodes and weeks keep parity`() {
        for ((path, expected) in listOf(
            "cxxskcb" to listOf(
                JwCourse("高等数学", "南湖教1-101", "张教授", 1, 1, 2, 1, 16),
                JwCourse("大学英语", "鉴湖教2-203", "李老师/王老师", 3, 6, 7, 2, 16, 2),
                JwCourse("数据结构", "马房山教4-302", "赵老师", 5, 11, 12, 3, 14),
                // 未登记的代码原值直通，不能丢行。
                JwCourse("新课", "", "", 4, 6, 6, 1, 2),
            ),
            // 哈工程的 xskcb 路径共用同一内核。
            "xskcb" to listOf(JwCourse("体育", "体育馆", "钱教练", 2, 3, 4, 1, 15, 1)),
        )) {
            val rows = if (path == "xskcb") row("体育", "钱教练", "体育馆", 2, 3, 4, "1010101010101010") else
                row("高等数学", "张教授", "南湖教1-101", 1, 1, 2, "1111111111111111") + "," +
                    row("大学英语", "李老师/王老师", "鉴湖教2-203", 3, 8, 9, "0101010101010101") + "," +
                    row("数据结构", "赵老师", "马房山教4-302", 5, 14, 15, "0011111111111100") + "," +
                    row("新课", "", "", 4, 6, 6, "1100000000000000")
            assertImportRoutes("whut", """{"datas":{"$path":{"rows":[$rows]}}}""", expected)
        }
    }

    /** 真实响应与采集器两种输出（带动态节次表、带回退表）逐周逐节对照原始行。 */
    @Test fun `live response and collector outputs match every source occurrence`() {
        val live = jwClasspathText("jw/whut-live/whut_cxxszhxqkb_live.json")
        val raw = JSONObject(live).getJSONObject("datas").getJSONObject("cxxszhxqkb").getJSONArray("rows")
        val physical = listOf(1, 2, 3, 4, 5, 8, 9, 10, 11, 12, 14, 15, 16).withIndex().associate { it.value to it.index + 1 }
        val expected = (0 until raw.length()).flatMap { index ->
            val r = raw.getJSONObject(index)
            r.getString("SKZC").indices.filter { r.getString("SKZC")[it] == '1' }.flatMap { w ->
                (physical.getValue(r.getInt("KSJC"))..physical.getValue(r.getInt("JSJC"))).map { n ->
                    listOf(r.getString("KCM"), (r.opt("SKJS") as? String).orEmpty(), (r.opt("JASMC") as? String).orEmpty(), r.getInt("SKXQ"), n, w + 1).toString()
                }
            }
        }.sorted()
        for ((label, source) in listOf("真实响应" to live) + listOf("dynamic", "fallback").map { it to jwClasspathText("jw/fixtures/whut-collector/$it.json") }) {
            val rows = JwImportViewModel.parseHtmlStatic(source, "whut").first
            assertEquals(label, 31, rows.size)
            assertEquals(label, expected, rows.flatMap { r ->
                (r.startWeek..r.endWeek).filter { r.type == 0 || it % 2 == r.type % 2 }.flatMap { w ->
                    (r.startNode..r.endNode).map { n -> listOf(r.name, r.teacher, r.room, r.day, n, w).toString() }
                }
            }.sorted())
        }
    }

    @Test fun `dynamic section map is applied once and invalid values keep the built in map`() {
        fun parse(first: Any, last: Any) = JwImportViewModel.parseHtmlStatic(JSONObject(
            """{"datas":{"cxxszhxqkb":{"rows":[${row("专题", "王", "A101", 2, 8, 9, "101")}]}}}"""
        ).put("sleepyWhutSectionMap", JSONObject().put("8", first).put("9", last)).toString(), "whut").first
        fun course(first: Int, last: Int) = listOf(JwCourse("专题", "A101", "王", 2, first, last, 1, 3, 1))
        assertEquals(course(14, 15), parse(14, 15))
        assertEquals(course(366, 366), parse(366, 366))
        for (invalid in listOf(0, -1, 2.5, 367, 2147483648L, "待定")) assertEquals("$invalid", course(6, 7), parse(invalid, invalid))
    }

    @Test fun `legacy page keeps sparse weeks and physical nodes and rejects incomplete timing`() {
        fun course(name: String, room: String, time: String) = "<a>$name<span>@$room</span><span>$time</span></a>"
        fun page(rows: String) = "<div id=xqkb><table class=table-class-even>$rows</table></div>"
        assertImportRoutes("whut", page("<tr><td>上午</td><td>忽略标签</td><td style=''>" +
            course("力学&amp;实验", "东1", "第1-5单周,第8-10双周(1-2节)") + course("力学&amp;实验", "西2", "第12周(5,7节)") +
            "</td><td></td><td>" + course("课程乙", "南3", "第3周(8-9节)") + "</td></tr><tr><td>下午</td><td style=''>" +
            course("课程丙", "北4", "第6周(35-37节)") + "</td></tr>"), listOf(
            JwCourse("力学&实验", "东1", "", 1, 1, 2, 1, 5, 1), JwCourse("力学&实验", "东1", "", 1, 1, 2, 8, 10, 2),
            JwCourse("力学&实验", "西2", "", 1, 5, 5, 12, 12), JwCourse("力学&实验", "西2", "", 1, 7, 7, 12, 12),
            JwCourse("课程乙", "南3", "", 3, 8, 9, 3, 3), JwCourse("课程丙", "北4", "", 1, 35, 37, 6, 6),
        ))
        val partial = page("<tr><td style=''>" + course("缺节", "A", "第1-4周") + course("坏周", "A", "第1-4,待定周(1-2节)") +
            course("物理第八节", "B", "第9周(8节)") + "</td></tr>")
        assertImportRoutes("whut", partial, listOf(JwCourse("物理第八节", "B", "", 1, 8, 8, 9, 9)))
        assertFalse(JwParserRegistry.allCandidates(partial).any { it.first == "whut" })
    }

    @Test fun `confidence needs the course list anchor`() {
        assertTrue(JwWhutParser("""{"trace":"cxxskcb.do","datas":{"cxxskcb":{"rows":[]}}}""").confidence() >= 80)
        assertTrue(JwWhutParser("""{"datas":{"cxxskcb":{"rows":[]}}}""").confidence() >= 80)
        assertEquals(0, JwWhutParser("""{"other":1}""").confidence())
    }

    private fun row(name: String, teacher: String, room: String, day: Int, first: Int, last: Int, weeks: String) =
        """{"KCM":"$name","SKJS":"$teacher","JASMC":"$room","SKXQ":"$day","KSJC":"$first","JSJC":"$last","SKZC":"$weeks"}"""
}
