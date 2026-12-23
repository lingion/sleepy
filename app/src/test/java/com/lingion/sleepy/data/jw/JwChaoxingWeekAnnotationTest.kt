package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwChaoxingWeekAnnotationTest {
    @Test fun parenthesizedAdjustmentNoteIsNotAWeek() {
        assertEquals(expect(meetings("数学", "A101", "教师", listOf(1, 3, 4, 5), 4, listOf(5))), JwChaoxingLegacyParser(
            """[{"kcmc":"<b>数学</b>","xq":"4","djc":5,"tmc":"教师","croommc":"A101","zc":"1(调整2),3-5","zctype":"0"}]""").generateCourseList().occurrences())
    }
}
