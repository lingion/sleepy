package com.lingion.sleepy.data.jw

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 解析结果经草稿写入课表实体后,学分、备注和真实钟点不能丢;非法坐标宁可失败也不挪动课程。 */
class JwImportFieldIntegrityTest {

    private fun entities(courses: List<JwCourse>) = JwImportViewModel(Application()).toCourseEntities(
        JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(JwImportDraftSnapshot(
            JwSchoolInfo(sortKey = "T", name = "字段回归"), courses, emptyList(),
        )))!!.courses, 9L, "#FF123456",
    )

    @Test
    fun `clock, credit and notes reach the stored course`() {
        val clock = entities(JwCumtbParser("""{"result":{"lessonList":[{"id":7,"courseName":"实验"}],
            "scheduleList":[{"lessonId":7,"weekday":3,"weekIndex":5,"startTime":815,"endTime":950,
            "personName":"王老师","room":{"nameZh":"A101"}}]}}""").generateCourseList()).single()
        assertEquals(listOf("实验", "王老师", "A101", 3, 5, 5, "08:15", "09:50"), listOf(clock.courseName, clock.teacher,
            clock.room, clock.day, clock.startWeek, clock.endWeek, clock.startTime, clock.endTime))
        assertTrue(clock.ownTime && clock.isIrregularTime)

        val print = entities(JwEams5Parser("""{"studentTableVm":{"activities":[
            {"courseName":"实验","weekday":3,"startUnit":5,"endUnit":6,"weekIndexes":[2,6],"teachers":["甲","乙"],
             "room":"A101","credits":2.5,"lessonCode":"LAB01","lessonRemark":"分组教学"}]}}""").generateCourseList())
        assertEquals(listOf(2, 6).map { listOf(it, 2.5f, "LAB01分组教学", "甲/乙") },
            print.map { listOf(it.startWeek, it.credit, it.note, it.teacher) })

        val form = """<table class="CourseFormTable"><tr><th>星期一</th></tr><tr><td rowspan="1">
            <div>&nbsp;实验<br>1-2周<br>(第3-4节)(分组教学)<br>甲<br>A101</div></td></tr></table>"""
        assertEquals("分组教学", entities(JwJzParser(form).generateCourseList()).single().note)
    }

    @Test
    fun `entity mapper refuses invalid coordinates`() {
        val valid = JwCourse("课", day = 3, startNode = 5, endNode = 6, startWeek = 2, endWeek = 8)
        val viewModel = JwImportViewModel(Application())
        for (course in listOf(valid.copy(day = 0), valid.copy(day = 8), valid.copy(startNode = 0), valid.copy(endNode = 4),
            valid.copy(startWeek = 0), valid.copy(endWeek = 1), valid.copy(type = 3))) {
            assertThrows("$course", IllegalArgumentException::class.java) {
                viewModel.toCourseEntities(listOf(course), 1L, "#FF123456")
            }
        }
    }

    @Test
    fun `EAMS5 rejects arrangements whose clock cannot be placed`() {
        for ((start, end) in listOf(870 to 950, 800 to 0, 1000 to 900, 2500 to 2600)) {
            assertEquals("$start-$end", emptyList<JwCourse>(), JwEams5Parser("""{"result":{
                "lessonList":[{"id":1,"courseName":"课"}],"scheduleList":[{"lessonId":1,"weekday":1,"weekIndex":1,
                "startTime":$start,"endTime":$end,"periods":2}]}}""").generateCourseList())
        }
        // 只有节数、没有起始节和钟点时无法定位。
        assertEquals(emptyList<JwCourse>(), JwEams5Parser("""{"data":{"lessons":[{"id":1,"courseName":"课","weekday":1,
            "weekIndex":1,"startTime":0,"endTime":0,"periods":3}]}}""").generateCourseList())
    }
}
