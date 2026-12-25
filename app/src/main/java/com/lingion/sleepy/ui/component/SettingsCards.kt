package com.lingion.sleepy.ui.component

import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.selection.toggleable
import com.lingion.sleepy.ui.theme.noRippleGlassClickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.lingion.sleepy.ui.component.liquidglass.GlassSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.component.liquidglass.glassSurfaceBackground
import com.lingion.sleepy.ui.component.liquidglass.GlassMaterialContent
import com.lingion.sleepy.ui.component.liquidglass.rememberGlassMaterialScope
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon

/**
 * [intentional custom] 官方 M3 无「分组标题+折叠卡+单选行+开关行」组合件;
 * 本文件 = Sleepy 设置页领域封装, 内部全部消费官方组件(Switch/Icon/AnimatedVisibility),
 * 颜色/形状/字体全部走 MaterialTheme 官方 token。
 *
 * 设置页公共卡片组件 — 自 AppearanceScreen 抽出(外观/通用两页共用):
 * SettingsCard 折叠卡 / DisplayModeOption 单选项 / SettingToggleRow 开关行。
 * SettingsFlatCard: 不折叠的平铺卡 — 内容只是简单选择或单个开关的设置项专用(用户 2026-09-03 指令:
 * 双选/三选纯选择、单开关项禁折叠, 直接露出)。
 */

