package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.parser.SleepyNativeFormat.WeekSpec
import com.lingion.sleepy.util.TimeTableUtils
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** sleepy-v1 原生格式的纯函数层:识别、转义、颜色、宽松文法、冻结预设与校验和。 */
class SleepyNativeFormatTest {
    @Test
    fun magicIsRecognizedInSloppyFormsWithinTheWindowOnly() {
        fun chatter(lines: Int) = (1..lines).joinToString("\n") { "转发语第 $it 行" }
        listOf(
            "#sleepy-v1\nC高数|1|1-2", "#SLEEPY-V1", "##sleepy-v1", "# sleepy-v1", "#sleepy v1", "#sleepy_v1",
            "＃sleepy-v1", "#sleepy-v1。", "#sleepy－v1", "> > #sleepy-v1", "${chatter(20)}\n#sleepy-v1",
        ).forEach { assertEquals(it, 1, SleepyNativeFormat.detectVersion(it)) }
        assertEquals(2, SleepyNativeFormat.detectVersion("#sleepy-v2"))
        // 其他导入格式不得被原生分支劫持。
        listOf(
            "${chatter(40)}\n#sleepy-v1", """{"name":"x","courses":[]}""", "BEGIN:VCALENDAR\nEND:VCALENDAR",
            "<html><body><table></table></body></html>", "课程,教师,星期\n高数,张三,1", "高数 张三 周一 1-2 1-16 3", "",
        ).forEach { assertEquals(it, -1, SleepyNativeFormat.detectVersion(it)) }
    }

    @Test
    fun escapingRoundTripsAndNeverEmitsDangerousLiterals() {
        listOf(
            "A|B候选", "C:\\fs\\A101", "带\"引号", "多行\n备注", "制表\t符", "<frameset", "{花括号", "(圆括号", "全角｜不必转", "データベース",
        ).forEach { assertEquals(it, SleepyNativeFormat.unescape(SleepyNativeFormat.escape(it))) }
        "\\|\"\n\t<{(".forEach { assertEquals("单独出现也要转义: $it", 4, SleepyNativeFormat.escape("a${it}b").length) }
        val escaped = SleepyNativeFormat.escape("\"courseDetailJson\" <<<SLEEPY-END>>> <frameset | { ( \\ \n")
        assertFalse(escaped, Regex("""(?<!\\)["<{(|]|\n""").containsMatchIn(escaped))
        // 回车按换行处理, 否则导入端会在此处把行切断。
        assertEquals("a\nb\nc", SleepyNativeFormat.unescape(SleepyNativeFormat.escape("a\r\nb\rc")))
        assertFalse('\r' in SleepyNativeFormat.escape("a\rb"))
        // 未知转义取字面值,尾部孤立反斜杠保留。
        assertEquals("aXb", SleepyNativeFormat.unescape("a\\Xb"))
        assertEquals("a\\", SleepyNativeFormat.unescape("a\\"))
    }

    @Test
    fun colorsUsePaletteIndexThenShortestHexThenAuto() {
        mapOf(
            "#FFEADDFF" to "1", "#EADDFF" to "1", "#f2c4de" to "9", "#FF388E3C" to "#388E3C", "#80388E3C" to "#80388E3C",
            SleepyNativeFormat.AUTO_COLOR to "", SleepyNativeFormat.AUTO_COLOR.lowercase() to "", "not-a-color" to "",
        ).forEach { (color, token) -> assertEquals(color, token, SleepyNativeFormat.colorToToken(color)) }
        // 已发布的文件按索引引用调色板,九个颜色都不能变。
        assertEquals(
            listOf("EADDFF", "FFD8E4", "FFDCC4", "FFF2B8", "D4F7C5", "C5F2E3", "C9E8FF", "CDD7FF", "F2C4DE").map { "#FF$it" },
            (1..9).map { SleepyNativeFormat.colorFromToken("$it") },
        )
        mapOf(
            "#EADDFF" to "#FFEADDFF", "#80388E3C" to "#80388E3C", "#80ABCDEF" to "#80ABCDEF",
            "" to SleepyNativeFormat.AUTO_COLOR, "99" to SleepyNativeFormat.AUTO_COLOR, "xyz" to SleepyNativeFormat.AUTO_COLOR,
        ).forEach { (token, color) -> assertEquals(token, color, SleepyNativeFormat.colorFromToken(token)) }
    }

