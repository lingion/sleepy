package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodHeaderFormatterTest {
    @Test fun formatsEveryNumberStyleAndFallsBackBeyondItsGlyphs() {
        for ((style, labels) in mapOf(
            "arabic" to listOf("第12节", "12", "1-2节", "17"),
            "chinese" to listOf("第十二节", "十二", "一-二", "17"),
            "financial" to listOf("第拾贰节", "拾贰", "壹-贰", "17"),
            "circled" to listOf("第⑫节", "⑫", "①-②", "17"),
            "roman" to listOf("第Ⅻ节", "Ⅻ", "Ⅰ-Ⅱ", "ⅩⅤⅠⅠ")
        )) assertEquals(style, labels, listOf(
            PeriodHeaderFormatter.fullLabel(12, style), PeriodHeaderFormatter.range(12, 12, style),
            PeriodHeaderFormatter.range(1, 2, style), PeriodHeaderFormatter.label(17, style)
        ))
        assertEquals("40", PeriodHeaderFormatter.label(40, "roman"))
    }
}
