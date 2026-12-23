package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwQzIeasParserTest {
    @Test fun `采集样本逐门还原，单双周与不连续周次保持原义`() {
        val source = jwFixture("qz_ieas/query-grkb.sample.html")
        val parser = JwQzIeasParser(source)
        assertEquals("""
            高等数学|张老师|主楼101|1|1-2|1-16|0
            大学英语|李老师|外语楼202|3|5-6|3-15|1
            程序设计|王老师|实验楼303|5|7-8|2-2|0
            程序设计|王老师|实验楼303|5|7-8|4-4|0
            程序设计|王老师|实验楼303|5|7-8|6-6|0
        """.trimIndent(), jwRows(parser.generateCourseList()))
        assertJwRoutes("qz_ieas", source, parser.generateCourseList(), "ieas")
        assertTrue(parser.confidence() >= 80)
        assertTrue("table#queryGrkb" in parser.matchedFeatures())
        assertEquals("没有 data 属性时按列读取，残缺行跳过", listOf(JwCourse("课", "室", "师", 1, 1, 2, 1, 2)), JwQzIeasParser(
            "<table><tr><td>课</td><td>师</td><td>室</td><td>1-2周</td><td>周一 第1,2节</td></tr><tr><td></td></tr></table>").generateCourseList())
    }
}
