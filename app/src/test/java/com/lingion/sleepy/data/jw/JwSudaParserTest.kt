package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 苏州大学旧课表 DataGrid1：每个物理行一节，跨行数决定结束节次。样例按源码字段合成。 */
class JwSudaParserTest {
    private fun course(name: String = "课程甲", weeks: String = "第1-7周单") = "课程:$name<br>(C303)<br>$weeks<br>主讲教师:赵老师"
    private fun table(rows: String, header: String = "<td>星期一</td>", id: String = "DataGrid1") = "<table id='$id'><tr align='center'>$header</tr>$rows</table>"
    private fun blank(count: Int) = "<tr><td></td></tr>".repeat(count)
    private fun c(day: Int, start: Int, end: Int, first: Int = 1, last: Int = 7, type: Int = 1, name: String = "课程甲") = JwCourse(name, "C303", "赵老师", day, start, end, first, last, type)
    private fun expect(label: String, html: String, vararg expected: JwCourse) = assertJwRoutes("suda_post", html, expected.toList(), label)

    @Test fun `跨行与居中的节次列不移动后面的星期，同格多门课各自保留`() {
        val gutter = "<td align='center'>第1节</td>"
        expect("跨行", table("<tr>$gutter<td rowspan='2'>${course(weeks = "第1-8周")}</td><td></td></tr><tr>$gutter<td>物理<br>${course("物理", "第2-10周双")}</td></tr>",
            "<td>节次</td><td>星期一</td><td>星期二</td>", "MainWork_DataGrid1"), c(1, 1, 2, 1, 8, 0), c(2, 2, 2, 2, 10, 2, "物理"))
        expect("同格多门课，缺周次的不猜", table("<tr><td>${course()}<br><br>${course("课程乙", "第2-8周双")}<br><br>课程:无周次课程<br>(C303)<br>主讲教师:丙老师</td></tr>"),
            c(1, 1, 1), c(1, 1, 1, 2, 8, 2, "课程乙"))
    }

    @Test fun `高节次按跨行数保留到资源上限，无效跨行拒绝但仍占住自己的列`() {
        expect("跨三十一行", table("<tr><td rowspan='31'>${course()}</td></tr>"), c(1, 1, 31))
        expect("上限", table(blank(364) + "<tr><td rowspan='2'>${course()}</td></tr>"), c(1, 365, 366))
        assertEquals("超过上限的行", emptyList<JwCourse>(), JwSudaParser(table(blank(366) + "<tr><td>${course()}</td></tr>")).generateCourseList())
        for (span in listOf("0", "-1", "bad", "2147483648", "2147483647", "367"))
            expect("跨行 $span", table("<tr><td rowspan='$span'>${course("坏课")}</td><td>${course()}</td></tr>"), c(2, 1, 1))
        expect("越过上限仍占列", table(blank(364) + "<tr><td rowspan='3'>${course("坏课")}</td><td></td></tr><tr><td>${course()}</td></tr>"), c(2, 366, 366))
        expect("超大跨行不溢出", table("<tr><td rowspan='2147483647'>${course("坏课")}</td><td></td></tr><tr><td>${course()}</td></tr>"), c(2, 2, 2))
    }
}
