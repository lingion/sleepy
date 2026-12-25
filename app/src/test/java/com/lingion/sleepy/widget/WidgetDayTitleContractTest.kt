package com.lingion.sleepy.widget

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/** 小组件列头星期必须走本地化资源, 不能写死某种语言。 */
class WidgetDayTitleContractTest {
    @Test
    fun `renderer has no hardcoded weekday names`() {
        val path = "src/main/java/com/lingion/sleepy/widget/WidgetBitmapRenderers.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        assertFalse(source.contains("\"Mon\""))
    }
}
