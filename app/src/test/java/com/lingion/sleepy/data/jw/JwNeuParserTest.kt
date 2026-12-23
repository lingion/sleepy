package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 东北大学 arrangedList 接口，以及复用同一结构的北航 byxt（周次、教师、地点以 cellDetail 为主）。 */
class JwNeuParserTest {
    private fun fixture(name: String) = javaClass.getResource("/jw/fixtures/neu/$name.sample.json")!!.readText()
    private fun arranged(fields: String) = """{"datas":{"arrangedList":[{"courseName":"课程","dayOfWeek":4,"beginSection":3,"endSection":4,$fields}]}}"""
    private fun course(room: String, teacher: String, from: Int, to: Int, type: Int = 0) = JwCourse("课程", room, teacher, 4, 3, 4, from, to, type)

    @Test fun `both sample responses keep every field discrete weeks and even week start`() {
        fun lab(room: String) = (2..16 step 2).map { JwCourse("数据结构实验", room, "张老师", 5, 7, 8, it, it) }
        assertEquals((lab("浑南校区计算机楼401") + JwCourse("高等数学", "浑南校区一教A楼301", "王教授", 1, 1, 2, 1, 16) +
            JwCourse("大学物理", "浑南校区一教B楼202", "李老师", 3, 5, 6, 2, 15) + JwCourse("英语口语", "南湖校区外语楼501", "Smith", 2, 9, 10, 2, 16, 2)).toSet(),
            JwNeuParser(fixture("courses")).generateCourseList().also { assertEquals(11, it.size) }.toSet())
        assertEquals((lab("沙河校区计算机楼401") + JwCourse("高等数学", "沙河校区主M101", "王教授", 1, 1, 2, 1, 16) +
            JwCourse("英语口语", "学院路校区外语楼501", "Smith", 2, 9, 10, 2, 16, 2)).toSet(),
            JwNeuParser(fixture("buaa-byxt")).generateCourseList().also { assertEquals(10, it.size) }.toSet())
    }

    @Test fun `week teacher and room variants of one arrangement`() {
        for ((name, fields, expected) in listOf(
            Triple("半角括号双周", """"weeksAndTeachers":"1-16周(双)/赵老师[主讲]","titleDetail":["汇总","1-16周(双) 一教C楼105"]""", listOf(course("一教C楼105", "赵老师", 2, 16, 2))),
            Triple("全角括号单周", """"weeksAndTeachers":"3-15周（单）/钱老师[主讲]","titleDetail":["汇总","3-15周（单） 综合楼201"]""", listOf(course("综合楼201", "钱老师", 3, 15, 1))),
            Triple("只有汇总行时没有教室", """"weeksAndTeachers":"1-8周/王老师[主讲]","titleDetail":["汇总: 1-8周 王老师"]""", listOf(course("", "王老师", 1, 8))),
            Triple("多个地点各有周次", """"weeksAndTeachers":"1-4/Teacher","titleDetail":["Summary","1-2 Room-A","3-4 Room-B"]""", listOf(course("Room-A", "Teacher", 1, 2), course("Room-B", "Teacher", 3, 4))),
            Triple("cellDetail 优先", """"placeName":"教室A","weeksAndTeachers":"","cellDetail":[{"text":"李老师[3-8周]"},{"text":"教室A"}],"titleDetail":["汇总","上课地点：学院路校区/教室A"]""", listOf(course("教室A", "李老师", 3, 8))),
            Triple("只有 placeName 时按整学期", """"placeName":"教室B","weeksAndTeachers":"","titleDetail":["汇总"]""", listOf(course("教室B", "", 1, 16))),
        )) assertEquals(name, expected, JwNeuParser(arranged(fields)).generateCourseList())
    }

    @Test fun `lab course reads teacher from the detail line and room from placeName`() {
        fun lab(detail: String, place: String) = JwNeuParser(arranged(""""weeksAndTeachers":"$detail","titleDetail":["汇总","${detail.substringBefore('[')} 张老师"],"placeName":"$place"""")
            .replace("\"课程\"", "\"[实] 实验课\"")).generateCourseList()
        fun expected(room: String, from: Int, to: Int) = course(room, "张老师", from, to).copy(name = "[实] 实验课")
        assertEquals(listOf(2, 4).map { expected("计算机楼401", it, it) }, lab("2,4周[张老师]", "计算机楼401 其他信息"))
        assertEquals(listOf(expected("暂未安排教室", 1, 2)), lab("1-2周[张老师]", "南湖校区)"))
    }

    @Test fun `arrangedList is the only recognised anchor`() {
        assertEquals(90, JwNeuParser(fixture("courses")).confidence())
        assertEquals(0, JwNeuParser("""{"other":{}}""").confidence())
    }
}
