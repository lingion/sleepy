package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 滑块手指位置、业务取值与绘制位置之间的换算。 */
class GlassSliderDragMappingTest {
    private fun mapping(
        downX: Float = 104f, downValue: Float = .25f, width: Float = 335f, span: Float = 1f,
        slop: Float = 10f, rtl: Boolean = false,
    ) = GlassSliderDragMapping(downX, downValue, width, span, slop, rtl)
    private fun visual(raw: Float, business: Float = raw.coerceIn(0f, 1f)) =
        nativeSliderVisualPosition(raw, business, controlWidthDp = 335f, thumbTravelDp = 298f)

    @Test fun activationConsumesSlopOnceAndKeepsTheAnchorWhenDirectionChanges() {
        val drag = mapping()
        assertEquals(.25f, drag.valueAt(95f), 0f)
        assertEquals(.25f, drag.valueAt(113f), 0f)
        assertEquals(.25f + 20f / 335f, drag.valueAt(134f), .0000001f)
        assertEquals(.25f, drag.valueAt(114f), .0000001f)
        assertEquals(.25f - 10f / 335f, drag.valueAt(104f), .0000001f)
        assertEquals(.25f - 30f / 335f, drag.valueAt(84f), .0000001f)
        assertEquals("a range other than 0..1 scales by its own span", 5f + 1f / 280f * 9f,
            mapping(downX = 100f, downValue = 5f, width = 280f, span = 9f).valueAt(111f), .00001f)
    }

    @Test fun rightToLeftAndDensityScalingKeepTheSameMapping() {
        val rtl = mapping(downX = 288f, rtl = true)
        val dense = mapping(downX = 208f, width = 670f, slop = 20f)
        assertEquals("still inside the slop", .25f, rtl.valueAt(278f), 0f)
        assertEquals("still inside the slop", .25f, dense.valueAt(228f), 0f)
        assertEquals(.7694029808f, rtl.valueAt(104f), .0000001f)
        assertEquals(.7694029808f, dense.valueAt(576f), .0000001f)
    }

    @Test fun endpointPullIsBoundedAndNeverShiftsOrdinaryValues() {
        assertEquals("snapped value", .25f, visual(.23f, business = .25f), 0f)
        assertEquals(0f, visual(0f), 0f)
        assertEquals(1f, visual(1f), 0f)
        assertTrue(visual(1.1f) > 1f && visual(-.1f) < 0f)
        assertTrue((visual(Float.MAX_VALUE) - 1f) * 298f <= 13.621f)
        assertTrue(visual(-Float.MAX_VALUE) * 298f >= -13.621f)
        assertEquals("invalid input adds no pull", .8f, nativeSliderVisualPosition(Float.NaN, .8f, 335f, 298f), 0f)
        assertEquals("invalid geometry adds no pull", 1f, nativeSliderVisualPosition(1.1f, 1f, 0f, 0f), 0f)
    }

    @Test fun denseBusinessStopsAreSubsampledWithoutDroppingEitherEndpoint() {
        val ticks = sliderTickFractions(10_001, width = 240f, minimumSpacing = 12f)
        assertEquals(21, ticks.size)
        assertEquals(0f, ticks.first(), 0f)
        assertEquals(1f, ticks.last(), 0f)
        assertTrue(ticks.zipWithNext().all { (a, b) -> b > a })
        // The visual sampler cannot change the caller's 10,001 selectable values.
        assertTrue(ticks.all { kotlin.math.abs(it * 10_000 - kotlin.math.round(it * 10_000)) < .001f })
    }

    @Test fun ovalCenterAndGhostFollowTheSameMirroredPath() {
        val singleInset = GlassSliderThumbMetrics.width(false) / 2f
        val rangeInset = GlassSliderThumbMetrics.width(true) / 2f
        assertEquals(18.5f, sliderVisualX(280f, 0f, singleInset, false), 0f)
        assertEquals(261.5f, sliderVisualX(280f, 1f, singleInset, false), 0f)
        assertEquals(sliderVisualX(280f, .25f, singleInset, false), sliderVisualX(280f, .75f, singleInset, true), 0f)
        assertEquals(13.875f, sliderVisualX(280f, -1f, rangeInset, false), 0f)
        assertEquals(266.125f, sliderVisualX(280f, 2f, rangeInset, false), 0f)
    }
}
