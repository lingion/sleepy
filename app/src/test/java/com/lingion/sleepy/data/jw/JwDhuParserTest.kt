package com.lingion.sleepy.data.jw

import org.junit.Test

/** 东华大学网格：四个空格分隔的字段组成一门课，节次标签用汉字。页面为合成。 */
class JwDhuParserTest {
    private fun page(vararg rows: String) = "<table><tr><td>节次</td>" + (1..7).joinToString("") { "<td>星期$it</td>" } + "</tr>" +
        rows.joinToString("") { "<tr>$it</tr>" } + "</table>"
    private fun blank(count: Int) = "<td></td>".repeat(count)

    @Test fun `blocks spans and sparse period labels keep weekday teacher room and parity`() {
        assertDeclaredOnly("dhu", page("<td>一节</td><td rowspan='2'>纺织 1-3单周,6双周 张 纺A 数学 4-5周 李 松B</td>" +
            "<td>材料 1-3周,3-5周 王 语C 材料 3周 李 B</td>" + blank(5), "<td>二节</td><td>独课 8周</td>" + blank(5),
            "<td>三节</td><td rowspan='2'></td><td colspan='2'></td><td rowspan='2'>设计 2周 陈 D</td>" + blank(3),
            "<td>四节</td><td>材料 7周 刘 E</td>" + blank(4), "<td>十一节</td><td rowspan='2'>晚课 11周 赵 F</td>" + blank(6)),
            meetings("纺织", "纺A", "张", listOf(1, 3, 6), 1, 1..2), meetings("数学", "松B", "李", 4..5, 1, 1..2),
            meetings("材料", "语C", "王", 1..5, 2, 1..1), meetings("材料", "B", "李", 3..3, 2, 1..1), meetings("独课", "", "", 8..8, 2, 2..2),
            meetings("设计", "D", "陈", 2..2, 4, 3..4), meetings("材料", "E", "刘", 7..7, 2, 4..4), meetings("晚课", "F", "赵", 11..11, 1, 11..12))
    }

    @Test fun `invalid weeks labels spans and cross weekday courses never become meetings`() {
        assertDeclaredOnly("dhu", page("<td>一节</td><td colspan='2'>不明 1周 张 A</td><td>负周 -1-3周 张 A 小数 1.5周 李 B 正常 7周 王 C</td>" + blank(4),
            "<td>一.五节</td><td>假节 1周 张 A</td>" + blank(6)), meetings("正常", "C", "王", 7..7, 3, 1..1))
        assertDeclaredOnly("dhu", page("<td>一节</td><td rowspan='-2'>坏课 1周 张 A</td>" + blank(6)))
    }
}
