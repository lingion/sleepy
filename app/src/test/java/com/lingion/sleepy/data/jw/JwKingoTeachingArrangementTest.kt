package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwKingoTeachingArrangementTest {
    @Test fun `five weekday kbDiv retains cells instead of requiring a weekend`() {
        val html = """<table id="kbDiv"><tbody><tr>
            <td></td><td>高等数学(1-8 A101)</td><td></td><td></td><td></td>
            </tr></tbody></table>"""
        assertEquals(listOf(JwCourse("高等数学", "A101", "", 2, 1, 1, 1, 8)),
            JwKingoParser(html).generateCourseList())
    }

    @Test fun `kbDiv separates final timing parentheses from parentheses in course name`() {
        val html = """<table id="kbDiv"><tbody><tr>
            <td>高等数学(下)(1-8 A101)</td><td></td><td></td><td></td><td></td><td></td><td></td>
            </tr></tbody></table>"""
        assertEquals(listOf(JwCourse("高等数学(下)", "A101", "", 1, 1, 1, 1, 8)),
            JwKingoParser(html).generateCourseList())
    }

    @Test fun `kbDiv preserves course name with numeric suffix parentheses`() {
        val html = """<table id="kbDiv"><tbody><tr>
            <td>大学英语(2)(1-16周 A101)</td><td></td><td></td><td></td><td></td><td></td><td></td>
            </tr></tbody></table>"""
        assertEquals(listOf(JwCourse("大学英语(2)", "A101", "", 1, 1, 1, 1, 16)),
            JwKingoParser(html).generateCourseList())
    }

    @Test fun `kbDiv splits multiple courses in one cell and propagates trailing parity`() {
        val html = """<table id="kbDiv"><tbody>
            <tr><td>时段</td><td>节次</td><td>星期一</td><td>星期二</td><td>星期三</td><td>星期四</td><td>星期五</td><td>星期六</td><td>星期日</td></tr>
            <tr><td>上午</td><td>1(08:00-08:50)</td><td></td><td></td><td></td><td>电力电子技术(6-17双周 3213电力电子技术实验室)</td><td></td><td></td><td></td></tr>
            <tr><td>2(09:00-09:50)</td><td></td><td></td><td></td><td>电力电子技术(6-17双周 3213电力电子技术实验室)</td><td></td><td></td><td></td></tr>
            <tr><td>3(10:10-11:00)</td>
                <td>电力电子技术(3-4,8-11,13-18双周 3213电力电子技术实验室)<br>电力电子技术(3-4,8-11,13-18单周 3213电力电子技术实验室)</td>
                <td>单片机原理及应用(1-2,4-18 S104软件实验室05)</td>
                <td></td>
                <td>电力电子技术(3-4,8-11,13-18双周 3213电力电子技术实验室) 电力电子技术(3-4,8-11,13-18单周 3213电力电子技术实验室) 电力电子技术(6-7 3213电力电子技术实验室)</td>
                <td>电力电子技术(3-4,8-11,13-18单周 3213电力电子技术实验室) 电力电子技术(6-8,11-16双周 3213电力电子技术实验室) 电力电子技术(7 3213电力电子技术实验室)</td>
                <td></td><td></td></tr>
            </tbody></table>"""
        val courses = JwKingoParser(html).generateCourseList()
        val mon3 = courses.filter { it.day == 1 && it.startNode == 3 }
        assertEquals(6, mon3.size)
        assertEquals(setOf(2, 1), mon3.map { it.type }.toSet())
        assertEquals(setOf("电力电子技术"), mon3.map { it.name }.toSet())
        assertEquals(setOf("3213电力电子技术实验室"), mon3.map { it.room }.toSet())
        assertEquals(listOf(3 to 4, 8 to 11, 13 to 18), mon3.filter { it.type == 2 }.map { it.startWeek to it.endWeek })
        assertEquals(listOf(3 to 4, 8 to 11, 13 to 18), mon3.filter { it.type == 1 }.map { it.startWeek to it.endWeek })

        val thu1 = courses.filter { it.day == 4 && it.startNode == 1 }
        assertEquals(listOf(JwCourse("电力电子技术", "3213电力电子技术实验室", "", 4, 1, 1, 6, 17, 2)), thu1)

        val thu3 = courses.filter { it.day == 4 && it.startNode == 3 }
        assertEquals(7, thu3.size)

        val fri3 = courses.filter { it.day == 5 && it.startNode == 3 }
        assertEquals(6, fri3.size)
    }
}
