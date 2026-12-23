package com.lingion.sleepy.ui.component

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavIconDriverTest {
    /** 动画途中再次点击同一项, 图标曾经跳回起点重播。 */
    @Test fun retriggerDuringPulseContinuesTheCurrentPhaseAndSettles() {
        val clock = BroadcastFrameClock()
        val job = Job()
        val scope = CoroutineScope(Dispatchers.Unconfined + clock + job)
        val driver = NavIconDriver(NavIconMotionKey.PageFlip)
        var frame = 0L
        fun advance(ms: Int) = repeat(ms / 16) { clock.sendFrame(frame++ * 16_000_000) }

        scope.launch { driver.activate() }
        advance(96)
        val before = driver.pulsePhase()
        assertTrue("$before", before in .1f..0.95f)
        scope.launch { driver.activate() }
        advance(16)
        assertTrue(driver.pulsePhase() < before)
        advance(320)
        assertEquals(0f, driver.pulsePhase(), .001f)
        job.cancel()
    }
}
