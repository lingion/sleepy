package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** JwSchoolTableParser：hbut、hnjm、lz、nau、nju、cqupt 六种页面。 */
class JwSchoolTableParserTest {
    private fun parse(source: String, type: String) = assertUndergradBImportRoutes(source, type)
    private val none = emptyList<JwCourse>()

    @Test fun hbutTimetableKeepsDoubleBreakCoursesAndLocalParity() {
        val source = "<div class='table-Schedule'><table><tr><th>表头</th></tr><tr><td>数学<br>王老师<br>第1-5单周 A<br><br>英语<br>第2-8双周 B</td>" + "<td></td>".repeat(6) + "</tr></table></div>"
        assertEquals(listOf(JwCourse("数学", "A", "王老师", 1, 1, 2, 1, 5, 1), JwCourse("英语", "B", "", 1, 1, 2, 2, 8, 2)), parse(source, "hbut"))
    }

    @Test fun hbutWeekScheduleKeepsEveryDaySparseWeekAndNode() {
        fun source(weeks: String, days: String, nodes: String) =
            "<table id='weekSchedule'><tr><td>物理,实验,说明</td><td>$weeks</td><td>$days</td><td>$nodes</td><td>地点:C</td></tr></table>"
        fun course(day: Int, first: Int, last: Int, start: Int, end: Int, parity: Int = 0) = JwCourse("物理,实验", "C", "", day, first, last, start, end, parity)
        assertEquals("跨天", listOf(course(6, 3, 5, 2, 8, 2), course(7, 3, 5, 2, 8, 2)), parse(source("第2~8双周", "星期六~星期日", "第3~5节"), "hbut"))
        assertEquals("单双周作用于全部周段", listOf(course(7, 3, 3, 7, 9, 2), course(7, 31, 32, 7, 9, 2)), parse(source("第1,3,7~9双周", "星期日", "第3,31~32节"), "hbut"))
        assertEquals("离散周次", listOf(course(1, 3, 3, 1, 1), course(1, 3, 3, 3, 3), course(1, 3, 3, 7, 9)), parse(source("第1,3,7~9周", "星期一", "第3节"), "hbut"))
        for ((weeks, days, nodes) in listOf(Triple("第1,3周,未知", "星期日", "第3节"), Triple("第1周", "星期日,未知", "第3节"),
            Triple("第1周", "星期日", "第3,5节,未知"), Triple("第1周", "星期日~星期一", "第3节")))
            assertEquals("$weeks $days $nodes", none, parse(source(weeks, days, nodes), "hbut"))
    }

    @Test fun hnjmUsesDayTitlesAndOnlyCompleteSchoolClocks() {
        val source = "<div class='Sub-kcbt'>上午</div><br><div class='Sub-kcbt'>星期日</div><table><tr><td>9-10节</td><td>英语 2-8周 （图301）】</td><td>王老师</td></tr><tr><td>3-4节</td><td>物理 1-5周 【说明；A101】</td><td>李老师</td></tr></table>"
        assertEquals(listOf(
            JwCourse("英语", "图301", "王老师", 7, 9, 10, 2, 8, 0, "19:00", "20:40"),
            JwCourse("物理", "A101", "李老师", 7, 3, 4, 1, 5, 0, "10:15", "11:55"),
        ), parse(source, "hnjm"))
        val single = source.replace("1-5周", "8-1周")
        for (nodes in listOf(9 to 12, 366 to 366)) assertEquals("超出作息表时不编造时间 $nodes",
            listOf(JwCourse("英语", "图301", "王老师", 7, nodes.first, nodes.second, 2, 8)), parse(single.replace("9-10节", "${nodes.first}-${nodes.second}节"), "hnjm"))
        assertEquals("半角括号且节字前有空格", listOf(JwCourse("数学", "101", "王老师", 2, 1, 2, 1, 8, startTime = "08:10", endTime = "09:50")),
            parse("<div class='Sub-kcbt'>星期二</div><table><tr><td>1-2 节</td><td>数学 1-8周 (101)</td><td>王老师</td></tr></table>", "hnjm"))
        for (nodes in listOf("0-1", "2-1", "366-367")) assertEquals(nodes, none, parse(single.replace("9-10节", "${nodes}节"), "hnjm"))
    }

    @Test fun lzReadsBothCellFormsAndDoesNotApplyParityToPreviousCourse() {
        val source = "<table id='TableLCRoomOccupy'><tbody><tr>" +
            "<td class='PuTongCell' id='jieci3day1'><div>数学<br>王老师<br>教室:A(教室人数50)<br>备注<br>周次:1-5周[单],8周</div></td>" +
            "<td class='PuTongCell'>英语<br>李老师<br>B<br>2-8周,双周[31-32节]</td><td class='PuTongCell'>单周</td></tr></tbody></table>"
        assertEquals(listOf(JwCourse("数学", "A", "王老师", 1, 3, 3, 1, 5, 1), JwCourse("数学", "A", "王老师", 1, 3, 3, 8, 8), JwCourse("英语", "B", "李老师", 2, 31, 32, 2, 8, 2)),
            parse(source, "lz"))
    }

