package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import com.lingion.sleepy.ui.theme.SleepyTextStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.PeriodHeaderFormatter

// 三行式表头字号(与 PeriodHeaderCellContent 内部一致):
// M3 labelSmall=11sp / labelMedium=12sp 下限, 乘 scale 联动。
// 仅作为宽度预算基线 (threeLineWidthDp) 与 legacy 两行渲染;
// 三行绘制字号由卡片尺寸自适应 (PeriodHeaderAdaptiveFont, 用户 2026-09-27 令)。
internal fun headerTimeStyle(scale: Float) = SleepyTextStyle.micro().copy(
    fontSize = (11f * scale).sp,
    lineHeight = (13f * scale).sp,
)

internal fun headerLabelStyle(scale: Float) = SleepyTextStyle.smallMeta().copy(
    fontWeight = FontWeight.SemiBold,
    fontSize = (12f * scale).sp,
    lineHeight = (14f * scale).sp,
)

/** 自适应字号 → Compose TextStyle: 数值单位是 sp (font.px 与 density 无关的字号语义)。 */
internal fun adaptiveHeaderTimeStyle(scale: Float, font: PeriodHeaderAdaptiveFont) =
    SleepyTextStyle.micro().copy(
        fontSize = (font.timeSize * scale).sp,
        lineHeight = (font.timeSize * 1.25f * scale).sp,
    )

internal fun adaptiveHeaderLabelStyle(scale: Float, font: PeriodHeaderAdaptiveFont) =
    SleepyTextStyle.smallMeta().copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = (font.labelSize * scale).sp,
        lineHeight = (font.labelSize * 1.25f * scale).sp,
    )

/**
 * 三行表头卡片内边距 — 预览/周视图/小组件唯一的边距事实来源 (用户 2026-09-28 令:
 * 预览是唯一视觉基准, 禁止任何一链自定边距)。单位 dp, 全部乘 scale。
 */
internal const val PERIOD_HEADER_CARD_PAD_DP = 3f

/** 三行式表头列所需宽度(dp): 在用户滑杆移动到极限时仍能完整显示三行文字。
 *  联合墨迹包络 = timeMax + 2×标签宽 (端点异锚各悬出半标签), 下限 = 3×开始时间宽轨道。
 *  与 PeriodHeaderCellContent 共享同一公式, 真实网格列宽与设置页预览卡共用。
 *
 * 2026-09-30 修截断: 列宽按自适应字号 (16sp) 投影, 不再用基准字号 (12sp) 测 —
 * 基准 12sp 测的墨迹宽比 16sp 实际渲染窄 33%, 列宽不够 → 文字被 .clip 裁掉。 */
internal fun threeLineWidthDp(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    density: androidx.compose.ui.unit.Density,
    hangingUnits: Float = 0f,
    showX: Boolean = false,
    targetLabelSp: Float = 16f,
): androidx.compose.ui.unit.Dp {
    val timeStyle = headerTimeStyle(scale)
    val labelStyle = headerLabelStyle(scale)
    // 投影到目标字号: 基准 12sp 测的宽度 × (目标字号 / 基准字号)
    val projection = targetLabelSp / PeriodHeaderAdaptiveFont.BASE_LABEL_SP
    var maxGroup = 0f
    for (slot in slots) {
        val label = if (showX && slot.nodeStart == slot.nodeEnd) {
            PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
        } else {
            PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
        }
        val startWidth = measurer.measure(slot.displayStart, timeStyle).size.width.toFloat()
        val endWidth = measurer.measure(slot.displayEnd, timeStyle).size.width.toFloat()
        val labelWidth = measurer.measure(label, labelStyle).size.width.toFloat()
        val metrics = PeriodHeaderMetrics(
            startWidth = startWidth,
            endWidth = endWidth,
            labelWidth = labelWidth,
            showX = showX && slot.nodeStart == slot.nodeEnd,
        )
        maxGroup = maxOf(maxGroup, metrics.inkWidth(hangingUnits) * projection)
    }
    // + 卡片内边距 ×2 (PERIOD_HEADER_CARD_PAD_DP, 预览/网格/widget 同一常量), 乘 scale
    return with(density) { maxGroup.toDp() } + (2f * PERIOD_HEADER_CARD_PAD_DP * scale).dp
}

