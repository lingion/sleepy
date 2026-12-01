package com.lingion.sleepy.ui.component

import com.lingion.sleepy.testutil.readProjectSource
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards settings typography against fixed-pixel sizing that would bypass system fontScale. */
class SettingsTypographyContractTest {
    private val source = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/component/SettingsLayout.kt",
    )

    @Test
    fun glasmio_settings_typography_remains_sp_based_and_density_driven() {
        assertTrue("设置正文必须使用 sp 字号", source.contains("fontSize = 16.sp"))
        assertTrue("设置说明必须使用 sp 字号", source.contains("fontSize = 14.sp"))
        assertTrue("设置布局不得用像素字号绕过系统缩放", !Regex("fontSize\\s*=\\s*[^\\n]*px").containsMatchIn(source))
    }
}
