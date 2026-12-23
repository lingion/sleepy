package com.lingion.sleepy

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/**
 * 从文件管理器、浏览器打开课表文件的入口。少注册一种类型,系统的打开方式里就没有 Sleepy;
 * 注册二进制类型则会把大文件按文本整个读进内存,所以清单必须逐项相等。
 */
class ManifestExternalOpenFilterTest {
    @Test
    fun externalOpenAcceptsExactlyTheSupportedTextFormats() {
        val file = sequenceOf(File("app/src/main/AndroidManifest.xml"), File("src/main/AndroidManifest.xml")).first { it.isFile }
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        fun Element.all(tag: String) = getElementsByTagName(tag).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }
        val alias = manifest.all("activity-alias").single { it.getAttribute("android:name") == ".OpenJsonAlias" }
        fun values(tag: String, attribute: String) =
            alias.all(tag).map { it.getAttribute("android:$attribute") }.filter { it.isNotEmpty() }.toSet()
        assertEquals("true", alias.getAttribute("android:exported"))
        assertEquals(
            setOf(
                "application/json", "text/plain", "text/html", "text/calendar", "text/x-vcalendar", "text/csv",
                "text/comma-separated-values", "text/xml", "application/xml", "application/xhtml+xml",
            ),
            values("data", "mimeType"),
        )
        assertEquals(setOf("content", "file"), values("data", "scheme"))
        assertEquals(setOf("android.intent.action.VIEW"), values("action", "name"))
        assertEquals(setOf("android.intent.category.DEFAULT", "android.intent.category.BROWSABLE"), values("category", "name"))
    }
}
