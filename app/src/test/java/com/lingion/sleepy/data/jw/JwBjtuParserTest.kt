package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 北京交通大学：本学期课表与选课任务课表两种页面，以及两页合并抓取时的取舍（issue 19）。 */
class JwBjtuParserTest {
    private fun page(name: String) = jwClasspathText("jw/fixtures/bjtu/bjtu-$name.sample.html")

    private fun combined(first: String) =
        JwBjtuParser.DOC_MARKER_PREFIX + "stuschedule-->" + page(first) +
            JwBjtuParser.DOC_MARKER_PREFIX + "schedule-->" + page("schedule")

    @Test fun `week grammar table`() {
        for ((text, expected) in listOf(
            "第01-16周 单老师" to listOf(Triple(1, 16, 0)),
            "第01-16周(单) 张三 主校区, 主区, 9-101" to listOf(Triple(1, 15, 1)),
            "第1-16周（双）" to listOf(Triple(2, 16, 2)),
            "第2,4,6周" to listOf(Triple(2, 6, 2)),
            "第3周" to listOf(Triple(3, 3, 0)),
            "第1-4,6-10周" to listOf(Triple(1, 4, 0), Triple(6, 10, 0)),
            "第1-8周 第9-16周" to listOf(Triple(1, 8, 0), Triple(9, 16, 0)),
            "主校区, 主区, 3-302" to emptyList(),
        )) assertEquals(text, expected, JwBjtuParser.parseWeekRuns(text).map { Triple(it.startWeek, it.endWeek, it.type) })
    }

    @Test fun `current semester page keeps every field`() {
        assertEquals(listOf(
            JwCourse("高等数学A(上)", "主校区, 主区, 3-302", "张三", 1, 1, 2, 1, 16),
            JwCourse("大学英语III", "主校区, 主区, 8-201", "李梅", 2, 3, 4, 1, 15, 1),
            JwCourse("体育IV", "主校区, 东校区, 田径场", "赵刚", 4, 5, 5, 1, 16),
            JwCourse("数据结构", "主校区, 主区, 9-101", "王强", 3, 6, 7, 1, 16),
            JwCourse("操作系统", "主校区, 主区, 2-105", "孙敏", 5, 6, 7, 10, 17),
        ), JwBjtuParser(page("stuschedule")).generateCourseList())
    }

    /** 两页同时抓到时以课程更全的选课任务课表为准；其中一页掉到登录页也不影响另一页。 */
    @Test fun `combined capture uses the full schedule even when the other page expired`() {
        val expected = listOf(
            JwCourse("高等数学A(上)", "主校区, 主区, 3-302", "张三", 1, 1, 2, 1, 16),
            JwCourse("大学英语III", "主校区, 主区, 8-105", "王五", 2, 1, 2, 1, 8),
            JwCourse("大学英语III", "主校区, 主区, 8-105", "赵六", 2, 1, 2, 9, 16),
            JwCourse("线性代数", "主校区, 主区, 8-203", "周芳", 2, 3, 3, 1, 15, 1),
            JwCourse("大学物理", "主校区, 主区, 9-201", "刘洋", 3, 6, 7, 1, 16),
            JwCourse("体育IV", "主校区, 东校区, 田径场", "赵刚", 4, 5, 5, 1, 16),
            JwCourse("数据结构实验", "主校区, 主区, 2-301", "钱进", 5, 3, 4, 6, 13),
            JwCourse("计算机组成原理", "主校区, 9-105", "郑浩", 1, 6, 7, 2, 12, 2),
        )
        assertImportRoutes(JwProtocol.TYPE_BJTU, combined("stuschedule"), expected)
        assertEquals(expected, JwBjtuParser(combined("login")).generateCourseList())
        val parser = JwBjtuParser(combined("stuschedule"))
        assertEquals(95, parser.confidence())
        assertTrue(parser.matchedFeatures().containsAll(listOf("bjtu:combined-doc", "path:stuschedule", "path:schedule",
            "th:星期一", "cell:第N节", "cell:[HH:MM-HH:MM]")))
    }

    @Test fun `login foreign and plain pages are rejected`() {
        for ((source, guard) in listOf(
            page("login") to "guard:login-page",
            page("zf-foreign") to "guard:foreign-anchor",
            "<html><body><p>学号: 20210001</p></body></html>" to null,
        )) {
            val parser = JwBjtuParser(source)
            assertEquals(guard, emptyList<JwCourse>(), parser.generateCourseList())
            assertEquals(guard, 0, parser.confidence())
            if (guard != null) assertTrue(guard, guard in parser.matchedFeatures())
        }
    }
}
