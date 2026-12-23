package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四川大学：dateList JSON，星期从零开始，周次来自 weekDescription。 */
class JwScuParserTest {
    @Test fun `fixture maps every field and expands separate weeks`() {
        val parser = JwScuParser(jwClasspathText("jw/fixtures/scu/courses.sample.json"))
        assertEquals(listOf(
        JwCourse("高等数学", "江安校区一教A楼301", "王教授", 1, 1, 2, 1, 16),
        JwCourse("大学物理", "江安校区一教B楼202", "李老师", 3, 5, 6, 2, 15),
    ) + (2..16 step 2).map { JwCourse("数据结构实验", "江安校区计算机楼401", "张老师", 5, 7, 8, it, it) } + listOf(
        JwCourse("英语口语", "望江校区外语楼501", "Smith", 2, 9, 10, 1, 16),
    ), parser.generateCourseList())
        assertTrue(parser.confidence() >= 80)
        assertTrue(parser.matchedFeatures().any { it.contains("selectCourseList", ignoreCase = true) })
        assertEquals(0, JwScuParser("""{"other":[]}""").confidence())
    }

    @Test fun `parity marker keeps its type and moves the endpoint onto that parity`() {
        for ((weeks, expected) in listOf("2-15周单" to Triple(3, 15, 1), "1-16周（双）" to Triple(2, 16, 2), "2-16周(双)" to Triple(2, 16, 2))) {
            val source = """{"dateList":[{"selectCourseList":[{"attendClassTeacher":"X","courseName":"周次","timeAndPlaceList":[{
                "classroomName":"A101","teachingBuildingName":"一教","weekDescription":"$weeks","classSessions":1,
                "continuingSession":2,"classDay":0,"campusName":"望江"}]}]}]}"""
            assertEquals(weeks, listOf(JwCourse("周次", "一教A101", "X", 1, 1, 2, expected.first, expected.second, expected.third)),
                JwScuParser(source).generateCourseList())
        }
    }
}
