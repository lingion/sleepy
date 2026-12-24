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
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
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
 * SectionHeader 分组标题 / SettingsCard 折叠卡 / DisplayModeOption 单选项 / SettingToggleRow 开关行。
 * SettingsFlatCard: 不折叠的平铺卡 — 内容只是简单选择或单个开关的设置项专用(用户 2026-09-03 指令:
 * 双选/三选纯选择、单开关项禁折叠, 直接露出)。
 */

@Composable
fun SectionHeader(title: String, subtitle: String? = null) {
    if (SettingsLayout.isGlasmioSettings) {
        io.github.neoruaa.glasmio.ui.GlasmioSectionTitle(title)
        if (!subtitle.isNullOrBlank()) {
            io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter(subtitle)
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
        Text(title, style = SettingsLayout.headingStyle, color = colors.onBackground)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
        }
    }
}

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
    val cardShape = if (isLiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large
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
                Text(text = title, style = SettingsLayout.headingStyle, color = colors.onSurface)
            }
            AccordionContent(expanded) {
                Column(
                    Modifier.padding(
                        start = SettingsLayout.cardInset,
                        end = SettingsLayout.cardInset,
                        top = SettingsLayout.headerGap,
                        bottom = SettingsLayout.cardInset,
                    )
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * 平铺设置卡：空间足够时标题与选项同行；窄屏或大字体时选项换行，极长选项改为单选行。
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
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val measurer = rememberTextMeasurer()
                                val labelWidths = options.map { label ->
                                    with(LocalDensity.current) {
                                        measurer.measure(AnnotatedString(label), MaterialTheme.typography.labelLarge)
                                            .size.width.toDp()
                                    }
                                }
                                val requiredWidth = ((labelWidths.maxOrNull() ?: 0.dp) + 28.dp) * options.size
                                if (requiredWidth <= maxWidth) {
                                    SegmentedSwitcher(
                                        options = options.mapIndexed { index, label -> index to label },
                                        selected = selectedKey,
                                        onSelect = onSelect,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        dbgTagPrefix = dbg,
                                    )
                                } else {
                                    Column(Modifier.fillMaxWidth()) {
                                        options.forEachIndexed { index, label ->
                                            if (index > 0) {
                                                androidx.compose.foundation.layout.Box(
                                                    Modifier.fillMaxWidth().height(1.dp)
                                                        .background(LocalGlassColors.current.separator.copy(alpha = .65f)),
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth()
                                                    .heightIn(min = SettingsLayout.minRowHeight)
                                                    .selectable(
                                                        selected = selectedKey == index,
                                                        role = Role.RadioButton,
                                                        onClick = { onSelect(index) },
                                                    )
                                                    .then(dbg?.let { Modifier.dbgTag("$it#$index", text = label, role = "radio") } ?: Modifier)
                                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(label, modifier = Modifier.weight(1f), style = SettingsLayout.itemStyle,
                                                    color = if (selectedKey == index) LocalGlassColors.current.accent else MaterialTheme.colorScheme.onSurface)
                                                if (selectedKey == index) {
                                                    Icon(Icons.Outlined.Check, null, tint = LocalGlassColors.current.accent,
                                                        modifier = Modifier.padding(start = SettingsLayout.controlGap).size(20.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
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
    val cardShape = if (isLiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large
    val backing = rememberGlassMaterialScope(cardShape)
    Column(
        // The backing owns its rounded shape; a lifted glass lens may overflow it.
        modifier = Modifier.fillMaxWidth()
            .then(if (isLiquidGlass) Modifier else Modifier.clip(cardShape))
            .glassSurfaceBackground(colors.surfaceContainer, cardShape, materialScope = backing)
            .padding(horizontal = SettingsLayout.cardInset, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsLayout.headerGap),
    ) {
        GlassMaterialContent(backing) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val titleStyle = SettingsLayout.headingStyle
                val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                val labelSizes = options.map { measurer.measure(AnnotatedString(it), labelStyle).size }
                val tabWidth = with(density) {
                    ((labelSizes.maxOfOrNull { it.width } ?: 0).toDp() + 32.dp) * options.size + 8.dp
                }
                val titleWidth = with(density) { measurer.measure(AnnotatedString(title), titleStyle).size.width.toDp() }
                val controlHeight = with(density) {
                    val minimum = if (LocalUiStyle.current == UiStyle.LiquidGlass) 48.dp else 44.dp
                    ((labelSizes.maxOfOrNull { it.height } ?: 0).toDp() + 16.dp).coerceAtLeast(minimum)
                }
                val inline = options.isNotEmpty() && titleWidth + SettingsLayout.controlGap + tabWidth <= maxWidth
                val choices: @Composable (Modifier) -> Unit = { modifier ->
                    if (tabWidth <= maxWidth) {
                        SegmentedSwitcher(
                            options = options.mapIndexed { i, label -> i to label },
                            selected = selectedKey,
                            onSelect = onSelect,
                            modifier = modifier.height(controlHeight),
                            containerColor = colors.surfaceContainerHighest,
                            dbgTagPrefix = dbg,
                        )
                    } else {
                        // Long translations / large fonts must remain readable and selectable.
                        Column(Modifier.fillMaxWidth()) {
                            options.forEachIndexed { index, label ->
                                DisplayModeOption(
                                    label = label,
                                    subtitle = "",
                                    selected = index == selectedKey,
                                    onClick = { onSelect(index) },
                                    showTopSeparator = index > 0,
                                    dbg = dbg?.let { "$it#$index" },
                                )
                            }
                        }
                    }
                }
                if (inline) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = SettingsLayout.minRowHeight),
                        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, style = titleStyle, color = colors.onSurface, modifier = Modifier.weight(1f))
                        choices(Modifier.width(tabWidth))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.headerGap)) {
                        Text(title, style = titleStyle, color = colors.onSurface)
                        if (options.isNotEmpty()) choices(Modifier.fillMaxWidth())
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = SettingsLayout.descriptionStyle, color = colors.onSurfaceVariant)
            }
            content()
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
            .padding(horizontal = LocalMaterialOptionRowInset.current, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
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
            .padding(horizontal = LocalMaterialOptionRowInset.current, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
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
        modifier = Modifier.padding(horizontal = SettingsLayout.dividerInset),
        color = SettingsLayout.separatorColor(),
    )
}
