package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** EAMS5 解析：学生课表接口 studentTableVms、data.lessons 元数据、result.scheduleList 三种响应形态。 */
class JwEams5ParserTest {
    private fun parse(source: String) = JwEams5Parser(source).generateCourseList()

    private fun printData(fields: String) =
        """{"studentTableVms":[{"activities":[{"courseName":"课程","weekday":1,"startUnit":1,"endUnit":2,$fields}]}]}"""

    private fun datum(fields: String, lessons: String = """{"id":7,"courseName":"课程"}""") =
        """{"result":{"lessonList":[$lessons],"scheduleList":[{"lessonId":7,"weekday":2,"weekIndex":3,$fields}]}}"""

    @Test fun `datum sample keeps every week clock and inferred period`() {
        val source = jwClasspathText("jw/fixtures/eams5/schedule-table-datum.sample.json")
        assertImportRoutes(JwProtocol.TYPE_EAMS5, source, listOf(
            JwCourse("高等数学", "A楼101", "张三", 1, 1, 2, 1, 1, 0, "08:00", "09:50"),
            JwCourse("高等数学", "A楼101", "张三", 1, 1, 2, 2, 2, 0, "08:00", "09:50"),
            JwCourse("大学物理", "B楼205", "李四", 3, 3, 4, 1, 1, 0, "10:10", "12:00"),
            JwCourse("数据结构实验", "实验楼401", "王五", 5, 5, 8, 5, 5, 0, "14:00", "18:00"),
        ))
        val parser = JwEams5Parser(source)
        assertEquals(95, parser.confidence())
        assertTrue(parser.matchedFeatures().any { "scheduleList" in it } && parser.matchedFeatures().any { "lessonList" in it })
    }

    @Test fun `print data sample expands every week form`() {
        val source = jwClasspathText("jw/fixtures/eams5/get-data-ahu.sample.json")
        assertImportRoutes(JwProtocol.TYPE_EAMS5, source, listOf(
            JwCourse("高等数学", "龙河校区 博学南楼 A101", "张教授", 1, 1, 2, 1, 16),
            JwCourse("大学物理", "龙河校区 博学南楼 B205", "李副教授/钱讲师", 2, 3, 4, 2, 8, 2),
        ) + listOf(5, 7, 9).map { JwCourse("数据结构", "磬苑校区 计算机学院实验楼 301", "王讲师", 3, 5, 6, it, it) } +
            JwCourse("离散数学", "龙河校区 博学北楼 302", "赵教授", 4, 7, 8, 1, 16, 1) +
            listOf(8, 10, 12, 14).map { JwCourse("形势与政策", "龙河校区 行政楼 报告厅", "钱老师", 5, 9, 10, it, it) })
        val parser = JwEams5Parser(source)
        assertEquals(100, parser.confidence())
        assertTrue(parser.matchedFeatures().any { "studentTableVms" in it })
    }

    /** 宣城校区真实抓取：响应自带作息表时，节次按开始时刻精确查表，不再套用通用五段作息。 */
    @Test fun `captured campus layout maps every start time exactly`() {
        val courses = parse(jwClasspathText("jw/fixtures/eams5/hfut-xc-datum-with-layout.json"))
        assertEquals(mapOf((1 to 2) to 22, (3 to 4) to 47, (5 to 6) to 35, (7 to 8) to 10, (10 to 11) to 8),
            courses.groupingBy { it.startNode to it.endNode }.eachCount())
        fun nodes(name: String, day: Int? = null, week: Int? = null) = courses
            .filter { it.name == name && (day == null || it.day == day) && (week == null || it.startWeek == week) }
            .map { it.startNode to it.endNode }.toSet()
        assertEquals(setOf(7 to 8), nodes("习近平新时代中国特色社会主义思想概论", 2, 5))
        assertEquals(setOf(10 to 11), nodes("情景喜剧与美国文化"))
        assertEquals(setOf(3 to 4), nodes("操作系统", 1))
        assertEquals(setOf(5 to 6, 3 to 4), nodes("数字媒体技术"))
    }

