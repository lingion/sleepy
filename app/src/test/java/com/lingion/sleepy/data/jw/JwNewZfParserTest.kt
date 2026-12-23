package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新版正方：kbList JSON 与 kbgrid、kblist、festival 三种网页视图。普通样本的逐字段核对在 JwParserFixtureTest。 */
class JwNewZfParserTest {
    /** 三份真实报文；期望由配套 expected.json 独立推导。湖北商贸的军训在 sjkList，不应成为课程。 */
    @Test fun `real kbList captures match every field`() {
        for (name in listOf("kblist_hzcu_issue90", "kblist_hbsm_20261010")) {
            val rows = JSONObject(jwClasspathText("zf-new/$name.expected.json")).getJSONArray("courses")
            val expected = (0 until rows.length()).map { index ->
                rows.getJSONObject(index).run {
                    JwCourse(getString("name"), getString("room"), getString("teacher"), getInt("day"), getInt("startNode"),
                        getInt("endNode"), getInt("startWeek"), getInt("endWeek"), getInt("type"))
                }
            }
            assertEquals(name, expected, JwNewZfParser(jwClasspathText("zf-new/$name.json")).generateCourseList().map { it.copy(credit = 0f, note = "") })
        }
        val huizhou = JwNewZfParser(jwClasspathText("zf-new/kblist_hzu_huizhou_20261004.json")).generateCourseList()
        assertEquals(16, huizhou.size)
        assertEquals(JwCourse("面向对象程序设计", "科技楼B座-103", "某某", 1, 8, 9, 6, 17), huizhou[0].copy(credit = 0f, note = ""))
        assertEquals(JwCourse("高等数学1", "旭日楼-101", "某某某", 4, 8, 9, 6, 16, 2), huizhou[9].copy(credit = 0f, note = ""))
    }

    @Test fun `inline kbList page parses while CF page and URL text are not claimed`() {
        val page = jwClasspathText("jw_fixtures/detection-pages/zf-new-xskbcx-kblist.html")
        assertEquals(listOf(
            JwCourse("高等数学", "教一101", "张老师", 1, 1, 2, 1, 16),
            JwCourse("大学英语", "外语楼308", "王老师", 3, 3, 4, 2, 16, 1),
            JwCourse("数据结构", "信息楼B205", "李老师", 5, 1, 2, 1, 16),
        ), JwNewZfParser(page).generateCourseList().map { it.copy(credit = 0f, note = "") })
        assertTrue(JwNewZfParser(page).confidence() >= 80)

        val cf = JwNewZfParser(jwClasspathText("jw_fixtures/cf-chengfang/typical_two_courses.html"))
        assertEquals(emptyList<JwCourse>(), cf.generateCourseList())
        assertTrue(cf.confidence() < 80)
        for (field in listOf("teaxms", "jxcdmcs", "jcdm2", "zcs")) assertEquals(field, emptyList<JwCourse>(), parse(row().put(field, "1")))
        assertEquals(emptyList<JwCourse>(), JwNewZfParser(
            """<script>var url = "/jwglxt/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151";</script><table><tr><td>no data</td></tr></table>""").generateCourseList())
    }

    /** 第一行缺周次、第三行缺课名，都不能补造；第二行只缺教室。 */
    @Test fun `rows missing weeks or name are dropped without inventing values`() {
        assertEquals(listOf(JwCourse("大学英语", "", "王老师", 3, 3, 4, 1, 16)),
            JwNewZfParser(jwClasspathText("jw_fixtures/detection-pages/zf-new-xskbcx-missing-fields.html")).generateCourseList())
    }

    @Test fun `kbList wins over kbxx and primary fields win over aliases`() {
        assertEquals(listOf(JwCourse("市场营销学(理论)", "真教室101", "真教师", 1, 1, 2, 1, 16)), JwNewZfParser(
            """{"kbList":[{"kcmc":"市场营销学(理论)","xqj":1,"jc":"1-2","zcd":"1-16周","jasmc":"甲上101","jxcd":"教学场地","cdmc":"真教室101","xm":"真教师","jsxm":"变体教师"}],
               "kbxx":[{"kcmc":"垃圾","xqj":9,"jc":"0","zcd":"","cdmc":"","xm":""}]}""").generateCourseList())
    }

    private fun row() = JSONObject().put("kcmc", "离散数学").put("xm", "教师甲").put("cdmc", "教学楼301").put("xqj", 3).put("jcs", "3-4").put("zcd", "1-4周")
    private fun parse(row: JSONObject) = JwNewZfParser(JSONObject().put("kbList", JSONArray().put(row)).toString()).generateCourseList()
    private fun base(from: Int, to: Int, type: Int = 0) = JwCourse("离散数学", "教学楼301", "教师甲", 3, 3, 4, from, to, type)

    @Test fun `week grammar keeps separate ranges with their own parity`() {
        for ((weeks, expected) in listOf(
            "{第1-16周}" to listOf(base(1, 16)),
            "第2-16周(双周)" to listOf(base(2, 16, 2)),
            "1-8,11-16周(双)" to listOf(base(1, 8), base(11, 16, 2)),
            "1-4周(双),7-11周(单),14周" to listOf(base(1, 4, 2), base(7, 11, 1), base(14, 14)),
            "1110101001" to listOf(base(1, 3), base(5, 7, 1), base(10, 10)),
            "0".repeat(365) + "1" to listOf(base(366, 366)),
        )) assertEquals(weeks, expected, parse(row().put("zcd", weeks)))
    }

