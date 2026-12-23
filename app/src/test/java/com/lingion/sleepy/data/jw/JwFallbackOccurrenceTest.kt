package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 通用兜底解析器：只接受给出完整坐标的数据，未知周次和星期不得猜测。 */
class JwFallbackOccurrenceTest {
    @Test fun `complete JSON rows keep sparse weeks ranges and parity`() {
        assertEquals(listOf(2, 6, 10).map { JwCourse("课程", "A101", "教师", 3, 5, 6, it, it) }, JwJzParser(
            """[{"courseName":"课程","weekday":3,"beginSection":5,"endSection":6,"weeks":[2,6,10],"teacher":"教师","room":"A101"}]""").generateCourseList())
        assertEquals(listOf(JwCourse("课程", day = 5, startNode = 7, endNode = 9, startWeek = 2, endWeek = 12, type = 2)), JwJzParser(
            """[{"name":"课程","day":5,"startNode":7,"endNode":9,"startWeek":2,"endWeek":12,"type":2}]""").generateCourseList())
    }

    @Test fun `unknown weeks and out of range weekdays create no course`() {
        for (source in listOf(
            """[{"courseName":"课程","weekday":3,"beginSection":5,"endSection":6}]""",
            """<table><tr data-day="3" data-node="5" data-course="课程"><td>课程</td><td>周三第5节</td><td>教师</td></tr></table>""",
            "课程,3,5,A101,教师",
        ) + listOf(-1, 0, 8).map { """[{"courseName":"课程","weekday":$it,"beginSection":5,"weeks":[1,2]}]""" }) {
            assertEquals(source, emptyList<JwCourse>(), JwJzParser(source).generateCourseList())
        }
    }
}
