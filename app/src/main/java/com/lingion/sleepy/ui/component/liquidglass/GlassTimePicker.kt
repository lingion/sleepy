package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.R as MaterialR
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.cancelSettingsRowSwipe
import com.lingion.sleepy.ui.theme.noRippleClickable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Each column owns its selection. Never commit a cached pair from a previous composition. */
@OptIn(ExperimentalMaterial3Api::class)
internal class SleepyTimePickerState(
    val material: TimePickerState,
    val hours: PagerState?,
    val minutes: PagerState?,
) {
    val hour get() = hours?.currentPage ?: material.hour
    val minute get() = minutes?.currentPage ?: material.minute
    private var pendingTaps by mutableIntStateOf(0)
    val canConfirm get() = pendingTaps == 0 &&
        hours?.isScrollInProgress != true && minutes?.isScrollInProgress != true

    fun selectPage(scope: CoroutineScope, pager: PagerState, index: Int) {
        // Count both wheels before dispatch. Completion also runs for taps cancelled before launch.
        pendingTaps++
        scope.launch { pager.animateScrollToPage(index) }.invokeOnCompletion { pendingTaps-- }
    }

    fun confirm(save: (String) -> Unit) {
        // A click can arrive before the disabled button has recomposed.
        if (canConfirm) save(hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0'))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberSleepyTimePickerState(initialHour: Int, initialMinute: Int): SleepyTimePickerState {
    val material = rememberTimePickerState(initialHour, initialMinute, is24Hour = true)
    // The Compose wheels do not depend on Glasmio's Android 12 rendering APIs.
    val wheels = liquidGlassControlsEnabled()
    val hours = if (wheels) rememberPagerState(initialPage = material.hour) { 24 } else null
    val minutes = if (wheels) rememberPagerState(initialPage = material.minute) { 60 } else null
    return remember(material, hours, minutes) { SleepyTimePickerState(material, hours, minutes) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassTimePicker(state: SleepyTimePickerState) {
    if (state.hours == null || state.minutes == null) {
        TimePicker(state = state.material)
        return
    }
    val colors = MaterialTheme.colorScheme
    val rowHeight = with(LocalDensity.current) { 34.dp * fontScale.coerceIn(1f, 1.6f) }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("glass-time-wheels"), contentAlignment = Alignment.Center) {
        val rows = if (maxHeight >= rowHeight * 5) 5 else 3
        val height = minOf(rowHeight, maxHeight / rows)
        Box(Modifier.fillMaxWidth().height(height).background(colors.onSurface.copy(alpha = .07f), RoundedCornerShape(10.dp)))
        val inset = height * (rows / 2)
        Row(Modifier.height(height * rows)) {
            TimeWheel(state, state.hours, stringResource(MaterialR.string.m3c_time_picker_hour), inset, Modifier.weight(1f))
            TimeWheel(state, state.minutes, stringResource(MaterialR.string.m3c_time_picker_minute), inset, Modifier.weight(1f))
        }
        Text(":", Modifier.clearAndSetSemantics {}, color = colors.onSurface)
    }
}

@Composable
private fun TimeWheel(
    state: SleepyTimePickerState,
    pager: PagerState,
    label: String,
    inset: Dp,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale, pager.pageCount) { List(pager.pageCount) { String.format(locale, "%02d", it) } }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pager, haptics) {
        snapshotFlow { pager.settledPage }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
    VerticalPager(
        state = pager,
        modifier = modifier.fillMaxHeight().semantics {
            contentDescription = label
            stateDescription = labels[pager.currentPage]
        },
        contentPadding = PaddingValues(vertical = inset),
        flingBehavior = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(10)),
    ) { index ->
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val offset = pager.getOffsetDistanceInPages(index)
                alpha = (1f - abs(offset) * .4f).coerceIn(.12f, 1f)
                rotationX = offset * -18f
            }.cancelSettingsRowSwipe().noRippleClickable { state.selectPage(scope, pager, index) },
            contentAlignment = Alignment.Center,
        ) {
            Text(labels[index], color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
