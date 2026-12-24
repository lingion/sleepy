package com.lingion.sleepy.ui.screen.imports

import android.content.ClipboardManager
import android.content.Context
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.decodeSelectedWeeks
import com.lingion.sleepy.data.parser.ScheduleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 资源打包时会再解一次转义并折叠空格,肉眼看资源文件看不出结果,所以核对剪贴板里和界面上的文字。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiPromptTextTest {
    private class Language(val qualifiers: String, val phrase: String, val dataStructures: String)

    private val languages = listOf(
        // 没有对应翻译的语言落到 values 目录的简体回退。
        Language("fr", "把完整结果放进一个代码块里输出", "数据结构"),
        Language("zh-rCN", "把完整结果放进一个代码块里输出", "数据结构"),
        Language("zh-rTW", "把完整結果放進一個程式碼區塊", "資料結構"),
        Language("en", "Every C line has exactly 10 columns", "Data Structures"),
        Language("ja", "結果全体を1つのコードブロックに入れて出力", "データ構造"),
        Language("es", "convierte el horario que te enviaré", "Estructuras de datos"),
    )

    private fun forEachLanguage(check: (Language, Context) -> Unit) = languages.forEach { language ->
        RuntimeEnvironment.setQualifiers(language.qualifiers)
        check(language, RuntimeEnvironment.getApplication())
    }

    private fun assertReadable(where: String, text: String) {
        for (bad in listOf("&lt;", "&gt;", "&amp;", "\\n", "\\t")) assertFalse("$where: $bad", text.contains(bad))
    }

    private fun assertImportsCleanly(language: Language, text: String) {
        val parsed = ScheduleParser.parse(text, 1L).getOrThrow()
        assertEquals(language.qualifiers, 6, parsed.courses.size)
        assertEquals(language.qualifiers, emptyList<String>(), parsed.droppedLines + parsed.warnings)
        val course = parsed.courses.single { it.courseName == language.dataStructures }
        assertEquals(language.qualifiers, setOf(3, 5, 7, 8, 9, 12), decodeSelectedWeeks(course.selectedWeeks))
    }

    @Test
    fun copiedPromptIsReadableAndItsExampleImportsCleanly() = forEachLanguage { language, context ->
        copyAiPrompt(context, context.getString(R.string.ai_prompt_text))
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip!!.getItemAt(0).text.toString()
        assertReadable(language.qualifiers, copied)
        for (text in listOf("\\|", language.phrase, "PDF", "HTML", "Excel", "CSV", "ICS")) assertTrue("${language.qualifiers}: $text", copied.contains(text))
        // 列说明靠行首两个空格缩进,打包时容易被折叠。
        assertTrue("${language.qualifiers}: 缩进", copied.contains("\n  "))
        assertImportsCleanly(language, copied.substring(copied.lastIndexOf("#sleepy-v1")))
    }

    @Test
    fun plainFormatHelpIsReadableAndItsExampleImportsCleanly() = forEachLanguage { language, context ->
        val spec = context.resources.getStringArray(R.array.format_plain_spec)
        assertEquals(language.qualifiers, 10, spec.size)
        spec.forEach { assertReadable(language.qualifiers, it) }
        assertTrue(language.qualifiers, spec.any { it.contains("\\|") })
        assertImportsCleanly(language, context.getString(R.string.format_plain_example))
    }

    /** 界面直接显示示例,不再二次还原,所以每种格式解码后都必须已经是真换行。 */
    @Test
    fun everyFormatExampleIsAlreadyDecoded() = forEachLanguage { language, context ->
        listOf(
            R.string.format_wakeup_share_example, R.string.format_wakeup_json_example, R.string.format_ics_example,
            R.string.format_csv_example, R.string.format_html_example, R.string.format_plain_example,
        ).forEach {
            val example = context.getString(it)
            assertTrue(language.qualifiers, example.contains("\n"))
            assertFalse(language.qualifiers, example.contains("\\t"))
        }
        // iCalendar 用反斜杠加 n 表示字段内换行,必须原样显示。
        assertTrue(language.qualifiers, context.getString(R.string.format_ics_example).contains("\\nA101\\n"))
    }
}
