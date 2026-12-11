package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.component.materialSliderGhostX
import com.lingion.sleepy.ui.component.sleepyPopupEnter
import com.lingion.sleepy.ui.component.sleepyPopupExit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun liquidGlassControlsEnabled(): Boolean =
    LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null

/** Relative thumb tracking, separate from the shorter visual center travel.
 * UIKit's recorded 335pt slider consumes 10pt once, then changes value by dx / 335.
 * This is a measured threshold, not Android's platform touchSlop.
 */
internal class GlassSliderDragMapping(
    private val downX: Float,
    private val downValue: Float,
    private val controlWidth: Float,
    private val valueSpan: Float,
    private val slop: Float,
    private val rtl: Boolean,
) {
    private var anchorX: Float? = null

    fun valueAt(x: Float): Float {
        val anchor = anchorX ?: run {
            val delta = x - downX
            if (abs(delta) <= slop) return downValue
            (downX + if (delta > 0f) slop else -slop).also { anchorX = it }
        }
        val delta = (x - anchor) / controlWidth.coerceAtLeast(1f) * valueSpan
        return downValue + if (rtl) -delta else delta
    }

    companion object {
        const val START_SLOP_DP = 10f
    }
}

/** The glass appearance has its own rendering; Material retains platform defaults. */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    initialValue: Float? = null,
    ghostEpsilon: Float = 0f,
    ghostTag: String = "slider-ghost",
    trackBrush: Brush? = null,
    // Existing callers may tint the rail; the shared thumb itself is always white.
    thumbColor: Color = MaterialTheme.colorScheme.primary,
) {
    if (!liquidGlassControlsEnabled()) {
        val state = remember(steps, valueRange) {
            androidx.compose.material3.SliderState(value = value, steps = steps, trackRange = valueRange)
        }
        state.value = value
        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(.0001f)
        val baseline = initialValue?.takeIf { it.isFinite() }?.coerceIn(valueRange.start, valueRange.endInclusive)
        val ghost = baseline?.takeIf { abs(it - value) > ghostEpsilon }
            ?.let { 0f..((it - valueRange.start) / span).coerceIn(0f, 1f) }
        Box {
            androidx.compose.material3.Slider(
                state = state, onValueChange = {},
                modifier = modifier
                    .materialSliderGestureOwnership(state, enabled, onValueChange, onValueChangeFinished),
                enabled = enabled,
            )
            MaterialSliderGhost(ghost, steps, range = false, tag = ghostTag)
        }
        return
    }
    GlassSliderBody(
        valueRange.start..value, { onValueChange(it.endInclusive) }, modifier, enabled,
        valueRange, steps, onValueChangeFinished, false,
        initialValue?.let { valueRange.start..it }, ghostEpsilon, ghostTag, trackBrush, thumbColor,
    )
}

@Composable
internal fun GlassRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    initialValue: ClosedFloatingPointRange<Float>? = null,
) {
    if (!liquidGlassControlsEnabled()) {
        val state = remember(steps, valueRange) {
            androidx.compose.material3.RangeSliderState(
                startValue = value.start, endValue = value.endInclusive,
                steps = steps, trackRange = valueRange,
            )
        }
        state.startValue = value.start
        state.endValue = value.endInclusive
        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(.0001f)
        fun fraction(v: Float) = ((v - valueRange.start) / span).coerceIn(0f, 1f)
        val baseline = initialValue?.takeIf { it.start.isFinite() && it.endInclusive.isFinite() }?.let {
            val first = it.start.coerceIn(valueRange.start, valueRange.endInclusive)
            first..it.endInclusive.coerceIn(first, valueRange.endInclusive)
        }
        val ghost = baseline?.takeIf { it.start != state.startValue || it.endInclusive != state.endValue }
            ?.let { fraction(it.start)..fraction(it.endInclusive) }
        Box {
            androidx.compose.material3.RangeSlider(
                state = state, onValueChange = onValueChange,
                modifier = modifier.fillMaxWidth(),
            )
            MaterialSliderGhost(ghost, steps, range = true, tag = "slider-ghost")
        }
        return
    }
    GlassSliderBody(value, onValueChange, modifier, true, valueRange, steps, null,
        true, initialValue, 0f, "slider-ghost", null, MaterialTheme.colorScheme.primary)
}

