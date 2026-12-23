package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 西北工业大学研究生：sample-table-1 表、校区作息与学期名。 */
class JwNwpuPostParserTest {
    private val fixture = jwClasspathText("jw/nwpu/sample-table-1.html")
    private val fixtureCourses = listOf(
        JwCourse("高等计算机体系结构(2024硕01班)", "教学西楼D 101", "张老师", 1, 1, 2, 1, 16, credit = 3.0f, note = "计算机学院 CP001 秋季必修"),
        JwCourse("高等计算机体系结构(2024硕01班)", "实验大楼B 204", "张老师", 3, 5, 6, 1, 16, credit = 3.0f, note = "计算机学院 CP001 秋季必修"),
        JwCourse("应用密码学(2024硕02班)", "长安校区教学东楼A 201", "李老师", 2, 7, 8, 2, 17, 2, credit = 2.0f, note = "网络空间安全学院 NS002 限选"),
        JwCourse("应用密码学(2024硕02班)", "友谊校区毅字楼 302", "李老师", 4, 11, 13, 1, 15, 1, credit = 2.0f, note = "网络空间安全学院 NS002 限选"),
        JwCourse("飞行器动力学", "新楼 401", "王老师", 5, 3, 4, 5, 5, credit = 2.5f, note = "航空学院 AE003 专业选修"),
    )

    @Test fun `fixture keeps every field through frame anchor and registry`() {
        val parser = JwNwpuPostParser(fixture)
        assertEquals(fixtureCourses, parser.generateCourseList())
        assertTrue(parser.confidence() >= 90)
        assertTrue(parser.matchedFeatures().containsAll(listOf("id:sample-table-1", "col:上课时间")))
        assertTrue(FrameTraversalTree.findAnchors(fixture).contains("sample-table-1"))
        assertEquals(fixtureCourses, JwParserRegistry.selectBest(fixture).first)
    }

    @Test fun `node grammar changes only the first slot and invalid slots disappear`() {
        val time = "教学西楼D-101(第1-16周 星期一上1-2节)"
        for ((replacement, nodes) in linkedMapOf(
            "教学西楼D-101(第1-16周 星期八上1-2节)" to null,
            "教学西楼D-101(星期一上1-2节)" to null,
            "教学西楼D-101(第1-16周 星期一晚4节)" to null,
            "教学西楼D-101(第1-16周 星期一上1-2节 第1-16周)" to (1 to 2),
            "教学西楼D-101(第1-16周 星期一上1节上1节)" to (1 to 1),
            "教学西楼D-101(第1-16周 星期一上1节,2节)" to (1 to 2),
        )) {
            val first = nodes?.let { listOf(fixtureCourses[0].copy(startNode = it.first, endNode = it.second)) }.orEmpty()
            assertEquals(replacement, first + fixtureCourses.drop(1), JwNwpuPostParser(fixture.replace(time, replacement)).generateCourseList())
        }
    }

    @Test fun `blank course name and login page produce no course`() {
        assertEquals(fixtureCourses.drop(2), JwNwpuPostParser(fixture.replace("<td>高等计算机体系结构</td>", "<td></td>")).generateCourseList())
        assertEquals(emptyList<JwCourse>(), JwNwpuPostParser("<html><form action='/login'><input type='password'></form></html>").generateCourseList())
    }

    private fun row(times: String): String = """
        <table id="sample-table-1">
        <thead><tr><th>院系</th><th>课程编号</th><th>课程名称</th><th>班级名称</th>
        <th>主讲教师</th><th>学分</th><th>班级说明</th><th>上课时间</th></tr></thead>
        <tbody><tr><td>数学</td><td>M501</td><td>数学分析2</td><td>硕一班</td>
        <td>陈老师</td><td>2.5</td><td>限选</td><td>$times</td></tr></tbody></table>
    """.trimIndent()

