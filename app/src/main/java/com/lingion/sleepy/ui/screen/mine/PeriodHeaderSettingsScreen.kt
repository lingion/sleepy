package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.ui.theme.noRippleGlassClickable
import com.lingion.sleepy.ui.component.liquidglass.glassControl
import com.lingion.sleepy.ui.component.liquidglass.controlFill
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassSlider
import com.lingion.sleepy.ui.component.liquidglass.liquidGlassControlsEnabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.PERIOD_HEADER_CARD_PAD_DP
import com.lingion.sleepy.ui.component.PeriodHeaderAdaptiveFont
import com.lingion.sleepy.ui.component.PeriodHeaderCellContent
import com.lingion.sleepy.ui.component.SettingsFlatCard
import com.lingion.sleepy.ui.component.SettingsFooter
import com.lingion.sleepy.ui.component.SettingToggleRow
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.TimeSlot
import com.lingion.sleepy.ui.component.legacyHeaderAxis
import com.lingion.sleepy.ui.component.periodHeaderColumnSize
import com.lingion.sleepy.ui.component.threeLineWidthDp
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimetableViewportPolicy
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodHeaderSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val continuousGlassInput = liquidGlassControlsEnabled()
    var layout by remember { mutableStateOf(AppPrefs.getPeriodHeaderLayout(context)) }
    var style by remember { mutableStateOf(AppPrefs.getPeriodHeaderStyle(context)) }
    // 幽灵基线 (需求 2026-10-29 用户定义原话语义, spec §3.1 第七站点): 进页时刻
    // 一次性捕获, 现值态从基线初始化; 基线绝不接 setter (松手即落 AppPrefs)。
    val hangingBaseline = remember { AppPrefs.getPeriodHeaderHanging(context) }
    var hangingUnits by remember { mutableStateOf(hangingBaseline) }
    var showX by remember { mutableStateOf(AppPrefs.isPeriodHeaderShowX(context)) }
    var hideTime by remember { mutableStateOf(AppPrefs.isPeriodHeaderHideTime(context)) }
    val fontScaleBaseline = remember { AppPrefs.getPeriodHeaderFontScale(context) }
    val widthScaleBaseline = remember { AppPrefs.getPeriodHeaderWidthScale(context) }
    var fontScale by remember { mutableFloatStateOf(fontScaleBaseline) }
    var widthScale by remember { mutableFloatStateOf(widthScaleBaseline) }
    var timeAlignment by remember { mutableStateOf(AppPrefs.getPeriodHeaderTimeAlignment(context)) }

    com.lingion.sleepy.ui.component.SleepySubpageScaffold(
        title = stringResource(R.string.appearance_period_header),
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SettingsLayout.pageInset,
                end = SettingsLayout.pageInset,
                top = padding.calculateTopPadding() + SettingsLayout.pageInset,
                bottom = padding.calculateBottomPadding() + SettingsLayout.pageInset,
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap),
        ) {
            item {
                HeaderStylePreviews(
                    layout = layout,
                    selectedStyle = style,
                    hangingUnits = hangingUnits,
                    showX = showX,
                    hideTime = hideTime,
                    timeAlignment = timeAlignment,
                    fontScale = fontScale,
                    widthScale = widthScale,
                    onStyleSelected = {
                        style = it
                        AppPrefs.setPeriodHeaderStyle(context, it)
                    },
                )
            }
            item {
                SettingsFlatCard(
                    title = stringResource(R.string.appearance_header_layout),
                    options = listOf(stringResource(R.string.appearance_layout_legacy), stringResource(R.string.appearance_layout_three_line)),
                    selectedKey = if (layout == "three_line") 1 else 0,
                    onSelect = { index ->
                        layout = if (index == 1) "three_line" else "legacy"
                        AppPrefs.setPeriodHeaderLayout(context, layout)
                    },
                )
            }
            item {
                Column {
                    DisplaySettingsGroup(richContent = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SteppedDisplaySlider(
                                label = stringResource(R.string.appearance_text_size),
                                read = { fontScale }, write = { fontScale = it },
                                commit = { AppPrefs.setPeriodHeaderFontScale(context, fontScale) },
                                valueText = { percent(it) },
                                range = AppPrefs.PERIOD_HEADER_SIZE_RANGE, step = 0.05f, initial = fontScaleBaseline,
                            )
                            SteppedDisplaySlider(
                                label = stringResource(R.string.appearance_header_width),
                                read = { widthScale }, write = { widthScale = it },
                                commit = { AppPrefs.setPeriodHeaderWidthScale(context, widthScale) },
                                valueText = { percent(it) },
                                range = AppPrefs.PERIOD_HEADER_SIZE_RANGE, step = 0.05f, initial = widthScaleBaseline,
                            )
                        }
                    }
                    SettingsFooter(stringResource(R.string.appearance_header_size_note))
                }
            }
            item {
                DisplaySettingsGroup {
                    SettingToggleRow(
                        label = stringResource(R.string.appearance_header_show_x),
                        checked = showX,
                        showTopSeparator = false,
                        onCheckedChange = { showX = it; AppPrefs.setPeriodHeaderShowX(context, it) },
                    )
                    // Hiding the time applies only to the legacy two-line header.
                    if (layout == "legacy") {
                        SettingToggleRow(
                            label = stringResource(R.string.appearance_header_hide_time),
                            subtitle = stringResource(R.string.appearance_header_hide_time_sub),
                            checked = hideTime,
                            onCheckedChange = { hideTime = it; AppPrefs.setPeriodHeaderHideTime(context, it) },
                        )
                    }
                    if (layout == "three_line") {
                        com.lingion.sleepy.ui.component.SettingsGroupedContent(
                            horizontalInset = if (SettingsLayout.isGlasmioSettings) SettingsLayout.cardInset else 0.dp,
                            verticalInset = if (SettingsLayout.isGlasmioSettings) SettingsLayout.cardGap else 4.dp,
                        ) {
                            Text(
                                stringResource(R.string.appearance_header_hanging, String.format("%+.1f", hangingUnits)),
                                style = SettingsLayout.itemStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // 幽灵接线 (spec §3.1 单头变体): 拖离进页基线 → 基线刻度出现细条,
                            // 纯装饰零手势零语义, testTag 仅供管线定位; 落库节奏一克不动。
                            GlassSlider(
                                value = hangingUnits,
                                onValueChange = { hangingUnits = if (continuousGlassInput) it else (it * 10f).roundToInt() / 10f },
                                onValueChangeFinished = {
                                    if (continuousGlassInput) hangingUnits = (hangingUnits * 10f).roundToInt() / 10f
                                    AppPrefs.setPeriodHeaderHanging(context, hangingUnits)
                                },
                                valueRange = -1f..1f, steps = 19,
                                initialValue = hangingBaseline, ghostEpsilon = .05f,
                                ghostTag = "header-hanging-ghost",
                            )
                        }
                    }
                }
            }
            if (layout == "legacy") {
                if (!hideTime) {
                    item {
                        SettingsFlatCard(
                            title = stringResource(R.string.appearance_header_time_alignment),
                            options = listOf(stringResource(R.string.appearance_header_alignment_dash), stringResource(R.string.appearance_header_alignment_center)),
                            selectedKey = if (timeAlignment == "center") 1 else 0,
                            onSelect = { index ->
                                timeAlignment = if (index == 1) "center" else "dash"
                                AppPrefs.setPeriodHeaderTimeAlignment(context, timeAlignment)
                            },
                        )
                    }
                }
            }
            item {
                ResetAppearanceButton(tag = "header-size-reset", label = R.string.appearance_reset_header_size) {
                    fontScale = 1f
                    widthScale = 1f
                    AppPrefs.setPeriodHeaderFontScale(context, 1f)
                    AppPrefs.setPeriodHeaderWidthScale(context, 1f)
                }
            }
        }
    }
}