/**
 * 老式表头列所需宽度(dp): 用户 2026-10-03 第二轮定稿 — dash 轴几何。
 * 列内所有行的 dash (时间串 "08:00-09:35" 中间 "-") 落在同一 X, 标签同轴居中;
 * 列宽 = 轴左最大延伸 + 轴右最大延伸 + pad×2 ("最宽的那一行, 余量也流出来")。
 * 与 PeriodHeaderCellContent legacy 分支共享同一字号, 测量与渲染同源。
 */
internal fun legacyLineWidthDp(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    density: androidx.compose.ui.unit.Density,
    showX: Boolean = false,
    textScale: Float = 1f,
): androidx.compose.ui.unit.Dp {
    val timeStyle = headerTimeStyle(scale * textScale)
    val labelStyle = headerLabelStyle(scale * textScale)
    val rows = slots.filter { !it.isPlaceholder }.map { slot ->
        val label = if (showX && slot.nodeStart == slot.nodeEnd) {
            PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
        } else {
            PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
        }
        LegacyDashRowInk(
            labelPx = measurer.measure(label, labelStyle).size.width.toFloat(),
            timeLeftPx = measurer.measure(slot.displayStart, timeStyle).size.width.toFloat(),
            dashPx = measurer.measure("-", timeStyle).size.width.toFloat(),
            timeRightPx = measurer.measure(slot.displayEnd, timeStyle).size.width.toFloat(),
        )
    }
    val geometry = legacyDashColumnPx(rows, padPx = 0f)
    // + 卡片内边距 ×2 (PERIOD_HEADER_CARD_PAD_DP, 预览/网格/widget 同一常量), 乘 scale
    return with(density) { geometry.columnWidthPx.toDp() } + (2f * PERIOD_HEADER_CARD_PAD_DP * scale).dp
}

/**
 * 旧式表头时间列宽(dp)。hideTime=false 走 dash 轴几何(legacyLineWidthDp 同源);
 * hideTime=true 时时间行不再渲染, 列宽收口到最长节次标签实测宽 + 卡片边距,
 * 下限 [hiddenTimeMinWidth] 防「第X节」等长标签被挤压。网格与设置页预览共用。
 * [textScale] 只放大文字, 不放大内边距。
 */
internal fun legacyTimeWidthDp(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
    density: androidx.compose.ui.unit.Density,
    showX: Boolean = false,
    hideTime: Boolean = false,
    centerTime: Boolean = false,
    textScale: Float = 1f,
    hiddenTimeMinWidth: Float = 36f,
): androidx.compose.ui.unit.Dp {
    if (!hideTime) {
        return if (centerTime) {
            val rows = slots.filter { !it.isPlaceholder }.map { slot ->
                val label = if (showX && slot.nodeStart == slot.nodeEnd) {
                    PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
                } else PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
                legacyRowInk(slot, label, measurer, scale * textScale)
            }
            with(density) { legacyCenteredColumnPx(rows, 0f).columnWidthPx.toDp() } +
                (2f * PERIOD_HEADER_CARD_PAD_DP * scale).dp
        } else legacyLineWidthDp(slots, headerStyle, scale, measurer, density, showX, textScale)
    }
    val labelStyle = headerLabelStyle(scale * textScale)
    var maxLabel = 0f
    for (slot in slots) {
        val label = if (showX && slot.nodeStart == slot.nodeEnd) {
            PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
        } else {
            PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
        }
        maxLabel = maxOf(maxLabel, measurer.measure(label, labelStyle).size.width.toFloat())
    }
    val content = with(density) { maxLabel.toDp() } + (2f * PERIOD_HEADER_CARD_PAD_DP * scale).dp
    return content.coerceAtLeast((hiddenTimeMinWidth * scale).dp)
}