    @Test fun nauReadsDynamicHeadersAndMultiplePlaces() {
        fun source(timing: String) = "<table id='content'><tr><th>任课教师</th><th>空</th><th>上课时间及地点</th><th>学分</th><th>空</th><th>课程名称</th><th>空</th><th>空</th></tr><tr><td>王老师</td><td></td><td>$timing</td><td>2</td><td></td><td>数学</td><td></td><td></td></tr></table>"
        val page = source("上课地点：A 上课时间：第1-5周之单周 星期 1 第 3-4节上课地点：B 上课时间：第2-8周之双周 星期 7 第 31-32节")
        assertEquals(listOf(JwCourse("数学", "A", "王老师", 1, 3, 4, 1, 5, 1, credit = 2f), JwCourse("数学", "B", "王老师", 7, 31, 32, 2, 8, 2, credit = 2f)), parse(page, "nau"))
        assertEquals("缺少教师列", none, parse(page.replace("任课教师", "未识别"), "nau"))
        assertEquals("星期越界", none, parse(source("上课地点：A 上课时间：第1-8周 星期 8 第 3-4节"), "nau"))
    }

    private fun njuCard(name: String, timing: String, room: String) = "<div class='mtt_arrange_item'><span class='mtt_item_kcmc'>$name</span><span class='mtt_item_jxbmc'>教学班001</span><span class='mtt_item_room'>$room</span><span class='mtt_item_sksj'>$timing</span></div>"
    private fun nju(cards: String, first: String = "第3节", more: String = "") = "<div id='kcb_container'><table class='wut_table'><tbody><tr><th>表头</th></tr>" +
        "<tr><td class='mtt_bgcolor_grey' data-unit='3'>$first</td><td data-role='item'>$cards</td></tr>$more</tbody></table></div>"

    @Test fun njuUsesEveryCardAndOnlyCompleteEndpointClocks() {
        val cards = njuCard("CODE 数学 1班", "周日 3-4节 1-5单周,8周", "A") + njuCard("CODE 英语 2班", "周二 3节 2周", "B")
        val fourth = "<tr><td class='mtt_bgcolor_grey' data-unit='4'>第4节(10:35~11:20)</td></tr>"
        fun want(mathStart: String, mathEnd: String) = listOf(
            JwCourse("数学", "A", "教学班001", 7, 3, 4, 1, 5, 1, mathStart, mathEnd),
            JwCourse("数学", "A", "教学班001", 7, 3, 4, 8, 8, 0, mathStart, mathEnd),
            JwCourse("英语", "B", "教学班001", 2, 3, 3, 2, 2, 0, "09:40", "10:25"))
        assertEquals(want("09:40", "11:20"), parse(nju(cards, "第3节(09:40~10:25)", fourth), "nju"))
        assertEquals("只有起点时间", want("", ""), parse(nju(cards, "第3节(09:40~10:25)"), "nju"))
    }

    @Test fun njuKeepsSparseWeeksAndNodesAndRejectsUnexplainedTiming() {
        assertEquals(listOf(3, 31).flatMap { node -> listOf(1, 3, 7).map { JwCourse("物理", "A", "教学班001", 1, node, node, it, it) } },
            parse(nju(njuCard("CODE 物理", "周一 3,31节 1,3,7周", "A")), "nju"))
        for (bad in listOf("周一 3-4节", "周八 3-4节 1-8周", "周一 4-3节 1-8周", "周一 3-4节 8-1周", "周一 3-4节 1,3周 未知"))
            assertEquals(bad, none, parse(nju(njuCard("CODE 物理", bad, "A")), "nju"))
    }

    @Test fun njuStripsOnlyUnambiguousClassSuffixes() {
        for ((label, name) in listOf("数学分析21班" to "数学分析21班", "数学分析2 1班" to "数学分析2", "数学分析2（1班）" to "数学分析2"))
            assertEquals(label, listOf(JwCourse(name, "A", "教学班001", 1, 3, 4, 1, 2)), parse(nju(njuCard("CODE $label", "周一 3-4节 1-2周", "A")), "nju"))
    }

    @Test fun cquptUsesWeekMaskAndConsecutiveDuration() {
        fun source(mask: String, duration: String) = "<table id='stuPanel'><tr style='text-align:center'><td>时段</td></tr><tr style='text-align:center'><td>节次</td><td><div zc='$mask'><span>001-数学</span><br><span>地点：A</span><br><span>王老师 2.5学分</span><br><span>$duration</span></div></td>" + "<td></td>".repeat(6) + "</tr></table>"
        fun course(last: Int, start: Int, end: Int) = JwCourse("数学", "A", "王老师", 1, 3, last, start, end, credit = 2.5f)
        assertEquals("三节连上", listOf(course(5, 1, 1), course(5, 3, 3), course(5, 7, 7)), parse(source("1010001", "3节连上"), "cqupt"))
        assertEquals("默认两节", listOf(course(4, 1, 8)), parse(source("11111111", ""), "cqupt"))
        for ((mask, duration) in listOf("10x1" to "", "0000" to "", "1".repeat(367) to "", "11" to "0节连上", "11" to "2147483647节连上"))
            assertEquals("$mask $duration", none, parse(source(mask, duration), "cqupt"))
    }

    @Test fun unrelatedTableYieldsNoCourses() {
        for (type in listOf("hbut", "hnjm", "lz", "nau", "nju", "cqupt")) assertEquals(type, none, parse("<table><tr><td>未知</td></tr></table>", type))
    }
}
