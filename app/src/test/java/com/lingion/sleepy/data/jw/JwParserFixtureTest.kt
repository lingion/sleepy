package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * T10 协议契约 fixture 测试 — 63 个手写脱敏样本逐一核对九字段契约。
 *
 * 资源: app/src/test/resources/jw_fixtures/ * oracle: 每个样本同名 *.expected.json 的 courses 数组 (九字段: name/day/startNode/
 *         endNode/startWeek/endWeek/type/teacher/room), 顺序敏感, 禁止自动重排或改写。
 * 失败分类见规格 §8; 任何字段不符必须修 parser, 禁止改 expected 迎合现状。
 */
class JwParserFixtureTest {

    private data class Case(
        val id: String,
        val source: String,
        val factory: (String) -> JwParser,
    )

    private val caseTable: List<Case> = listOf(
        // ---- 老正方 (zf / zf_1) ----
        Case("zf-old-standard",  "zf-old-table1/standard_single_course.html",                 ::JwOldZfParser),
        Case("zf-old-multi",     "zf-old-table1/standard_multi_course.html",                  ::JwOldZfParser),
        Case("zf-old-property",  "zf-old-table1/property_row_extended.html",                  ::JwOldZfParser),
        Case("zf-old-br3",       "zf-old-table1/abnormal_br3.html",                           ::JwOldZfParser),
        Case("zf-old-digit",     "zf-old-table1/digit_headers.html",                          ::JwOldZfParser),
        Case("zf-old-node-override", "zf-old-variants/course_property_with_node_override.html", ::JwOldZfParser),
        Case("zf-old-blacktab",  "zf-old-variants/blacktab_merged_node_header.html",          ::JwOldZfParser),
        Case("zf-old-zf1", "zf-old-variants/zf_1_space_separated.html",
             factory = { JwOldZfParser(it, 1) }),  // zf_1 必须 type=1
        Case("zf-old-empty",     "zf-old-table1/empty_table.html",                            ::JwOldZfParser),
        Case("zf-old-login",     "zf-old-table1/login_page.html",                             ::JwOldZfParser),
        // ---- 新版正方 (zf_new) ----
        Case("zf-new-kblist-range",  "zf-new-kblist/kblist_range_sections.json",              ::JwNewZfParser),
        Case("zf-new-kblist-sd",     "zf-new-kblist/kblist_single_double_weeks.json",         ::JwNewZfParser),
        Case("zf-new-kblist-bitmap", "zf-new-kblist/kblist_bitmap_and_extremes.json",         ::JwNewZfParser),
        Case("zf-new-kblist-sjk",    "zf-new-kblist/kblist_with_sjklist_and_empty.json",      ::JwNewZfParser),
        Case("zf-new-kblist-wrap",   "zf-new-kblist/kblist_mobile_deeply_wrapped.json",       ::JwNewZfParser),
        Case("zf-new-kblist-missing","zf-new-kblist/kblist_missing_fields.json",              ::JwNewZfParser),
        Case("zf-new-kblist-none",   "zf-new-kblist/kblist_no_courses_this_semester.json",    ::JwNewZfParser),
        Case("zf-new-t1-festival",   "zf-new-html/table1_festival_view.html",                 ::JwNewZfParser),
        Case("zf-new-grid",          "zf-new-html/grid_dual_view.html",                       ::JwNewZfParser),
        Case("zf-new-list",          "zf-new-html/list_dual_view.html",                       ::JwNewZfParser),
        Case("zf-new-grid-empty",    "zf-new-html/grid_empty_semester.html",                  ::JwNewZfParser),
        Case("zf-new-grid-missing",  "zf-new-html/grid_missing_fields.html",                  ::JwNewZfParser),
        Case("zf-new-login",         "zf-new-html/login_page.html",                           ::JwNewZfParser),
        // ---- 强智全家 (qz / qz_crazy / qz_br / qz_with_node / qz_old) ----
        Case("qz-base-teacher",      "qz-base-crazy/edge_teacher_attr.html",                  ::JwQzCrazyParser),  // fixture _doc: 适用 JwQzCrazyParser
        Case("qz-crazy-normal",      "qz-base-crazy/normal_grid.html",                        ::JwQzCrazyParser),
        Case("qz-crazy-nohdr",       "qz-base-crazy/normal_grid_no_header.html",              ::JwQzCrazyParser),
        Case("qz-crazy-comma",       "qz-base-crazy/edge_comma_weeks.html",                   ::JwQzCrazyParser),
        Case("qz-crazy-display",     "qz-base-crazy/edge_display_none.html",                  ::JwQzCrazyParser),
        Case("qz-empty-kbtable",     "qz-base-crazy/empty_kbtable.html",                      ::JwQzCrazyParser),
        Case("qz-br-normal",         "qz-br-withnode/timetable_qzbr_normal.html",             ::JwQzBrParser),
        Case("qz-wn-space",          "qz-br-withnode/timetable_qzbr_withnode_space.html",     ::JwQzWithNodeParser),
        Case("qz-wn-split",          "qz-br-withnode/timetable_qzbr_withnode_split_title.html", ::JwQzWithNodeParser),
        Case("qz-br-empty",          "qz-br-withnode/timetable_kbtable_empty.html",           ::JwQzBrParser),
        Case("qz-old-normal",        "qz-old/timetable_kbtable_normal.html",                  ::JwOldQzParser),
        Case("qz-old-hidden",        "qz-old/timetable_kbtable_hidden.html",                  ::JwOldQzParser),
        Case("qz-old-empty",         "qz-old/timetable_kbtable_empty.html",                   ::JwOldQzParser),
        // ---- 青果/乘方 (cf) ----
        Case("cf-typical",  "cf-chengfang/typical_two_courses.html",     ::JwChengFangParser),
        Case("cf-sd",       "cf-chengfang/single_double_weeks.html",     ::JwChengFangParser),
        Case("cf-multi",    "cf-chengfang/multi_segment_weeks.html",     ::JwChengFangParser),
        Case("cf-escaped",  "cf-chengfang/escaped_quotes_multiline.html", ::JwChengFangParser),
        Case("cf-missing",  "cf-chengfang/missing_fields.html",          ::JwChengFangParser),
        Case("cf-empty",    "cf-chengfang/empty_timetable.html",         ::JwChengFangParser),
        Case("cf-login",    "cf-chengfang/login_page_no_kbxx.html",      ::JwChengFangParser),
        // ---- 北大 (pku) / 北师珠 (bnuz) ----
        Case("pku-normal",  "pku-bnuz/pku_normal.html",             ::JwPekingParser),
        Case("pku-sd",      "pku-bnuz/pku_single_double_week.html", ::JwPekingParser),
        Case("pku-missing", "pku-bnuz/pku_missing_fields.html",     ::JwPekingParser),
        Case("pku-empty",   "pku-bnuz/pku_empty.html",              ::JwPekingParser),
        Case("pku-login",   "pku-bnuz/pku_login.html",              ::JwPekingParser),
        Case("bnuz-normal",  "pku-bnuz/bnuz_normal.html",           ::JwBnuzParser),
        Case("bnuz-missing", "pku-bnuz/bnuz_missing_fields.html",   ::JwBnuzParser),
        Case("bnuz-empty",   "pku-bnuz/bnuz_empty.html",            ::JwBnuzParser),
        Case("bnuz-login",   "pku-bnuz/bnuz_login.html",            ::JwBnuzParser),
        // ---- 湖南科技大学 (hnust) ----
        Case("hnust-hidden", "hnust-urp/hnust_kbtable_hidden_div.html", ::JwHnustParser),
        Case("hnust-empty",  "hnust-urp/hnust_empty_kbtable.html",      ::JwHnustParser),
        Case("hnust-login",  "hnust-urp/hnust_login_page.html",         ::JwHnustParser),
        // ---- URP (urp) / URP Nova (urp_new) ----
        Case("urp-displaytag", "hnust-urp/urp_displayTag_table.html",           ::JwUrpParser),
        Case("urp-striped",    "hnust-urp/urp_striped_table_trimmed_cols.html", ::JwUrpParser),
        Case("urp-grid",       "hnust-urp/urp_grid_day_node_td_id.html",        ::JwUrpParser),
        Case("urp-empty",      "hnust-urp/urp_grid_empty.html",                 ::JwUrpParser),
        Case("urp-new-courses","detection-pages/urp-new-schedule-courses.html", ::JwNewUrpParser),
        // ---- 金智 (wisedu) ----
        Case("wisedu-normal",  "wisedu-json/xskcb_normal.json",       ::JwWiseduParser),
        Case("wisedu-missing", "wisedu-json/xskcb_missing_fields.json", ::JwWiseduParser),
        Case("wisedu-empty",   "wisedu-json/xskcb_empty_rows.json",   ::JwWiseduParser),
    )

