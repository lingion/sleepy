package com.lingion.sleepy.ui.screen.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

/** 导出落盘的失败路径。 */
class ExportFileWriteTest {
    @Test
    fun reservedCharactersInTableNameAreReplaced() {
        assertEquals("sleepy_大二_下_a_b.ics", sanitizeExportFileName("sleepy_大二/下_a:b.ics"))
        assertEquals("a_b_c_d", sanitizeExportFileName("a\\b\nc?d"))
    }

    @Test
    fun missingOutputStreamIsAFailure() {
        assertThrows(IOException::class.java) { writeExportContent(null, "x") }
        val out = ByteArrayOutputStream()
        writeExportContent(out, "课表")
        assertEquals("课表", out.toString("UTF-8"))
    }
}