    @Test fun `datum without layout falls back to duration but never invents a start`() {
        fun course(name: String, start: Int, end: Int, from: String, to: String) =
            listOf(JwCourse(name, "", "", 2, start, end, 3, 3, 0, from, to))
        for ((source, expected) in listOf(
            datum(""""startTime":805,"endTime":940,"periods":2""") to course("课程", 1, 2, "08:05", "09:40"),
            datum(""""startTime":1400,"endTime":1755,"periods":4""") to course("课程", 5, 8, "14:00", "17:55"),
            datum(""""startTime":1550,"endTime":1730,"periods":2""") to course("课程", 1, 2, "15:50", "17:30"),
            datum(""""room":null,"startTime":1900,"endTime":1950,"periods":1""", lessons = "") to course("7", 9, 9, "19:00", "19:50"),
            datum(""""startTime":0,"endTime":0,"periods":3""") to emptyList(),
            datum(""""startTime":0,"endTime":0,"periods":0""") to emptyList(),
        )) assertEquals(source, expected, parse(source))
    }

    @Test fun `each week segment keeps its own range and parity`() {
        for ((weeks, expected) in listOf(
            "1-16单" to listOf(Triple(1, 16, 1)),
            "1-16双" to listOf(Triple(2, 16, 2)),
            "2-15双" to listOf(Triple(2, 15, 2)),
            "6-6双" to listOf(Triple(6, 6, 2)),
            "1-16 odd" to listOf(Triple(1, 16, 1)),
            "1-16 even" to listOf(Triple(2, 16, 2)),
            "5周" to listOf(Triple(5, 5, 0)),
            "1-8,10-16" to listOf(Triple(1, 8, 0), Triple(10, 16, 0)),
            "1-8周(单),9-16周(双)" to listOf(Triple(1, 8, 1), Triple(10, 16, 2)),
        )) assertEquals(weeks, expected.map { (start, end, type) -> JwCourse("课程", "", "", 1, 1, 2, start, end, type) },
            parse(printData(""""weekIndexes":"$weeks"""")))
    }

    @Test fun `missing weeks and invalid weekday never create a class`() {
        for (weeks in listOf("[]", "null", "\"\"", "\"invalid\"")) {
            assertEquals(weeks, emptyList<JwCourse>(), parse(printData(""""weekIndexes":$weeks""")))
        }
        assertEquals(emptyList<JwCourse>(), parse(printData(""""weekIndexes":"1-2"""").replace("\"weekday\":1", "\"weekday\":8")))
    }

    @Test fun `teacher falls back through every known field`() {
        for ((fields, expected) in listOf(
            """"teacherNames":["张三","李四"]""" to "张三/李四",
            """"teachers":["甲","乙"]""" to "甲/乙",
            """"teacherList":["王老师"]""" to "王老师",
            """"teacherNames":[],"teacher":"外教"""" to "外教",
            """"personName":"兜底教师"""" to "兜底教师",
            """"lessonId":"A"""" to "",
        )) assertEquals(fields, listOf(JwCourse("课程", "", expected, 1, 1, 2, 1, 2)),
            parse(printData(fields + ""","weekIndexes":"1-2"""")))
    }

    @Test fun `all student tables and numeric week arrays retain every occurrence`() {
        val source = """{
          "studentTableVms":[
            {"activities":[{"courseName":"课程甲","weekday":1,"startUnit":1,"endUnit":2,
              "room":"A101","teachers":["王老师","李老师"],"weekIndexes":[1,5,9]}]},
            {"activities":[{"courseName":"课程乙","weekday":2,"startUnit":3,"endUnit":4,
              "room":"B202","teachers":["张老师"],"weekIndexes":[2,6]}]}
          ],
          "studentTableVm":{"activities":[{"courseName":"课程丙","weekday":7,"startUnit":9,"endUnit":10,
            "room":"C303","teachers":[],"weekIndexes":[8]}]}
        }"""
        val expected = listOf(1,5,9).map { JwCourse("课程甲", "A101", "王老师/李老师", 1,1,2,it,it) } +
            listOf(2,6).map { JwCourse("课程乙", "B202", "张老师", 2,3,4,it,it) } +
            JwCourse("课程丙", "C303", "", 7,9,10,8,8)
        assertEquals(expected, JwEams5Parser(source).generateCourseList())
    }

    @Test fun `print data outranks lesson metadata which outranks the datum list`() {
        val tables = """"studentTableVms":[{"activities":[{"courseName":"学生课表","campus":"X","building":"Y","room":"Z","weekday":1,"weekIndexes":"1-16","startUnit":1,"endUnit":2}]}]"""
        val lessons = """"data":{"lessons":[{"lessonId":1,"courseName":"元数据","teacher":"T","room":"R","weekday":1,"weekIndex":1,"startTime":800,"endTime":950,"periods":2}]}"""
        val schedule = """"result":{"lessonList":[{"id":"99","courseName":"排课表"}],"scheduleList":[{"lessonId":99,"weekday":1,"weekIndex":1,"startTime":800,"endTime":950,"periods":2}]}"""
        val all = JwEams5Parser("{$tables,$lessons,$schedule}")
        assertEquals(listOf(JwCourse("学生课表", "X Y Z", "", 1, 1, 2, 1, 16)), all.generateCourseList())
        assertEquals(100, all.confidence())
        val metadata = JwEams5Parser("{$lessons,$schedule}")
        assertEquals(listOf(JwCourse("元数据", "R", "T", 1, 1, 2, 1, 1, 0, "08:00", "09:50")), metadata.generateCourseList())
        assertEquals(85, metadata.confidence())
    }

    /** 学生课表里的起止字段可能是上课时刻，也可能是开课日期；只有时刻能进入课程。 */
    @Test fun `nested teachers custom place and only real clocks reach the course`() {
        fun source(start: String, end: String) = """{"studentTableVm":{"activities":[{"courseName":"拓扑学","weekday":3,
            "weekIndexes":[2,6],"startUnit":3,"endUnit":4,"startDate":"$start","endDate":"$end","room":null,"customPlace":"线上教室",
            "credits":2.5,"lessonCode":"0708","lessonRemark":"研讨课",
            "teacherDeepVms":[{"person":{"nameZh":"王老师"}},{"person":{"nameZh":"李老师"}}]}]}}"""
        for ((dates, clock) in listOf(("09:45" to "11:20") to ("09:45" to "11:20"), ("2026-09-07" to "2026-12-18") to ("" to ""))) {
            assertEquals(dates.toString(), listOf(2, 6).map {
                JwCourse("拓扑学", "线上教室", "王老师/李老师", 3, 3, 4, it, it, 0, clock.first, clock.second, 2.5f, "0708研讨课")
            }, parse(source(dates.first, dates.second)))
        }
    }

    @Test fun `supported entry addresses select EAMS5 while portals and lookalikes do not`() {
        for ((url, expected) in listOf(
            "https://jxglstu.hfut.edu.cn" to JwProtocol.TYPE_EAMS5,
            "https://jxglstu.hfut.edu.cn/eams5-student/for-std/course-table" to JwProtocol.TYPE_EAMS5,
            "https://unknown-supwisdom.edu.cn/student/for-std/course-table" to JwProtocol.TYPE_EAMS5,
            "https://jw.ahu.edu.cn/student/for-std" to JwProtocol.TYPE_EAMS5,
            "https://one.hfut.edu.cn/" to null,
            "https://example.com/forum-standard" to null,
            "https://webvpn.example.edu.cn/http/77726476706e697374/student/for-std/course-table" to null,
            "https://jxglstu.webvpn.example.edu.cn/eams5-student/for-std/course-table" to null,
        )) assertEquals(url, expected, JwImportViewModel.detectProtocolFromUrlForTest(url))
    }

    /** issue 25：统一门户首页与它自带的两周课表切片都不是教务课表，不能识别出协议或课程。 */
    @Test fun `captured unified portal never becomes a timetable`() {
        val html = jwClasspathText("jw/fixtures/eams5/hfut-portal-home-issue25.sample.html")
        assertNull(JwImportViewModel.detectProtocolFromHtmlForTest(html))
        assertEquals(emptyList<JwCourse>(), JwImportViewModel.tryAllParsersForTestWithAttempts(html).first)
        assertEquals(emptyList<JwCourse>(), parse(jwClasspathText("jw/fixtures/eams5/hfut-portal-course-timetable-issue25.sample.json")))
    }
}
