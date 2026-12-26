package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 北京大学 pku 协议：datagrid 表。 */
class JwPekingParserTest {
    private fun parse(path: String) = JwPekingParser(jwClasspathText(path)).generateCourseList()

    @Test fun `未选课程跳过且多时段拆成独立课程`() {
        assertEquals(listOf(
        JwCourse("高等数学", "教101", "张老师", 1, 1, 2, 1, 16),
        JwCourse("大学英语", "教202", "李老师", 3, 3, 4, 1, 16),
        JwCourse("大学英语", "教303", "李老师", 5, 5, 6, 1, 16),
    ), parse("jw_fixtures/pku-bnuz/pku_normal.html"))
    }

    @Test fun `单双周标记保留`() {
        assertEquals(listOf(
        JwCourse("大学物理", "实验楼101", "物理老师", 1, 1, 2, 1, 16, 1),
        JwCourse("化学实验", "实验楼202", "化学老师", 4, 5, 6, 1, 16, 2),
    ), parse("jw_fixtures/pku-bnuz/pku_single_double_week.html"))
    }

    /** 依次为：列数不足、时段为空、教室只写在括号里、状态为「退课申请中」。 */
    @Test fun `缺字段的行只丢弃无法定位的课程`() {
        assertEquals(listOf(
        JwCourse("大学物理", "实验楼201", "物理老师", 2, 5, 6, 1, 16),
        JwCourse("大学英语(二)", "教305", "英语老师", 5, 7, 8, 1, 16),
    ), parse("jw_fixtures/pku-bnuz/pku_missing_fields.html"))
    }

    @Test fun `空课表与两种登录页不产出课程`() {
        for (path in listOf("jw_fixtures/pku-bnuz/pku_empty.html", "jw_fixtures/pku-bnuz/pku_login.html", "jw_fixtures/adversarial/login-expired/pku_iaaa_login_redirect.html")) {
            assertEquals(path, emptyList<JwCourse>(), parse(path))
        }
    }
}
