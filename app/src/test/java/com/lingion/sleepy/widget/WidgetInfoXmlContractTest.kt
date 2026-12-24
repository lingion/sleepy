package com.lingion.sleepy.widget

import com.lingion.sleepy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 桌面直接读取的清单与资源契约：这些值不经过任何 Kotlin 代码，写错只会在真机桌面上暴露。 */
class WidgetInfoXmlContractTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(main, path)).documentElement

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { n -> (0 until n.length).map { n.item(it) as Element } }
    private fun Element.attr(name: String) = getAttribute("android:$name")
    private val manifest = parse("AndroidManifest.xml")

    /** 接收器全名对应的 info 资源名。 */
    private val infoByReceiver = manifest.all("receiver").mapNotNull { receiver ->
        receiver.all("meta-data").firstOrNull { it.attr("name") == "android.appwidget.provider" }?.let {
            receiver.attr("name").let { n -> if (n.startsWith(".")) "com.lingion.sleepy$n" else n } to
                it.attr("resource").removePrefix("@xml/")
        }
    }.toMap()

    @Test
    fun `manifest and info resources describe exactly the registered widgets`() {
        assertEquals(ALL_WIDGET_VARIANTS.map { it.receiverClass.name }.toSet(), infoByReceiver.keys)
        assertEquals(
            File(main, "res/xml").list()!!.filter { it.endsWith("_widget_info.xml") }.map { it.removeSuffix(".xml") }.toSet(),
            infoByReceiver.values.toSet()
        )
        val stringNames = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        val cells = mapOf((110 to 110) to "2x2", (300 to 160) to "4x2", (300 to 250) to "4x4")
        ALL_WIDGET_VARIANTS.forEach { variant ->
            val name = infoByReceiver.getValue(variant.receiverClass.name)
            val info = parse("res/xml/$name.xml")
            // 横竖两款固定网格缩到四行以下会截断，其余可自由缩放。
            val fixedGrid = name in setOf("week_grid_vertical_widget_info", "week_grid_horizontal_widget_info")
            mapOf(
                "description" to "@string/${stringNames.getValue(variant.displayNameRes).removeSuffix("_label")}_description",
                "minWidth" to "${variant.widthDp}dp",
                "minHeight" to "${variant.heightDp}dp",
                "minResizeWidth" to if (fixedGrid) "300dp" else "40dp",
                "minResizeHeight" to if (fixedGrid) "160dp" else "40dp",
                "resizeMode" to "horizontal|vertical",
                "initialLayout" to "@layout/widget_initial_loading",
                // 声明 configure 会在添加时弹出白屏；声明 keyguard 会让部分厂商桌面无法拖放。
                "configure" to "",
                "widgetCategory" to "home_screen",
                "widgetFeatures" to "reconfigurable"
            ).forEach { (attribute, want) -> assertEquals("$name $attribute", want, info.attr(attribute)) }
            assertEquals(
                "$name targetCell", cells[variant.widthDp to variant.heightDp],
                "${info.attr("targetCellWidth")}x${info.attr("targetCellHeight")}"
            )
        }
    }

    /** 未经厂商审核就声明私有组件，系统会把它移出标准小组件列表。 */
    @Test
    fun `manifest declares no unaudited vendor widget extensions`() {
        val names = (manifest.all("meta-data") + manifest.all("action")).map { it.attr("name") }
        assertFalse(names.toString(), names.any { it.startsWith("miui") || it.startsWith("vivo") })
    }

    /** 首次渲染到达前桌面只显示 initialLayout, 空白内容会让人以为添加失败。 */
    @Test
    fun `initial layout shows a loading hint on an opaque background`() {
        val initial = parse("res/layout/widget_initial_loading.xml")
        assertEquals("@string/loading", initial.attr("text"))
        assertEquals("@drawable/widget_loading_background", initial.attr("background"))
    }

    /** RemoteViews 只能加载白名单内的控件，其余类型（包括裸 View）会让桌面显示加载失败。 */
    @Test
    fun `widget layouts only use classes that RemoteViews can inflate`() {
        val allowed = setOf(
            "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "GridView", "ListView", "StackView",
            "AdapterViewFlipper", "ViewFlipper", "TextView", "Button", "ImageButton", "ImageView", "CheckBox",
            "RadioButton", "ProgressBar", "AnalogClock", "TextClock", "ViewStub"
        )
        val layouts = File(main, "res/layout").list()!!.filter { it.startsWith("widget_") }
        assertTrue(layouts.isNotEmpty())
        val offenders = layouts.flatMap { file ->
            val root = parse("res/layout/$file")
            (root.all("*") + root).map { it.tagName }.filterNot { it in allowed }.map { "$file: $it" }
        }
        assertEquals(emptyList<String>(), offenders)

        val container = parse("res/layout/widget_bitmap_container.xml")
        assertEquals(
            listOf("ImageView", "@+id/widget_bitmap", "match_parent", "match_parent"),
            listOf(container.tagName, container.attr("id"), container.attr("layout_width"), container.attr("layout_height"))
        )
    }
}
