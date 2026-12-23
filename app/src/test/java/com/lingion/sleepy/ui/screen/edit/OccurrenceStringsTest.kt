package com.lingion.sleepy.ui.screen.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 译文漏写占位符时 lint 只给警告, 界面会静默少掉课名、节次或时间。 */
class OccurrenceStringsTest {
    @Test fun everyTranslationKeepsThePlaceholdersOfTheDefaultText() {
        val res = File(System.getProperty("sleepy.test.root"), "app/src/main/res")
        val placeholder = Regex("""%(\d+\$)?(\.\d+)?[sdf]""")
        fun placeholders(dir: File) = dir.listFiles { file -> file.extension == "xml" }.orEmpty().flatMap { file ->
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
            (0 until nodes.length).map(nodes::item).map { node ->
                node.attributes.getNamedItem("name").nodeValue to
                    placeholder.findAll(node.textContent.replace("%%", "")).map { it.value }.sorted().toList()
            }
        }.toMap()

        val base = placeholders(File(res, "values"))
        val locales = res.listFiles { file -> file.name.startsWith("values-") }.orEmpty()
            .associate { it.name to placeholders(it) }.filterValues { it.isNotEmpty() }
        assertTrue("没有读到译文: ${locales.keys}", locales.size >= 5 && base.isNotEmpty())
        val broken = locales.flatMap { (locale, strings) ->
            strings.filter { (key, found) -> key in base && base[key] != found }
                .map { (key, found) -> "$locale/$key: ${base[key]} -> $found" }
        }
        assertEquals(emptyList<String>(), broken)
    }
}
