package com.lingion.sleepy.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 桌面选择器优先用 previewLayout，旧桌面用 previewImage：两者必须显示同一张预览图。 */
class WidgetPreviewFacesContractTest {

    @Test
    fun `picker layout and picker image show the same dedicated face`() {
        val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        fun parse(path: String): Element =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, path)).documentElement

        val faces = File(res, "xml").list()!!.filter { it.endsWith("_widget_info.xml") }.map { file ->
            val info = parse("xml/$file")
            val face = info.getAttribute("android:previewImage").removePrefix("@drawable/")
            assertEquals(file, "@layout/$face", info.getAttribute("android:previewLayout"))
            val layout = parse("layout/$face.xml")
            assertEquals(
                file,
                listOf("ImageView", "@drawable/$face", "match_parent", "match_parent"),
                listOf(layout.tagName) + listOf("src", "layout_width", "layout_height").map { layout.getAttribute("android:$it") }
            )
            face
        }
        assertEquals("每个变体都有自己的预览图", ALL_WIDGET_VARIANTS.size, faces.toSet().size)
    }
}
