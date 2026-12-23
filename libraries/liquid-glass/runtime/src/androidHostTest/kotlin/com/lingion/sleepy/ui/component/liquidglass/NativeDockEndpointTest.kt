package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeDockEndpointTest {
    private val nativePitch = 236.75f / 3f

    @Test fun fourTabOverdriveStopsAtFourPhysicalDpInBothDirectionsAndLayouts() {
        for (pitch in listOf(nativePitch, 60f, -60f, 120f, -120f)) {
            val magnitude = kotlin.math.abs(pitch)
            assertEquals("last seat, pitch $pitch", 4f,
                (nativeDockDragPosition(3f + 56.125f / magnitude, 4, pitch) - 3f) * magnitude, .001f)
            assertEquals("first seat, pitch $pitch", -4f,
                nativeDockDragPosition(-56.125f / magnitude, 4, pitch) * magnitude, .001f)
        }
    }

    @Test fun otherTabCountsKeepTheirLogicalRubberBand() {
        assertEquals(2.154f, nativeDockDragPosition(2.5f, 3, nativePitch), .000001f)
        assertEquals(-.154f, nativeDockDragPosition(-.5f, 3, nativePitch), .000001f)
        assertEquals(1.154f, nativeDockDragPosition(1.5f, 2, nativePitch), .000001f)
    }

    @Test fun inRangeSingleSeatAndUnmeasuredPitchStayBounded() {
        for (position in listOf(0f, .25f, 1.5f, 3f)) {
            assertEquals(position, nativeDockDragPosition(position, 4, nativePitch), 0f)
        }
        assertEquals(0f, nativeDockDragPosition(-1f, 1, nativePitch), 0f)
        assertEquals(0f, nativeDockDragPosition(2f, 0, nativePitch), 0f)
        assertEquals(3f, nativeDockDragPosition(4f, 4, 0f), 0f)
    }
}
