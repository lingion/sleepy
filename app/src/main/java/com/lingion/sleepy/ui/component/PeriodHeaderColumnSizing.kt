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
     * 列宽从预留宽度算起, 字号由行高和列宽共同收口: 任何取值下实际文字都放得进列宽, 不截断。
     * 行高装不下默认字号时([maxTextScale] 小于 1), 用户系数从装得下的字号起算, 滑杆全程有效。
     *
     * @param drawnWidthAt 给定文字系数下按实际字号量出的整列宽, 含两侧内边距; 不传则等于预留宽度
     * @param reservedWidthAt 给定文字系数下的默认列宽, 含两侧内边距。三行布局按最大字号预留,
     *   收窄时先用掉这部分余量, 放不下实际文字才缩字
     */
    fun solve(
        fontScale: Float,
        widthScale: Float,
        maxTextScale: Float,
        minWidthDp: Float,
        horizontalPadDp: Float,
        totalWidthDp: Float,
        drawnWidthAt: ((Float) -> Float)? = null,
        reservedWidthAt: (Float) -> Float,
    ): Result {
        val fitting = if (maxTextScale >= 0.999f) 1f else maxTextScale
        val drawn = minOf(fitting * fontScale, maxOf(fitting, maxTextScale))
        val drawnWidth = (drawnWidthAt ?: reservedWidthAt)(drawn)
        val reserveScale = if (fontScale <= 1f) fontScale else maxOf(1f, drawn)
        val reserved = maxOf(reservedWidthAt(reserveScale), drawnWidth, minWidthDp)
        val defaultWidth = maxOf(if (reserveScale == 1f) reserved else reservedWidthAt(1f), minWidthDp)
        val widest = maxOf(totalWidthDp * MAX_WIDTH_FRACTION, defaultWidth)
        val text = (drawnWidth - horizontalPadDp).coerceAtLeast(0f)
        val narrowest = horizontalPadDp + text * minOf(1f, MIN_TEXT_SCALE / drawn)
        val width = (reserved * widthScale)
            .coerceAtMost(widest)
            .coerceAtLeast(narrowest)
        val room = width - horizontalPadDp
        val shrink = if (room < text) room / text else 1f
        return Result(width, drawn * shrink)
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
            else -> {
                // 行高不够时先让出两行间距, 再缩字 (legacyColumnVerticalFit 同一口径)
                val lines = (LEGACY_LABEL_LINE_SP + LEGACY_TIME_LINE_SP) * spPerDp
                val withGap = (contentHeightDp - LEGACY_ROW_GAP_DP * scale) / lines
                if (withGap >= 1f) withGap else minOf(1f, contentHeightDp / lines)
            }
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
        drawnWidthAt = { textScale ->
            if (threeLineFont != null) {
                val column = threeLineColumn(
                    slots, headerStyle, scale, threeLineFont.scaledBy(textScale), measurer, hangingUnits, showX,
                )
                with(density) { (column.firstOrNull()?.contentWidth ?: 0f).toDp().value } +
                    2f * PERIOD_HEADER_CARD_PAD_DP * scale
            } else {
                legacyTimeWidthDp(
                    slots, headerStyle, scale, measurer, density, showX, hideTime, centerTime,
                    textScale = textScale, hiddenTimeMinWidth = 0f,
                ).value
            }
        },
    ) { textScale ->
        if (threeLineFont != null) {
            threeLineWidthDp(
                slots, headerStyle, scale, measurer, density, hangingUnits, showX,
                targetLabelSp = PeriodHeaderAdaptiveFont.MAX_LABEL_SP * textScale,
            ).value
        } else {
            legacyTimeWidthDp(
                slots, headerStyle, scale, measurer, density, showX, hideTime,
                textScale = textScale, hiddenTimeMinWidth = 0f,
            ).value
        }
    }
    return PeriodHeaderColumnSize(result.widthDp.dp, result.textScale)
}

/**
 * 三行布局整列的排布, 按实际绘制字号实测; 占位行不参与。
 * 每行的 contentWidth 相同, 等于对齐后的整列文字宽 (px)。
 */
internal fun threeLineColumn(
    slots: List<TimeSlot>,
    headerStyle: String,
    scale: Float,
    font: PeriodHeaderAdaptiveFont,
    measurer: TextMeasurer,
    hangingUnits: Float,
    showX: Boolean,
): List<PeriodHeaderPlacement> = solveColumnPlacement(
    slots.filter { !it.isPlaceholder }.map { threeLineInk(it, headerStyle, scale, font, measurer, showX).metrics },
    hangingUnits.coerceIn(-1f, 1f),
)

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

internal fun headerLabel(slot: TimeSlot, headerStyle: String, showX: Boolean): String =
    if (showX && slot.nodeStart == slot.nodeEnd) PeriodHeaderFormatter.fullLabel(slot.nodeStart, headerStyle)
    else PeriodHeaderFormatter.range(slot.nodeStart, slot.nodeEnd, headerStyle)
