package com.lingion.sleepy.data.jw

import org.junit.Test

class JwKgZxParserTest {
    @Test fun kgZxPreservesReportCreditAndTeacher() {
        val cells = MutableList(11) { "<td></td>" }
        cells[1] = "<td>[001]材料学</td>"; cells[2] = "<td>2.5</td>"; cells[4] = "<td>王老师</td>"
        cells[10] = "<td>[1-3周]星期三[3-4节]/A</td>"
        verify("kg_zx", "<div id='pageRpt'><table><tr>" + cells.joinToString("") + "</tr></table></div>",
            listOf(JwCourse("材料学", "A", "王老师", 3, 3, 4, 1, 3, credit = 2.5f)))
    }

    private fun verify(type: String, source: String, expected: List<JwCourse>) {
        assertImportRoutes(type, source, expected)
        assertDeclaredHtmlFrame(type, source, expected)
    }
}
