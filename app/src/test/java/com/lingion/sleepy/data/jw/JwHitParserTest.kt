package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 哈工大课表页：一格内多位教师、多段周次，节次可以写在行首或安排里。 */
class JwHitParserTest {
    private fun parse(source: String) = assertUndergradBImportRoutes(source, "hit")
    private fun table(nodes: String, card: String, eightColumns: Boolean = false, anchor: String = "class='xfyq_con'") =
        "<table $anchor><tr>" + (if (eightColumns) "" else "<td>上午</td>") + "<td>$nodes</td><td>$card</td>" + "<td></td>".repeat(6) + "</tr></table>"
    private val math = JwCourse("数学", "A", "王老师", 1, 1, 2, 1, 8)

    @Test fun keepsTeachersRoomsParityAndSparseWeeksScopedToEachArrangement() {
        val card = "数学<br>王老师[1-5单]周A，李老师[2-8双]周B<br>英语<br>陈老师[1,3,7]周C<br>物理<br>[1-8]周D，李老师[9-16]周E<br>化学<br>[1-8]周"
        assertEquals(listOf(
            JwCourse("数学", "A", "王老师", 1, 1, 2, 1, 5, 1), JwCourse("数学", "B", "李老师", 1, 1, 2, 2, 8, 2),
            JwCourse("英语", "C", "陈老师", 1, 1, 2, 1, 1), JwCourse("英语", "C", "陈老师", 1, 1, 2, 3, 3), JwCourse("英语", "C", "陈老师", 1, 1, 2, 7, 7),
            JwCourse("物理", "D", "", 1, 1, 2, 1, 8), JwCourse("物理", "E", "李老师", 1, 1, 2, 9, 16),
            JwCourse("化学", "", "", 1, 1, 2, 1, 8),
        ), parse(table("第1-2节", card)))
    }

    @Test fun eightColumnRowsUseRowNodesUnlessTheArrangementNamesItsOwn() {
        assertEquals("安排自带节次并沿用课名", listOf(math.copy(startNode = 31, endNode = 32), JwCourse("数学", "B", "李老师", 1, 31, 32, 9, 16)),
            parse(table("第3,5节", "数学<br>王老师[1-8]周A第31-32节<br>李老师[9-16]周B第31-32节", eightColumns = true)))
        assertEquals("行首离散节次", listOf(math.copy(startNode = 3, endNode = 3), math.copy(startNode = 5, endNode = 5)),
            parse(table("第3,5节", "数学<br>王老师[1-8]周A", eightColumns = true)))
    }

    @Test fun usesFirstProductiveHeadSegmentAndSecondTableAnchor() {
        assertEquals(listOf(math), parse("<head>metadata</head>" + table("第1-2节", "数学<br>王老师[1-8周]A", anchor = "id='xszp'") +
            "<head>duplicate</head>" + table("第9-10节", "数学<br>王老师[1-8]周A")))
    }

    @Test fun rejectsBadRangesAndNeverBorrowsNameAcrossCells() {
        for ((node, card) in listOf("第0节" to "数学<br>王老师[1-8]周A", "第1-2节" to "数学<br>王老师[8-1]周A", "第1-2节" to "数学<br>王老师[1-367]周A",
            "第1-2节" to "王老师[1-8]周A", "第1-2节" to "数学<br>王老师[未知]周A"))
            assertEquals("$node $card", emptyList<JwCourse>(), parse(table(node, card)))
        assertEquals("后一格没有课名", listOf(math), parse(table("第1-2节", "数学<br>王老师[1-8]周A").replaceFirst("<td></td>", "<td>李老师[1-8]周B</td>")))
    }
}