@Composable
fun SettingsCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    // ui-ops 语义身份(屏前缀_控件语义), null = 不打标(既有调用点行为不变)
    dbg: String? = null,
    content: @Composable () -> Unit,
) {
    if (SettingsLayout.isGlasmioSettings) {
        val stateDescription = androidx.compose.ui.res.stringResource(
            if (expanded) R.string.accordion_expanded else R.string.accordion_collapsed,
        )
        SettingsGroupedList {
            SettingsPreferenceEntry(
                title = title,
                modifier = (dbg?.let { Modifier.dbgTag(it, text = title, role = "button") } ?: Modifier)
                    .semantics { this.stateDescription = stateDescription },
                onClick = onToggle,
                trailing = {
                    SfIcon(
                        if (expanded) "chevron.up" else "chevron.down",
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        size = 17.dp,
                        tint = LocalGlassColors.current.tertiaryContent,
                    )
                },
                showTopSeparator = false,
            )
            // AnimatedVisibility's content is measured as a single Layout; multiple
            // emitted settings rows otherwise overlap at the same origin. Give its
            // children the vertical list parent they need, matching the non-Glasmio path.
            AccordionContent(expanded = expanded) {
                Column(Modifier.fillMaxWidth()) { content() }
            }
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    val cardShape = if (isLiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large
    val backing = rememberGlassMaterialScope(cardShape)
    Column(
        modifier = Modifier.fillMaxWidth().clip(cardShape)
            .glassSurfaceBackground(colors.surfaceContainer, cardShape, materialScope = backing),
        verticalArrangement = Arrangement.Top
    ) {
        GlassMaterialContent(backing) {
            AccordionHeader(
                expanded = expanded,
                onToggle = onToggle,
                modifier = dbg?.let { Modifier.dbgTag(it, text = title, role = "button") } ?: Modifier,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.padding(vertical = 8.dp),
                    style = SettingsLayout.itemStyle,
                    color = colors.onSurface,
                )
            }
            AccordionContent(expanded) {
                // 每个内容块自带上下 12dp，卡片底部不再补一层。
                Column(
                    Modifier.padding(
                        start = SettingsLayout.cardInset,
                        end = SettingsLayout.cardInset,
                    )
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * 平铺设置卡：标题在上、说明在中、选项独占一行撑满，两种风格一致；极长选项改为单选行。
 * 用于内容为纯选项选择或单个开关的设置项; 有滑杆/多段逻辑的仍用 SettingsCard 折叠。
 * options 为空 = 单开关卡, 由 content 自行露出开关。
 */
@Composable
fun SettingsFlatCard(
    title: String,
    subtitle: String? = null,
    options: List<String> = emptyList(),
    selectedKey: Int = 0,
    onSelect: (Int) -> Unit = {},
    // ui-ops: 非空 = 内嵌分段每段注册 "<dbg>#<index>"(带选项文本), null 不打标
    dbg: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    if (SettingsLayout.isGlasmioSettings) {
        SettingsGroupedList(allowOverflow = options.isNotEmpty()) {
            SettingsPreferenceEntry(
                title = title,
                modifier = dbg?.let { Modifier.dbgTag(it, text = title, role = "button") } ?: Modifier,
                description = subtitle?.takeIf { it.isNotBlank() },
                content = if (options.isNotEmpty()) {
                    {
                        Column(Modifier.fillMaxWidth().padding(top = SettingsLayout.controlGap)) {
                            SettingsChoiceControl(
                                options = options.mapIndexed { index, label -> index to label },
                                selected = selectedKey,
                                onSelect = onSelect,
                                dbgTagPrefix = dbg,
                            )
                            content()
                        }
                    }
                } else null,
                showTopSeparator = false,
            )
            if (options.isEmpty()) content()
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    val cardShape = if (isLiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large
    val backing = rememberGlassMaterialScope(cardShape)
    Column(
        // The backing owns its rounded shape; a lifted glass lens may overflow it.
        modifier = Modifier.fillMaxWidth()
            .then(if (isLiquidGlass) Modifier else Modifier.clip(cardShape))
            .glassSurfaceBackground(colors.surfaceContainer, cardShape, materialScope = backing)
            .padding(horizontal = SettingsLayout.cardInset, vertical = SettingsLayout.rowInset),
        verticalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
    ) {
        GlassMaterialContent(backing) {
            Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                Text(title, style = SettingsLayout.itemStyle, color = colors.onSurface)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
                }
            }
            if (options.isNotEmpty()) {
                SettingsChoiceControl(
                    options = options.mapIndexed { index, label -> index to label },
                    selected = selectedKey,
                    onSelect = onSelect,
                    dbgTagPrefix = dbg,
                )
            }
            content()
        }
    }
}

/** 简单文字选项的重载，规则见下方同名组件。 */
@JvmName("SettingsChoiceControlPairs")
@Composable
fun <T> SettingsChoiceControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    onPage: Boolean = false,
    dbgTagPrefix: String? = null,
) {
    SettingsChoiceControl(
        options = options.map { SegmentOption(it.first, it.second) },
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
        onPage = onPage,
        dbgTagPrefix = dbgTagPrefix,
    )
}

/**
 * 设置与编辑页唯一的多选一控件：永远独占一行撑满；任一选项在等宽分段里放不下时，
 * 整组改为单选行，文字不截断。[onPage] 表示直接铺在页面上，否则视为位于卡片内。
 */
@Composable
fun <T> SettingsChoiceControl(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    onPage: Boolean = false,
    dbgTagPrefix: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        val badgeStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
        val labelSizes = options.map { measurer.measure(AnnotatedString(it.label), labelStyle, softWrap = false).size }
        val segmentWidth = with(density) {
            options.mapIndexed { index, option ->
                // 徽标 = 文字 + 左右各 4dp 内距 + 与标签间 4dp 间隔
                val badgeWidth = option.badge?.let {
                    measurer.measure(AnnotatedString(it), badgeStyle, softWrap = false).size.width.toDp() + 12.dp
                } ?: 0.dp
                labelSizes[index].width.toDp() + badgeWidth
            }.maxOrNull() ?: 0.dp
        }
        val fits = (segmentWidth + 12.dp) * options.size + 8.dp <= maxWidth
        if (fits) {
            val labelHeight = with(density) { (labelSizes.maxOfOrNull { it.height } ?: 0).toDp() }
            SegmentedSwitcher(
                options = options,
                selected = selected,
                onSelect = onSelect,
                modifier = Modifier.fillMaxWidth().then(
                    if (isLiquidGlass) Modifier
                    else Modifier.height((labelHeight + 16.dp).coerceAtLeast(44.dp))
                ),
                trackHeight = 44.dp,
                containerColor = if (onPage) null else colors.surfaceContainerHighest,
                dbgTagPrefix = dbgTagPrefix,
            )
        } else if (onPage) {
            SettingsGroupedList {
                Column(Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.cardInset)) {
                    SettingsChoiceRows(options, selected, onSelect, dbgTagPrefix)
                }
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                SettingsChoiceRows(options, selected, onSelect, dbgTagPrefix)
            }
        }
    }
}

@Composable
private fun <T> SettingsChoiceRows(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    dbgTagPrefix: String?,
) {
    val glassRows = SettingsLayout.isGlasmioSettings
    options.forEachIndexed { index, option ->
        val isSelected = option.value == selected
        val tag = dbgTagPrefix?.let { "$it#$index" }
        if (!glassRows) {
            DisplayModeOption(
                label = option.label,
                subtitle = option.badge.orEmpty(),
                selected = isSelected,
                onClick = { onSelect(option.value) },
                showTopSeparator = index > 0,
                dbg = tag,
            )
        } else {
            val glassColors = LocalGlassColors.current
            if (index > 0) {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().height(1.dp)
                        .background(glassColors.separator.copy(alpha = SleepyTheme.Alpha.inactive)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = SettingsLayout.minRowHeight)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option.value) },
                    )
                    .then(tag?.let { Modifier.dbgTag(it, text = option.label, role = "radio") } ?: Modifier)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        option.label,
                        style = SettingsLayout.itemStyle,
                        color = if (isSelected) glassColors.accent else MaterialTheme.colorScheme.onSurface,
                    )
                    option.badge?.let {
                        Text(it, style = SettingsLayout.descriptionStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (isSelected) {
                    Icon(
                        Icons.Outlined.Check, null, tint = glassColors.accent,
                        modifier = Modifier.padding(start = SettingsLayout.controlGap).size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun DisplayModeOption(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    showTopSeparator: Boolean = true,
    // ui-ops 语义身份(屏前缀_控件语义), null = 不打标(既有调用点行为不变)
    dbg: String? = null,
) {
    if (SettingsLayout.isGlasmioSettings) {
        val colors = LocalGlassColors.current
        SettingsPreferenceEntry(
            title = label,
            description = subtitle.takeIf { it.isNotBlank() },
            modifier = (dbg?.let { Modifier.dbgTag(it, text = label, role = "radio") } ?: Modifier)
                .semantics { this.selected = selected },
            onClick = onClick,
            showTopSeparator = showTopSeparator,
            titleColor = if (selected) colors.accent else androidx.compose.ui.graphics.Color.Unspecified,
            trailing = {
                if (selected) SfIcon("checkmark", contentDescription = null, size = 17.dp, tint = colors.accent)
            },
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    // MD3E (Task 7b): 选中态色彩/徽标切换统一走 motionScheme — 文字色 fastEffects
    // 缓动, Check 徽标弹入弹出吃 popup mini 家族 (与 T6 徽标/幽灵同族)。
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "displayModeOptionLabel",
    )
    if (showTopSeparator) MaterialRowSeparator()
    Row(
        modifier = Modifier.fillMaxWidth().noRippleGlassClickable(onClick)
            .then(dbg?.let { Modifier.dbgTag(it, text = label, role = "radio") } ?: Modifier)
            .semantics { this.selected = selected }
            .heightIn(min = SettingsLayout.minRowHeight)
            .padding(horizontal = LocalMaterialOptionRowInset.current),
        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = SettingsLayout.rowInset), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
            Text(text = label, style = SettingsLayout.itemStyle, color = labelColor)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
            }
        }
        AnimatedVisibility(
            visible = selected,
            enter = sleepyPopupEnter(),
            exit = sleepyPopupExit(),
            modifier = Modifier.testTag("display-mode-check"),
        ) {
            // 徽标只伴随 selected 态存在 (含退场插帧), tint 恒 primary — 显隐交 popup 家族。
            Icon(Icons.Outlined.Check, null, tint = colors.primary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    showTopSeparator: Boolean = true,
    // ui-ops 语义身份(屏前缀_控件语义), null = 不打标(既有调用点行为不变)
    dbg: String? = null,
) {
    if (SettingsLayout.isGlasmioSettings) {
        val colors = LocalGlassColors.current
        SettingsPreferenceEntry(
            title = label,
            description = subtitle?.takeIf { it.isNotBlank() },
            trailing = {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = dbg?.let { Modifier.dbgTag(it, text = label, role = "switch") } ?: Modifier,
                )
            },
            onClick = { onCheckedChange(!checked) },
            showTopSeparator = showTopSeparator,
            titleColor = colors.content,
            onClickRole = Role.Switch,
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off,
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    if (showTopSeparator) MaterialRowSeparator()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = SettingsLayout.minRowHeight)
            .padding(horizontal = LocalMaterialOptionRowInset.current),
        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = SettingsLayout.rowInset), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
            Text(text = label, style = SettingsLayout.itemStyle, color = colors.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange,
            modifier = Modifier.then(dbg?.let { Modifier.dbgTag(it, text = label, role = "switch") } ?: Modifier))
    }
}

/** 经典样式下设置行之间的分隔线, 与 SettingsListRow 同一画法。 */
@Composable
private fun MaterialRowSeparator() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = LocalMaterialOptionRowInset.current),
        color = SettingsLayout.separatorColor(),
    )
}

/** Form card: one bold title, optional description, then its fields. Not clipped, so a lifted glass lens may overflow. */
@Composable
fun SettingsFormCard(title: String, subtitle: String = "", content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, SettingsLayout.groupShape())
            .padding(SettingsLayout.cardInset),
        verticalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
            Text(title, style = SettingsLayout.cardTitleStyle, color = colors.onSurface)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
            }
        }
        content()
    }
}