/** Baseline decoration is separate so it cannot replace Material's track or handles. */
@Composable
private fun BoxScope.MaterialSliderGhost(
    value: ClosedFloatingPointRange<Float>?,
    steps: Int,
    range: Boolean,
    tag: String,
) {
    var retained by remember { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }
    if (value != null) retained = value
    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    AnimatedVisibility(
        visible = value != null, enter = sleepyPopupEnter(), exit = sleepyPopupExit(),
        modifier = Modifier.matchParentSize().testTag(tag),
    ) {
        val ghost = retained
        if (ghost != null) Canvas(Modifier.fillMaxSize().testTag("$tag-canvas")) {
            fun x(frac: Float) = materialSliderGhostX(
                size.width, if (layoutDirection == LayoutDirection.Rtl) 1f - frac else frac,
                steps, 4.dp.toPx(), 16.dp.toPx(),
            )
            val startX = x(ghost.start)
            val endX = x(ghost.endInclusive)
            val trackHeight = 16.dp.toPx()
            if (range && abs(endX - startX) >= 1f) drawRoundRect(
                primary.copy(alpha = .25f), Offset(minOf(startX, endX), (size.height - trackHeight) / 2),
                androidx.compose.ui.geometry.Size(abs(endX - startX), trackHeight), CornerRadius(trackHeight / 2),
            )
            val handleWidth = 4.dp.toPx()
            val handleHeight = 44.dp.toPx()
            for (center in if (range) floatArrayOf(startX, endX) else floatArrayOf(endX)) drawRoundRect(
                primary.copy(alpha = .40f), Offset(center - handleWidth / 2, (size.height - handleHeight) / 2),
                androidx.compose.ui.geometry.Size(handleWidth, handleHeight), CornerRadius(handleWidth / 2),
            )
        }
    }
}

