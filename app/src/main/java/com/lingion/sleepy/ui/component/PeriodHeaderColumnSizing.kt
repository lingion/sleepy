package com.lingion.sleepy.ui.component

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.util.PeriodHeaderFormatter

/** 左侧节次栏的最终尺寸: 列宽, 以及相对默认字号的文字系数。 */
internal data class PeriodHeaderColumnSize(val width: Dp, val textScale: Float)

/** 节次栏列宽与字号的取舍, 纯计算, 单位 dp。 */
internal object PeriodHeaderColumnSizing {
    /** 默认列宽下限(未乘网格缩放)。 */
    const val MIN_WIDTH_DP = 46f
    /** 收窄列宽时文字最多缩到默认的这个比例, 再窄就看不清了。 */
    const val MIN_TEXT_SCALE = 0.55f
    /** 加宽后最多占网格总宽的比例, 给课程列留出空间。 */
    const val MAX_WIDTH_FRACTION = 0.35f

    data class Result(val widthDp: Float, val textScale: Float)

    /**
     * 字号先按行高收口([maxTextScale] 是行高装得下的最大系数), 列宽再从该字号的内容宽算起。
     * 列宽比内容窄时文字等比缩小, 不截断。两个系数都为 1 时结果等于内容宽与下限的较大者。
     *
     * @param drawnTextFraction 实际绘制的文字宽与 [contentWidthAt] 所按宽度之比。三行布局按最大字号
     *   预留列宽, 实际字号受行高限制往往更小; 收窄时先用掉这部分余量, 放不下实际文字才缩字
     * @param contentWidthAt 给定文字系数下的内容宽, 含两侧内边距
     */
    fun solve(
        fontScale: Float,
        widthScale: Float,
        maxTextScale: Float,
        minWidthDp: Float,
        horizontalPadDp: Float,
        totalWidthDp: Float,
        drawnTextFraction: Float = 1f,
        contentWidthAt: (Float) -> Float,
    ): Result {
        val wanted = if (fontScale <= 1f) fontScale else minOf(fontScale, maxOf(1f, maxTextScale))
        val content = contentWidthAt(wanted)
        val defaultWidth = maxOf(if (wanted == 1f) content else contentWidthAt(1f), minWidthDp)
        val widest = maxOf(totalWidthDp * MAX_WIDTH_FRACTION, defaultWidth)
        val text = (content - horizontalPadDp).coerceAtLeast(0f) * drawnTextFraction
        val narrowest = horizontalPadDp + text * minOf(1f, MIN_TEXT_SCALE / wanted)
        val width = (maxOf(content, minWidthDp) * widthScale)
            .coerceAtMost(widest)
            .coerceAtLeast(narrowest)
        val room = width - horizontalPadDp
        val shrink = if (room < text) room / text else 1f
        return Result(width, wanted * shrink)
    }

    /**
     * 行高装得下的最大文字系数。三行布局的默认字号由行高决定([threeLineLabelSp]),
     * 所以常规行高下几乎没有放大余量; 经典布局是标签加时间两行, 隐藏时间后只剩标签。
     */
    fun maxTextScale(
        contentHeightDp: Float,
        scale: Float,
        systemFontScale: Float,
        threeLineLabelSp: Float?,
        hideTime: Boolean,
    ): Float {
        val spPerDp = scale * systemFontScale
        return when {
            threeLineLabelSp != null ->
                PeriodHeaderAdaptiveFont.labelSpForHeight(contentHeightDp / spPerDp) / threeLineLabelSp
            hideTime -> contentHeightDp / (LEGACY_LABEL_LINE_SP * spPerDp)
            else -> (contentHeightDp - LEGACY_ROW_GAP_DP * scale) /
                ((LEGACY_LABEL_LINE_SP + LEGACY_TIME_LINE_SP) * spPerDp)
        }
    }

    // 与 adaptiveHeaderLabelStyle / adaptiveHeaderTimeStyle 的行高一致: 字号 × 1.25
    private const val LEGACY_LABEL_LINE_SP = PeriodHeaderAdaptiveFont.BASE_LABEL_SP * 1.25f
    private const val LEGACY_TIME_LINE_SP = PeriodHeaderAdaptiveFont.BASE_TIME_SP * 1.25f
}

/** 经典布局标签与时间两行之间的间距(未乘网格缩放)。 */
internal const val LEGACY_ROW_GAP_DP = 2f

/**
 * 真实网格与设置页预览共用的列尺寸入口。
 * @param threeLineFont 三行布局的整列默认字号; 经典布局传 null
 * @param contentHeightDp 最矮一行的内容高, 已扣内边距
 */
internal fun periodHeaderColumnSize(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    measurer: TextMeasurer,
    density: Density,
    threeLineFont: PeriodHeaderAdaptiveFont?,
    hangingUnits: Float,
    showX: Boolean,
    hideTime: Boolean,
    centerTime: Boolean,
    contentHeightDp: Float,
    totalWidth: Dp,
    fontScale: Float,
    widthScale: Float,
): PeriodHeaderColumnSize {
    val result = PeriodHeaderColumnSizing.solve(
        fontScale = fontScale,
        widthScale = widthScale,
        maxTextScale = PeriodHeaderColumnSizing.maxTextScale(
            contentHeightDp = contentHeightDp,
            scale = scale,
            systemFontScale = density.fontScale,
            threeLineLabelSp = threeLineFont?.labelSize,
            hideTime = hideTime,
        ),
        minWidthDp = PeriodHeaderColumnSizing.MIN_WIDTH_DP * scale,
        horizontalPadDp = 2f * PERIOD_HEADER_CARD_PAD_DP * scale,
        totalWidthDp = totalWidth.value,
        drawnTextFraction = threeLineFont?.let { it.labelSize / PeriodHeaderAdaptiveFont.MAX_LABEL_SP } ?: 1f,
    ) { textScale ->
        if (threeLineFont != null) {
            threeLineWidthDp(
                slots, headerStyle, scale, measurer, density, hangingUnits, showX,
                targetLabelSp = PeriodHeaderAdaptiveFont.MAX_LABEL_SP * textScale,
            ).value
        } else {
            legacyTimeWidthDp(
                slots, headerStyle, scale, measurer, density, showX, hideTime, centerTime,
                textScale = textScale, hiddenTimeMinWidth = 0f,
            ).value
        }
    }
    return PeriodHeaderColumnSize(result.widthDp.dp, result.textScale)
}

/**
 * 经典布局整列共用的时间连字符轴线, 相对卡片内容框左缘。
 * 列比内容宽时整组内容水平居中。
 */
internal fun legacyHeaderAxis(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    measurer: TextMeasurer,
    density: Density,
    showX: Boolean,
    size: PeriodHeaderColumnSize,
): Dp {
    val rows = slots.filter { !it.isPlaceholder }.map { slot ->
        legacyRowInk(slot, headerLabel(slot, headerStyle, showX), measurer, scale * size.textScale)
    }
    val column = legacyDashColumnPx(rows, padPx = 0f)
    return with(density) {
        val inner = (size.width - (2f * PERIOD_HEADER_CARD_PAD_DP * scale).dp).toPx()
        (column.dashCenterX + ((inner - column.columnWidthPx) / 2f).coerceAtLeast(0f)).toDp()
    }
}

private fun headerLabel(slot: TimeSlot, headerStyle: String, showX: Boolean): String =
    if (showX && slot.nodeStart == slot.nodeEnd) PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
    else PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
