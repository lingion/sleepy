package com.lingion.sleepy.ui.screen.manage

import android.content.Intent
import com.lingion.sleepy.ui.component.SettingsLayout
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.ui.screen.imports.JwImportActivity
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable
import kotlinx.coroutines.launch

@Composable
fun ManagementPage(
    onAddTable: () -> Unit,
    onManualAdd: () -> Unit,
    onEditCurrentTable: () -> Unit,
    onOpenPeriodTables: () -> Unit,
    onExportRequested: () -> Unit,
    onOpenAllTables: () -> Unit,
    viewModel: ScheduleViewModel = viewModel()
) {
    val liveState by viewModel.state.collectAsState()
    val state = com.lingion.sleepy.ui.nav.rememberNavigationEntrySnapshot(liveState)
    val colors = MaterialTheme.colorScheme
    val table = state.currentTable
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importDrafts by rememberImportDrafts()
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    val cardShape = SettingsLayout.groupShape()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Dock 悬浮底栏: 滚动尾部多留 Dock 总高(FAB 语义, 同今日/我的页)
        // contentPadding(非 Modifier.padding): 内容能滚到屏幕边缘自然滑出, 禁列表整体内缩硬裁
        val navExtra = com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = SettingsLayout.pageInset, end = SettingsLayout.pageInset, top = SettingsLayout.pageInset, bottom = SettingsLayout.pageInset + navExtra
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 页首大标题(2026-10-26 用户定令恢复): 底部导航短标签 "Manage" 不动, 页面用全称
            item {
                Text(
                    text = stringResource(R.string.manage_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onBackground
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.surfaceContainer),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .noRippleClickable(enabled = table != null, onClick = onEditCurrentTable)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.manage_current_table),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.primary
                        )
                        Text(
                            text = table?.name ?: stringResource(R.string.manage_no_table),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = if (table != null) {
                                stringResource(R.string.table_info, table.startDate, state.currentWeek, state.courses.size)
                            } else {
                                stringResource(R.string.manage_no_table_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onOpenAllTables,
                        modifier = Modifier
                            .padding(top = if (isLiquidGlass) 8.dp else 4.dp, end = 8.dp)
                            .heightIn(min = 48.dp),
                        shape = if (isLiquidGlass) CircleShape else SleepyTheme.shapes.small
                    ) {
                        Text(
                            text = stringResource(R.string.manage_view_all_tables),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            // 导入页选了「保留草稿」后，只能从这里继续或删除，不能当成无用代码移除。
            if (importDrafts.isNotEmpty()) {
                item(key = "import_drafts") {
                    ImportDraftCard(
                        drafts = importDrafts,
                        onRestore = { id ->
                            context.startActivity(
                                Intent(context, JwImportActivity::class.java)
                                    .putExtra(JwImportActivity.EXTRA_DRAFT_ID, id)
                            )
                        },
                        onDelete = { id ->
                            scope.launch { SleepyApp.get().importDraftRepository.delete(id) }
                        },
                    )
                }
            }

            // 添加课表、添加课程、作息表管理、备份与导出。
            item {
                Column(verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.sm)) {
                    ManageCard(
                        icon = if (isLiquidGlass) Icons.Rounded.FileUpload else Icons.Outlined.FileUpload,
                        title = stringResource(R.string.manage_add_table),
                        subtitle = stringResource(R.string.manage_add_table_sub),
                        onClick = onAddTable
                    )
                    ManageCard(
                        icon = if (isLiquidGlass) Icons.Rounded.Add else Icons.Outlined.Add,
                        title = stringResource(R.string.manage_manual_add),
                        subtitle = stringResource(R.string.manage_manual_add_sub),
                        onClick = onManualAdd
                    )
                    ManageCard(
                        icon = if (isLiquidGlass) Icons.Rounded.Schedule else Icons.Outlined.Schedule,
                        title = stringResource(R.string.manage_period_tables),
                        subtitle = stringResource(R.string.manage_period_tables_sub),
                        onClick = onOpenPeriodTables
                    )
                    ManageCard(
                        icon = if (isLiquidGlass) Icons.Rounded.Share else Icons.Outlined.Share,
                        title = stringResource(R.string.manage_export),
                        subtitle = stringResource(R.string.manage_export_sub),
                        onClick = onExportRequested
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    val cardShape = SettingsLayout.groupShape()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isLiquidGlass) Modifier.heightIn(min = 68.dp) else Modifier)
            .clip(cardShape)
            .background(colors.surfaceContainer)
            .noRippleClickable(onClick)
            .padding(horizontal = 16.dp, vertical = if (isLiquidGlass) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLiquidGlass) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(SleepyTheme.shapes.medium)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = SleepyTheme.Spacing.sm)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = SettingsLayout.secondaryContentColor().copy(alpha = SleepyTheme.Alpha.inactive),
            modifier = Modifier.size(20.dp),
        )
    }
}
