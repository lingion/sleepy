package com.lingion.sleepy.data.jw

import org.junit.Test

/** 乘方旧版：课程数据写在页面脚本变量 kbxx 里。 */
class JwChengFangParserTest {
    private fun kbxx(day: String, nodes: String, weeks: String, room: String = "A;B") =
        """<script>var kbxx = [{"kcmc":"实验","xq":"$day","jcdm2":"$nodes","zcs":"$weeks","teaxms":"张/李","jxcdmcs":"$room"}];</script>"""

    @Test fun `fixtures keep every field of regular odd even split and escaped rows`() {
        for ((name, expected) in listOf(
            "typical_two_courses" to listOf(
                JwCourse("高等数学", "A101", "张老师", 1, 1, 2, 1, 16),
                JwCourse("大学英语", "B202", "王老师", 3, 3, 4, 1, 16),
            ),
            "single_double_weeks" to listOf(
                JwCourse("体育", "田径场", "李老师", 5, 6, 7, 1, 15, 1),
                JwCourse("程序设计实验", "工程楼315", "陈老师", 2, 9, 10, 2, 16, 2),
            ),
            "multi_segment_weeks" to listOf(
                JwCourse("线性代数", "C301", "赵老师", 2, 5, 6, 1, 8),
                JwCourse("线性代数", "C301", "赵老师", 2, 5, 6, 10, 16),
                JwCourse("思政课", "D102", "刘老师", 4, 11, 11, 5, 15, 1),
                JwCourse("工程制图", "E405", "孙老师", 7, 1, 3, 1, 12),
            ),
            "escaped_quotes_multiline" to listOf(
                JwCourse("毛泽东思想和中国特色社会主义理论体系概论", "主教学楼 \"304\" 室", "周老师 / 课程组", 4, 1, 2, 1, 16),
                JwCourse("C++程序设计（实验）", "实验楼 B-205", "吴老师", 1, 9, 11, 2, 9),
            ),
            "missing_fields" to listOf(
                JwCourse("完整课程", "A101", "张老师", 1, 1, 2, 1, 8),
                JwCourse("缺教室", "", "李老师", 2, 3, 4, 1, 8),
                JwCourse("缺教师", "B202", "", 3, 5, 6, 1, 4),
            ),
            "empty_timetable" to emptyList(),
            "login_page_no_kbxx" to emptyList(),
        )) assertImportRoutes("cf", jwClasspathText("jw_fixtures/cf-chengfang/$name.html"), expected)
        assertImportRoutes("cf", jwClasspathText("jw/adversarial/cf_qingguo_authserver_login.html"), emptyList())
    }

    @Test fun `sparse unordered sections and repeated weeks never fill holes`() {
        assertImportRoutes("cf", kbxx("7", "06,01,02,06", "5,1,3,3,9"), listOf(
            JwCourse("实验", "A;B", "张/李", 7, 1, 2, 1, 5, 1),
            JwCourse("实验", "A;B", "张/李", 7, 1, 2, 9, 9),
            JwCourse("实验", "A;B", "张/李", 7, 6, 6, 1, 5, 1),
            JwCourse("实验", "A;B", "张/李", 7, 6, 6, 9, 9),
        ))
    }

    @Test fun `invalid explicit coordinates are not clamped to legal lessons`() {
        for ((day, nodes, weeks) in listOf(
            Triple("0", "1", "1"), Triple("8", "1", "1"), Triple("1", "0", "1"), Triple("1", "-1,2", "1"),
            Triple("1", "1,x", "1"), Triple("1", "1", "0,1"), Triple("1", "1", "-1"), Triple("1", "1", "1,x"),
        )) assertImportRoutes("cf", kbxx(day, nodes, weeks), emptyList())
    }
}