    @Test
    fun `every fixture matches its nine-field expected contract`() {
        assertTrue("caseTable 应 >= 60 行", caseTable.size >= 60)
        assertEquals("id 不得重复", caseTable.size, caseTable.distinctBy { it.id }.size)
        val failures = StringBuilder()
        for (c in caseTable) {
            val source = res(c.source)
            val expected = expectedCourses(res(expectedPath(c.source)))
            val actual = try {
                c.factory(source).generateCourseList()
            } catch (e: Exception) {
                failures.append("${c.id}: parser threw ${e::class.simpleName}: ${e.message}\n")
                continue
            }
            if (expected.size != actual.size) {
                failures.append("${c.id}: count expected=${expected.size} actual=${actual.size}\n")
                continue
            }
            expected.zip(actual).forEachIndexed { i, (e, a) ->
                if (a.name != e.name)
                    failures.append("${c.id}[$i].name expected=${e.name} actual=${a.name}\n")
                listOf("day" to a.day, "startNode" to a.startNode,
                       "endNode" to a.endNode, "startWeek" to a.startWeek,
                       "endWeek" to a.endWeek, "type" to a.type).forEach { (k, v) ->
                    val exp = when (k) {
                        "day" -> e.day; "startNode" -> e.startNode; "endNode" -> e.endNode
                        "startWeek" -> e.startWeek; "endWeek" -> e.endWeek; else -> e.type
                    }
                    if (exp != v)
                        failures.append("${c.id}[$i].$k expected=$exp actual=$v\n")
                }
                if (a.teacher != e.teacher)
                    failures.append("${c.id}[$i].teacher expected=${e.teacher} actual=${a.teacher}\n")
                if (a.room != e.room)
                    failures.append("${c.id}[$i].room expected=${e.room} actual=${a.room}\n")
            }
        }
        assertTrue("契约不符:\n$failures", failures.isBlank())
    }

