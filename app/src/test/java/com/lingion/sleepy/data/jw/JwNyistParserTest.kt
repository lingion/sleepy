package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 南阳理工学院卡片课表，时间文本含周次、星期、节次和钟点。 */
class JwNyistParserTest {
    private fun card(time: String, room: String = "A", teacher: String = "张") =
        "<div class='course-content'><div class='name'>网络</div><div class='course-item-list'>" +
            "<div class='teacher'><p class='content'>$teacher</p></div><div class='address'><p class='content'>$room</p></div>" +
            "<div class='time'><p class='content'>$time</p></div></div></div>"

    @Test fun `arrangements keep mixed parity weeks actual clock teacher and room`() {
        assertDeclaredOnly("nyist", card("第[1-5]周(单) 第[6-8]周(双) 周日 5-6节 14:30~16:00") +
            card("第[6]周 周四 9-10节 19:00~20:30", "实验室", "王") + card("第[3]周 周一 1-2节 08:00~09:30"),
            meetings("网络", "A", "张", listOf(1, 3, 5, 6, 8), 7, 5..6, start = "14:30", end = "16:00"),
            meetings("网络", "实验室", "王", 6..6, 4, 9..10, start = "19:00", end = "20:30"),
            meetings("网络", "A", "张", 3..3, 1, 1..2, start = "08:00", end = "09:30"))
    }

    @Test fun `unknown weeks coordinates and clocks are rejected without another family fallback`() {
        for (time in listOf("", "第[0-3]周 周一 1-2节 08:00~09:30", "第[1.5]周 周一 1-2节 08:00~09:30",
            "第[1]周 周八 1-2节 08:00~09:30", "第[1]周 周一 3-1节 08:00~09:30", "第[1]周 周一 1-2节 18:00~09:30",
            "待定 周一 1-2节 08:00~09:30", "第[[1]周 周一 1-2节 08:00~09:30")) {
            assertEquals(time, emptyList<JwCourse>(), JwNyistParser(card(time)).generateCourseList())
        }
        assertTrue(JwParserRegistry.selectBest("""[{"courseName":"无关","weeks":[1]}]""", "nyist").first.isEmpty())
    }
}