/** Legacy geometry for centering the complete time range instead of its dash. */
internal fun legacyCenteredColumnPx(rows: List<LegacyDashRowInk>, padPx: Float): LegacyDashColumn {
    if (rows.isEmpty()) return LegacyDashColumn(0f, 0f, emptyList())
    val halfExtent = rows.maxOf { maxOf(it.labelPx / 2f, (it.timeLeftPx + it.dashPx + it.timeRightPx) / 2f) }
    val center = padPx + halfExtent
    val width = 2f * halfExtent + 2f * padPx
    return LegacyDashColumn(
        columnWidthPx = width,
        dashCenterX = center,
        placements = rows.map {
            LegacyDashPlacement(
                labelLeft = center - it.labelPx / 2f,
                timeLeft = center - (it.timeLeftPx + it.dashPx + it.timeRightPx) / 2f,
            )
        },
    )
}

/** 老式表头单行墨迹: 标签整宽 + 时间串三段 (start / dash / end, px 实测, 含行高)。 */
internal fun legacyRowInk(
    slot: TimeSlot,
    label: String,
    measurer: androidx.compose.ui.text.TextMeasurer,
    scale: Float,
): LegacyDashRowInk {
    // 与绘制用的同一组样式, 行高也一致
    val baseFont = PeriodHeaderAdaptiveFont(PeriodHeaderAdaptiveFont.BASE_TIME_SP, PeriodHeaderAdaptiveFont.BASE_LABEL_SP)
    val timeStyle = adaptiveHeaderTimeStyle(scale, baseFont)
    val labelStyle = adaptiveHeaderLabelStyle(scale, baseFont)
    val labelM = measurer.measure(label, labelStyle)
    val startM = measurer.measure(slot.displayStart, timeStyle)
    val dashM = measurer.measure("-", timeStyle)
    val endM = measurer.measure(slot.displayEnd, timeStyle)
    return LegacyDashRowInk(
        labelPx = labelM.size.width.toFloat(),
        timeLeftPx = startM.size.width.toFloat(),
        dashPx = dashM.size.width.toFloat(),
        timeRightPx = endM.size.width.toFloat(),
        // 行高取两行 union 用的实测值: label=标签行高, time=start 行高
        // (dash/end 与 start 同字号同行, 行高一致; 单值代表整行)
        labelHeightPx = labelM.size.height.toFloat(),
        timeHeightPx = startM.size.height.toFloat(),
    )
}

/** 三行布局一行的实测结果: 三段文字的宽度, 与三行行盒总高 (px)。 */
internal class ThreeLineInk(val metrics: PeriodHeaderMetrics, val heightPx: Float)

internal fun threeLineInk(
    slot: TimeSlot,
    headerStyle: String,
    scale: Float,
    font: PeriodHeaderAdaptiveFont,
    measurer: androidx.compose.ui.text.TextMeasurer,
    showX: Boolean,
): ThreeLineInk {
    val timeStyle = adaptiveHeaderTimeStyle(scale, font)
    val start = measurer.measure(slot.displayStart, timeStyle).size
    val end = measurer.measure(slot.displayEnd, timeStyle).size
    val label = measurer.measure(headerLabel(slot, headerStyle, showX), adaptiveHeaderLabelStyle(scale, font)).size
    return ThreeLineInk(
        metrics = PeriodHeaderMetrics(
            startWidth = start.width.toFloat(),
            endWidth = end.width.toFloat(),
            labelWidth = label.width.toFloat(),
            showX = showX && slot.nodeStart == slot.nodeEnd,
        ),
        heightPx = (start.height + label.height + end.height).toFloat(),
    )
}

/**
 * 单元格的最后一道保护: 返回能装下文字的字号系数(不大于 1)。
 * 系统大字体下像素宽与字号不成正比, 一次等比缩小未必够, 所以缩完重新实测。
 * @param overflowAt 给定系数下, 文字所需尺寸与可用尺寸之比, 宽高取较大者
 */
internal inline fun fitHeaderText(overflowAt: (Float) -> Float): Float {
    var fit = 1f
    repeat(4) {
        val overflow = overflowAt(fit)
        if (overflow <= 1f) return fit
        fit = (fit / overflow).coerceAtLeast(MIN_HEADER_FIT)
    }
    return fit
}

internal const val MIN_HEADER_FIT = 0.1f

