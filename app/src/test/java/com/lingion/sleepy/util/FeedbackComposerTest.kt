package com.lingion.sleepy.util

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedbackComposerTest {
    private val diagnostic = FeedbackComposer.Diagnostic(
        versionName = "1.0.42", versionCode = 42, androidVersion = "14", brand = "Google",
        model = "Pixel_7", resolution = "1080x2400", locale = "zh-CN", isDebug = true,
    )
    private val block = """
        ---
        **Version:** 1.0.42
        **VersionCode:** 42
        **Android:** 14
        **Device:** Google Pixel\_7
        **Resolution:** 1080x2400
        **Locale:** zh-CN
        **Build:** Debug
    """.trimIndent()

    @Test
    fun diagnosticBlock_listsFieldsAndEscapesMarkdown() {
        assertEquals(block, FeedbackComposer.formatDiagnostic(diagnostic))
        assertEquals(
            block.replace("1.0.42", "\\*\\`\\[x\\]\\(y\\)").replace("Debug", "Release"),
            FeedbackComposer.formatDiagnostic(diagnostic.copy(versionName = "*`[x](y)", isDebug = false)),
        )
    }

    /** 各字段先按与号拆开再解码，正文里的与号和换行不能破坏参数边界。 */
    @Test
    fun links_encodeFieldsAndAppendDiagnostics() {
        fun params(url: String) = url.substringAfter('?').split('&').map {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        val body = "描述\n含 & 符号"
        val github = FeedbackComposer.githubIssueUrl("Bug: 中文 & 符号", body, diagnostic, "bug_report")
        assertEquals("https://github.com/lingion/sleepy/issues/new", github.substringBefore('?'))
        assertEquals(
            listOf("template" to "bug_report", "title" to "Bug: 中文 & 符号", "body" to "$body\n\n$block"),
            params(github),
        )
        assertEquals(
            listOf("title", "body"),
            params(FeedbackComposer.githubIssueUrl("t", "b", diagnostic)).map { it.first },
        )

        val mail = FeedbackComposer.mailtoUri("中文标题", body, diagnostic)
        assertEquals("mailto:lingion@hrbeu.edu.cn", mail.substringBefore('?'))
        assertEquals(listOf("subject" to "中文标题", "body" to "$body\n\n$block"), params(mail))
    }
}
