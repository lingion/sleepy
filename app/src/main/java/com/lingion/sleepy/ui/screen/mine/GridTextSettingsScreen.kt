package com.lingion.sleepy.ui.screen.mine

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.component.CourseOverlayCard
import com.lingion.sleepy.ui.component.GridHeaderSpec
import com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding
import com.lingion.sleepy.ui.component.SettingsFooter
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsRowDivider
import com.lingion.sleepy.ui.component.SettingsSection
import com.lingion.sleepy.ui.component.SleepySubpageScaffold
import com.lingion.sleepy.ui.component.rememberGridPreviewMetrics
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton
import com.lingion.sleepy.ui.component.liquidglass.liquidGlassControlsEnabled
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.GridCardTextSpec
import com.lingion.sleepy.util.GridTextSpec
import kotlin.math.roundToInt

/** 预览固定在顶部时, 除两节课卡片以外至少要有的高度: 预览边距加上能操作的滑杆区域。 */
private val MIN_SLIDER_AREA = 300.dp
private const val SCALE_STEP = 0.05f
private const val POSITION_STEP = 0.05f

/** 一段文字四条滑杆的现值。行数也用小数保存, 玻璃滑杆拖动途中不能被取整打断。 */
private class GridTextDraft(spec: GridTextSpec) {
    var scale by mutableFloatStateOf(spec.scale)
    var lines by mutableFloatStateOf(spec.maxLines.toFloat())
    var x by mutableFloatStateOf(spec.x)
    var y by mutableFloatStateOf(spec.y)

    fun set(spec: GridTextSpec) {
        scale = spec.scale
        lines = spec.maxLines.toFloat()
        x = spec.x
        y = spec.y
    }

    fun toSpec() = GridTextSpec(scale = scale, maxLines = lines.roundToInt(), x = x, y = y)
}

/** 网格课程卡片里课程名与副信息的字号、行数和位置。顶部预览固定不动, 拖动时即时变化。 */
@Composable
fun GridTextSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 滑杆残影标在进页时的值上, 之后不再改动
    val baseline = remember { AppPrefs.getGridCardText(context) }
    val name = remember { GridTextDraft(baseline.name) }
    val sub = remember { GridTextDraft(baseline.sub) }
    val subInfo = remember { AppPrefs.getGridSubInfo(context) }
    val commit = { AppPrefs.setGridCardText(context, GridCardTextSpec(name.toSpec(), sub.toSpec())) }

    val metrics = rememberGridPreviewMetrics()
    val cardWidth = remember(metrics) { metrics.courseCardWidth(metrics.header(GridHeaderSpec.fromPrefs(context)).size.width) }
    val cardHeights = listOf(metrics.courseCardHeight(1), metrics.courseCardHeight(2))
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        GridTextPreview(
            spec = GridCardTextSpec(name.toSpec(), sub.toSpec()),
            scale = metrics.scale,
            cornerRatio = metrics.cornerRatio,
            cardWidth = cardWidth,
            cardHeights = cardHeights,
            modifier = modifier,
        )
    }

    SleepySubpageScaffold(title = stringResource(R.string.grid_text_title), onBack = onBack) { padding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            // 横屏或分屏时高度不够, 预览跟着滑杆一起滚动, 不挤占滑杆的位置
            val pinned = maxHeight - cardHeights.last() >= MIN_SLIDER_AREA
            Column(modifier = Modifier.fillMaxSize()) {
                if (pinned) preview(Modifier.padding(SettingsLayout.pageInset))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = SettingsLayout.pageInset,
                            end = SettingsLayout.pageInset,
                            bottom = padding.calculateBottomPadding() + SleepyTheme.Spacing.lg + LocalNavExtraBottomPadding.current,
                        ),
                    verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap),
                ) {
                    if (!pinned) preview(Modifier.padding(top = SettingsLayout.pageInset))
                    SettingsSection(stringResource(R.string.grid_text_course_name), first = true) {
                        GridTextSliders(name, baseline.name, AppPrefs.GRID_NAME_LINES_RANGE, commit)
                    }
                    if (subInfo == "none") {
                        SettingsFooter(stringResource(R.string.grid_text_sub_hidden))
                    } else {
                        val title = if (subInfo == "teacher") R.string.settings_grid_sub_teacher else R.string.settings_grid_sub_room
                        SettingsSection(stringResource(title)) {
                            GridTextSliders(sub, baseline.sub, AppPrefs.GRID_SUB_LINES_RANGE, commit)
                        }
                    }
                    ResetAppearanceButton(tag = "grid-text-reset") {
                        val defaults = GridCardTextSpec()
                        name.set(defaults.name)
                        sub.set(defaults.sub)
                        commit()
                    }
                }
            }
        }
    }
}