/** 文字宽度实测按整像素取上整, 1px 以内的超出落在内边距里, 不必为它缩字。 */
private const val FIT_SLOP_PX = 1f

/** 占位行的时间文字: 放不下时缩小, 不用省略号。 */
@Composable
internal fun PeriodHeaderPlaceholderText(text: String, scale: Float, color: Color) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val measurer = rememberTimetableTextMeasurer()
        fun style(fit: Float) = SleepyTextStyle.micro().copy(
            fontSize = (9f * scale * fit).sp,
            lineHeight = (11f * scale * fit).sp,
        )
        val fit = fitHeaderText {
            val size = measurer.measure(text, style(it), softWrap = false, maxLines = 1).size
            max(size.width / (constraints.maxWidth + FIT_SLOP_PX), size.height / (constraints.maxHeight + FIT_SLOP_PX))
        }
        HeaderText(text, style(fit), color)
    }
}

/** 表头里的一段单行文字。 */
@Composable
private fun HeaderText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = Text(
    text = text,
    style = style,
    color = color,
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Visible,
    textAlign = TextAlign.Start,
    modifier = modifier,
)

/**
 * Shared by the real grid header and the settings preview.
 *
 * 内边距由卡片层统一负责 (SingleTimeHeadCell 与预览各补 [PERIOD_HEADER_CARD_PAD_DP]), 这里不再叠加。
 * 整列的字号、排布由调用方解一次传入; 单元格只在装不下时整体缩小, 不裁字、不重叠。
 */
