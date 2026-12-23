package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 页面能给出的课表名和学期长度,只对声明了对应协议的学校生效。 */
class JwSourceTableNameTest {
    private val wuhan = "武汉船舶职业技术学院"

    private fun classes(vararg values: String) = "<table><tr>" + values.joinToString("") {
        "<td data-role='item'><div class='mtt_arrange_item'><div class='mtt_item_bjmc'>$it</div></div></td>"
    } + "</tr></table>"

    @Test
    fun `WIST uses sorted class names and its declared twenty weeks`() {
        assertEquals("武船课表", JwSourceTableName.resolve("<table></table>", "wist", wuhan))
        assertEquals("武船A班,B班课表", JwSourceTableName.resolve(classes("B班", "A班", "B班", " "), "wist", wuhan))
        assertEquals(20, JwSourceCalendar.resolveWeekCount("<table></table>", "wist", wuhan))
        for ((type, name) in listOf("wist" to "其他学校", "wisedu" to wuhan, "jz" to wuhan)) {
            assertNull(type, JwSourceTableName.resolve(classes("A"), type, name))
            assertEquals(type, 0, JwSourceCalendar.resolveWeekCount(classes("A"), type, name))
        }
    }

    @Test
    fun `Shanghai University uses the quarter shown on the page`() {
        val page = "<a class='gologin-btn'><span class='el-link--inner'>2026-2027学年秋季学期</span></a>"
        assertEquals("26-27秋", JwSourceTableName.resolve(page, "shu2024", "上海大学"))
        assertNull(JwSourceTableName.resolve(page, "unknown", "上海大学"))
    }
}
