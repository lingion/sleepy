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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.ui.component.CopyNameDialog
import com.lingion.sleepy.ui.component.SettingsGroupedList
import androidx.compose.foundation.layout.navigationBarsPadding
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit

/**
 * 独立时间节次表管理页(issue#40 设计 §4.1) — 我的页入口, 只管时间表增删改查,
 * 不混入课程编辑。列表显示各时间表 + "已绑定 N 张课表"(§4.1 树形图)。
 *
 * @param onOpenEdit 进入某张时间表的编辑页(编辑/复制既有表)
 * @param onCreateNew 立即进入新建编辑页；数据库初始化由目的地负责。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PeriodTablesScreen(
    onBack: () -> Unit,
    onOpenEdit: (Long) -> Unit,
    onCreateNew: () -> Unit,
    viewModel: ScheduleViewModel = viewModel()
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val livePeriodTables by viewModel.allPeriodTables.collectAsState()
    val liveTables by viewModel.state.collectAsState()
    val periodTables = com.lingion.sleepy.ui.nav.rememberNavigationEntrySnapshot(livePeriodTables)
    val tables = com.lingion.sleepy.ui.nav.rememberNavigationEntrySnapshot(liveTables)

    // v1.0.56 T7: 删除入口迁至编辑页底部 — 本页不再持有删除弹窗/绑定拦截状态
    // v1.0.56 T8: 复制先命名, 确认后才落库; 复制成功留在管理页
    var copyTarget by remember { mutableStateOf<PeriodTableEntity?>(null) }
    var copyName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.all_period_tables)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), onClick = onBack, modifier = Modifier)
                    } else {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                )
            )
        },
        containerColor = colors.background
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = SettingsLayout.pageInset)
        ) {
            val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = padding.calculateTopPadding() + SettingsLayout.pageInset,
                    bottom = SettingsLayout.pageInset,
                ),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)
            ) {
                items(periodTables, key = { it.id }) { pt ->
                    val openEdit = { onOpenEdit(pt.id) }
                    val copy: () -> Unit = {
                        scope.launch {
                            val suggested = viewModel.suggestPeriodTableCopyName(pt.id)
                            if (suggested != null) {
                                copyTarget = pt
                                copyName = suggested
                            }
                        }
                    }
                    if (SettingsLayout.isGlasmioSettings) {
                        SettingsGroupedList {
                            SettingsListRow(
                                title = pt.name,
                                subtitle = stringResource(R.string.period_table_bound_count, pt.boundCount(tables.tables)),
                                onClick = openEdit,
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                        GlasmioIsolatedIconButton(
                                            icon = Icons.Rounded.Edit,
                                            contentDescription = stringResource(R.string.edit_table_title),
                                            onClick = openEdit,
                                            tint = colors.onSurfaceVariant,
                                        )
                                        GlasmioIsolatedIconButton(
                                            icon = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.period_table_copy),
                                            onClick = copy,
                                            tint = colors.onSurfaceVariant,
                                        )
                                    }
                                },
                                showTopSeparator = false,
                                showDisclosure = false,
                            )
                        }
                    } else Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (isLiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
                            .background(colors.surfaceContainer)
                            .padding(SettingsLayout.cardInset),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pt.name,
                                style = SettingsLayout.itemStyle.copy(fontWeight = FontWeight.Medium),
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.period_table_bound_count, pt.boundCount(tables.tables)),
                                style = SettingsLayout.descriptionStyle,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(
                                    icon = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.edit_table_title),
                                    onClick = openEdit,
                                    tint = colors.onSurfaceVariant,
                                )
                            } else {
                                IconButton(onClick = { onOpenEdit(pt.id) }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit_table_title), tint = colors.onSurfaceVariant)
                                }
                            }
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(
                                    icon = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.period_table_copy),
                                    onClick = copy,
                                    tint = colors.onSurfaceVariant,
                                )
                            } else {
                                IconButton(onClick = copy) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.period_table_copy), tint = colors.onSurfaceVariant)
                                }
                            }
                        }
                        // v1.0.56 T7: 删除键从列表行挪到编辑页底部(用户 2026-09-16);
                        // 行内只留 编辑+复制, 删除弹窗与绑定拦截逻辑整体迁至 PeriodTableEditScreen
                    }
                }
            }
            SleepyGlassActionButton(
                onClick = onCreateNew,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = SleepyTheme.Spacing.sm),
                shape = glassButtonShape(SleepyTheme.Buttons.shape)
            ) {
                Icon(if (glasmioChromeEnabled()) Icons.Rounded.Add else Icons.Outlined.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(SleepyTheme.Spacing.xs))
                Text(stringResource(R.string.period_table_new))
            }
        }
    }

    copyTarget?.let { target ->
        val candidate = copyName.trim()
        val nameTaken = candidate.isNotBlank() && TimeTableUtils.isTableNameTaken(
            candidate,
            tables.tables.map { it.name },
            periodTables.map { it.name }
        )
        CopyNameDialog(
            title = stringResource(R.string.period_table_copy_dialog_title),
            name = copyName,
            onNameChange = { copyName = it },
            nameLabel = stringResource(R.string.period_table_name_label),
            nameTaken = nameTaken,
            onDismiss = { copyTarget = null },
            onConfirm = {
                scope.launch {
                    // The repository rechecks names if lists changed while the form was open.
                    val newId = viewModel.copyPeriodTableAs(target.id, candidate)
                    if (newId > 0) copyTarget = null
                }
            },
            tagPrefix = "period_copy",
        )
    }
}

/** 绑定数 = time_tables 里 periodTableId 指向本表的行数(与 DAO boundTableCount 同口径, 用已加载列表算免额外查询) */
private fun PeriodTableEntity.boundCount(tables: List<com.lingion.sleepy.data.entity.TimeTableEntity>): Int =
    tables.count { it.periodTableId == id }
