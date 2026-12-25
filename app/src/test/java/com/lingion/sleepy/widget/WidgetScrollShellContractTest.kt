package com.lingion.sleepy.widget

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四个可滚动家族在半透明时都不能画壳图首屏。 */
class WidgetScrollShellContractTest {
    @Test
    fun `every scrollable family hides the shell when translucent`() {
        listOf("TodayWidget", "TwoDayWidget", "WeekListWidget", "WeekViewWidget").forEach { name ->
            val path = "src/main/java/com/lingion/sleepy/widget/$name.kt"
            val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
            assertTrue(name, source.contains("if (translucent) android.view.View.INVISIBLE"))
        }
    }
}