@Composable
private fun GlassSliderBody(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onFinished: (() -> Unit)?,
    range: Boolean,
    initialValue: ClosedFloatingPointRange<Float>?,
    ghostEpsilon: Float,
    ghostTag: String,
    trackBrush: Brush?,
    thumbColor: Color,
) {
    val start = value.start.coerceIn(valueRange.start, valueRange.endInclusive)
    val end = value.endInclusive.coerceIn(start, valueRange.endInclusive)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(.0001f)
    fun fraction(v: Float) = ((v - valueRange.start) / span).coerceIn(0f, 1f)
    val currentValue by rememberUpdatedState(start..end)
    val update by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onFinished)
    val inputTimeNanos by rememberUpdatedState(LocalDockInputTimeNanos.current)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val view = LocalView.current
    val backdrop = rememberLayerBackdrop()
    var active by remember { mutableIntStateOf(-1) }
    var measuredWidthPx by remember { mutableIntStateOf(0) }
    val restingWidth = GlassSliderThumbMetrics.width(range)
    val travelDistanceDp = (measuredWidthPx / density.density - restingWidth).coerceAtLeast(0f) *
        (if (rtl) -1f else 1f)
    // Both thumb sizes share the same silhouette and isotropic lift.
    val pointerEchoTolerance = if (steps > 0) .5f / (steps + 1)
        else if (span > 2f) .5f / span else 0f
    val startDriver = rememberTimedGlassControlMotion(fraction(start), enabled, GlassControlMotionSpec.NativeSlider,
        travelDistanceDp, preserveActivePointer = true, pointerEchoTolerance = pointerEchoTolerance)
    val endDriver = rememberTimedGlassControlMotion(fraction(end), enabled, GlassControlMotionSpec.NativeSlider,
        travelDistanceDp, preserveActivePointer = true, pointerEchoTolerance = pointerEchoTolerance)
    val startMotion = startDriver.motion
    val endMotion = endDriver.motion
    val startRevision = startDriver.requestRevision
    val endRevision = endDriver.requestRevision
    val externalStartChange = abs(fraction(start) - startDriver.requestedPosition) > pointerEchoTolerance
    val externalEndChange = abs(fraction(end) - endDriver.requestedPosition) > pointerEchoTolerance
    SideEffect {
        // Each driver's echo has already been handled by synchronize. Only a
        // real controlled update, including one to the other range handle,
        // may invalidate an active pointer epoch.
        if ((externalStartChange || externalEndChange) && startRevision == startDriver.requestRevision &&
            endRevision == endDriver.requestRevision) {
            val receivedNanos = inputTimeNanos()
            startDriver.cancelPointerInput(receivedNanos)
            endDriver.cancelPointerInput(receivedNanos)
        }
    }
    val inset = with(density) { (restingWidth / 2).dp.toPx() }
    val baseline = initialValue?.takeIf { it.start.isFinite() && it.endInclusive.isFinite() }?.let {
        val first = if (range) it.start.coerceIn(valueRange.start, valueRange.endInclusive) else valueRange.start
        first..it.endInclusive.coerceIn(first, valueRange.endInclusive)
    }
    val ghost = baseline?.takeIf { abs(it.start - start) > ghostEpsilon || abs(it.endInclusive - end) > ghostEpsilon }

    fun snap(v: Float): Float {
        val f = fraction(v)
        return valueRange.start + (if (steps > 0) (f * (steps + 1)).roundToInt().toFloat() / (steps + 1) else f) * span
    }
    fun change(index: Int, v: Float): Boolean {
        val now = currentValue
        val next = snap(v)
        val changed = if (index == 0) next.coerceAtMost(now.endInclusive)..now.endInclusive
            else now.start..next.coerceAtLeast(if (range) now.start else valueRange.start)
        if (changed == now) return false
        update(changed)
        return true
    }
    Layout(
        modifier = modifier.fillMaxWidth().height(GlassSliderThumbMetrics.TOUCH_HEIGHT.dp).alpha(if (enabled) 1f else .38f)
            .onSizeChanged { measuredWidthPx = it.width }
            .glassGestureOwnership(enabled)
            .pointerInput(enabled, rtl, valueRange, steps, range) {
                if (!enabled) return@pointerInput
                val pointerPixelsPerDp = this.density
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val downReceipt = inputTimeNanos()
                    fun at(x: Float): Float {
                        val physical = ((x - inset) / (size.width - 2 * inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        return valueRange.start + (if (rtl) 1f - physical else physical) * span
                    }
                    val downValue = at(down.position.x)
                    fun requestedValues(): ClosedFloatingPointRange<Float> {
                        val controlled = currentValue
                        fun requested(driver: TimedGlassControlMotion, value: Float) =
                            if (driver.requestedPosition == fraction(value)) value
                            else valueRange.start + driver.requestedPosition * span
                        return requested(startDriver, controlled.start)..requested(endDriver, controlled.endInclusive)
                    }
                    val now = requestedValues()
                    var selectedIndex = if (range && (
                        abs(downValue - now.start) < abs(downValue - now.endInclusive) ||
                            // Coincident thumbs have equal distance on either side.
                            // A rail tap must reopen the range toward that side.
                            (now.start == now.endInclusive && downValue < now.start)
                        )) 0 else 1
                    var driver = if (selectedIndex == 0) startDriver else endDriver
                    var epoch = driver.begin(pressed = true, dragging = true,
                        receivedNanos = downReceipt, sampleUptimeMillis = down.uptimeMillis)
                        ?: return@awaitEachGesture
                    active = selectedIndex
                    down.consume()
                    var lastTick = (fraction(if (selectedIndex == 0) now.start else now.endInclusive) * (if (steps > 0) steps + 1 else 40)).roundToInt()
                    // Track taps retain their absolute mapping; thumb drags start from the
                    // actual value, consume the measured slop once, then use full width.
                    val selectedValue = if (selectedIndex == 0) now.start else now.endInclusive
                    val onThumb = abs(downValue - selectedValue) / span * size.width <= 24.dp.toPx()
                    val dragMapping = if (onThumb) GlassSliderDragMapping(
                        downX = down.position.x,
                        downValue = selectedValue,
                        controlWidth = size.width.toFloat(),
                        valueSpan = span,
                        slop = GlassSliderDragMapping.START_SLOP_DP.dp.toPx(),
                        rtl = rtl,
                    ) else null
                    fun publish(target: Float, receivedNanos: Long, sampleUptimeMillis: Long) {
                        val requested = requestedValues()
                        val next = snap(target)
                        val changed = if (selectedIndex == 0) next.coerceAtMost(requested.endInclusive)..requested.endInclusive
                            else requested.start..next.coerceAtLeast(if (range) requested.start else valueRange.start)
                        val selected = if (selectedIndex == 0) changed.start else changed.endInclusive
                        val businessFraction = fraction(selected)
                        // The raw relative value retains excess after the same
                        // one-time slop. Only a single-thumb drag may pull its
                        // lens past the clamped business endpoint; track taps
                        // and RangeSlider keep their existing value geometry.
                        val visualFraction = if (!range && dragMapping != null) nativeSliderVisualPosition(
                            rawFraction = (target - valueRange.start) / span,
                            businessFraction = businessFraction,
                            controlWidthDp = size.width / pointerPixelsPerDp,
                            thumbTravelDp = (size.width - 2 * inset) / pointerPixelsPerDp,
                        ) else businessFraction
                        if (driver.moveContinuously(epoch, businessFraction, receivedNanos, sampleUptimeMillis,
                                visualTarget = visualFraction) &&
                            changed != requested) update(changed)
                    }
                    var released = false
                    var cancelReceipt: Long? = null
                    var cancelSample: Long? = null
                    try {
                        LiquidGlassHaptics.selectionClick(view)
                        publish(if (onThumb) selectedValue else downValue, downReceipt, down.uptimeMillis)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val receivedNanos = inputTimeNanos()
                            val pointer = event.changes.firstOrNull { it.id == down.id }
                            cancelReceipt = receivedNanos
                            cancelSample = pointer?.uptimeMillis
                            if (pointer == null || !driver.isCurrent(epoch)) break
                            // Compose represents platform cancellation as an
                            // already-consumed synthetic up. It must not commit.
                            if (pointer.isConsumed) break
                            if (!pointer.pressed) {
                                pointer.consume()
                                released = driver.release(epoch, driver.requestedPosition, activate = true,
                                    receivedNanos = receivedNanos, sampleUptimeMillis = pointer.uptimeMillis)
                                break
                            }
                            val target = dragMapping?.valueAt(pointer.position.x) ?: at(pointer.position.x)
                            if (range && now.start == now.endInclusive && target != now.start) {
                                val nextIndex = if (target < now.start) 0 else 1
                                if (nextIndex != selectedIndex) {
                                    driver.cancel(epoch, receivedNanos, pointer.uptimeMillis)
                                    selectedIndex = nextIndex
                                    driver = if (selectedIndex == 0) startDriver else endDriver
                                    epoch = driver.begin(pressed = true, dragging = true,
                                        receivedNanos = receivedNanos, sampleUptimeMillis = pointer.uptimeMillis) ?: break
                                    active = selectedIndex
                                }
                            }
                            publish(target, receivedNanos, pointer.uptimeMillis)
                            val tick = (fraction(snap(target)) * (if (steps > 0) steps + 1 else 40)).roundToInt()
                            if (tick != lastTick) { LiquidGlassHaptics.selectionClick(view); lastTick = tick }
                            pointer.consume()
                            // A pointerInput restart has no delivered cancel sample.
                            cancelReceipt = null
                            cancelSample = null
                        }
                    } finally {
                        if (!released) {
                            driver.cancel(epoch, cancelReceipt ?: inputTimeNanos(), cancelSample)
                        }
                        active = -1
                        if (released) finish?.invoke()
                    }
                }
            },
        content = {
            // This sibling records only ordinary pixels; neither thumb is inside its source.
            AppSliderTrack(
                startFraction = { if (range) startMotion.position.value else 0f },
                endFraction = { endMotion.position.value },
                tickCount = if (range || steps > 0) steps + 2 else 11,
                modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
                inset = (restingWidth / 2f).dp, range = range, activeColor = thumbColor, trackBrush = trackBrush,
                ghost = ghost?.let { fraction(it.start)..fraction(it.endInclusive) }, ghostTag = ghostTag,
            )
            for (index in (if (range) 0 else 1)..1) {
                val current = if (index == 0) start else end
                val accessibleRange = if (index == 0) valueRange.start..end else (if (range) start else valueRange.start)..valueRange.endInclusive
                val accessibleSteps = if (steps > 0) {
                    // TalkBack divides this local range, so retain the full-domain step size.
                    (((accessibleRange.endInclusive - accessibleRange.start) / span * (steps + 1)).roundToInt() - 1)
                        .coerceAtLeast(0)
                } else 0
                GlassSliderThumb(
                    trackBackdrop = backdrop,
                    pressedOverride = active == index,
                    range = range,
                    enabled = enabled,
                    motionOverride = if (index == 0) startMotion else endMotion,
                    modifier = Modifier.testTag(if (index == 0) "glass-slider-start" else "glass-slider-end")
                        .semantics {
                            if (!enabled) disabled()
                            progressBarRangeInfo = ProgressBarRangeInfo(current, accessibleRange, accessibleSteps)
                            setProgress { target ->
                                if (!enabled || !target.isFinite()) false
                                else change(index, target).also { changed -> if (changed) finish?.invoke() }
                            }
                        }
                        .onKeyEvent {
                            if (!enabled || it.type != KeyEventType.KeyDown) false else {
                                val direction = when (it.key) {
                                    Key.DirectionRight -> if (rtl) -1 else 1
                                    Key.DirectionLeft -> if (rtl) 1 else -1
                                    Key.DirectionUp -> 1
                                    Key.DirectionDown -> -1
                                    else -> 0
                                }
                                if (direction == 0) false else {
                                    change(index, current + direction * span / (if (steps > 0) steps + 1 else 100)); finish?.invoke(); true
                                }
                            }
                        }.focusable(enabled),
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val track = measurables[0].measure(Constraints.fixed(width, height))
        val thumbs = measurables.drop(1).map { it.measure(Constraints()) }
        layout(width, height) {
            track.place(0, 0)
            thumbs.forEachIndexed { i, thumb ->
                val index = if (range) i else 1
                val f = (if (index == 0) startMotion else endMotion).position.value
                val x = inset + (width - 2 * inset) * (if (rtl) 1f - f else f)
                thumb.placeWithLayer((x - thumb.width / 2f).roundToInt(), (height - thumb.height) / 2)
            }
        }
    }
}