@Composable
fun PeriodHeaderCellContent(
    slot: TimeSlot,
    layout: String,
    style: String,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
    hangingUnitsOverride: Float? = null,
    showXOverride: Boolean? = null,
    sharedFont: PeriodHeaderAdaptiveFont? = null,
    sharedPlacement: PeriodHeaderPlacement? = null,
    sharedLegacyAxis: androidx.compose.ui.unit.Dp? = null,
    hideTimeOverride: Boolean? = null,
    centerTimeOverride: Boolean? = null,
    // 经典布局的用户字号系数; 三行布局的系数已经乘进 sharedFont。
    textScale: Float = 1f,
) {
    val colors = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val showX = showXOverride ?: AppPrefs.isPeriodHeaderShowX(context)
    val label = headerLabel(slot, style, showX)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val measurer = rememberTimetableTextMeasurer()
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        if (layout == "three_line") {
            // 三行式悬挂: 首末行时间共享左缘; 标签端点异锚, u=-1 右缘贴时间块左缘,
            // u=+1 左缘贴时间块右缘, u=0 两者中心重合。
            val hangingUnits = (hangingUnitsOverride ?: AppPrefs.getPeriodHeaderHanging(context))
                .coerceIn(-1f, 1f)
            val baseFont = sharedFont ?: PeriodHeaderAdaptiveFont.forPreview(
                cardWidthSp = maxWidth.value,
                cardHeightSp = PeriodHeaderAdaptiveFont.heightForFont(maxHeight.value, scale, density.fontScale),
            )
            fun ink(fit: Float) = threeLineInk(slot, style, scale, baseFont.scaledBy(fit), measurer, showX)
            fun placement(fit: Float) = sharedPlacement?.scaledBy(fit) ?: ink(fit).metrics.solvePlacement(hangingUnits)
            val fit = fitHeaderText {
                max(placement(it).contentWidth / (widthPx + FIT_SLOP_PX), ink(it).heightPx / heightPx)
            }
            val font = baseFont.scaledBy(fit)
            val placed = placement(fit)
            val timeStyle = adaptiveHeaderTimeStyle(scale, font)
            val timeLeft = with(density) { placed.timeBaseLeft.toDp() }
            val labelLeft = with(density) { placed.labelLeft.toDp() }
            // 盒宽取整列共用的包络宽, 每行居中的结果相同, 列内中点保持对齐
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(
                        width = with(density) { placed.contentWidth.toDp() },
                        height = with(density) { ink(fit).heightPx.toDp() },
                    ),
            ) {
                HeaderText(slot.displayStart, timeStyle, colors.onSurfaceVariant, Modifier.align(Alignment.TopStart).offset(x = timeLeft))
                HeaderText(label, adaptiveHeaderLabelStyle(scale, font), colors.onSurface, Modifier.align(Alignment.CenterStart).offset(x = labelLeft))
                HeaderText(slot.displayEnd, timeStyle, colors.onSurfaceVariant, Modifier.align(Alignment.BottomStart).offset(x = timeLeft))
            }
        } else {
            // 经典两行: 标签在上, 时间串在下。默认整列的连字符落在同一轴线, 标签以该轴居中;
            // 时间居中模式改用单元格中线。两行作为整体垂直居中, 高度不够先让行距再缩字。
            val hideTime = hideTimeOverride ?: AppPrefs.isPeriodHeaderHideTime(context)
            val centerTime = centerTimeOverride ?: (AppPrefs.getPeriodHeaderTimeAlignment(context) == "center")
            val textSize = scale * textScale
            fun ink(fit: Float) = legacyRowInk(slot, label, measurer, textSize * fit)
            // 时间串左缘到对齐线的距离
            fun timeLead(row: LegacyDashRowInk) =
                if (centerTime) (row.timeLeftPx + row.dashPx + row.timeRightPx) / 2f
                else row.timeLeftPx + row.dashPx / 2f
            fun leftExtent(row: LegacyDashRowInk) =
                if (hideTime) row.labelPx / 2f else max(row.labelPx / 2f, timeLead(row))
            fun rightExtent(row: LegacyDashRowInk) =
                if (hideTime) row.labelPx / 2f
                else max(row.labelPx / 2f, row.timeLeftPx + row.dashPx + row.timeRightPx - timeLead(row))

            // 对齐线离单元格中线的距离, 随缩字同比收拢
            val axisShift = when {
                hideTime || centerTime -> 0f
                sharedLegacyAxis != null -> with(density) { sharedLegacyAxis.toPx() } - widthPx / 2f
                else -> ink(1f).let { (leftExtent(it) - rightExtent(it)) / 2f }
            }
            val fit = fitHeaderText {
                val row = ink(it)
                val halfWidth = max(leftExtent(row) - axisShift * it, rightExtent(row) + axisShift * it)
                val rows = row.labelHeightPx + if (hideTime) 0f else row.timeHeightPx
                max(halfWidth / (widthPx / 2f + FIT_SLOP_PX), rows / heightPx)
            }
            val row = ink(fit)
            val axis = widthPx / 2f + axisShift * fit
            val font = PeriodHeaderAdaptiveFont(PeriodHeaderAdaptiveFont.BASE_TIME_SP, PeriodHeaderAdaptiveFont.BASE_LABEL_SP)
            val labelStyle = adaptiveHeaderLabelStyle(textSize * fit, font)
            fun Modifier.at(x: Float, y: Float) = with(density) { this@at.offset(x = x.toDp(), y = y.toDp()) }
            val labelLeft = axis - row.labelPx / 2f
            if (hideTime) {
                HeaderText(label, labelStyle, colors.onSurface, Modifier.at(labelLeft, (heightPx - row.labelHeightPx) / 2f))
            } else {
                val vertical = legacyColumnVerticalFit(
                    rows = listOf(row),
                    cardContentHeightPx = heightPx,
                    rowGapPx = with(density) { (LEGACY_ROW_GAP_DP * scale).dp.toPx() },
                )
                val timeStyle = adaptiveHeaderTimeStyle(textSize * fit, font)
                val timeLeft = axis - timeLead(row)
                HeaderText(label, labelStyle, colors.onSurface, Modifier.at(labelLeft, vertical.labelTopPx))
                HeaderText(slot.displayStart, timeStyle, colors.onSurfaceVariant, Modifier.at(timeLeft, vertical.timeTopPx))
                HeaderText("-", timeStyle, colors.onSurfaceVariant, Modifier.at(timeLeft + row.timeLeftPx, vertical.timeTopPx))
                HeaderText(slot.displayEnd, timeStyle, colors.onSurfaceVariant, Modifier.at(timeLeft + row.timeLeftPx + row.dashPx, vertical.timeTopPx))
            }
        }
    }
}