    @Test
    fun `qz missing kbtable throws recognizable parse exception`() {
        // T8 契约: #kbtable 不存在 → JwParseException (message 非空, 不再静默空成功)。
        val missing = listOf(
            "qz-base-crazy/missing_kbtable.html",
            "qz-base-crazy/no_kbtable_login.html",
            "qz-br-withnode/login_page.html",
            "qz-old/login_page.html",
        )
        for (path in missing) {
            val error = assertThrows(path, JwParseException::class.java) {
                JwQzParser(res(path)).generateCourseList()
            }
            assertEquals(path, "NO_TABLE_CONTAINER_MARKER", error.attempts.first().exception)
            assertTrue(path, !error.message.isNullOrBlank())
        }
    }

    // ---------- helpers ----------
    private fun resOrNull(relPath: String): String? =
        JwParserFixtureTest::class.java.classLoader?.getResourceAsStream("jw_fixtures/$relPath")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

    private fun res(relPath: String): String =
        requireNotNull(resOrNull(relPath)) { "missing fixture jw_fixtures/$relPath" }

    /** 兼容三种命名: X.expected.json (html/json 去扩展名) 与 wisedu-json 的 X.json.expected.json */
    private fun expectedPath(sourceRel: String): String {
        val dir = sourceRel.substringBeforeLast('/')
        val base = sourceRel.substringAfterLast('/')
        val stem = base.substringBeforeLast('.')   // X.html / X.json → X
        val candidates = listOf(
            "$dir/$stem.expected.json",
            "$dir/$base.expected.json",
            "$dir/$base.json.expected.json",
        )
        for (c in candidates) {
            if (resOrNull(c) != null) return c
        }
        throw AssertionError("expected 缺失: $sourceRel (试过 $candidates)")
    }

    private fun expectedCourses(jsonText: String): List<ExpectedCourse> {
        val root = jsonText.trim()
        val arr: JSONArray = if (root.startsWith("["))
            JSONArray(root)
        else
            JSONObject(root).optJSONArray("courses") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ExpectedCourse(
                name = o.optString("name"),
                day = o.getInt("day"),
                startNode = o.getInt("startNode"), endNode = o.getInt("endNode"),
                startWeek = o.getInt("startWeek"), endWeek = o.getInt("endWeek"),
                type = o.getInt("type"),
                teacher = o.optString("teacher"), room = o.optString("room"),
            )
        }
    }

    /** expected 行 (不用 JwCourse 直接比, 避免依赖其默认值语义) */
    private data class ExpectedCourse(
        val name: String, val day: Int, val startNode: Int, val endNode: Int,
        val startWeek: Int, val endWeek: Int, val type: Int,
        val teacher: String, val room: String,
    )
}
