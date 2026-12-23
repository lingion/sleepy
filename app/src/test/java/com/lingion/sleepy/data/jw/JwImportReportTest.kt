package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 用户粘贴给维护者的报告:全文固定,只含学校公开信息,不得带入账号或会话内容。 */
class JwImportReportTest {
    @Test
    fun `report text is fixed and names missing or unknown protocols`() {
        fun report(type: String?, protocol: String) = assertEquals(
            """
            [Sleepy导入成功]
            app=1.0.62 (10062)
            date=2026-10-18
            school=测试大学
            catalogId=MOE-12345
            status=grad_unverified
            protocol=$protocol
            url=https://jw.example.edu.cn/index
            courses=37
            """.trimIndent(),
            JwImportReport.build(JwSchoolInfo("测", "测试大学", "https://jw.example.edu.cn/index", type,
                JwSchoolInfo.STATUS_GRAD_UNVERIFIED, catalogId = "MOE-12345"), 37, "1.0.62", 10062, LocalDate.of(2026, 10, 18)),
        )
        report("zf_new", "${JwProtocol.displayName("zf_new")} (zf_new)")
        report("brand_new_protocol", "brand_new_protocol (brand_new_protocol)")
        report(null, "unknown (unknown)")
    }
}
