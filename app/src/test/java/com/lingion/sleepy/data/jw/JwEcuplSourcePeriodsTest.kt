package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 华东政法大学两种页面的来源作息：年表表头与脚本矩阵各自归属，不能互借。 */
class JwEcuplSourcePeriodsTest {
    private val school = "华东政法大学"
    private val none = emptyList<Triple<Int, String, String>>()
    private val annualTypes = listOf(JwProtocol.TYPE_ECUPL, JwProtocol.TYPE_ECUPL_SUPER)
    private fun resolve(source: String, type: String, captured: List<Triple<Int, String, String>> = none) =
        JwSourcePeriods.resolve(source, type, school, captured)

    private fun table(vararg times: String) = "<table class='listTable extra'><tr><td>星期</td>" +
        times.joinToString("") { "<td>$it</td>" } + "</tr></table>"

    private fun script(matrix: String = "[800,845],[900,945],[1900,1945],[1955,2040]", date: String = "2026-09-07") = """
        <script>new CourseTable('$date',[$matrix]);
        var activity=newActivity("T1","甲老师","C01","法学(C01)","R1","A101","2026-09-07",42);
        addActivityByTime(activity,2,800,945);</script>
    """.trimIndent()

    @Test fun `annual header columns become numbered periods`() {
        val source = table("8:00 - 8:45", "08:55-09:40", "10:00-10:45") +
            "<table class='listTable'><tr><td>课程名</td><td>教师</td></tr></table>"
        for (type in annualTypes) assertEquals(type, listOf(Triple(1, "08:00", "08:45"), Triple(2, "08:55", "09:40"),
            Triple(3, "10:00", "10:45")), resolve(source, type))
        assertEquals("三十节以外仍保留原节次", (1..32).map { Triple(it, "08:00", "08:45") },
            resolve(table(*Array(32) { "08:00-08:45" }), "ecupl"))
        for (type in listOf("classic_eams", "jz", "ecupl_script", "unknown")) assertEquals(type, none, resolve(source, type))
    }

    @Test fun `one broken annual header rejects the whole group`() {
        for (value in listOf("坏时间", "24:00-24:45", "08:00-24:10", "08:60-09:40", "08:00-08:60", "09:00-08:45", "08:00-08:00"))
            assertEquals(value, none, resolve(table("08:00-08:45", value, "10:00-10:45") + table("11:00-11:45"), "ecupl"))
        assertEquals("首表不是作息", none, resolve(table("课程名称", "教师") + table("08:00-08:45"), "ecupl"))
    }

    @Test fun `script matrix is kept whole on every script route`() {
        val expected = listOf(Triple(1, "08:00", "08:45"), Triple(2, "09:00", "09:45"),
            Triple(3, "19:00", "19:45"), Triple(4, "19:55", "20:40"))
        for (type in listOf("ecupl_script", "ecupl", "ecupl_super", "classic_eams")) assertEquals(type, expected, resolve(script(), type))
        assertEquals("未使用的尾部节次", (1..32).map { Triple(it, "08:00", "08:45") },
            resolve(script(List(32) { "[800,845]" }.joinToString(",")), "ecupl_script"))
    }

    @Test fun `invalid script matrix rejects the whole group and its courses`() {
        for (matrix in listOf("[800,845],[900,999],[1900,1945]", "[800,845],[900],[1900,1945]",
            "[800,845],[],[1900,1945]", "[800,845],[945,900]", "[800,845],[2400,2445]")) {
            assertEquals(matrix, none, resolve(script(matrix), "ecupl_script"))
            assertEquals(matrix, emptyList<JwCourse>(), JwEcuplScriptParser(script(matrix)).generateCourseList())
        }
        assertEquals("起始日期不存在", none, resolve(script(date = "2026-02-30"), "ecupl_script"))
        assertEquals("裸脚本不是页面", none, resolve(script().substringAfter("<script>").substringBefore("</script>"), "ecupl_script"))
        assertEquals("其他协议", none, resolve(script(), "qz"))
    }

    @Test fun `captured periods stay authoritative`() {
        val captured = listOf(Triple(7, "15:00", "15:45"))
        assertEquals("年表", captured, resolve(table("08:00-08:45"), "ecupl", captured))
        assertEquals("脚本", captured, resolve(script(), "ecupl_script", captured))
    }

    private fun mixedPage(lastAnnualClock: String = "13:55-14:40") = """
        <script>var table0=new CourseTable(2024,84);var unitCount=12;
        activity=new TaskActivity("T1","甲","C1","年表课(C1)","R1","A101","${"0".repeat(35)}1${"0".repeat(18)}");
        index=2*unitCount+4;index=2*unitCount+5;table0.activities[index][0]=activity;
        table0.marshalTable(36,1,20);</script>
        <table class="listTable"><tr><td>星期</td><td>08:00-08:45</td><td>08:55-09:40</td>
        <td>10:00-10:45</td><td>10:55-11:40</td><td>13:00-13:45</td><td>$lastAnnualClock</td></tr></table>
        <table class="listTable"><tr><td>课程序号</td><td>课程名称</td><td>教师</td><td>学分</td><td>备注</td></tr>
        <tr><td>C1</td><td>年表课</td><td>乙</td><td>2.5</td><td>分组教学</td></tr></table>
        <script>new CourseTable('2026-09-07',[[900,945],[955,1040],[1900,1945]]);
        var activity=newActivity("T2","丙","C2","脚本课(C2)","R2","B202","2026-09-07",2);
        addActivityByTime(activity,2,900,1040);</script>
    """.trimIndent()

    @Test fun `mixed page takes periods from the branch that supplied the courses`() {
        val annual = listOf(Triple(1, "08:00", "08:45"), Triple(2, "08:55", "09:40"), Triple(3, "10:00", "10:45"),
            Triple(4, "10:55", "11:40"), Triple(5, "13:00", "13:45"), Triple(6, "13:55", "14:40"))
        val scriptPeriods = listOf(Triple(1, "09:00", "09:45"), Triple(2, "09:55", "10:40"), Triple(3, "19:00", "19:45"))
        val renamed = listOf("table0" to "年度表", "activity" to "年度活动", "unitCount" to "每日节数", "index" to "时段")
            .fold(mixedPage()) { text, (old, new) -> text.replace(Regex("\\b$old\\b"), new) }
            .replace("年度表.marshalTable", "年度表 . marshalTable")
        val marshal = "table0.marshalTable(36,1,20);"
        val course = listOf(JwCourse("年表课", "A101", "乙", 3, 5, 6, 1, 1, credit=2.5f, note="分组教学"))
        for ((message, source, periods) in listOf(
            Triple("年表已出课", mixedPage(), annual),
            Triple("年表作息残缺时不借脚本作息", mixedPage("缺失时间"), none),
            Triple("绑定改名", renamed, annual),
            Triple("整理调用在另一段脚本", mixedPage().replace("$marshal</script>", "</script><script>$marshal</script>"), annual),
            Triple("另一张表的整理调用不算年表", mixedPage().replace(marshal, "</script><script>unrelatedTable.marshalTable(36,1,20);"), scriptPeriods),
        )) for (type in annualTypes) {
            assertEquals("$message $type", periods, resolve(source, type))
            if (periods != scriptPeriods) assertEquals("$message $type", course,
                (if (type == JwProtocol.TYPE_ECUPL) JwEcuplParser(source) else JwEcuplSuperParser(source)).generateCourseList())
        }
    }
}
