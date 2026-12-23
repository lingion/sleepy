package com.lingion.sleepy.ui.component

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.lingion.sleepy.ui.component.liquidglass.ActiveFrame
import com.lingion.sleepy.ui.component.liquidglass.runActiveFrameLoop
import com.lingion.sleepy.ui.component.liquidglass.runTimestampedActiveFrameLoop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test

/** 帧循环只在活跃时请求帧; 唤醒后的第一帧不带闲置期间的时长。 */
class ActiveFrameLoopTest {
    private val clock = BroadcastFrameClock()
    private val active = mutableStateOf(true)

    private fun wake() {
        active.value = true
        Snapshot.sendApplyNotifications()
    }

    private fun running(loop: suspend () -> Unit, check: () -> Unit) {
        val job = CoroutineScope(Dispatchers.Unconfined + clock).launch { loop() }
        try {
            check()
        } finally {
            job.cancel()
        }
        assertFalse("取消后不再请求帧", clock.hasAwaiters)
    }

    @Test fun timestampedFramesKeepAbsoluteTimeAndResetThePreviousFrameOnWake() {
        val frames = mutableListOf<ActiveFrame>()
        running({
            runTimestampedActiveFrameLoop({ active.value }) {
                frames += it
                if (frames.size == 2) active.value = false
            }
        }) {
            clock.sendFrame(1_000_000_000L)
            clock.sendFrame(1_500_000_000L)
            assertFalse(clock.hasAwaiters)
            wake()
            clock.sendFrame(90_000_000_000L)
            assertEquals(
                listOf(ActiveFrame(1_000_000_000L, null), ActiveFrame(1_500_000_000L, 1_000_000_000L), ActiveFrame(90_000_000_000L, null)),
                frames,
            )
        }
    }

    @Test fun deltaIsClampedAndRestartsAtZeroAfterIdle() {
        val deltas = mutableListOf<Double>()
        running({
            runActiveFrameLoop({ active.value }) {
                deltas += it
                if (deltas.size == 3) active.value = false
            }
        }) {
            clock.sendFrame(1_000_000_000L)
            clock.sendFrame(1_020_000_000L)
            clock.sendFrame(3_000_000_000L)
            assertFalse("闲置时停止请求帧", clock.hasAwaiters)
            wake()
            assertTrue(clock.hasAwaiters)
            clock.sendFrame(90_000_000_000L)
            assertEquals(listOf(0.0, 0.02, 0.05, 0.0), deltas)
        }
    }
}
