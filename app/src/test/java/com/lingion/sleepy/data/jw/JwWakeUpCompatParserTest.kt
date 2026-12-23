package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 与 WakeUp 兼容的小型协议，每种输入结构一条整行对账。苏大、jz、青果各有自己的测试文件。 */
class JwWakeUpCompatParserTest {
    @Test fun `旧版超星 kckbData 去掉标签并拆开不连续周次`() = assertEquals(
        "高等数学|张老师|教一-101|2|3-3|1-16|0\n高等数学|张老师|教一-101|2|3-3|18-18|0",
        jwRows(JwChaoxingLegacyParser("""{"data":{"kckbData":[{"kcmc":"<b>高等数学</b>","xq":"2","djc":3,"tmc":"张老师","croommc":"教一-101","zc":"1-16,18","zctype":"0"}]}}""").generateCourseList()))

    @Test fun `矿大北京按课程编号取课名，编号缺失时标为未知而不丢课`() {
        val source = """{"result":{"lessonList":[{"id":7,"courseName":"数据库"}],"scheduleList":[
            {"lessonId":7,"personName":"李老师","weekday":4,"weekIndex":6,"startTime":800,"endTime":945,"room":{"nameZh":"信科-201"}},
            {"lessonId":99,"personName":"王老师","weekday":2,"weekIndex":3,"startTime":1400,"endTime":1535,"room":{"nameZh":"教1-102"}}]}}"""
        val courses = JwCumtbParser(source).generateCourseList()
        assertEquals("数据库|李老师|信科-201|4|1-2|6-6|0\n未知|王老师|教1-102|2|5-6|3-3|0", jwRows(courses))
    }

    @Test fun `南软星期取自 KEY，节次与单双周取自 SKSJ`() = assertEquals("线性代数|张老师|A-101|3|2-3|1-16|1",
        jwRows(JwSouthSoftParser("""[{"KCWZSM":"线性代数","KEY":"xq3_jc2","SKSJ":"[数学][周1-16单][张老师][A-101][第2-3节]"}]""").generateCourseList()))

    @Test fun `新疆大学花括号课程块，星期日在首列时不错位`() {
        fun table(header: String, rows: String) = "<table id='ctl00_contentParent_dgData'><tr><th>节次</th>${header.map { "<th>星期$it</th>" }.joinToString("")}</tr>$rows</table>"
        assertEquals("大学物理|李老师|物理楼-1|1|1-1|1-16|1\n有机化学|周老师|化学楼-2|2|3-3|2-15|2", jwRows(JwXjuParser(table("一二",
            "<tr><td align='center'>第1-2节</td><td>{大学物理(1-16周单)[教师:李老师,地点:物理楼-1]}</td><td>&nbsp;</td></tr>" +
                "<tr><td align='center'>第3-4节</td><td>&nbsp;</td><td>{有机化学(2-15周双)[教师:周老师,地点:化学楼-2]}</td></tr>")).generateCourseList()))
        val sundayFirst = table("日一二三四五六", "<tr><td align='center'>1</td><td></td><td>｛高等数学(1-16周)[教师：张三,地点：X101]｝</td>${"<td></td>".repeat(5)}</tr>")
        val (courses, attempts) = JwParserRegistry.selectBest(sundayFirst, declaredType = null)
        assertEquals("高等数学|张三|X101|1|1-1|1-16|0", jwRows(courses))
        assertEquals("未声明协议时也由本协议胜出", "xju_post", attempts.filter { it.courseCount == courses.size }.maxByOrNull { it.confidence }?.type)
    }

    @Test fun `树维活动列表保留逐段单双周`() = assertEquals("编译原理|王老师|C-201|5|7-8|1-15|1\n编译原理|王老师|C-201|5|7-8|2-16|2",
        jwRows(JwShuweiParser("""{"activities":[{"courseName":"编译原理","weekday":5,"startSection":7,"endSection":8,"weeksStr":"1-15单,2-16双","room":"C-201","teacher":"王老师"}]}""").generateCourseList()))
}
