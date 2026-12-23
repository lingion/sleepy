package com.lingion.sleepy.widget

import android.appwidget.AppWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ALL_WIDGET_VARIANTS 是唯一注册表：刷新、固定到桌面与画廊都必须覆盖其中每一项。 */
class WidgetRegistryTest {
    private val receivers = ALL_WIDGET_VARIANTS.map { it.receiverClass }

    @Test
    fun `every registered widget is refreshed and renders its own size variant`() {
        assertEquals("接收器不得重复", receivers.size, receivers.toSet().size)
        assertEquals(receivers.map { it.name }.sorted(), WidgetUpdater.remoteViewsReceiverClasses.map { it.name }.sorted())

        val hints = listOf(
            TodayWidgetReceiver() to TodaySmallWidgetReceiver(),
            TwoDayWidgetReceiver() to TwoDaySmallWidgetReceiver(),
            WeekListWidgetReceiver() to WeekListSmallWidgetReceiver(),
            WeekViewWidgetReceiver() to WeekViewSmallWidgetReceiver(),
            WeekGridWidgetProvider() to WeekGridSmallWidgetProvider()
        )
        fun hint(widget: AppWidgetProvider) = when (widget) {
            is TodayWidgetReceiver -> widget.variantHint
            is TwoDayWidgetReceiver -> widget.variantHint
            is WeekListWidgetReceiver -> widget.variantHint
            is WeekViewWidgetReceiver -> widget.variantHint
            else -> (widget as WeekGridWidgetProvider).variantHint
        }
        hints.forEach { (regular, small) ->
            assertEquals(regular.javaClass.simpleName, WidgetVariant.REGULAR, hint(regular))
            assertEquals(small.javaClass.simpleName, WidgetVariant.SMALL, hint(small))
        }
    }

    @Test
    fun `pin requests resolve every variant plus legacy short keys`() {
        receivers.forEach { assertEquals(it, PinWidgetRouting.resolveClass(it.simpleName.lowercase())) }
        mapOf(
            "weekgrid" to WeekGridWidgetProvider::class.java,
            "today" to TodayWidgetReceiver::class.java,
            "twoday" to TwoDayWidgetReceiver::class.java,
            "weeklist" to WeekListWidgetReceiver::class.java,
            "weekgridvertical" to WeekGridVerticalWidgetProvider::class.java,
            "weekgridhorizontal" to WeekGridHorizontalWidgetProvider::class.java,
            "  TODAY " to TodayWidgetReceiver::class.java,
            "garbage" to WeekGridWidgetProvider::class.java,
            null to WeekGridWidgetProvider::class.java
        ).forEach { (key, want) -> assertEquals("key=$key", want, PinWidgetRouting.resolveClass(key)) }
    }

    @Test
    fun `gallery groups every variant into five families led by the largest size`() {
        val groups = WidgetGalleryData.buildGroups()
        assertEquals(listOf("WeekGrid", "Today", "WeekList", "WeekView", "TwoDay"), groups.map { it.key })
        assertEquals(ALL_WIDGET_VARIANTS.size, groups.sumOf { it.allVariants.size })
        assertEquals(ALL_WIDGET_VARIANTS.toSet(), groups.flatMap { it.allVariants }.toSet())
        groups.forEach { group ->
            assertEquals(group.key, 300 to 250, group.primaryVariant.widthDp to group.primaryVariant.heightDp)
            assertEquals(group.allVariants - group.primaryVariant, group.remainingVariants)
        }
        assertTrue(ALL_WIDGET_VARIANTS.all { it.displayNameRes != 0 })
    }
}
