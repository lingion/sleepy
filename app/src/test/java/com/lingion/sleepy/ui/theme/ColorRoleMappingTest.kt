package com.lingion.sleepy.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 提示条等组件用的反色与色调角色必须跟随当前主题, 不能落回 M3 基线紫色。 */
class ColorRoleMappingTest {
    @Test
    fun inverseAndToneRolesFollowEveryPreset() {
        for (preset in ThemePresets.all) for ((scheme, dark) in listOf(preset.light to false, preset.dark to true)) {
            val m3 = wakeToM3Scheme(scheme, dark)
            val label = "${preset.key} dark=$dark"
            assertEquals(label, scheme.onSurface, m3.inverseSurface)
            assertEquals(label, scheme.surface, m3.inverseOnSurface)
            assertEquals(label, scheme.primaryContainer, m3.inversePrimary)
            assertEquals(label, scheme.primary, m3.surfaceTint)
            assertEquals(label, if (dark) scheme.surface else scheme.surfaceContainerHighest, m3.surfaceDim)
            assertEquals(label, if (dark) scheme.surfaceContainerHighest else scheme.surface, m3.surfaceBright)
        }
    }

    @Test
    fun presetRolesThatMustContrastAreNotIdentical() {
        for (preset in ThemePresets.all) for (scheme in listOf(preset.light, preset.dark)) {
            assertNotEquals(preset.key, scheme.primaryContainer, scheme.secondaryContainer)
            assertNotEquals(preset.key, scheme.primary, scheme.onSurfaceVariant)
        }
    }
}
