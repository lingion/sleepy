package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwZjuParserTest {
    @Test fun `sample keeps every field and discrete week`() {
        val source = jwClasspathText("jw/fixtures/zju/courses.sample.json")
        assertImportRoutes("zju", source, listOf(
        JwCourse("高等数学", "紫金港东1A-301", "王教授", 1, 1, 2, 1, 16),
        JwCourse("大学物理", "紫金港西2-202", "李老师", 3, 5, 6, 3, 15, 1),
    ) + (2..16 step 2).map { JwCourse("数据结构实验", "计算机楼401", "张老师", 5, 7, 8, it, it) } + listOf(
        JwCourse("英语口语", "外语楼501", "Smith", 2, 9, 10, 2, 16, 2),
    ))
        assertTrue(JwZjuParser(source).confidence() >= 80)
        assertTrue(JwZjuParser(source).matchedFeatures().any { "kbList" in it })
        assertEquals(0, JwZjuParser("""{"other":[]}""").confidence())
    }

    @Test fun `short course text without teacher or room does not crash`() = assertEquals(
        listOf(JwCourse("微积分", "", "", 4, 1, 2, 1, 8)),
        JwZjuParser("""{"kbList":[{"xkkh":"TEST","xqj":"4","dsz":"2","djj":"1","skcd":"2","kcb":"微积分<br>1-8周<br> ","xxq":"秋冬"}]}""").generateCourseList())
}
