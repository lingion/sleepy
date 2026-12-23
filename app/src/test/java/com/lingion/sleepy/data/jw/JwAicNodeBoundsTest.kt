package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwAicNodeBoundsTest {
    private fun parse(node: Int) = JwAicParser("<table id=\"table\"><tr><td>节次</td><td>星期一</td></tr>" +
        (1..node).joinToString("") { "<tr><td>$it</td><td>" + (if (it != node) "" else
            "<div class=\"courseInfo\"><b>实验</b><span class=\"weekDetail\">第2-3周</span><span class=\"teacher\">张老师</span>" +
                "<span class=\"place\">实训楼</span></div>") + "</td></tr>" } +
        "</table><script>getScheduleNew.do</script>").generateCourseList()

    @Test fun `grid row number is the period up to the resource boundary`() {
        assertEquals(listOf(JwCourse("实验", "实训楼", "张老师", 1, 366, 366, 2, 3)), parse(366))
        assertEquals(emptyList<JwCourse>(), parse(367))
    }
}