    @Test
    fun clockDateDayAndPeriodSpansAreLenientButRejectNonsense() {
        mapOf("8:00" to LocalTime.of(8, 0), "08：00" to LocalTime.of(8, 0), "25:00" to null, "abc" to null, "8:5" to null)
            .forEach { (text, time) -> assertEquals(text, time, SleepyNativeFormat.parseClock(text)) }
        // 日期归到所在周一。
        mapOf(
            "2026-03-02" to "2026-03-02", "2026/03/02" to "2026-03-02", "2026.3.2" to "2026-03-02", "20260302" to "2026-03-02",
            "2026-03-04" to "2026-03-02", "abc" to null, "2026-13-40" to null,
        ).forEach { (text, date) -> assertEquals(text, date, SleepyNativeFormat.parseDate(text)) }
        mapOf("1" to 1, "周一" to 1, "周三" to 3, "日" to 7, "天" to 7, "星期5" to 5, "礼拜二" to 2, "张三" to null, "13" to null)
            .forEach { (text, day) -> assertEquals(text, day, SleepyNativeFormat.parseDay(text)) }
        mapOf("1" to (1 to 1), "3-4" to (3 to 4), "5–6" to (5 to 6),
            "0-0" to (0 to 0), "-1" to (-1 to -1), "-1--1" to (-1 to -1), "-1-2" to (-1 to 2),
            "abc" to null, "1-2-3" to null, "1–2-3" to null, "5,6" to null, "3x" to null)
            .forEach { (text, span) -> assertEquals(text, span, SleepyNativeFormat.parseNodeSpan(text)) }
    }

    @Test
    fun weekSpecsCoverEveryShapeAndExplicitSets() {
        mapOf(
            "1-16" to WeekSpec(1, 16, 0), "1-15单" to WeekSpec(1, 15, 1), "1-15奇" to WeekSpec(1, 15, 1), "1-15odd" to WeekSpec(1, 15, 1),
            "2-16双" to WeekSpec(2, 16, 2), "2-16even" to WeekSpec(2, 16, 2), "2-16e" to WeekSpec(2, 16, 2),
            "1-15單" to WeekSpec(1, 15, 1), "2-16雙" to WeekSpec(2, 16, 2), "3,5單" to null, "3,5" to null,
            "3-4定" to WeekSpec(3, 4, 3), "3-4散" to WeekSpec(3, 4, 3), "8定" to WeekSpec(8, 8, 3), "8" to WeekSpec(8, 8, 3),
            "3,5,7-9定" to WeekSpec(3, 9, 3, setOf(3, 5, 7, 8, 9)),
            // 反写区间原样返回,由调用方交换并上报。
            "16-1" to WeekSpec(16, 1, 0), "1-16x" to null, "张三" to null,
        ).forEach { (text, spec) -> assertEquals(text, spec, SleepyNativeFormat.parseWeekSpec(text)) }
        assertEquals(listOf("1-15单", "2-16双"), listOf(SleepyNativeFormat.weekSpecToToken(1, 15, 1), SleepyNativeFormat.weekSpecToToken(2, 16, 2)))
        assertEquals("3-4定", SleepyNativeFormat.weekSpecToToken(3, 4, 3, null))
        assertEquals("3,5,7-9定", SleepyNativeFormat.weekSpecToToken(3, 9, 3, setOf(3, 5, 7, 8, 9)))
        // 连续集合必须写成显式列表,否则回读后丢失“集合”语义;单周集合以集合为准。
        assertEquals("3,4,5定", SleepyNativeFormat.weekSpecToToken(3, 5, 3, setOf(3, 4, 5)))
        assertEquals("5定", SleepyNativeFormat.weekSpecToToken(1, 16, 3, setOf(5)))
    }

    @Test
    fun frozenPresetAndChecksumStayCompatibleWithPublishedFiles() {
        val defaults = TimeTableUtils.parseNodes(TimeTableUtils.DEFAULT_TIME_JSON)
        assertEquals((1..12).toList(), defaults.map { it.node })
        assertEquals(defaults.map { it.start to it.end }, SleepyNativeFormat.ND_PRESET.toList())
        assertEquals("cbf43926", SleepyNativeFormat.crc32("123456789".toByteArray()))
    }
}
