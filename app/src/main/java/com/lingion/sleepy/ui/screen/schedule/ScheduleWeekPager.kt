package com.lingion.sleepy.ui.screen.schedule

import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.lingion.sleepy.ui.component.CourseFloatState
import kotlinx.coroutines.launch

private val weekPageAnimation = tween<Float>(durationMillis = 300)

@Composable
internal fun ScheduleWeekSelectionEffect(
    pager: PagerState,
    selectedWeek: Int,
    draggingCourse: Boolean,
    onWeekSettled: (Int) -> Unit,
) {
    val dragging by rememberUpdatedState(draggingCourse)
    val onSettled by rememberUpdatedState(onWeekSettled)
    val targetPage = (selectedWeek - 1).coerceIn(0, pager.pageCount - 1)
    LaunchedEffect(pager, targetPage) {
        if (pager.currentPage != targetPage || pager.currentPageOffsetFraction != 0f) {
            // A touch can cancel the animation. Keep observing its eventual resting page.
            launch { pager.animateScrollToPage(targetPage, animationSpec = weekPageAnimation) }.join()
        }
        snapshotFlow {
            if (pager.isScrollInProgress || dragging) null else pager.settledPage
        }.collect { page ->
            if (page != null && page != targetPage) onSettled(page + 1)
        }
    }
}

@Composable
internal fun ScheduleFloatWeekEffect(pager: PagerState, selectedWeek: Int, card: CourseFloatState) {
    val settledWeek = if (pager.isScrollInProgress) null else pager.settledPage + 1
    LaunchedEffect(card, selectedWeek, card.dragging, card.chipPending, settledWeek) {
        if (card.dragging) return@LaunchedEffect
        if (card.chipPending) {
            // An edge drop already belongs to its destination while the selected week can still lag.
            if (settledWeek != selectedWeek) return@LaunchedEffect
            card.chipPending = false
        }
        if (card.active && card.week != selectedWeek) card.dismiss()
    }
}

@Composable
internal fun ScheduleWeekPager(
    state: PagerState,
    draggingCourse: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable PagerScope.(Int) -> Unit,
) {
    HorizontalPager(
        state = state,
        overscrollEffect = null,
        // Extra pages are needed for edge dragging, not before showing the selected week.
        // Ordinary swipes use the pager's directional prefetch and visible-page layout.
        beyondViewportPageCount = if (draggingCourse) 1 else 0,
        modifier = modifier,
        pageContent = content,
    )
}
