package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 华东交通大学网格：名称、教师@教室、周次加节次各占一行。页面为合成。 */
class JwEcjtuParserTest {
    private fun page(vararg rows: String) = "<table class='table_border'><tr><td>节次</td>" +
        (1..7).joinToString("") { "<td>星期$it</td>" } + "</tr>" + rows.joinToString("") { "<tr>$it</tr>" } + "</table>"
    private fun blank(count: Int) = "<td></td>".repeat(count)

    @Test fun `records keep teacher room sparse nodes markup and union overlapping weeks`() {
        assertDeclaredOnly("ecjtu", page("<td>上午</td><td>线性代数<br>张老师@南A<br>1-5(单),8(双) 1,3,5<br>大学物理<br>李老师@北B<br>6-7 7,8</td>" +
            "<td>材料<br>张@A<br>1-3 1,3<br>材料<br>张@A<br>3-5 1,3<br>材料<br>李@B<br>3 1,3<br></td>" + blank(4) +
            "<td><b>设计&amp;艺术</b><br/><span>张&amp;李@A&amp;B</span><br/>2 11,12</td>"),
            meetings("线性代数", "南A", "张老师", listOf(1, 3, 5, 8), 1, listOf(1, 3, 5)), meetings("大学物理", "北B", "李老师", 6..7, 1, 7..8),
            meetings("材料", "A", "张", 1..5, 2, listOf(1, 3)), meetings("材料", "B", "李", 3..3, 2, listOf(1, 3)),
            meetings("设计&艺术", "A&B", "张&李", 2..2, 7, 11..12))
    }

    @Test fun `three token form takes the teacher without manufacturing a room`() {
        for (teacher in listOf("10021", "张老师")) {
            assertEquals(teacher, meetings("实验", "", teacher, listOf(2, 4), 4, listOf(9, 11)), JwEcjtuParser(page("<td>下午</td>" + blank(3) +
                "<td>实验<br>$teacher 2-4(双) 9,11<br></td>" + blank(3))).generateCourseList().occurrences())
        }
    }

    @Test fun `spans keep visual weekdays while unknown layouts never guess one`() {
        assertDeclaredOnly("ecjtu", page("<td>一</td><td rowspan='2'>跨行<br>陈@C<br>3 1,2<br></td><td colspan='2'></td><td>中课<br>刘@D<br>4 3,4<br></td>" + blank(3),
            "<td>二</td><td>续课<br>王@E<br>7 5,6<br></td>" + blank(5)),
            meetings("跨行", "C", "陈", 3..3, 1, 1..2), meetings("中课", "D", "刘", 4..4, 4, 3..4), meetings("续课", "E", "王", 7..7, 2, 5..6))
        assertDeclaredOnly("ecjtu", page("<td>一</td><td colspan='2'>未知<br>张@A<br>1 1,2<br></td><td>明确<br>李@B<br>3 5,6<br></td>" + blank(4),
            "<td>二</td><td>短行<br>赵@C<br>8 7,8<br></td>"), meetings("明确", "B", "李", 3..3, 3, 5..6))
        assertEquals(emptyList<JwCourse>(), JwEcjtuParser("<table><tr><td>普通页面</td></tr></table>").generateCourseList())
    }

    @Test fun `malformed blocks end locally and do not rename later valid courses`() {
        val bad = listOf("-1-4 1,2", "1.5 1,2", "4-1 1,2", "2 0,2", "3 1.5,2", "2 1,0")
            .mapIndexed { index, value -> "错误$index<br>坏教师@坏教室<br>$value<br>" }.joinToString("")
        assertEquals(meetings("有效课", "真教室", "真教师", 9..9, 1, listOf(2, 4)), JwEcjtuParser(page("<td>上午</td><td>$bad" +
            "有效课<br>真教师@真教室<br>9 2,4<br></td>" + blank(6))).generateCourseList().occurrences())
    }
}