@Composable
private fun GridTextSliders(draft: GridTextDraft, baseline: GridTextSpec, lines: IntRange, commit: () -> Unit) {
    DisplaySettingsGroup {
        DisplayBlock {
            SteppedDisplaySlider(
                label = stringResource(R.string.appearance_text_size),
                read = { draft.scale }, write = { draft.scale = it }, commit = commit,
                valueText = { percent(it) },
                range = AppPrefs.GRID_CARD_TEXT_SCALE_RANGE, step = SCALE_STEP, initial = baseline.scale,
            )
            SettingsRowDivider()
            SteppedDisplaySlider(
                label = stringResource(R.string.grid_text_max_lines),
                read = { draft.lines }, write = { draft.lines = it }, commit = commit,
                valueText = { it.roundToInt().toString() },
                range = lines.first.toFloat()..lines.last.toFloat(), step = 1f, initial = baseline.maxLines.toFloat(),
            )
            SettingsRowDivider()
            SteppedDisplaySlider(
                label = stringResource(R.string.grid_text_vertical),
                read = { draft.y }, write = { draft.y = it }, commit = commit,
                valueText = { positionText(it, R.string.grid_text_top, R.string.grid_text_bottom) },
                range = 0f..1f, step = POSITION_STEP, initial = baseline.y,
            )
            SettingsRowDivider()
            SteppedDisplaySlider(
                label = stringResource(R.string.grid_text_horizontal),
                read = { draft.x }, write = { draft.x = it }, commit = commit,
                valueText = { positionText(it, R.string.grid_text_left, R.string.grid_text_right) },
                range = 0f..1f, step = POSITION_STEP, initial = baseline.x,
            )
        }
    }
}

/**
 * 样例卡依次为一节课和两节课, 直接用网格的课程卡渲染, 宽高与网格当前的卡片相同。
 * 只显示一两天时卡片很宽, 放不下可以横向滑动。
 */
@Composable
private fun GridTextPreview(
    spec: GridCardTextSpec,
    scale: Float,
    cornerRatio: Float,
    cardWidth: Dp,
    cardHeights: List<Dp>,
    modifier: Modifier,
) {
    val courseName = stringResource(R.string.grid_text_sample_course)
    val room = stringResource(R.string.grid_text_sample_room)
    val teacher = stringResource(R.string.grid_text_sample_teacher)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, SleepyTheme.shapes.medium)
            .padding(12.dp)
            .testTag("grid-text-preview")
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cardHeights.forEachIndexed { index, height ->
            val course = remember(courseName, room, teacher) {
                CourseEntity(
                    groupId = "grid-text-preview-$index", tableId = 0, courseName = courseName,
                    teacher = teacher, room = room, day = 1, startNode = 1, step = 1,
                    startWeek = 1, endWeek = 1, color = "",
                )
            }
            Box(Modifier.testTag("grid-text-preview-card-$index").width(cardWidth).height(height)) {
                CourseOverlayCard(
                    course = course,
                    modifier = Modifier.fillMaxSize(),
                    scale = scale,
                    cornerRatio = cornerRatio,
                    cardText = spec,
                )
            }
        }
    }
}

@Composable
private fun positionText(value: Float, @StringRes start: Int, @StringRes end: Int): String {
    val snapped = snapTo(value, POSITION_STEP)
    return when (snapped) {
        0f -> stringResource(start)
        0.5f -> stringResource(R.string.grid_text_middle)
        1f -> stringResource(end)
        else -> percent(snapped)
    }
}

internal fun percent(value: Float): String = "${(value * 100).roundToInt()}%"

/** 取整到最近的刻度。用刻度数的倒数相除, 避免 0.05 累乘出 1.0000001 这样的值。 */
internal fun snapTo(value: Float, step: Float): Float {
    val perUnit = 1f / step
    return (value * perUnit).roundToInt() / perUnit
}

/**
 * 带刻度的设置滑杆。普通滑杆边拖边吸附; 玻璃滑杆拖动途中保持连续, 松手才吸附。
 * 松手时调用 [commit] 落库。
 */
@Composable
internal fun SteppedDisplaySlider(
    label: String,
    read: () -> Float,
    write: (Float) -> Unit,
    commit: () -> Unit,
    valueText: @Composable (Float) -> String,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    initial: Float,
) {
    val continuous = liquidGlassControlsEnabled()
    DisplaySlider(
        label = label,
        value = read(),
        valueText = valueText(snapTo(read(), step)),
        range = range,
        initial = initial,
        epsilon = step / 2f,
        onValueChange = { write(if (continuous) it else snapTo(it, step)) },
        onFinished = {
            write(snapTo(read(), step))
            commit()
        },
    )
}

/** 外观子页底部的恢复默认按钮。 */
@Composable
internal fun ResetAppearanceButton(
    tag: String,
    @StringRes label: Int = R.string.appearance_reset_defaults,
    onClick: () -> Unit,
) {
    GlassTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(stringResource(label))
    }
}
