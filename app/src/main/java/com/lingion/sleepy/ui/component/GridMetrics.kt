package com.lingion.sleepy.ui.component

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimetableViewportPolicy
import java.time.LocalTime

// 周网格的尺寸计算。真实网格与设置页预览都只从这里取尺寸, 两边不会各算各的。

/** 节次栏的全部外观设置。 */
internal data class GridHeaderSpec(
    val layout: String,
    val style: String,
    val hangingUnits: Float,
    val showX: Boolean,
    val hideTime: Boolean,
    val centerTime: Boolean,
    val fontScale: Float,
    val widthScale: Float,
) {
    companion object {
        fun fromPrefs(context: Context) = GridHeaderSpec(
            layout = AppPrefs.getPeriodHeaderLayout(context),
            style = AppPrefs.getPeriodHeaderStyle(context),
            hangingUnits = AppPrefs.getPeriodHeaderHanging(context),
            showX = AppPrefs.isPeriodHeaderShowX(context),
            hideTime = AppPrefs.isPeriodHeaderHideTime(context),
            centerTime = AppPrefs.getPeriodHeaderTimeAlignment(context) == "center",
            fontScale = AppPrefs.getPeriodHeaderFontScale(context),
            widthScale = AppPrefs.getPeriodHeaderWidthScale(context),
        )
    }
}

/**
 * 节次栏整列的排布结果。
 * [placements] 只含非占位行, 三行布局才有; [legacyAxis] 只有经典布局按连字符对齐时才有。
 */
internal class GridHeaderColumn(
    val size: PeriodHeaderColumnSize,
    val font: PeriodHeaderAdaptiveFont?,
    val placements: List<PeriodHeaderPlacement>?,
    val legacyAxis: Dp?,
)

/** 顶部星期栏的高度。 */
internal fun gridDayHeadHeight(scale: Float): Dp = (52f * scale).dp

internal fun gridRowGap(scale: Float): Dp = (TimetableViewportPolicy.ROW_GAP_DP * scale).dp

internal fun gridColumnGap(scale: Float): Dp = (5f * scale).dp

/** 网格底板的内边距, 取整到像素。 */
internal fun gridOuterPadding(scale: Float, density: Density): Dp =
    with(density) { (8f * scale).dp.roundToPx().toDp() }

/** 长课间薄带的高度, 关闭时为 0。 */
internal fun gridMealBandHeight(enabled: Boolean, scale: Float, systemFontScale: Float): Dp =
    if (enabled) (24f * scale).dp * systemFontScale else 0.dp

/**
 * 双指缩放前的标准行高(含行隙)。自适应时按可用高度拟合, 否则为固定行高。
 * @param contentHeight 网格底板内的总高
 * @param reservedHeight 底部导航与长课间薄带占去的高度
 */
internal fun gridBaseRowHeight(
    contentHeight: Dp,
    reservedHeight: Dp,
    slotWeights: List<Float>,
    scale: Float,
    adaptive: Boolean,
): Dp = TimetableViewportPolicy.baseRowHeightDp(
    adaptive = adaptive,
    fitRowHeightDp = TimetableViewportPolicy.fitRowHeightDp(
        availableGridHeightDp = (contentHeight - gridDayHeadHeight(scale) - gridRowGap(scale) - reservedHeight)
            .value.coerceAtLeast(0f),
        slotWeights = slotWeights,
        slotCount = slotWeights.size,
        contentScale = scale,
    ),
    contentScale = scale,
).dp

/** 叠加用户行高倍率后的标准行高(含行隙)。 */
internal fun gridRowHeight(baseRowHeight: Dp, scale: Float, rowScale: Float): Dp =
    TimetableViewportPolicy.manualRowHeightDp(
        baseRowHeightDp = baseRowHeight.value,
        verticalScale = rowScale,
        minRowHeightDp = TimetableViewportPolicy.MIN_ROW_DP * scale.coerceIn(0.7f, 1.3f),
        maxRowHeightDp = TimetableViewportPolicy.MAX_ROW_DP * scale.coerceIn(0.7f, 1.3f),
    ).dp

/** 每个日期列的宽度。 */
internal fun gridDayWidth(contentWidth: Dp, headerWidth: Dp, dayCount: Int, scale: Float): Dp =
    (contentWidth - headerWidth - gridColumnGap(scale) * (dayCount + 1)) / dayCount

