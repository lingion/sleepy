package com.lingion.sleepy.data.parser

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ImportTextTest {
    private val text = "BEGIN:VCALENDAR\n课程名,教师"

    @Test
    fun byteOrderMarkIsRemovedAndSelectsTheEncoding() {
        val bom = "\uFEFF" + text
        assertEquals(text, ImportText.decode(bom.toByteArray(Charsets.UTF_8)))
        assertEquals(text, ImportText.decode(bom.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, ImportText.decode(bom.toByteArray(Charsets.UTF_16BE)))
    }

    @Test
    fun plainUtf8AndGbkBothKeepChineseText() {
        assertEquals(text, ImportText.decode(text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, ImportText.decode(text.toByteArray(charset("GBK"))))
    }

    @Test
    fun oversizedInputIsRejected() {
        val atLimit = ByteArray(ImportText.MAX_BYTES) { 'a'.code.toByte() }
        assertEquals(ImportText.MAX_BYTES, ImportText.read(ByteArrayInputStream(atLimit)).length)
        assertThrows(ImportText.TooLargeException::class.java) {
            ImportText.read(ByteArrayInputStream(atLimit + 'a'.code.toByte()))
        }
    }
}
