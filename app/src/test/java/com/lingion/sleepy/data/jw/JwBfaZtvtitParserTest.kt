package com.lingion.sleepy.data.jw

import org.junit.Assert.assertFalse
import org.junit.Test

/** 北京电影学院与浙江交通职业技术学院：两种列序固定的课表。 */
class JwBfaZtvtitParserTest {
    private fun tr(vararg cells: String) = cells.joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }

    private fun bfa(vararg rows: String) =
        rows.joinToString("", "<table id=\"studentRecordTable\"><tbody>", "</tbody></table>")

    private fun ztvtit(cells: String) = "<table class=\"scheduleTable table table-bordered table-hover\"><tr>$cells</tr></table>"

    private fun info(name: String, room: String, teacher: String, weeks: String) = "<div class=\"courseInfo\">" +
        "<span>$name</span><span class=\"place\">$room</span><span class=\"teacher\">$teacher</span>" +
        "<span class=\"WeekDetail\">$weeks</span></div>"

    @Test fun `BFA preserves six columns disjoint periods and each week fragment`() {
        val source = bfa(tr("电影&amp;声音", "李老师", "第1-5单周,第8-10双周", "7", "1-2,5-6", "-"),
            tr("电影&amp;声音", "王老师", "12周", "3", "9", "摄影棚"))
        assertImportRoutes("bfa", source, listOf(
            JwCourse("电影&声音", "", "李老师", 7, 1, 2, 1, 5, 1),
            JwCourse("电影&声音", "", "李老师", 7, 1, 2, 8, 10, 2),
            JwCourse("电影&声音", "", "李老师", 7, 5, 6, 1, 5, 1),
            JwCourse("电影&声音", "", "李老师", 7, 5, 6, 8, 10, 2),
            JwCourse("电影&声音", "摄影棚", "王老师", 3, 9, 9, 12, 12),
        ))
        assertFalse(JwParserRegistry.allCandidates(source).any { it.first == "bfa" })
    }

    @Test fun `BFA invalid nodes and weeks never fall back to another row`() {
        assertImportRoutes("bfa", bfa(
            tr("坏周", "T", "1-4,待定", "1", "1-2", "A"), tr("坏节", "T", "1-4周", "1", "-1-2", "A"),
            tr("缺日", "T", "1-4周", "0", "1-2", "A"), tr("好课", "T", "9周", "2", "3", "B"),
        ), listOf(JwCourse("好课", "B", "T", 2, 3, 3, 9, 9)))
    }

    @Test fun `ZTVTIT English weekday attribute and lesson are independent of DOM position`() {
        val source = ztvtit("<td week=\"sun\" lesson=\"9\">" + info("课程甲", "A", "张老师", "第1-5(单周),第8-10(双周)") +
            info("课程乙", "B", "李老师", "第12周") + "</td>" +
            "<td week=\"mon\" lesson=\"3\">" + info("课程甲", "C", "王老师", "6,8周") + "</td>")
        assertImportRoutes("ztvtit", source, listOf(
            JwCourse("课程甲", "A", "张老师", 7, 9, 9, 1, 5, 1),
            JwCourse("课程甲", "A", "张老师", 7, 9, 9, 8, 10, 2),
            JwCourse("课程乙", "B", "李老师", 7, 9, 9, 12, 12),
            JwCourse("课程甲", "C", "王老师", 1, 3, 3, 6, 6),
            JwCourse("课程甲", "C", "王老师", 1, 3, 3, 8, 8),
        ))
        assertFalse(JwParserRegistry.allCandidates(source).any { it.first == "ztvtit" })
    }

    @Test fun `ZTVTIT invalid attributes and missing week detail do not invent schedules`() {
        assertImportRoutes("ztvtit", ztvtit("<td week=\"bad\" lesson=\"1\">" + info("坏日", "A", "T", "1周") + "</td>" +
            "<td week=\"mon\" lesson=\"0\">" + info("坏节", "A", "T", "1周") + "</td>" +
            "<td week=\"mon\" lesson=\"1\">" + info("缺周", "A", "T", "待定") + "</td>"), emptyList())
    }
}
