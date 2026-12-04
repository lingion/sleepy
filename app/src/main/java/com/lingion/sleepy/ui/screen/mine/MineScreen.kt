package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.BuildConfig
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding
import com.lingion.sleepy.ui.component.SectionHeader
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.component.SettingsSectionTitle
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.AppPrefs
import io.github.neoruaa.glasmio.core.LocalGlassColors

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
    updateNoticeVisible: Boolean = false,
) {
    val state by viewModel.state.collectAsState()
    val periodTables by viewModel.allPeriodTables.collectAsState()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass

    val styleSummary = stringResource(
        if (isLiquidGlass) R.string.dock_theme_liquid_glass else R.string.dock_theme_classic,
    )
    val startViewSummary = when (AppPrefs.getStartView(context)) {
        "full" -> stringResource(R.string.settings_start_view_full)
        "today" -> stringResource(R.string.tab_today)
        else -> stringResource(R.string.settings_start_view_cards)
    }
    val reminderSummary = stringResource(
        if (AppPrefs.isReminderEnabled(context)) R.string.settings_state_on else R.string.settings_state_off,
    )
    val languageSummary = when (AppPrefs.getLanguage(context)) {
        "zh-TW" -> "繁體中文"
        "en" -> "English"
        "ja" -> "日本語"
        "es" -> "Español"
        else -> "简体中文"
    }
    val aboutSummary = if (updateNoticeVisible) {
        stringResource(R.string.settings_update_available_short)
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val navExtra = LocalNavExtraBottomPadding.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SettingsLayout.pageInset,
                end = SettingsLayout.pageInset,
                top = SettingsLayout.pageInset,
                bottom = SettingsLayout.pageInset + navExtra,
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsLayout.sectionGap),
        ) {
            // Header: "我的" + 副标题
            item {
                Column(verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xxs)) {
                    Text(
                        text = stringResource(R.string.tab_mine),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.mine_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            // 紧凑数据速览卡：直达所有课表 / 课程清单 / 作息表，避免与下方设置分组重复
            item {
                StatsCard(
                    tableCount = state.tables.size,
                    courseCount = state.courses
                        .distinctBy { it.courseName.ifBlank { "#${it.groupId}" } }
                        .size,
                    periodTableCount = periodTables.size,
                    onOpenTables = onOpenAllTables,
                    onOpenCourses = onOpenCourseList,
                    onOpenPeriodTables = onOpenPeriodTables,
                )
            }

            // 分组 1：外观与显示
            item {
                MineSettingsSection(
                    title = stringResource(R.string.settings_group_appearance_display),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroupedList {
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.Palette else Icons.Outlined.Palette,
                            label = stringResource(R.string.mine_appearance),
                            detail = styleSummary,
                            onClick = onOpenAppearance,
                            showTopSeparator = false,
                        )
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.ViewWeek else Icons.Outlined.ViewWeek,
                            label = stringResource(R.string.mine_schedule_settings),
                            detail = startViewSummary,
                            onClick = onOpenScheduleDisplay,
                        )
                    }
                }
            }

            // 分组 2：提醒与日程
            item {
                MineSettingsSection(
                    title = stringResource(R.string.settings_group_schedule_reminders),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroupedList {
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                            label = stringResource(R.string.reminder_title),
                            detail = reminderSummary,
                            onClick = onOpenReminder,
                            showTopSeparator = false,
                        )
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.DateRange else Icons.Outlined.DateRange,
                            label = stringResource(R.string.settings_holidays),
                            onClick = onOpenHoliday,
                        )
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.Widgets else Icons.Outlined.Widgets,
                            label = stringResource(R.string.mine_widget),
                            onClick = onOpenWidgetSettings,
                        )
                    }
                }
            }

            // 分组 3：通用与数据
            item {
                MineSettingsSection(
                    title = stringResource(R.string.settings_group_general_data),
                    isLiquidGlass = isLiquidGlass,
                ) {
                    SettingsGroupedList {
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.Tune else Icons.Outlined.Tune,
                            label = stringResource(R.string.mine_general),
                            detail = languageSummary,
                            onClick = onOpenGeneral,
                            showTopSeparator = false,
                        )
                        SettingsItem(
                            icon = if (isLiquidGlass) Icons.Filled.SaveAlt else Icons.Outlined.SaveAlt,
                            label = stringResource(R.string.settings_backup),
                            onClick = onOpenBackup,
                        )
                    }
                }
            }

            // 分组 4：关于
            item {
                SettingsGroupedList {
                    SettingsItem(
                        icon = if (isLiquidGlass) Icons.Filled.Info else Icons.Outlined.Info,
                        label = stringResource(R.string.about_title),
                        detail = aboutSummary,
                        onClick = onOpenAbout,
                        highlighted = updateNoticeVisible,
                        showTopSeparator = false,
                    )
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
    onOpenPeriodTables: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val cardShape = SettingsLayout.groupShape()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceContainer)
            .padding(vertical = SleepyTheme.Spacing.md, horizontal = SleepyTheme.Spacing.xs),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatItem(value = tableCount.toString(), label = stringResource(R.string.mine_stat_tables), onClick = onOpenTables)
        VerticalDivider(
            modifier = Modifier
                .height(36.dp)
                .width(1.dp),
            color = SettingsLayout.separatorColor(),
        )
        StatItem(value = courseCount.toString(), label = stringResource(R.string.mine_stat_courses), onClick = onOpenCourses)
        VerticalDivider(
            modifier = Modifier
                .height(36.dp)
                .width(1.dp),
            color = SettingsLayout.separatorColor(),
        )
        StatItem(value = periodTableCount.toString(), label = stringResource(R.string.mine_stat_period_tables), onClick = onOpenPeriodTables)
    }
}

@Composable
private fun StatItem(value: String, label: String, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xxs),
        modifier = if (onClick != null) {
            Modifier
                .clip(SleepyTheme.shapes.medium)
                .noRippleClickable(onClick)
                .padding(horizontal = SleepyTheme.Spacing.sm, vertical = SleepyTheme.Spacing.xxs)
        } else {
            Modifier.padding(horizontal = SleepyTheme.Spacing.sm, vertical = SleepyTheme.Spacing.xxs)
        },
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit = {},
    subtitle: String? = null,
    detail: String? = null,
    highlighted: Boolean = false,
    showTopSeparator: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val isGlasmio = SettingsLayout.isGlasmioSettings
    SettingsListRow(
        title = label,
        subtitle = subtitle,
        detail = detail,
        leading = {
            if (isGlasmio) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(SleepyTheme.shapes.medium)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        onClick = onClick,
        showTopSeparator = showTopSeparator,
        showDisclosure = true,
        titleColor = when {
            highlighted && isGlasmio -> LocalGlassColors.current.accent
            highlighted -> colors.primary
            else -> Color.Unspecified
        },
    )
}

@Composable
private fun MineSettingsSection(
    title: String,
    isLiquidGlass: Boolean,
    content: @Composable () -> Unit,
) {
    if (isLiquidGlass) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionTitle(title)
            content()
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsLayout.headerGap),
        ) {
            SectionHeader(title)
            content()
        }
    }
}
