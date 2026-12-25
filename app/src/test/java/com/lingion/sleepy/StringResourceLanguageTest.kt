package com.lingion.sleepy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 默认目录以中文为准, 繁体中文要覆盖默认目录的中文文案, 缺一条就会直接显示简体或英文。 */
class StringResourceLanguageTest {
    private val res = File(System.getProperty("sleepy.test.root"), "app/src/main/res")
    private val han = Regex("""\p{IsHan}""")

    private fun strings(dir: String): Map<String, String> =
        File(res, dir).listFiles { file -> file.extension == "xml" }.orEmpty().flatMap { file ->
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
            (0 until nodes.length).map(nodes::item)
                .filter { it.attributes.getNamedItem("translatable")?.nodeValue != "false" }
                .map { it.attributes.getNamedItem("name").nodeValue to it.textContent }
        }.toMap()

    @Test fun traditionalChineseCoversEveryChineseDefaultString() {
        val base = strings("values").filterValues { han.containsMatchIn(it) }
        assertTrue(base.isNotEmpty())
        assertEquals(emptySet<String>(), base.keys - strings("values-zh-rTW").keys)
    }

    @Test fun defaultStringsAreChineseWhereverSimplifiedChineseIs() {
        val base = strings("values")
        val mixed = strings("values-zh-rCN")
            .filter { (key, value) -> han.containsMatchIn(value) && base[key]?.let { !han.containsMatchIn(it) } == true }
        assertEquals(emptyList<String>(), mixed.keys.sorted())
    }
}
