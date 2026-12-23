package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 上海科技大学 2024 研究生系统：沿用金智表格，但节次时刻由学校作息给出。 */
class JwShtu2024OccurrenceTest {
    private fun html(node: Int, span: Int = 1) = """<table id="jsTbl_1"><tr><td xq="5" jc="$node" rowspan="$span">
        <div class="arrage"><p>研</p><p>第2-6双周(张老师)</p><p>研讨(一班)</p><p>C303</p><p>面授讲课</p></div>
        </td></tr></table>"""
    private fun parse(node: Int, span: Int = 1) = JwParserRegistry.parserFor("shtu_post_2024", html(node, span)).generateCourseList()

    @Test fun `every official period carries its actual time`() {
        listOf("08:15" to "09:00", "09:10" to "09:55", "10:15" to "11:00", "11:10" to "11:55",
            "13:00" to "13:45", "13:55" to "14:40", "15:00" to "15:45", "15:55" to "16:40",
            "16:50" to "17:35", "18:00" to "18:45", "18:55" to "19:40", "19:50" to "20:35", "20:45" to "21:30",
        ).forEachIndexed { index, (start, end) ->
            assertEquals(listOf(JwCourse("研讨", "C303", "张老师", 5, index + 1, index + 1, 2, 6, 2, start, end)), parse(index + 1))
        }
        assertEquals("没有第 14 节", emptyList<JwCourse>(), parse(14))
    }

    @Test fun `multi period clock survives import and draft but is not guessed for other jz schools`() {
        val rows = assertDeclaredOnly("shtu_post_2024", html(11, 3),
            meetings("研讨", "C303", "张老师", listOf(2, 4, 6), 5, 11..13, start = "18:55", end = "21:30"))
        val entity = JwImportViewModel(android.app.Application()).toCourseEntities(rows, 7L, "#FF6750A4").single()
        assertEquals(listOf("18:55", "21:30", true), listOf(entity.startTime, entity.endTime, entity.ownTime))
        assertEquals("", JwParserRegistry.selectBest(html(1), "jz").first.single().startTime)
    }
}
