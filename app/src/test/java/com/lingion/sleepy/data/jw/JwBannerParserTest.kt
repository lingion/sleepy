package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JwBannerParser] 测试。
 *
 * 夹具 HTML 的表格 `summary` 属性值、单元格顺序逐字抄自 [JwBannerParser] 类注释
 * 引用的三份许可证兼容开源实现（minervaclient BSD-2-Clause / Self-Service MIT /
 * banner-notifications MIT）所记录的真实 Ellucian Banner 页面结构，不是凭空编造的
 * HTML——但本仓库自己没有用真实 Banner 账号截取过页面，详见类注释「已知限制」。
 */
class JwBannerParserTest {

    @Test fun parsesRegisteredCoursesSplitsMultiDayAndComputesRelativeWeeks() {
        val courses = JwParserRegistry.parserFor(JwProtocol.TYPE_BANNER, FIXTURE).generateCourseList()
        assertEquals(
            listOf(
                // A: MWF -> 一条拆成三天, Sep 04 (周一) 起算为内部第 1 周, Dec 08 为第 14 周
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 1, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 3, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                JwCourse("Introduction to Programming", "Burnside Hall 1B39", "Smith, John", 5, 1, 2, 1, 14,
                    startTime = "10:00", endTime = "10:50", credit = 3f, note = "Lecture"),
                // B: 10 格课程表 (含候补字段但本人非候补), TR -> 两天, pm 时间正确转 24 小时制
                JwCourse("Calculus II", "Leacock 132", "Lee, Anna", 2, 1, 2, 1, 7,
                    startTime = "13:05", endTime = "14:25", credit = 4f, note = "Lecture"),
                JwCourse("Calculus II", "Leacock 132", "Lee, Anna", 4, 1, 2, 1, 7,
                    startTime = "13:05", endTime = "14:25", credit = 4f, note = "Lecture"),
                // Organic Chemistry 状态为 Waitlisted，被整体跳过（不出现在此列表中）
                // D: 只有一天 (F), 起始日比 A 晚一周 -> 第 2 周起算；TBA 时间 -> 不带时钟时间
                JwCourse("Independent Study", "TBA", "Patel, R.", 5, 1, 2, 2, 13,
                    credit = 1f, note = "Independent Study"),
            ),
            courses,
        )
    }

    @Test fun confidenceAndMatchedFeaturesRequireBothBannerAnchorTables() {
        val parser = JwBannerParser(FIXTURE)
        assertEquals(90, parser.confidence())
        assertEquals(listOf("banner:course-detail-table", "banner:meeting-times-table"), parser.matchedFeatures())

        val onlyCourseTable = """<table summary="This layout table is used to present the schedule course detail"><caption>X. - Y 1 - 1</caption><tr><td>1</td></tr></table>"""
        assertEquals(55, JwBannerParser(onlyCourseTable).confidence())
        assertTrue(JwBannerParser(onlyCourseTable).generateCourseList().isEmpty())

        assertEquals(0, JwBannerParser("<html><body>not banner at all</body></html>").confidence())
    }

    companion object {
        // 字段顺序/summary 文案来源见类上方 KDoc 引用的三份开源实现。
        private val FIXTURE = """
            <html><body>
            <table summary="This layout table is used to present the schedule course detail">
              <caption>Introduction to Programming. - COMP 202 - 001</caption>
              <tr><td>202309</td><td>12345</td><td>**Registered** on Aug 15, 2023</td><td>Smith, John</td>
                  <td>Standard Letter-Graded</td><td>3.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>10:00 am - 10:50 am</td><td>MWF</td><td>Burnside Hall 1B39</td>
                  <td>Sep 04, 2023 - Dec 08, 2023</td><td>Lecture</td><td>Smith, John</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Calculus II. - MATH 141 - 002</caption>
              <tr><td>202309</td><td>23456</td><td>**Registered** on Aug 10, 2023</td><td></td><td></td>
                  <td>Lee, Anna</td><td>Standard Letter-Graded</td><td>4.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>1:05 pm - 2:25 pm</td><td>TR</td><td>Leacock 132</td>
                  <td>Sep 05, 2023 - Oct 19, 2023</td><td>Lecture</td><td>Lee, Anna</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Organic Chemistry. - CHEM 212 - 001</caption>
              <tr><td>202309</td><td>34567</td><td>Waitlisted on Aug 20, 2023</td><td>Nguyen, T.</td>
                  <td>Standard Letter-Graded</td><td>4.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>09:35 am - 10:55 am</td><td>TR</td><td>Otto Maass 10</td>
                  <td>Sep 05, 2023 - Dec 07, 2023</td><td>Lecture</td><td>Nguyen, T.</td></tr>
            </table>

            <table summary="This layout table is used to present the schedule course detail">
              <caption>Independent Study. - HIST 480 - 001</caption>
              <tr><td>202309</td><td>45678</td><td>**Registered** on Aug 18, 2023</td><td>Patel, R.</td>
                  <td>Satisfactory/Unsatisfactory</td><td>1.000</td><td>Undergraduate</td><td>Downtown Campus</td></tr>
            </table>
            <table summary="This table lists the scheduled meeting times and assigned instructors for this class..">
              <tr><td>TBA</td><td>F</td><td>TBA</td>
                  <td>Sep 11, 2023 - Dec 01, 2023</td><td>Independent Study</td><td>Patel, R.</td></tr>
            </table>
            </body></html>
        """.trimIndent()
    }
}