    @Test fun `credit and note survive every separated occurrence without blank separators`() {
        val expected = listOf(
            JwCourse("数学分析2(硕一班)", "长安 教一", "陈老师", 1, 1, 1, 1, 7, 1, credit = 2.5f, note = "数学 M501 限选"),
            JwCourse("数学分析2(硕一班)", "长安 教一", "陈老师", 1, 3, 3, 1, 7, 1, credit = 2.5f, note = "数学 M501 限选"),
            JwCourse("数学分析2(硕一班)", "长安 教二", "陈老师", 3, 7, 8, 2, 6, 2, credit = 2.5f, note = "数学 M501 限选"),
        )
        val html = row("长安-教一(第1-7周 单周 星期一上1节上3节)<br>长安-教二(第2-6周 双周 星期三下1节下2节)")
        assertEquals(expected, JwNwpuPostParser(html).generateCourseList())
        assertEquals(expected.map { it.copy(note = "M501") }, JwNwpuPostParser(
            html.replace("<td>数学</td>", "<td></td>").replace("<td>限选</td>", "<td></td>")).generateCourseList())
    }

    private fun source(vararg times: String, term: String = "2026-2027秋"): String = """
        <select id="xq"><option>2025-2026春</option><option selected>$term</option></select>
        <table id="sample-table-1"><thead><tr><th>课程名称</th><th>上课时间</th></tr></thead>
        <tbody>${times.joinToString("") { "<tr><td>数学分析2</td><td>$it</td></tr>" }}</tbody></table>
    """.trimIndent()

    private fun periods(html: String) = JwSourcePeriods.resolve(html, "nwpu_post", "西北工业大学 - 研究生", emptyList())

    @Test fun changanDefaultRetainsAllThirteenPeriods() {
        val actual = periods(source("长安-教一(第1-7周 星期一上1节)"))
        val expected = "08:30-09:15 09:25-10:10 10:30-11:15 11:25-12:10 12:20-13:05 13:05-13:50 14:00-14:45 14:55-15:40 16:00-16:45 16:55-17:40 19:00-19:45 19:55-20:40 20:40-21:25"
            .split(' ').mapIndexed { index, value -> Triple(index + 1, value.substringBefore('-'), value.substringAfter('-')) }
        assertEquals(expected, actual)
    }

    @Test fun campusVoteCountsRowsAndIgnoresTextOutsideTheTimeColumn() {
        for (html in listOf(
            source("长安", "友谊"),
            source("长安<br>友谊<br>友谊"),
            source("友谊<br>友谊<br>友谊", "长安", "长安"),
            source("无校区"),
            source("长安").replace("数学分析2", "友谊友谊友谊") + "<p>友谊</p>",
        )) assertEquals(html, Triple(1, "08:30", "09:15"), periods(html).firstOrNull())
    }

    @Test fun youyiSeasonUsesCurrentMonthWithBothBoundaries() {
        val html = source("友谊", "友谊", "长安")
        val winter = "08:00-08:50 09:00-09:50 10:10-11:00 11:10-12:00 12:10-13:00 13:10-14:00 14:00-14:50 15:00-15:50 16:10-17:00 17:10-18:00 19:00-19:50 20:00-20:50 20:50-21:25"
        val summer = "08:00-08:50 09:00-09:50 10:10-11:00 11:10-12:00 12:10-13:10 13:20-14:20 14:30-15:20 15:30-16:20 16:40-17:30 17:40-18:30 19:30-20:20 20:30-21:20 20:40-21:25"
        for (month in 1..12) {
            val expected = (if (month in 5..9) summer else winter).split(' ').mapIndexed { index, value ->
                Triple(index + 1, value.substringBefore('-'), value.substringAfter('-'))
            }
            assertEquals("month=$month", expected, JwNwpuPostSourceMetadata.periods(html, month))
        }
    }

    @Test fun selectedTermSeedsTheImportedTableName() {
        assertEquals("西工大研 2026-2027秋", JwSourceTableName.resolve(source("长安"), "nwpu_post", "西北工业大学"))
        assertEquals("西工大研 2027春", JwSourceTableName.resolve(source("友谊", term = "2027春"), "nwpu_post", "西北工业大学"))
    }

    @Test fun unrelatedPageHasNoSourceMetadata() {
        assertTrue(periods("<p>长安 友谊</p>").isEmpty())
        assertNull(JwSourceTableName.resolve("<select id='xq'><option selected>2026秋</option></select>", "nwpu_post", "西北工业大学"))
        assertNull(JwSourceTableName.resolve(source("长安").replace(" selected", ""), "nwpu_post", "西北工业大学"))
    }

    @Test fun capturedClockAlwaysOverridesDefaults() {
        val captured = listOf(Triple(1, "09:01", "09:46"))
        assertEquals(captured, JwSourcePeriods.resolve(source("友谊"), "nwpu_post", "西北工业大学", captured))
    }
}
