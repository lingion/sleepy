package com.lingion.sleepy.widget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGalleryContractTest {
    @Test
    fun `gallery groups partition ALL_WIDGET_VARIANTS into 5 primary families`() {
        val groups = WidgetGalleryData.buildGroups()
        assertEquals("画廊必须分为 5 个主组件家族", 5, groups.size)
        assertEquals(
            "5 个主家族按注册表首现顺序排列",
            listOf("WeekGrid", "Today", "WeekList", "WeekView", "TwoDay"),
            groups.map { it.key }
        )
        val allVariants = groups.flatMap { it.allVariants }
        assertEquals(
            "全 15 个变体完整保留在 5 组中, 无遗漏",
            ALL_WIDGET_VARIANTS.size,
            allVariants.size
        )
        assertEquals(
            "变体集合与 ALL_WIDGET_VARIANTS 完全一致",
            ALL_WIDGET_VARIANTS.toSet(),
            allVariants.toSet()
        )
        allVariants.forEach { variant ->
            assertTrue(variant.displayNameRes != 0)
            assertTrue(variant.previewImageRes != 0)
        }
    }

    @Test
    fun `each primary variant is the largest size variant in its group`() {
        val groups = WidgetGalleryData.buildGroups()
        groups.forEach { group ->
            val primary = group.primaryVariant
            val maxArea = group.allVariants.maxOf { it.widthDp.toLong() * it.heightDp }
            assertEquals(
                "家族 ${group.key} 的主变体必须是组内面积最大档位",
                maxArea,
                primary.widthDp.toLong() * primary.heightDp
            )
            assertEquals(
                "当前 5 族最大档位均为 4×4 (300×250)",
                300L * 250L,
                primary.widthDp.toLong() * primary.heightDp
            )
            assertEquals(
                "remainingVariants 必须恰好排除主变体",
                group.allVariants.filter { it != primary },
                group.remainingVariants
            )
            assertTrue("主变体必须在 allVariants 中", group.allVariants.contains(primary))
        }
    }
}
