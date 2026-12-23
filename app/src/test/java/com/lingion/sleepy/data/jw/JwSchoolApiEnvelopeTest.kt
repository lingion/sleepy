package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.JwSchoolApiCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 生产采集脚本离线输出的接口数据，必须原样通过解析器、导入入口和草稿。 */
class JwSchoolApiEnvelopeTest {
    private fun source(type: String) = javaClass.getResource("/jw/fixtures/school-api/$type-offline-envelope.json")!!.readText()

    @Test fun `single response collectors keep every field and term start`() {
        assertDeclaredOnly("jlu_post", source("jlu"), meetings("研究方法", "研教楼", "张", 1..3, 3, 5..6))
        assertDeclaredOnly("ccibe", source("ccibe"), meetings("逐周课程", "A楼", "张老师", listOf(1, 3), 3, listOf(1, 3)))
        assertDeclaredOnly("cppu", source("cppu"), meetings("课程甲", "实验楼", "李老师", 1..1, 3, 3..4, credit = 2.5f),
            meetings("课程乙", "主楼", "王老师", 2..2, 1, 7..8, credit = 1f))
        for (type in listOf("ccibe", "cppu")) {
            assertEquals(type, "2026-08-31", JwSourceCalendar.resolveStartDate(source(type), type, ""))
            assertTrue(type, JwSchoolApiCapture.scriptFor(type)!!.contains("var type = '$type'"))
        }
        assertNull("上海海关学院读页面脚本，不走接口采集", JwSchoolApiCapture.scriptFor("shcc"))
    }

    @Test fun `paged collectors keep all 65 records across pages`() {
        assertDeclaredOnly("fstvc", source("fstvc"), *Array(65) { i ->
            meetings("课程$i", "教室$i", "教师$i", listOf(1 + i % 20), 1 + i % 7, if (i % 2 == 0) 3..4 else 11..12, note = "内容$i")
        })
        assertDeclaredOnly("gdbh", source("gdbh"), *Array(65) { i ->
            meetings("课程$i", "教室$i", "教师$i", listOf(1 + i % 10), 1 + i % 7, (i % 6 * 2 + 1)..(i % 6 * 2 + 2), credit = 2.5f)
        })
    }
}
