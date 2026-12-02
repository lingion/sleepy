package com.lingion.sleepy.ui.component

import com.lingion.sleepy.testutil.readProjectSource
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards settings typography against overrides that would bypass Glasmio Dynamic Type. */
class SettingsTypographyContractTest {
    private val source = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/component/SettingsLayout.kt",
    )

    @Test
    fun glasmio_settings_typography_remains_sp_based_and_density_driven() {
        assertTrue("设置正文必须使用 Glasmio Body 语义 token", source.contains("LocalGlasmioTextStyles.current.body"))
        assertTrue("设置说明必须使用 Glasmio Subheadline 语义 token", source.contains("LocalGlasmioTextStyles.current.subheadline"))
        assertTrue("设置 footer 必须使用 Glasmio Footnote 语义 token", source.contains("LocalGlasmioTextStyles.current.footnote"))
        assertTrue("设置正文不得覆盖 Glasmio 的字号", !source.contains("fontSize = 16.sp"))
        assertTrue("设置说明不得覆盖 Glasmio 的字号", !source.contains("fontSize = 14.sp"))
        assertTrue("设置 footer 不得覆盖 Glasmio 的字号", !source.contains("fontSize = 13.sp"))
        assertTrue("设置布局不得用像素字号绕过系统缩放", !Regex("fontSize\\s*=\\s*[^\\n]*px").containsMatchIn(source))
    }
}
