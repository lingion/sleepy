package com.lingion.sleepy

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 清单的对外暴露面。 */
class ManifestExposureTest {

    private fun elements(sourceSet: String, vararg tags: String): List<Element> {
        val path = "src/$sourceSet/AndroidManifest.xml"
        val file = sequenceOf(File("app/$path"), File(path)).first { it.isFile }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        return tags.flatMap { tag ->
            val nodes = doc.getElementsByTagName(tag)
            (0 until nodes.length).map { nodes.item(it) as Element }
        }
    }

    @Test
    fun release_manifest_has_no_widget_debug_pages() {
        val debugPages = setOf(
            ".widget.WeekGridPreviewActivity",
            ".widget.PinWidgetActivity",
            ".widget.WidgetRenderActivity",
        )
        val found = elements("main", "activity").map { it.getAttribute("android:name") }.filter { it in debugPages }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun before_class_receiver_is_not_exported() {
        val receiver = elements("main", "receiver")
            .single { it.getAttribute("android:name") == ".widget.notification.BeforeClassNotifyReceiver" }
        assertEquals("false", receiver.getAttribute("android:exported"))
    }

    @Test
    fun release_manifest_requests_no_storage_or_media_permission() {
        val names = elements("main", "uses-permission").map { it.getAttribute("android:name") }
        assertEquals(
            emptyList<String>(),
            names.filter { it.endsWith("_EXTERNAL_STORAGE") || it.startsWith("android.permission.READ_MEDIA_") },
        )
    }

    @Test
    fun exported_debug_components_are_limited_to_adb() {
        val open = elements("debug", "activity", "receiver", "service", "provider")
            .filter { it.getAttribute("android:exported") == "true" }
            .filter { it.getAttribute("android:permission") != "android.permission.DUMP" }
            .map { it.getAttribute("android:name") }
        assertEquals(emptyList<String>(), open)
    }
}
