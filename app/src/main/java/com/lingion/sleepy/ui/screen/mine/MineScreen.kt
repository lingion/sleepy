package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.SaveAlt
import com.lingion.sleepy.ui.component.SectionHeader
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsLayout
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable

@Composable
fun MineScreen(
    viewModel: ScheduleViewModel = viewModel(),
    onOpenAllTables: () -> Unit = {},
    onOpenCourseList: () -> Unit = {},
    onOpenPeriodTables: () -> Unit = {},
    onOpenHoliday: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenScheduleDisplay: () -> Unit = {},
    onOpenGeneral: () -> Unit = {},
    onOpenWidgetSettings: () -> Unit = {},
    onOpenReminder: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    updateNoticeVisible: Boolean = false
) {
    val state by viewModel.state.collectAsState()
    val periodTables by viewModel.allPeriodTables.collectAsState()
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass

    Box(
        modifier = Modifier.fillMaxSize().background(colors.background)
    ) {
        // Dock 悬浮底栏: 滚动尾部多留 Dock 总高(FAB 语义, 同今日页)
        val navExtra = com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + navExtra
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: "我的" + 副标题
            item {
                Column {
                    Text(
                        text = stringResource(R.string.tab_mine),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.mine_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // 数据统计卡
            item {
                StatsCard(
                    tableCount = state.tables.size,
                    // 与 CourseListScreen 同口径: 同名课程一组, 空名按 groupId 区分
                    courseCount = state.courses
                        .distinctBy { it.courseName.ifBlank { "#${it.groupId}" } }
                        .size,
                    periodTableCount = periodTables.size,
                    onOpenTables = onOpenAllTables,
                    onOpenCourses = onOpenCourseList,
                    onOpenPeriodTables = onOpenPeriodTables
                )
            }

            item {
                SettingsSection(
                    title = stringResource(R.string.settings_schedule_management),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroup {
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Edit else Icons.Outlined.Edit, label = stringResource(R.string.all_tables), onClick = onOpenAllTables, showTopSeparator = false)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Schedule else Icons.Outlined.Schedule, label = stringResource(R.string.mine_period_tables), onClick = onOpenPeriodTables)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.DateRange else Icons.Outlined.DateRange, label = stringResource(R.string.settings_holidays), onClick = onOpenHoliday)
                    }
                }
            }
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_application),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroup {
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Notifications else Icons.Outlined.Notifications, label = stringResource(R.string.reminder_title), onClick = onOpenReminder, showTopSeparator = false)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Palette else Icons.Outlined.Palette, label = stringResource(R.string.mine_appearance), onClick = onOpenAppearance)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.DateRange else Icons.Outlined.DateRange, label = stringResource(R.string.mine_schedule_settings), onClick = onOpenScheduleDisplay)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Tune else Icons.Outlined.Tune, label = stringResource(R.string.mine_general), onClick = onOpenGeneral)
                        Divider()
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Widgets else Icons.Outlined.Widgets, label = stringResource(R.string.mine_widget), onClick = onOpenWidgetSettings)
                    }
                }
            }
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_data),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroup {
                        SettingsItem(icon = if (isLiquidGlass) Icons.Filled.SaveAlt else Icons.Outlined.SaveAlt, label = stringResource(R.string.settings_backup), onClick = onOpenBackup, showTopSeparator = false)
                    }
                }
            }
            item {
                SettingsGroup {
                    SettingsItem(icon = if (isLiquidGlass) Icons.Filled.Info else Icons.Outlined.Info, label = stringResource(R.string.about_title), onClick = onOpenAbout, highlighted = updateNoticeVisible, showTopSeparator = false)
                }
            }

        }
    }
}

@Composable
private fun StatsCard(
    tableCount: Int,
    courseCount: Int,
    periodTableCount: Int,
    onOpenTables: () -> Unit,
    onOpenCourses: () -> Unit,
    onOpenPeriodTables: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val cardShape = if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large
    Row(
        modifier = Modifier.fillMaxWidth().clip(cardShape).background(colors.surfaceContainer).padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 三个统计格分别进入所有课表、课程清单和作息表管理。
        StatItem(value = tableCount.toString(), label = stringResource(R.string.mine_stat_tables), onClick = onOpenTables)
        Divider(vertical = true)
        StatItem(value = courseCount.toString(), label = stringResource(R.string.mine_stat_courses), onClick = onOpenCourses)
        Divider(vertical = true)
        StatItem(value = periodTableCount.toString(), label = stringResource(R.string.mine_stat_period_tables), onClick = onOpenPeriodTables)
    }
}

@Composable
private fun StatItem(value: String, label: String, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) Modifier
            .clip(SleepyTheme.shapes.medium)
            .noRippleClickable(onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
        else Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(text = value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = colors.primary)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

@Composable
// isLast / trailing 死参数已删（函数体从未读取 isLast; trailing 无任何调用方传值）
private fun SettingsItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit = {},
    subtitle: String? = null,
    highlighted: Boolean = false,
    showTopSeparator: Boolean = true,
) {
    if (SettingsLayout.isGlasmioSettings) {
        // Every navigation entry keeps its original themed icon. Only the disclosure
        // accessory is rendered by SettingsListRow; the icon itself has no background.
        com.lingion.sleepy.ui.component.SettingsListRow(
            title = label,
            leading = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp),
                )
            },
            onClick = onClick,
            subtitle = subtitle,
            showTopSeparator = showTopSeparator,
            showDisclosure = true,
            titleColor = if (highlighted) io.github.neoruaa.glasmio.core.LocalGlassColors.current.accent else androidx.compose.ui.graphics.Color.Unspecified,
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isLiquidGlass) Modifier.heightIn(min = if (subtitle == null) 52.dp else 68.dp) else Modifier)
            .background(if (highlighted) colors.primary.copy(alpha = 0.10f) else colors.surfaceContainer)
            .noRippleClickable(onClick)
            .padding(horizontal = 16.dp, vertical = if (isLiquidGlass) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLiquidGlass) {
            Icon(icon, null, tint = colors.primary, modifier = Modifier.size(23.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(SleepyTheme.shapes.medium)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        if (isLiquidGlass) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    isLiquidGlass: Boolean,
    content: @Composable () -> Unit,
) {
    if (isLiquidGlass) {
        Column(modifier = Modifier.fillMaxWidth()) {
            com.lingion.sleepy.ui.component.SettingsSectionTitle(title)
            content()
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(title)
            content()
        }
    }
}

@Composable
private fun Divider(vertical: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val startInset = if (LocalUiStyle.current == UiStyle.LiquidGlass) 55.dp else 72.dp
    if (vertical) androidx.compose.material3.VerticalDivider(Modifier.height(36.dp).width(1.dp), color = colors.outline.copy(alpha = SleepyTheme.Alpha.hairline))
    else if (LocalUiStyle.current == UiStyle.LiquidGlass) return
    else androidx.compose.material3.HorizontalDivider(Modifier.padding(start = startInset), color = colors.outline.copy(alpha = SleepyTheme.Alpha.hairline))
}

@Composable
private fun SettingsGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (SettingsLayout.isGlasmioSettings) {
        SettingsGroupedList(content)
        return
    }
    val groupShape = if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large
    Column(
        modifier = Modifier.fillMaxWidth().clip(groupShape).background(MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}
