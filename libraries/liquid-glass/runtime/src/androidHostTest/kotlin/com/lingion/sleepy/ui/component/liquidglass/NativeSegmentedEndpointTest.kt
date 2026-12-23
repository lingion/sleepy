package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeSegmentedEndpointTest {
    @Test fun physicalOverdriveIsSymmetricAndIndependentOfSeatPitchAndItsSign() {
        for (pitch in listOf(111.75f, 80f, -80f, 160f, -160f)) {
            val magnitude = kotlin.math.abs(pitch)
            assertEquals("last seat, pitch $pitch", 9.085020f,
                (nativeSegmentedDragPosition(2f + 68f / magnitude, 3, pitch) - 2f) * magnitude, .001f)
            assertEquals("first seat, pitch $pitch", -9.085020f,
                nativeSegmentedDragPosition(-68f / magnitude, 3, pitch) * magnitude, .001f)
        }
    }

    @Test fun inRangeSingleSeatAndUnmeasuredPitchStayBounded() {
        for (position in listOf(0f, .25f, 1f, 1.75f, 2f)) {
            assertEquals(position, nativeSegmentedDragPosition(position, 3, 111.75f), 0f)
        }
        assertEquals(0f, nativeSegmentedDragPosition(4f, 1, 111.75f), 0f)
        assertEquals(2f, nativeSegmentedDragPosition(4f, 3, 0f), 0f)
    }
}
