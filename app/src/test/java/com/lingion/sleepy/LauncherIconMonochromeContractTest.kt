package com.lingion.sleepy

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** 桌面主题图标:两份自适应图标都带单色层,单色层只用白色,右侧四枚胶囊淡出,整体缩小留白。 */
class LauncherIconMonochromeContractTest {
    private val mainRes = sequenceOf(File("app/src/main/res"), File("src/main/res")).first { it.isDirectory }

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(mainRes, path)).documentElement

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }

    @Test
    fun themedIconKeepsItsLayersAndHierarchy() {
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val icon = parse("mipmap-anydpi-v26/$name.xml")
            assertEquals(name, listOf("@drawable/ic_launcher_monochrome"), icon.all("monochrome").map { it.getAttribute("android:drawable") })
            assertEquals(name, listOf(1, 1), listOf("background", "foreground").map { icon.all(it).size })
        }
        val group = parse("drawable/ic_launcher_monochrome.xml").all("group").single()
        assertEquals(listOf("0.7", "0.7"), listOf("scaleX", "scaleY").map { group.getAttribute("android:$it").toDouble().toString() })
        val paths = group.all("path")
        assertEquals(List(17) { "#FFFFFF" }, paths.map { it.getAttribute("android:fillColor") })
        assertEquals(List(13) { "" } + List(4) { "0.45" }, paths.map { it.getAttribute("android:fillAlpha") })
    }
}
