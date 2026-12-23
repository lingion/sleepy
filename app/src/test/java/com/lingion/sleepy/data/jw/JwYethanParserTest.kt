package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 西南交通大学 yhxt.swjtu.edu.cn 课表接口。顿号只枚举周次，整串共用一个“星期几第几节”后缀。 */
class JwYethanParserTest {
    private fun load(name: String) = File("src/test/resources/jw_fixtures/$name.json").readText()

    @Test fun `构造样张覆盖四种地点写法，三条入口一致`() {
        val source = load("yethan-schedule")
        val courses = JwYethanParser(source).generateCourseList()
        assertEquals("""
            测试课程A|教师甲|X30547(犀浦)|3|5-5|7-7|0
            测试课程A|教师甲|X30547(犀浦)|3|5-5|10-12|0
            测试课程A|教师甲|X30547(犀浦)|3|5-5|14-15|0
            测试课程A|教师甲|X5218|5|6-7|1-2|0
            测试课程B|教师丙|北区田径场(犀浦)|5|3-4|1-17|0
            测试课程C|教师丁|Online|1|1-1|3-3|0
        """.trimIndent(), jwRows(courses))
        assertJwRoutes("yethan", source, courses, "样张")
    }

    /** 期望值另用 Python 从响应原文独立复算过，九十八段逐段一致。 */
    @Test fun `真实采集包十门课九十八段逐段还原`() {
        val parser = JwYethanParser(load("yethan-schedule-live-20261008"))
        assertEquals("""
            体育健康课程Ⅰ|刘丹|北区田径场(犀浦)|5/3-4/1-17
            形势与政策V|张进|X2319(犀浦)|4/11-12/7-9
            工程沟通与交流技巧2|白云|Online|1/11-11/1-1 4/11-12/6-6 4/11-12/10-11
            工程沟通与交流技巧2|白云|X30520(犀浦)|3/3-4/3-3
            机械工程素养训练Ⅱ|Man Zhang|Online|1/12-12/7-7 4/7-7/5-5
            机械工程素养训练Ⅱ|Man Zhang|X30547(犀浦)|3/5-5/6-6
            机械工程素养训练Ⅱ|Man Zhang|X30517(犀浦)|2/4-4/6-6 1/9-10/9-9 1/11-12/9-9
            工程力学|刘伟群|X30547(犀浦)|2/3-5/14-15 4/3-5/14-15 1/8-8/14-14 1/3-4/8-10 1/5-5/9-9 1/3-5/6-7 1/3-5/11-13 1/3-5/2-2 1/3-5/4-4 4/3-4/8-10 3/8-10/14-14 1/3-5/15-15
            工程力学|刘伟群|X30548(犀浦)|1/3-4/3-3 3/9-9/3-3 3/10-10/3-3
            振动与控制|华春蓉|X30547(犀浦)|1/6-7/11-11 4/9-10/10-10 4/9-10/2-2 3/3-4/1-1 3/3-4/9-9 3/6-7/11-15
            振动与控制|华春蓉|X30554(犀浦)|1/6-8/1-2 1/6-8/9-10 2/3-7/1-2 2/3-7/9-10 2/8-8/1-1 2/8-8/9-9 3/9-10/2-2 3/9-10/10-10
            振动与控制|华春蓉|X5218|3/6-8/1-1 4/3-5/1-1 4/6-8/1-1 3/6-8/9-9 4/6-8/9-9 5/8-10/9-9
            振动与控制|华春蓉|X2321(犀浦)|3/6-7/3-3
            设计与制造2|罗大兵|X30554(犀浦)|3/5-5/7-7 3/5-5/10-12 3/5-5/14-15 2/6-6/13-13 2/7-7/13-13
            设计与制造2|罗大兵|X5213|4/9-10/6-6 4/6-7/6-6
            设计与制造2|罗大兵|X30517(犀浦)|4/4-4/6-6 2/5-5/11-11 4/9-10/11-11
            经济与管理|郭鹏|X30548(犀浦)|4/9-10/7-8 2/4-4/7-7 3/9-10/7-7 2/4-4/8-8 3/9-10/8-8
            经济与管理|郭鹏|X30547(犀浦)|3/3-4/6-6 3/3-4/10-13 3/9-10/9-9
            机电一体化和测量系统|黄慧萍|X30554(犀浦)|2/9-10/2-3 2/9-10/7-10 2/9-10/12-13 2/9-9/11-11 2/10-10/11-11 4/9-10/5-5 2/6-7/6-6 2/8-8/6-6
            机电一体化和测量系统|黄慧萍|X5419(犀浦)|2/6-8/11-11 3/8-10/11-11 4/3-5/11-11 4/6-8/11-11
            热流体2|袁中原|X30554(犀浦)|5/6-7/5-5 5/8-8/7-7 4/6-7/3-3 4/8-8/3-3 5/6-7/1-2 5/6-7/7-12 3/3-4/4-4
            热流体2|袁中原|X30517(犀浦)|5/6-8/13-14 2/6-8/14-14
            热流体2|袁中原|X30521(犀浦)|2/3-5/13-13
            热流体2|袁中原|X5416|1/6-8/4-4 2/3-5/4-4 2/6-8/4-4 1/6-8/12-12 2/3-5/12-12 2/6-8/12-12 1/6-8/15-15 2/6-8/15-15 4/6-8/15-15
            热流体2|袁中原|X30547(犀浦)|4/10-10/15-15
        """.trimIndent(), jwGroupedRows(parser.generateCourseList()))
        assertTrue(parser.confidence() >= 90)
        assertTrue(parser.matchedFeatures().isNotEmpty())
    }

    @Test fun `登录失效与残缺响应返回空`() {
        for (source in listOf("", "not json", """{"code":"00000","data":null}""", """{"code":"A0422","message":"登录失效"}"""))
            assertEquals(source, emptyList<JwCourse>(), JwYethanParser(source).generateCourseList())
        assertTrue("登录失效仍认得出是本协议", JwYethanParser("""{"code":"A0422","message":"登录失效"}""").confidence() > 0)
        assertEquals(0, JwYethanParser("random text").confidence())
    }

    @Test fun `只有 yhxt 域名归本协议`() {
        for ((url, type) in listOf("https://yhxt.swjtu.edu.cn/study/teach/course/stu-course-list" to "yethan", "https://jwc.swjtu.edu.cn/" to null))
            assertEquals(url, type, JwImportViewModel.detectProtocolFromUrlForTest(url))
    }
}
