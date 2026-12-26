package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 北京师范大学珠海校区：新版按星期分行的页面与旧版 table1 页面。 */
class JwBnuzParserTest {
    private fun modernRow(vararg schedules: String) = """<tr><td><div ng-repeat="c in s.info"><h4>材料 &amp; 实验</h4>
        <ul><li>${schedules.joinToString("") { "<p ng-repeat=\"t in c.times\">$it</p>" }}</li></ul>
        </div></td></tr>"""

    private fun modern(rows: String) = "<table id=\"schedule\"><tbody>$rows</tbody></table>"

    private fun legacy(node: Int, weeks: String, step: Int) =
        """<table id="table1"><tr><td>$node</td><td><span></span>材料 &amp; 实验<br>张&amp;李{$weeks}<br>A &amp; B(${step}节)<br></td></tr></table>"""

    @Test fun `modern rows are weekdays and each paragraph owns its full schedule`() {
        val source = modern("<tr><td>周一空课</td></tr>" + modernRow(
            "第1-7单,10双周第3-4节[A &amp; B]<span>张老师</span>",
            "第2,6周第8节[C303]<span>李老师</span>",
        ) + "<tr><td></td></tr>".repeat(4) + modernRow("第9周第11-13节[线上]<span>王老师</span>"))
        val expected = listOf(
            JwCourse("材料 & 实验", "A & B", "张老师", 2, 3, 4, 1, 7, 1),
            JwCourse("材料 & 实验", "A & B", "张老师", 2, 3, 4, 10, 10, 2),
            JwCourse("材料 & 实验", "C303", "李老师", 2, 8, 8, 2, 2),
            JwCourse("材料 & 实验", "C303", "李老师", 2, 8, 8, 6, 6),
            JwCourse("材料 & 实验", "线上", "王老师", 7, 11, 13, 9, 9),
        )
        assertImportRoutes("bnuz", source, expected)
        assertEquals(expected, JwParserRegistry.selectBest(source).first)
    }

    @Test fun `legacy fixture keeps parity segments and both teachers of one cell`() {
        assertImportRoutes("bnuz", jwClasspathText("jw_fixtures/pku-bnuz/bnuz_normal.html"), listOf(
            JwCourse("高等数学", "教101", "张老师", 1, 1, 2, 1, 16),
            JwCourse("大学英语", "教202", "李老师", 3, 3, 4, 1, 8, 1),
            JwCourse("大学英语", "教202", "李老师", 3, 3, 4, 9, 16, 2),
            JwCourse("体育", "体育馆", "张老师", 5, 5, 6, 1, 16),
            JwCourse("化学实验", "教401", "张老师", 2, 7, 8, 1, 16),
            JwCourse("化学实验", "教402", "李老师", 2, 7, 8, 1, 16),
        ))
        assertImportRoutes("bnuz", legacy(3, "1-3周", 2), listOf(JwCourse("材料 & 实验", "A & B", "张&李", 1, 3, 4, 1, 3)))
    }

    @Test fun `invalid coordinates and incomplete cells never become courses`() {
        for (text in listOf("第0-3周第1节[A]", "第3-1周第1节[A]", "第1,bad周第1节[A]", "第1周第0节[A]", "第1周第5-2节[A]",
            "第1周[A]", "周第1节[A]")) assertImportRoutes("bnuz", modern(modernRow(text)), emptyList())
        assertImportRoutes("bnuz", modern("<tr><td></td></tr>".repeat(7) + modernRow("第1周第1节[A]")), emptyList())
        for ((node, weeks, step) in listOf(Triple(0, "1周", 1), Triple(1, "0周", 1), Triple(1, "3-1周", 1),
            Triple(1, "1周", 0), Triple(1, "-1周", 1))) assertImportRoutes("bnuz", legacy(node, weeks, step), emptyList())
        // 四个单元格分别缺课程名结束标记、周次括号、节数和不缺字段，只有最后一个能成课。
        assertImportRoutes("bnuz", jwClasspathText("jw_fixtures/pku-bnuz/bnuz_missing_fields.html"),
            listOf(JwCourse("艺术史", "艺术楼201", "艺术老师", 4, 7, 8, 1, 16)))
        for (path in listOf("jw_fixtures/pku-bnuz/bnuz_empty.html", "jw_fixtures/pku-bnuz/bnuz_login.html", "jw_fixtures/adversarial/login-expired/bnuz_es_default_login.html"))
            assertEquals(path, emptyList<JwCourse>(), JwBnuzParser(jwClasspathText(path)).generateCourseList())
    }
}
