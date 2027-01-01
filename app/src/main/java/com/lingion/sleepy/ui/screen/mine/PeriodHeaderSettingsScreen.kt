package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.ui.component.cancelSettingsRowSwipe
import com.lingion.sleepy.ui.component.liquidglass.glassSwitchScrollParent
import com.lingion.sleepy.ui.theme.noRippleGlassClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.ui.component.rememberTimetableTextMeasurer
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.GridHeaderSpec
import com.lingion.sleepy.ui.component.PERIOD_HEADER_CARD_PAD_DP
import com.lingion.sleepy.ui.component.PeriodHeaderCellContent
import com.lingion.sleepy.ui.component.SettingsFlatCard
import com.lingion.sleepy.ui.component.SettingsFooter
import com.lingion.sleepy.ui.component.SettingToggleRow
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsRowDivider
import com.lingion.sleepy.ui.component.periodHeaderCardShape
import com.lingion.sleepy.ui.component.rememberGridPreviewMetrics
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.AppPrefs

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
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().glassSwitchScrollParent(listState),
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
                    spec = GridHeaderSpec(
                        layout = layout,
                        style = style,
                        hangingUnits = hangingUnits,
                        showX = showX,
                        hideTime = hideTime,
                        centerTime = timeAlignment == "center",
                        fontScale = fontScale,
                        widthScale = widthScale,
                    ),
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
                    DisplaySettingsGroup {
                        DisplayBlock {
                            SteppedDisplaySlider(
                                label = stringResource(R.string.appearance_text_size),
                                read = { fontScale }, write = { fontScale = it },
                                commit = { AppPrefs.setPeriodHeaderFontScale(context, fontScale) },
                                valueText = { percent(it) },
                                range = AppPrefs.PERIOD_HEADER_SIZE_RANGE, step = 0.05f, initial = fontScaleBaseline,
                            )
                            SettingsRowDivider()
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
                        DisplayBlock(showTopSeparator = true) {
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

/**
 * 五个样式选项。卡片取网格当前的列宽、行高、字号和圆角, 与网格里的节次卡片一样大;
 * 未选中的样式也用这个大小, 文字放不下时由单元格缩小, 选中后按它自己的列宽显示。
 */
@Composable
private fun HeaderStylePreviews(spec: GridHeaderSpec, onStyleSelected: (String) -> Unit) {
    val styles = listOf(
        "arabic" to "1  2  3",
        "chinese" to "一  二  三",
        "financial" to "壹  贰  叁",
        "circled" to "①  ②  ③",
        "roman" to "Ⅰ  Ⅱ  Ⅲ",
    )
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTimetableTextMeasurer()
    val metrics = rememberGridPreviewMetrics()
    val column = remember(metrics, spec) { metrics.header(spec) }
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelSizes = styles.map { (_, label) -> measurer.measure(label, labelStyle, maxLines = 1).size }
    val labelHeight = with(density) { labelSizes.maxOf { it.height }.toDp() }
    val tileContentWidth = maxOf(60.dp, column.size.width, with(density) { labelSizes.maxOf { it.width }.toDp() })
    Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)) {
        Text(stringResource(R.string.appearance_header_preview), style = SettingsLayout.cardTitleStyle)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            styles.forEach { (value, label) ->
                val selected = value == spec.style
                // 选项用实底, 液态玻璃主题下也不叠玻璃材质: 预览要看清文字和卡片边界
                Surface(
                    modifier = Modifier
                        .testTag("header-style-$value")
                        .cancelSettingsRowSwipe().noRippleGlassClickable { onStyleSelected(value) },
                    color = if (selected) colors.primaryContainer else colors.surfaceContainer,
                    shape = SleepyTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier.padding(SleepyTheme.Spacing.xs).width(tileContentWidth),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xxs),
                    ) {
                        Surface(
                            modifier = Modifier
                                .testTag("header-style-card-$value")
                                .width(column.size.width)
                                .height(metrics.headerCardHeight),
                            shape = periodHeaderCardShape(metrics.scale, metrics.cornerRatio),
                            color = colors.surfaceContainerLow,
                        ) {
                            // 内边距与 SingleTimeHeadCell 相同
                            Box(modifier = Modifier.padding((PERIOD_HEADER_CARD_PAD_DP * metrics.scale).dp)) {
                                PeriodHeaderCellContent(
                                    slot = metrics.sampleSlot,
                                    layout = spec.layout,
                                    style = value,
                                    scale = metrics.scale,
                                    hangingUnitsOverride = spec.hangingUnits,
                                    showXOverride = spec.showX,
                                    sharedFont = column.font,
                                    // 整列对齐只属于选中的样式, 其余样式各自居中
                                    sharedPlacement = if (selected) column.placements?.last() else null,
                                    sharedLegacyAxis = if (selected) column.legacyAxis else null,
                                    hideTimeOverride = spec.hideTime,
                                    centerTimeOverride = spec.centerTime,
                                    textScale = column.size.textScale,
                                )
                            }
                        }
                        Text(
                            text = label,
                            modifier = Modifier.height(labelHeight),
                            style = labelStyle,
                            maxLines = 1,
                            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