@Composable
private fun HeaderStylePreviews(
    layout: String,
    selectedStyle: String,
    hangingUnits: Float,
    showX: Boolean,
    hideTime: Boolean,
    timeAlignment: String,
    fontScale: Float,
    widthScale: Float,
    onStyleSelected: (String) -> Unit,
) {
    val previewSlot = remember {
        TimeSlot(
            label = "12", start = java.time.LocalTime.of(8, 0), end = java.time.LocalTime.of(8, 45),
            displayStart = "08:00", displayEnd = "08:45", nodeStart = 12, nodeEnd = 12,
        )
    }
    val styles = listOf(
        "arabic" to "1  2  3",
        "chinese" to "一  二  三",
        "financial" to "壹  贰  叁",
        "circled" to "①  ②  ③",
        "roman" to "Ⅰ  Ⅱ  Ⅲ",
    )
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // 每种样式按自己的文字包络定宽; 最长样式有最长卡片, 禁截断.
    // legacy 布局同样按实测 (标签/时间串取大) — 与三行式同一精神, 禁硬钉 68dp。
    // 列宽与字号系数走网格同一入口 [periodHeaderColumnSize]。
    // 字号统一 = 同一算法、同一输入 (网格当前行高的卡片内容高 → 高度驱动, 可读区间钳制):
    // 预览与网格共用 forPreview/forColumn 的同一 compute 核心, 圈圈/罗马/汉字全同字号。
    // 谁的内容更长谁的卡片变宽 (contentWidths 已按样式实测), 禁止缩字号迁就。
    val context = LocalContext.current
    val cardHeight = remember {
        TimetableViewportPolicy.previewCardHeightDp(1, AppPrefs.getGridRowScale(context), contentScale = 1f)
    }
    val contentHeight = cardHeight - 2f * PERIOD_HEADER_CARD_PAD_DP
    val previewFont = if (layout == "three_line") {
        PeriodHeaderAdaptiveFont.forPreview(
            cardWidthSp = styles.maxOf { (style, _) ->
                threeLineWidthDp(
                    slots = listOf(previewSlot),
                    headerStyle = style,
                    scale = 1f,
                    measurer = measurer,
                    density = density,
                    hangingUnits = hangingUnits,
                    showX = showX,
                ).value
            },
            cardHeightSp = contentHeight,
        )
    } else null
    val columnSizes = styles.map { (style, _) ->
        periodHeaderColumnSize(
            slots = listOf(previewSlot),
            headerStyle = style,
            scale = 1f,
            measurer = measurer,
            density = density,
            threeLineFont = previewFont,
            hangingUnits = hangingUnits,
            showX = showX,
            hideTime = hideTime,
            centerTime = timeAlignment == "center",
            contentHeightDp = contentHeight,
            totalWidth = LocalConfiguration.current.screenWidthDp.dp,
            fontScale = fontScale,
            widthScale = widthScale,
        )
    }
    // 与网格同一条轴线: 栏宽大于内容时整组文字居中。时间居中模式由单元格自己居中。
    val legacyAxes = if (layout == "three_line" || timeAlignment == "center") null else {
        styles.mapIndexed { index, (style, _) ->
            legacyHeaderAxis(listOf(previewSlot), style, 1f, measurer, density, showX, columnSizes[index])
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.appearance_header_preview), style = SettingsLayout.cardTitleStyle)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            styles.forEachIndexed { styleIndex, (value, label) ->
                Surface(
                    modifier = Modifier
                        .widthIn(min = 76.dp)
                        .glassControl(shape = SleepyTheme.shapes.medium, tint = if (value == selectedStyle) colors.primaryContainer else null)
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                        .noRippleGlassClickable { onStyleSelected(value) },
                    color = if (value == selectedStyle) colors.primaryContainer else controlFill(colors.surfaceContainer),
                    shape = SleepyTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Surface(
                            modifier = Modifier.width(columnSizes[styleIndex].width).height(cardHeight.dp),
                            shape = SleepyTheme.shapes.small,
                            color = colors.surfaceContainerLow,
                        ) {
                            // 与 SingleTimeHeadCell 的 3dp 内边距对齐 — 三行模式的
                            // padding 只由卡片层负责, 两条链必须逐层相等。
                            // 与 SingleTimeHeadCell 的内边距对齐 — 三行模式的
                            // padding 只由卡片层负责, 两条链必须逐层相等 (2026-09-28 令)。
                            Box(modifier = Modifier.padding(PERIOD_HEADER_CARD_PAD_DP.dp)) {
                            PeriodHeaderCellContent(
                                slot = previewSlot,
                                layout = layout,
                                style = value,
                                scale = 1f,
                                hangingUnitsOverride = hangingUnits,
                                showXOverride = showX,
                                sharedFont = previewFont?.scaledBy(columnSizes[styleIndex].textScale),
                                textScale = columnSizes[styleIndex].textScale,
                                hideTimeOverride = hideTime,
                                sharedLegacyAxis = legacyAxes?.get(styleIndex),
                            )
                            }
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (value == selectedStyle) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