    @Test fun `missing malformed or out of range weeks never manufacture a term`() {
        assertEquals(emptyList<JwCourse>(), parse(row().apply { remove("zcd") }))
        for (weeks in listOf("", "garbage", "1-3周,garbage", "第8garbage周", "0-4周", "9-2周", "367周", "0".repeat(366) + "1")) {
            assertEquals(weeks, emptyList<JwCourse>(), parse(row().put("zcd", weeks)))
        }
    }

    @Test fun `weekday text is used only when the numeric field is absent`() {
        for ((text, day) in listOf("星期五" to 5, "周天" to 7, "坏一字段" to null)) {
            assertEquals(text, day?.let { listOf(base(1, 4).copy(day = it)) }.orEmpty(), parse(row().apply { remove("xqj"); put("xqjmc", text) }))
        }
        for (day in listOf(-1, 0, 8, "broken", "3.5", "null")) {
            assertEquals("$day", emptyList<JwCourse>(), parse(row().put("xqj", day).put("xqjmc", "星期三")))
        }
    }

    /** 节次写法在 JSON 与三种网页视图里必须同界：上限 366，反向、零、负数、溢出、缺终点一律拒绝。 */
    @Test fun `explicit periods share one boundary across JSON and HTML views`() {
        fun course(first: Int, last: Int) = JwCourse("数学", "A", "王老师", 1, first, last, 1, 4)
        val views = linkedMapOf<String, (String) -> String>(
            "json" to { """{"kbList":[{"kcmc":"数学","xqj":1,"jc":"$it","zcd":"1-4周","cdmc":"A","xm":"王老师"}]}""" },
            "festival" to { "<table id='table1'><tr><td id='1-1' class='festival'><div class='timetable_con'><div class='title'>数学</div>" +
                "<p title='教师'>王老师</p><p title='上课地点'>A</p><p title='节/周'>(${it}节)1-4周</p></div></td></tr></table>" },
            "kbgrid" to { "<table id='kbgrid_table_0'><tr><td id='1-1'><div class='timetable_con'><div class='title'>数学</div>" +
                "<p>1-4周(${it}节)</p><p>A</p><p>王老师</p></div></td></tr></table>" },
            "kblist" to { "<table id='kblist_table'><tbody><tr><td>表头</td></tr></tbody><tbody><tr><td>$it</td><td>" +
                "<div class='title'>数学</div>周数：1-4周 上课地点：A 教师：王老师</td></tr></tbody></table>" },
        )
        for ((name, view) in views) {
            for ((nodes, range) in listOf("5" to (5 to 5), "366" to (366 to 366), "17-18" to (17 to 18))) {
                assertEquals("$name $nodes", listOf(course(range.first, range.second)), JwNewZfParser(view(nodes)).generateCourseList())
            }
            for (nodes in listOf("0-1", "2-1", "366-367", "367", "1--2", "1-", "1-2147483648")) {
                assertEquals("$name $nodes", emptyList<JwCourse>(), JwNewZfParser(view(nodes)).generateCourseList())
            }
        }
        for ((nodes, ranges) in listOf("01021314" to listOf(1 to 2, 13 to 14), "01121718" to listOf(1 to 12, 17 to 18), "0201" to emptyList())) {
            assertEquals(nodes, ranges.map { course(it.first, it.second) }, JwNewZfParser(views.getValue("json")(nodes)).generateCourseList())
        }
    }

    /** 网页视图的字段标题可以写在 title、嵌套图标或 data-original-title 上，也可以没有 festival 标记。 */
    @Test fun `HTML titles in every supported position keep the same fields`() {
        fun page(fields: String, festival: Boolean = true) = "<table id='table1'><tr>" + (if (festival) "<td class='festival'>1</td>" else "") +
            "<td id='2-1' rowspan='2'><div><span class='title'>离散数学</span>$fields</div></td></tr></table>"
        fun titled(nodes: String = "(1-2节)1-4周", extra: String = "") = "<p title='教师'>陈老师</p><p title='上课地点'>理科楼305</p><p title='节/周'>$nodes</p>$extra"
        val course = JwCourse("离散数学", "理科楼305", "陈老师", 2, 1, 2, 1, 4)
        for ((label, html, expected) in listOf(
            Triple("学分与选课备注", page(titled(extra = "<p title='学分'>2.5</p><p title='选课备注'>合班教学</p>")), listOf(course.copy(credit = 2.5f, note = "合班教学"))),
            Triple("嵌套图标标题", page("<p><i title='教师'></i>陈老师</p><p><i title='上课地点'></i>理科楼305</p><p><i title='周/节'></i>(1-2节)1-4周</p>"), listOf(course)),
            Triple("Bootstrap 原始标题", page("<p title='' data-original-title='教师'>陈老师</p><p title='' data-original-title='上课地点'>理科楼305</p><p title='' data-original-title='节/周'>(1-2节)1-4周</p>"), listOf(course)),
            Triple("不连续节次与单周", page(titled("(1-2,5-6节)1-4周(单)")), listOf(course.copy(type = 1), course.copy(startNode = 5, endNode = 6, type = 1))),
            Triple("没有 festival 标记", page(titled(), festival = false), listOf(course)),
        )) assertEquals(label, expected, JwNewZfParser(html).generateCourseList())
    }
}
