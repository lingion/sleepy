package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 超星公开分享课表。LessonArray 形状来自 WakeUp 6.6.2 o0O0O00，均为合成样本。 */
class JwChaoxingShareParserTest {
    private val type = "chaoxing_share"

    @Test fun `只有真实分享地址走分享协议`() {
        assertEquals(type, JwImportViewModel.detectProtocolFromUrlImpl("https://kb.chaoxing.com/curriculum/share.html?id=sample"))
        for (url in listOf("https://kb.chaoxing.com.evil.test/share.html?id=x",
            "https://example.test/?next=https://kb.chaoxing.com/share.html?id=x", "https://kb.chaoxing.com/share.html"))
            assertNotEquals(url, type, JwImportViewModel.detectProtocolFromUrlImpl(url))
        assertEquals("chaoxing", JwImportViewModel.detectProtocolFromUrlImpl("https://hbut.jw.chaoxing.com/admin"))
    }

    @Test fun `乱序稀疏周次与线上地点完整保留并能存草稿转课程`() {
        val source = """[
            {"name":"实验","dayOfWeek":7,"beginNumber":3,"length":3,"location":"A301","onlineLocation":"线上会议123","teacherName":"张老师","weeks":"7, 1,3,3,5"},
            {"name":"同名课","dayOfWeek":1,"beginNumber":8,"length":2,"location":null,"onlineLocation":"线上B","teacherName":null,"weeks":"2,4,10"}
        ]"""
        val courses = listOf(
            JwCourse("实验", "A301线上会议123", "张老师", 7, 3, 5, 1, 7, 1),
            JwCourse("同名课", "线上B", "", 1, 8, 9, 2, 4, 2),
            JwCourse("同名课", "线上B", "", 1, 8, 9, 10, 10),
        )
        assertJwRoutes(type, source, courses)
        val draft = JwImportDraftSnapshot(JwSchoolInfo("F", "分享课表", type = type), courses, emptyList())
        val restored = JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft))!!.courses
        assertEquals(courses, restored)
        val entity = JwImportViewModel(android.app.Application()).toCourseEntities(restored, 1L, "#FF6750A4").first()
        assertEquals(listOf("实验", "张老师", "A301线上会议123"), listOf(entity.courseName, entity.teacher, entity.room))
        assertEquals(listOf(7, 3, 3, 1, 7, 1), listOf(entity.day, entity.startNode, entity.step, entity.startWeek, entity.endWeek, entity.type))
    }

    @Test fun `逐周响应重叠时去重但换教室换教师分开`() {
        fun row(room: String, teacher: String, weeks: String) =
            """{"name":"实验","dayOfWeek":2,"beginNumber":1,"length":2,"location":"$room","teacherName":"$teacher","weeks":"$weeks"}"""
        assertJwRoutes(type, listOf(row("A", "张", "1,3,5"), row("A", "张", "3,5,7"), row("B", "张", "3,5"), row("A", "李", "3")).toString(), listOf(
            JwCourse("实验", "A", "张", 2, 1, 2, 1, 7, 1),
            JwCourse("实验", "B", "张", 2, 1, 2, 3, 5, 1),
            JwCourse("实验", "A", "李", 2, 1, 2, 3, 3),
        ))
    }

    @Test fun `坐标缺失越界或非法时拒绝且不落入通用解析`() {
        fun row(day: String = "1", begin: String = "1", length: String = "2", weeks: String = "1") =
            """[{"name":"错误课","dayOfWeek":$day,"beginNumber":$begin,"length":$length,"weeks":"$weeks"}]"""
        for (source in listOf(row(day = "0"), row(day = "8"), row(begin = "0"), row(length = "0"), row(begin = "2147483647"),
            row(weeks = ""), row(weeks = "0,1"), row(weeks = "1,x"), row(weeks = "1-3"), row(weeks = "1,367"),
            """[{"name":"缺长度","dayOfWeek":1,"beginNumber":1,"weeks":"1"}]""",
            """{"rows":[{"kcmc":"其他协议","xingqi":1,"xjc":1,"zcstr":"1"}]}""")) assertJwRoutes(type, source, emptyList())
    }
}
