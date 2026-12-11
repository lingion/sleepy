package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.SliderState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress

/** Own touch input before Material's slop detector; retain its rendering and semantics.
 * SliderState performs discrete snapping; Material's default 4dp handle defines input travel.
 */
@Composable
internal fun Modifier.materialSliderGestureOwnership(
    state: SliderState,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onFinished: (() -> Unit)?,
): Modifier {
    val update by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onFinished)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    return semantics {
        setProgress { progress ->
            if (!enabled) return@setProgress false
            state.value = progress.coerceIn(state.trackRange.start, state.trackRange.endInclusive)
            update(state.value)
            finish?.invoke()
            true
        }
    }.glassGestureOwnership(enabled).pointerInput(state, enabled, rtl) {
        if (!enabled) return@pointerInput
        // Same tick cadence as the liquid path: press plus each snapped-step crossing.
        fun tickOf(value: Float): Int {
            val span = (state.trackRange.endInclusive - state.trackRange.start).coerceAtLeast(.0001f)
            val fraction = ((value - state.trackRange.start) / span).coerceIn(0f, 1f)
            return (fraction * (if (state.steps > 0) state.steps + 1 else 40))
                .let { kotlin.math.round(it) }.toInt()
        }
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            down.consume()
            LiquidGlassHaptics.selectionClick(view)
            var lastTick = tickOf(state.value)
            // Relative motion leaves the value unchanged for purely vertical detours.
            var pointerId = down.id
            var moved = false
            var movedHorizontally = false
            // Material snaps SliderState on every assignment. Keep the pointer's
            // unsnapped position separately from the parent's controlled echo.
            var dragValue = state.value
            val inset = 2.dp.toPx()
            val trackWidth = (size.width - 2 * inset).coerceAtLeast(1f)
            val range = state.trackRange.endInclusive - state.trackRange.start
            val downValue = state.trackRange.start +
                (if (rtl) 1f - (down.position.x - inset) / trackWidth
                else (down.position.x - inset) / trackWidth).coerceIn(0f, 1f) * range
            val mapping = if (kotlin.math.abs(downValue - state.value) / range * trackWidth <= 24.dp.toPx()) {
                GlassSliderDragMapping(down.position.x, state.value, size.width.toFloat(), range, 0f, rtl)
            } else null
            if (mapping == null) dragValue = downValue
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pointer = event.changes.firstOrNull { it.id == pointerId } ?: break
                // Material consumes ordinary position updates; cancellation is a consumed up.
                if (pointer.isConsumed && !pointer.pressed) break
                if (!pointer.pressed) {
                    val next = event.changes.firstOrNull { it.pressed }
                    event.changes.forEach { it.consume() }
                    if (next == null) {
                        if (!moved && !movedHorizontally && mapping == null) {
                            state.value = downValue
                            update(state.value)
                        }
                        finish?.invoke()
                        break
                    }
                    pointerId = next.id
                    continue
                }
                if ((pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                if (pointer.position.x != pointer.previousPosition.x) {
                    movedHorizontally = true
                    dragValue = (dragValue + (if (rtl) -1f else 1f) *
                        (pointer.position.x - pointer.previousPosition.x) / trackWidth * range)
                        .coerceIn(state.trackRange.start, state.trackRange.endInclusive)
                    // Publish Material's snapped state while retaining the raw
                    // position for the next event, including sub-step movements.
                    state.value = dragValue
                    update(state.value)
                    val tick = tickOf(state.value)
                    if (tick != lastTick) { LiquidGlassHaptics.selectionClick(view); lastTick = tick }
                }
                event.changes.forEach { it.consume() }
            }
        }
    }
}

/** Consume after child controls, before ancestor scrollables, until every finger is up.
 * No shared lock survives cancellation, disabling, or removal from composition.
 */
internal fun Modifier.glassGestureOwnership(enabled: Boolean = true): Modifier =
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            do {
                val event = currentEvent
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
                awaitPointerEvent(PointerEventPass.Main)
            } while (true)
        }
    }
