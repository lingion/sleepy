package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 金智教务 xskcb.do 课表响应。 */
class JwWiseduParserTest {
    /** 哈尔滨工程大学真实响应 34 行；期望值另由脚本从原始 JSON 的 SKZC 位图独立换算，并与 ZCMC 文字周次逐行核对一致。 */
    @Test fun `真实整表逐条核对，断开的周次拆段，隔周压缩为单周`() {
        assertEquals("""
            体育（二）|鲍伟|篮球训练馆|4/3-4/2-17
            概率论与数理统计|王立刚|21B2103中|3/1-2/6-18 5/6-7/6-8 5/6-7/10-15 5/6-7/17-18
            形势与政策|肖迪|21B0120中|4/1-2/11-17单
            电路与电子I|罗天放|21B4115中|1/3-4/2-5 1/3-4/7-9 1/3-4/11-14 3/3-4/2-10
            中国近现代史纲要|黄丽|21B2104中|2/8-10/2-9 2/8-10/11-16
            军事理论|刁莹|21B0117中|2/6-7/2-9 2/6-7/11-18
            学生心理工作技能|王俊红|21B2079中|4/11-13/3-10
            电路与电子I|戚连刚|电工电子实验室3(21B3065、3067)|2/1-2/18-18
            电路与电子I|戚连刚|电子电路智慧实验室3（21B2067、2069）|2/1-2/15-15 2/1-2/11-11 2/1-2/8-8 2/1-2/5-5
            创新思维训练与实践——专业工程实践Ⅲ|侯长波|21B0071|6/11-13/2-4 6/11-13/6-8 7/6-9/6-6 7/6-10/3-4
            大学英语（二）|孙卓敏|21B3107小|1/6-7/2-5 1/6-7/7-9 1/6-7/11-18 2/8-9/17-17
            工科数学分析（二）|王晓莺|21B2086中|2/3-5/8-9 2/3-5/11-18 5/3-5/7-8 5/3-5/10-10
            工科数学分析（二）|夏云霏|21B2086中|2/3-5/2-7 5/3-5/2-6
            C程序与算法设计|张诣涵|11#123大|2/1-2/2-4 4/1-2/2-4 5/6-9/2-4
            材料工程基础|张诣涵|11#122大|1/1-2/2-4 5/1-2/2-4 6/3-5/2-4
            大学物理Ⅵ（一）|王雷|21B2104中|1/8-9/11-14 4/8-9/9-14
            大学物理Ⅵ（一）|李春燕|21B2104中|1/8-9/2-5 1/8-9/7-9 4/8-9/2-8
            大学物理Ⅵ（一）|张晓峻|逸03大|7/11-13/4-4
        """.trimIndent(), jwGroupedRows(JwWiseduParser(checkNotNull(javaClass.getResource("/xskcb_heu.json")).readText()).generateCourseList()))
    }

    @Test fun `空响应、非 JSON 与缺少课表模块返回空`() {
        for (source in listOf("", "not json", """{"code":"0","datas":{}}""")) assertEquals(source, emptyList<JwCourse>(), JwWiseduParser(source).generateCourseList())
    }

    /** 哈尔滨工程大学 2026 年 12 月真实响应的形态（姓名虚构）：xskcb.do 把代课的第 12 周也记在原教师名下，网页课表接口逐周给出实际教师。 */
    @Test fun `某一周换了教师时按网页课表逐周的教师拆分`() {
        assertEquals("""
            测试课程|教师甲|逸01大|2/3-4/1-5 2/3-4/7-11
            测试课程|教师乙|逸01大|2/3-4/12-12
        """.trimIndent(), jwGroupedRows(coursesWithCells((1..12).filter { it != 6 }.flatMap { week ->
            (3..4).map { node -> cell(week, node, if (week == 12) "教师乙" else "教师甲") }
        })))
    }

    /** 逐周教师只用来换教师：对不上的教学班、缺失的周次、同一次课前后两节教师不同，都保留课表接口的教师，不丢课也不拆节。 */
    @Test fun `逐周教师不完整或无法对应时保留原教师`() {
        val original = "测试课程|教师甲|逸01大|2/3-4/1-5 2/3-4/7-12"
        for ((case, cells) in mapOf(
            "没有逐周教师" to emptyList(),
            "别的教学班" to listOf(cell(12, 3, "教师乙", "B2"), cell(12, 4, "教师乙", "B2")),
            "教师为空" to listOf(cell(12, 3, ""), cell(12, 4, "")),
            "只有其中一节" to listOf(cell(12, 3, "教师乙")),
            "两节教师不同" to listOf(cell(12, 3, "教师乙"), cell(12, 4, "教师丙")),
        )) assertEquals(case, original, jwGroupedRows(coursesWithCells(cells)))
    }

    private fun cell(week: Int, node: Int, teacher: String, clazz: String = "A1") =
        """{"JXBID":"$clazz","ZC":$week,"XQ":2,"JC":$node,"JSM":"$teacher"}"""

    private fun coursesWithCells(cells: List<String>) = JwWiseduParser(
        """{"code":"0","datas":{"xskcb":{"rows":[{"KCM":"测试课程","SKJS":"教师甲","SKZC":"111110111111","SKXQ":"2","KSJC":"3","JSJC":"4","JASMC":"逸01大","JXBID":"A1"}]},"timetables":[${cells.joinToString(",")}]}}"""
    ).generateCourseList()
}
