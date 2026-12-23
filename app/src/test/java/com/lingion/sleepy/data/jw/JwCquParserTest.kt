package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 重庆大学 my-table-detail 接口：教师取首个短横线前一段，周次是位图。 */
class JwCquParserTest {
    @Test fun `my table fixture keeps every field`() {
        val source = jwClasspathText("my_table_cqu.json")
        assertImportRoutes(JwProtocol.TYPE_CQU, source, listOf(
            JwCourse("高等数学Ⅰ-1", "A区第一教学楼101", "张三", 1, 1, 2, 1, 17),
            JwCourse("大学物理", "虎溪校区物理实验楼", "李四", 3, 3, 4, 2, 16, 2),
            JwCourse("体育（三）", "篮球场", "王五", 5, 6, 7, 7, 24),
            JwCourse("军事理论", "", "", 2, 10, 11, 1, 5),
            JwCourse("电路与电子Ⅱ", "A区主教206", "赵六", 4, 3, 4, 1, 10),
            JwCourse("金工实习", "工程培训中心", "孙七", 1, 1, 1, 17, 20),
        ))
        assertTrue(JwCquParser(source).confidence() >= 80)
        assertTrue(JwCquParser(source).matchedFeatures().isNotEmpty())
    }

    @Test fun `unrelated input and hosts are not Chongqing timetables`() {
        for (source in listOf("", "not json", """{"classTimetableVOList":null}""")) {
            assertEquals(source, emptyList<JwCourse>(), JwCquParser(source).generateCourseList())
        }
        assertEquals(0, JwCquParser("random text").confidence())
        for ((url, expected) in listOf("https://my.cqu.edu.cn/enroll/Home" to "cqu", "https://jw.cqu.edu.cn/" to null))
            assertEquals(url, expected, JwImportViewModel.detectProtocolFromUrlForTest(url))
    }
}