/** 最矮一个节次行的文字可用高度(dp), 已扣行隙与卡片内边距。整列字号由它决定。 */
internal fun gridHeaderContentHeight(slots: List<TimeSlot>, slotWeights: List<Float>, rowHeight: Dp, scale: Float): Float {
    val weight = slots.indices.filter { !slots[it].isPlaceholder }.minOfOrNull { slotWeights.getOrNull(it) ?: 1f } ?: 1f
    val card = (rowHeight * weight - gridRowGap(scale)).value.coerceAtLeast(0f)
    return (card - 2f * PERIOD_HEADER_CARD_PAD_DP * scale).coerceAtLeast(1f)
}

/** 解出节次栏整列的宽度、字号与对齐。整列共用一个字号, 由最紧的一行决定。 */
internal fun gridHeaderColumn(
    slots: List<TimeSlot>,
    spec: GridHeaderSpec,
    scale: Float,
    contentHeightDp: Float,
    contentWidth: Dp,
    measurer: TextMeasurer,
    density: Density,
): GridHeaderColumn {
    val baseFont = if (spec.layout == "three_line") threeLineBaseFont(slots, spec, scale, contentHeightDp, measurer, density) else null
    val size = periodHeaderColumnSize(
        slots = slots,
        headerStyle = spec.style,
        scale = scale,
        measurer = measurer,
        density = density,
        threeLineFont = baseFont,
        hangingUnits = spec.hangingUnits,
        showX = spec.showX,
        hideTime = spec.hideTime,
        centerTime = spec.centerTime,
        contentHeightDp = contentHeightDp,
        totalWidth = contentWidth,
        fontScale = spec.fontScale,
        widthScale = spec.widthScale,
    )
    val font = baseFont?.scaledBy(size.textScale)
    return GridHeaderColumn(
        size = size,
        font = font,
        placements = font?.let {
            threeLineColumn(slots, spec.style, scale, it, measurer, spec.hangingUnits, spec.showX)
        },
        // 时间居中模式以单元格中线为准, 不用连字符轴线
        legacyAxis = if (font != null || spec.centerTime) null
        else legacyHeaderAxis(slots, spec.style, scale, measurer, density, spec.showX, size),
    )
}

/** 节次卡片的圆角。 */
internal fun periodHeaderCardShape(scale: Float, cornerRatio: Float) =
    RoundedCornerShape((8f * cornerRatio.coerceAtMost(1f) * scale).dp)

private fun threeLineBaseFont(
    slots: List<TimeSlot>,
    spec: GridHeaderSpec,
    scale: Float,
    contentHeightDp: Float,
    measurer: TextMeasurer,
    density: Density,
): PeriodHeaderAdaptiveFont {
    val timeStyle = headerTimeStyle(scale)
    val labelStyle = headerLabelStyle(scale)
    val rows = slots.filter { !it.isPlaceholder }.map { slot ->
        val time = maxOf(
            measurer.measure(slot.displayStart, timeStyle).size.width,
            measurer.measure(slot.displayEnd, timeStyle).size.width,
        ) / density.density
        val label = measurer.measure(headerLabel(slot, spec.style, spec.showX), labelStyle).size.width / density.density
        PeriodHeaderAdaptiveFont.RowConstraint(inkWidthSp = time + label, timeMaxWidthSp = time, labelWidthSp = label)
    }
    return PeriodHeaderAdaptiveFont.forColumn(
        cardWidthSp = 240f,
        cardHeightSp = PeriodHeaderAdaptiveFont.heightForFont(contentHeightDp, scale, density.fontScale),
        rows = rows,
    )
}

/**
 * 网格最近一次显示时所处的环境。只记外部条件, 不记算好的尺寸:
 * 之后在设置里改缩放或行高, 预览要按新设置重新计算。
 */
