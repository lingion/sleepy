package com.lingion.sleepy.data.jw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 博雅研究生平台。样本取自燕山大学研究生平台 (yjsxt.ysu.edu.cn/pp, 2026-09-06)，
 * 5 门课抽周裁剪至 56 行，期望值与页面第 2 周视图逐格比对过；末尾两行是手工补的停课行与字符串周次行。
 */
class JwBoyaPpParserTest {
    private val fixture = jwFixture("boya_pp/ysu-2026-2027-1.json")

    @Test fun `单节行合并为课块且同课不同周的节次教室各自保留`() {
        assertEquals(
            """
            心理健康教育专题|李亚蕾|西(四)201多媒体|2|5-8|2-2|0
            新时代中国特色社会主义理论与实践|何茜曦|（里）J207多媒体|1|5-6|2-3|0
            新时代中国特色社会主义理论与实践|何茜曦|（里）J207多媒体|1|5-6|10-10|0
            新时代中国特色社会主义理论与实践|何茜曦|（里）J207多媒体|3|5-6|2-3|0
            新时代中国特色社会主义理论与实践|何茜曦|（里）J207多媒体|3|5-6|10-10|0
            材料与化工现代研究方法|田克松|（里）AD401|6|3-4|6-6|0
            材料与化工现代研究方法|田克松|（里）AD401|6|5-6|2-2|0
            材料与化工现代研究方法|田克松|（里）AD401|6|5-6|5-7|0
            材料与化工现代研究方法|田克松|（里）AD401|6|7-8|2-2|0
            材料与化工现代研究方法|田克松|（里）AD401|6|7-8|5-5|0
            材料与化工现代研究方法|田克松|（里）AD401|2|7-8|7-7|0
            高等催化原理|张亚茹|（里）AD401|3|9-12|2-2|0
            高等催化原理|张亚茹|（里）AD401|3|9-12|7-7|0
            高等催化原理|张亚茹|（里）J105|7|9-12|2-2|0
            高等催化原理|张亚茹|（里）J105|7|9-12|7-7|0
            学科前沿专题|钟金玲|（里）AD401|6|1-4|13-13|0
            学科前沿专题|钟金玲|（里）AD401|4|7-8|15-15|0
            测试字符串周次课|李四|999888|4|3-3|6-6|0
            """.trimIndent(),
            jwRows(JwBoyaPpParser(fixture).generateCourseList()),
        )
    }

    @Test fun `裸数组与 code data 信封得到同样结果`() {
        val expected = JwBoyaPpParser(fixture).generateCourseList()
        val rows = Json.parseToJsonElement(fixture).jsonObject["rows"].toString()
        assertEquals("裸数组", expected, JwBoyaPpParser(rows).generateCourseList())
        assertEquals("信封", expected,
            JwBoyaPpParser("""{"code":200,"message":"操作成功","data":$rows}""").generateCourseList())
    }

    @Test fun `教师去重排序且单双周与多段周次分开`() {
        fun row(week: Int, name: String) =
            """{"courseName":"$name","week":1,"lessonNumber":1,"whichWeek":$week,"classroomName":"A","courseTeacher":[{"name":"乙"},{"name":"甲"},{"name":"乙"}]}"""
        val rows = listOf(1, 3, 5).map { row(it, "单") } + listOf(2, 4).map { row(it, "双") } + listOf(1, 2, 5).map { row(it, "断") }
        assertEquals("单|乙、甲|A|1|1-1|1-5|1\n双|乙、甲|A|1|1-1|2-4|2\n断|乙、甲|A|1|1-1|1-2|0\n断|乙、甲|A|1|1-1|5-5|0",
            jwRows(JwBoyaPpParser("""{"rows":$rows}""").generateCourseList()))
    }

    @Test fun `非课表内容返回空且不抢占其他协议`() {
        for (bad in listOf("<html>404</html>", "", """{"code":200,"data":[]}"""))
            assertEquals(bad, emptyList<JwCourse>(), JwBoyaPpParser(bad).generateCourseList())
        assertTrue(JwBoyaPpParser(fixture).confidence() >= 80)
        assertEquals(0, JwBoyaPpParser("""{"kbList":[]}""").confidence())
    }
}
