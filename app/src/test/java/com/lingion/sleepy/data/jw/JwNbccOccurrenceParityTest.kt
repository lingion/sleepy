package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 宁波城市职业技术学院。fixture 按公开页面结构合成，不代表真实登录采集。 */
class JwNbccOccurrenceParityTest {
    @Test fun `fixture and declared registry preserve all 38 period occurrences`() {
        val html = javaClass.getResource("/jw/fixtures/classic_eams/nbcc-course-table-action.html")!!.readText()
        val expected = expect(
            meetings("体育健康-1(020D01G35)", "体育馆-201乒乓球馆", "赵老师/钱老师", (5..8) + (10..17), 4, 3..4),
            meetings("毛泽东思想和中国特色社会主义理论体系概论(032A04C02)", "教学楼-101", "孙老师", 1..9 step 2, 1, 10..11),
            meetings("高等数学(下)(032A04C03)", "教学楼-202", "李老师", 2..8 step 2, 4, 7..7),
        )
        assertEquals(38, expected.size)
        assertEquals(expected, JwClassicEamsParser(html).generateCourseList().occurrences())
        assertEquals(expected, JwParserRegistry.selectBest(html, JwProtocol.TYPE_CLASSIC_EAMS).first.occurrences())
    }
}