internal data class GridEnvironment(
    val outerWidth: Dp,
    val outerHeight: Dp,
    val navExtra: Dp,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val slots: List<TimeSlot>,
    val slotWeights: List<Float>,
    val mealBandCount: Int,
) {
    /** 旋转或分屏后网格还没重新显示时, 按屏幕尺寸的变化量推算。 */
    fun resizedTo(widthDp: Int, heightDp: Int) = copy(
        outerWidth = outerWidth + (widthDp - screenWidthDp).dp,
        outerHeight = outerHeight + (heightDp - screenHeightDp).dp,
        screenWidthDp = widthDp,
        screenHeightDp = heightDp,
    )

    companion object {
        @Volatile var last: GridEnvironment? = null

        /** 网格还没显示过时的样例: 占满屏宽, 十二节课。 */
        fun sample(widthDp: Int, heightDp: Int): GridEnvironment {
            val slots = List(12) { i ->
                val start = LocalTime.of(8, 0).plusMinutes(55L * i)
                val end = start.plusMinutes(45)
                TimeSlot(
                    label = "${i + 1}", start = start, end = end,
                    displayStart = start.toString(), displayEnd = end.toString(),
                    nodeStart = i + 1, nodeEnd = i + 1,
                )
            }
            return GridEnvironment(
                outerWidth = widthDp.dp, outerHeight = (heightDp - 200).coerceAtLeast(0).dp, navExtra = 0.dp,
                screenWidthDp = widthDp, screenHeightDp = heightDp,
                slots = slots, slotWeights = List(slots.size) { 1f }, mealBandCount = 0,
            )
        }
    }
}

/** 设置页预览用的网格尺寸, 与真实网格同一套计算。 */
internal class GridPreviewMetrics(
    val scale: Float,
    val cornerRatio: Float,
    private val slots: List<TimeSlot>,
    private val slotWeights: List<Float>,
    private val contentWidth: Dp,
    private val rowHeight: Dp,
    private val dayCount: Int,
    private val measurer: TextMeasurer,
    private val density: Density,
) {
    private val sampleIndex = slots.indexOfLast { !it.isPlaceholder }

    /** 预览展示的节次: 网格里的最后一节, 节号通常最宽。 */
    val sampleSlot: TimeSlot = slots[sampleIndex]

    val headerCardHeight: Dp =
        (rowHeight * slotWeights[sampleIndex] - gridRowGap(scale)).coerceAtLeast(0.dp)

    fun header(spec: GridHeaderSpec): GridHeaderColumn = gridHeaderColumn(
        slots, spec, scale, gridHeaderContentHeight(slots, slotWeights, rowHeight, scale), contentWidth, measurer, density,
    )

    /** 占 [periods] 节课的课程卡高度。 */
    fun courseCardHeight(periods: Int): Dp =
        TimetableViewportPolicy.longBreakCardHeightDp((rowHeight * periods).value, gridRowGap(scale).value).dp

    fun courseCardWidth(headerWidth: Dp): Dp =
        gridDayWidth(contentWidth, headerWidth, dayCount, scale).coerceAtLeast(0.dp)
}

@Composable
internal fun rememberGridPreviewMetrics(): GridPreviewMetrics {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val measurer = rememberTimetableTextMeasurer()
    return remember(context, density, configuration, measurer) {
        val screenWidth = configuration.screenWidthDp
        val screenHeight = configuration.screenHeightDp
        val environment = GridEnvironment.last
            ?.takeIf { env -> env.slots.any { !it.isPlaceholder } }
            ?.resizedTo(screenWidth, screenHeight)
            ?: GridEnvironment.sample(screenWidth, screenHeight)
        val scale = AppPrefs.getGridScale(context)
        val padding = gridOuterPadding(scale, density) * 2
        val mealBand = gridMealBandHeight(AppPrefs.isGridLongBreakSpacing(context), scale, configuration.fontScale)
        GridPreviewMetrics(
            scale = scale,
            cornerRatio = AppPrefs.getGridCornerRatio(context),
            slots = environment.slots,
            slotWeights = environment.slotWeights,
            contentWidth = environment.outerWidth - padding,
            rowHeight = gridRowHeight(
                baseRowHeight = gridBaseRowHeight(
                    contentHeight = environment.outerHeight - padding,
                    reservedHeight = environment.navExtra + mealBand * environment.mealBandCount,
                    slotWeights = environment.slotWeights,
                    scale = scale,
                    adaptive = AppPrefs.isGridAdaptiveHeight(context),
                ),
                scale = scale,
                rowScale = AppPrefs.getGridRowScale(context),
            ),
            dayCount = AppPrefs.getVisibleDays(context).size.coerceAtLeast(1),
            measurer = measurer,
            density = density,
        )
    }
}
