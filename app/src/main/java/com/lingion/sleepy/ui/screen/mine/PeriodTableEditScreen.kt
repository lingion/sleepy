package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.component.CopyNameDialog
import com.lingion.sleepy.ui.component.AccordionHeader
import com.lingion.sleepy.ui.component.AccordionContent
import androidx.compose.foundation.layout.PaddingValues
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.ui.component.TimeSlotEditor
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import androidx.compose.ui.graphics.Color
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 独立时间节次表编辑页(issue#40 设计 §4.2) — 复用 [TimeSlotEditor]:
 * 手动/智慧节次、保存前预览(§5.2 决策 3)、保存写 period_tables + 全部兼容列同步。
 * 编辑保存走 [ScheduleViewModel.updatePeriodTableContent](→ repo.savePeriodTable,
 * 课程行零改动); 取消预览则数据库零改动。
 *
 * @param periodTableId 目标时间表 id(管理页保证已存在; null = 无效直接返回)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PeriodTableEditScreen(
    periodTableId: Long,
    /** issue#40: 本表是否为"新建后直接进入"的未保存表 — 返回(未保存)时整行丢弃, 管理页不留空壳 */
    isNewUnsaved: Boolean = false,
    onBack: () -> Unit,
    onSaved: () -> Unit = onBack,
    onCopied: () -> Unit = onBack,
    onDiscardPending: (() -> Unit)? = null,
    onSaveStarted: () -> Boolean = { true },
    onSaveJob: (kotlinx.coroutines.Job) -> Unit = {},
    viewModel: ScheduleViewModel = viewModel()
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val validationErrorMessage = stringResource(R.string.edit_table_validation_error)
    val courseNodeFormat = stringResource(R.string.course_node_format)
    val periodTables by viewModel.allPeriodTables.collectAsState()
    val scheduleState by viewModel.state.collectAsState()

    val livePeriodTable = periodTables.find { it.id == periodTableId }
    var lastTable by remember(periodTableId) { mutableStateOf<PeriodTableEntity?>(null) }
    SideEffect { livePeriodTable?.let { lastTable = it } }
    val periodTable = livePeriodTable ?: lastTable.takeIf { isNewUnsaved }
    if (periodTable == null) {
        if (isNewUnsaved) {
            com.lingion.sleepy.ui.nav.EditorInitializingPage(
                R.string.period_tables_title, onDiscardPending ?: onBack
            )
            return
        }
        Scaffold(containerColor = colors.background) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.edit_table_not_found), color = colors.onBackground)
            }
        }
        return
    }

    var name by remember(periodTable.id) { mutableStateOf(periodTable.name) }
    var timeSlotsExpanded by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // 预览态: 非 null = 显示确认弹窗; 确认才落库, 取消只清 state(§5.2 用户取消权)
    var pendingPreview by remember { mutableStateOf<TimeTableUtils.PeriodTablePreview?>(null) }
    var pendingSave by remember { mutableStateOf<PeriodTableEntity?>(null) }
    // issue#40: 新建未保存表的丢弃标记 — 用户确认保存后翻 false, 返回不再删行
    var unsavedNew by remember { mutableStateOf(isNewUnsaved) }
    var saving by remember { mutableStateOf(false) }
    // 2026-09-20 用户拍板(issue#40 反馈, aa23a443): 作息表编辑页不再有「作息表」第三 Tab。
    // 绑定只存在于课表→作息表单向; 作息表之间禁绑定/取入, 防循环改写。复制走管理页按钮。
    // 删除前提示绑定课表将保留相同的内置作息。
    var showDeleteConfirm by remember(periodTable.id) { mutableStateOf(false) }
    // v1.0.56 T8: 复制先命名, 确认后才建; 成功后回管理页
    var showCopyDialog by remember(periodTable.id) { mutableStateOf(false) }
    var copyName by remember(periodTable.id) { mutableStateOf("") }
    // v1.0.56 T11: 分享底部弹窗(原生格式/JSON 二选一)
    var showShareSheet by remember(periodTable.id) { mutableStateOf(false) }

    val slotRows = remember(periodTable.id, periodTable.updatedAt, periodTable.timeJson) {
        mutableStateListOf<TimeTableUtils.TimeSlotRow>().apply {
            addAll(TimeTableUtils.parseTimeSlotRows(periodTable.timeJson))
        }
    }
    // issue#23 Task 4: 已存配置仍能 derive 出当前行 → 原样保留; 否则从当前行重推断;
    // 行不可推断 → 最简默认兜底(旧行为)。
    val smartConfig = remember(periodTable.id, periodTable.smartConfigJson) {
        val stored = com.lingion.sleepy.ui.component.decodeSmartPeriodConfig(periodTable.smartConfigJson)
        mutableStateOf(
            com.lingion.sleepy.ui.component.resolveAutoPeriodConfig(slotRows.toList(), stored)
                ?: SmartPeriodConfig(
                    totalPeriods = slotRows.size.coerceAtLeast(1),
                    startTime = slotRows.firstOrNull()?.start?.takeIf { it.isNotBlank() } ?: "08:00"
                )
        )
    }

    val fieldColors = SleepyTheme.fieldColors()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.period_tables_title)) },
                navigationIcon = {
                    val handlePeriodBack: () -> Unit = {
                        if (!saving) {
                            if (unsavedNew && onDiscardPending != null) {
                                onDiscardPending()
                            } else {
                                if (unsavedNew) viewModel.discardNewPeriodTable(periodTableId)
                                onBack()
                            }
                        }
                    }
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            onClick = handlePeriodBack,
                            modifier = Modifier,
                        )
                    } else {
                        IconButton(onClick = handlePeriodBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    val handleCopy: () -> Unit = {
                        scope.launch {
                            val suggested = viewModel.suggestPeriodTableCopyName(periodTable.id)
                            if (suggested != null) {
                                copyName = suggested
                                showCopyDialog = true
                            }
                        }
                    }
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(
                            icon = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.period_table_share_sheet_title),
                            onClick = { showShareSheet = true },
                            modifier = Modifier,
                            tint = colors.onBackground,
                        )
                        GlasmioIsolatedIconButton(
                            icon = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.period_table_copy),
                            onClick = handleCopy,
                            modifier = Modifier,
                            tint = colors.onBackground,
                        )
                    } else {
                        IconButton(onClick = { showShareSheet = true }) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.period_table_share_sheet_title), tint = colors.onBackground)
                        }
                        IconButton(onClick = handleCopy) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.period_table_copy), tint = colors.onBackground)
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SettingsLayout.pageInset,
                end = SettingsLayout.pageInset,
                top = padding.calculateTopPadding() + SettingsLayout.pageInset,
                bottom = padding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)
        ) {

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.extraLarge)
                        .background(colors.surfaceContainer)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    androidx.compose.material3.TextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.period_table_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SleepyTheme.fieldShape,
                        colors = fieldColors
                    )
                }
            }

            // 节次时间表(可折叠, 与 EditTableScreen 同款交互)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.extraLarge)
                        .background(colors.surfaceContainer)
                ) {
                    AccordionHeader(
                        expanded = timeSlotsExpanded,
                        onToggle = { timeSlotsExpanded = !timeSlotsExpanded },
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.edit_table_time_slots),
                                style = SettingsLayout.headingStyle,
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.n_periods, slotRows.size) + " · " +
                                    if (timeSlotsExpanded) stringResource(R.string.collapse) else stringResource(R.string.expand),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }

                    AccordionContent(expanded = timeSlotsExpanded) {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        ) {
                            TimeSlotEditor(
                                rows = slotRows.toList(),
                                onRowsChange = { newRows ->
                                    slotRows.clear()
                                    slotRows.addAll(newRows)
                                    // 2b(用户 2026-10-05): 手动改行后 smartConfig 同步重播种 —
                                    // stored 仍能 derive 当前行则定点保留(分组/标签不丢), 否则按行
                                    // 重推断; 不可推断保持旧值。与 EditTableScreen 同口径, 否则
                                    // 陈旧 config 被 Auto 模式 derive 覆盖手动行 = "多出 44 分钟课"根因。
                                    smartConfig.value = com.lingion.sleepy.ui.component
                                        .resolveAutoPeriodConfig(newRows, smartConfig.value)
                                        ?: smartConfig.value
                                },
                                smartConfig = smartConfig.value,
                                onSmartConfigChange = { smartConfig.value = it },
                                dbgTagPrefix = "period_table_edit_slot"
                                // 作息表编辑页只允许编辑本表内容; 活绑定仅由课程表→作息表入口提供。
                            )
                        }
                    }
                }
            }

            error?.let { msg ->
                item {
                    Text(text = msg, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // 保存 — 先预览后确认(§5.2)
            item {
                SleepyGlassActionButton(
                    onClick = {
                        val validation = TimeTableUtils.validatePeriodRows(slotRows.toList())
                        if (validation !is TimeTableUtils.PeriodValidationResult.Valid) {
                            error = validation.errorMessage(context)
                        } else {
                        error = null
                        val smartConfigJson = com.lingion.sleepy.ui.component.encodeMatchingSmartPeriodConfig(
                            slotRows.toList(), smartConfig.value
                        )
                        val newTimeJson = TimeTableUtils.buildTimeJsonFromRows(slotRows.toList())
                        val updated = periodTable.copy(
                            name = name.ifBlank { periodTable.name },
                            timeJson = newTimeJson,
                            smartConfigJson = smartConfigJson,
                            nodesPerDay = slotRows.size.coerceAtLeast(1)
                        )
                        pendingSave = updated
                        // 预览: 全库范围内所有绑定本表的课程(§5.2 受影响课表列表)。
                        // 修复: state.courses 只装当前选中表的课, 直接用它统计会漏掉其他绑定表 —
                        // 从 repo 拉全库课程再按绑定表过滤
                        scope.launch {
                            val boundIds = scheduleState.tables
                                .filter { it.periodTableId == periodTable.id }
                                .map { it.id }
                                .toSet()
                            val allCourses = viewModel.getAllCourses().filter { it.tableId in boundIds }
                            val oldJson = periodTable.timeJson
                            pendingPreview = TimeTableUtils.previewPeriodTableChange(oldJson, newTimeJson, allCourses)
                        }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)
                ) {
                    Icon(if (glasmioChromeEnabled()) Icons.Rounded.Check else Icons.Outlined.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.edit_table_save))
                }
            }

            // v1.0.56 T7: 删除键从管理页列表行挪到这里(用户 2026-09-16)。
            // 新建未保存的表不显示 — 退出即丢弃, 无"已存在的东西"可删。
            // 删除成功后回管理页，绑定课表的作息在仓库事务内保留。
            if (!unsavedNew) {
                item {
                    SleepyGlassActionButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = colors.error,
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = colors.errorContainer
                        )
                    ) {
                        val deleteTint = if (glasmioChromeEnabled()) Color.Unspecified else colors.onErrorContainer
                        Icon(if (glasmioChromeEnabled()) Icons.Rounded.Delete else Icons.Outlined.Delete, contentDescription = null, tint = deleteTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.period_table_delete_confirm), color = deleteTint)
                    }
                }
            }

        }
    }

    // 保存前预览确认弹窗(§9 决策 3): 取消 = 零写库零快照
    if (pendingPreview != null && pendingSave != null) {
        val boundCount = scheduleState.tables.count { it.periodTableId == periodTable.id }
        val nativeDialogActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
        val actions: @Composable () -> Unit = {
            com.lingion.sleepy.ui.component.DialogActionButtons(
                confirmText = stringResource(R.string.period_table_preview_confirm),
                onConfirm = confirm@{
                    if (saving || !onSaveStarted()) return@confirm
                    saving = true
                    val toSave = pendingSave!!
                    pendingPreview = null
                    pendingSave = null
                    // issue#40: 已确认保存 — 新建行的丢弃标记解除, 返回不再清行
                    scope.launch {
                        viewModel.updatePeriodTableContent(toSave).also(onSaveJob).join()
                        unsavedNew = false
                        onSaved()
                    }
                },
                dismissText = stringResource(R.string.cancel),
                onDismiss = { pendingPreview = null; pendingSave = null }
            )
        }
        AlertDialog(
            onDismissRequest = { pendingPreview = null; pendingSave = null },
            title = { Text(stringResource(R.string.period_table_save_preview_title), color = colors.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.period_table_preview_summary,
                            boundCount,
                            pendingPreview!!.changedCourses.size,
                            pendingPreview!!.unchangedCount
                        ),
                        color = colors.onSurfaceVariant
                    )
                    // 逐课旧时间→新时间(§5.2) + 变化节次标注, 最多列 8 行防溢出。
                    // 2026-09-16 用户要求: 改早八必须列出所有第一节课的课程名+几点到几点。
                    pendingPreview!!.changedCourses.take(8).forEach { change ->
                        val oldT = change.oldTime ?: "?"
                        val newT = change.newTime ?: "?"
                        val nodesTag = if (change.changedNodes.size == 1) {
                            courseNodeFormat.format(change.changedNodes.first().toString())
                        } else {
                            "${change.changedNodes.first()}-${change.changedNodes.last()}"
                        }
                        Text(
                            "${change.courseName}($nodesTag): $oldT → $newT",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface
                        )
                    }
                    if (pendingPreview!!.changedCourses.size > 8) {
                        Text(
                            stringResource(R.string.period_table_preview_more, pendingPreview!!.changedCourses.size - 8),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (!nativeDialogActions) {
                        Spacer(modifier = Modifier.height(12.dp))
                        // 2026-09-16 用户: 裸 TextButton 无边界无色块 — 统一色块按钮行
                        actions()
                    }
                }
            },
            confirmButton = { if (nativeDialogActions) actions() },
            dismissButton = {}
        )
    }

    // 删除确认同时说明绑定课表的作息保留方式。
    if (showDeleteConfirm) {
        val boundCount = scheduleState.tables.count { it.periodTableId == periodTable.id }
        val nativeDialogActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
        val actions: @Composable () -> Unit = {
            com.lingion.sleepy.ui.component.DialogActionButtons(
                confirmText = stringResource(R.string.delete),
                onConfirm = {
                    showDeleteConfirm = false
                    scope.launch {
                        viewModel.deletePeriodTable(periodTable.id)
                        onBack()
                    }
                },
                dismissText = stringResource(R.string.cancel),
                onDismiss = { showDeleteConfirm = false },
                destructive = true
            )
        }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.period_table_delete_confirm), color = colors.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.period_table_delete_msg_body, periodTable.name), color = colors.onSurfaceVariant)
                    if (boundCount > 0) {
                        Text(
                            stringResource(R.string.period_table_delete_bound_hint, boundCount),
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (!nativeDialogActions) {
                        Spacer(modifier = Modifier.height(12.dp))
                        actions()
                    }
                }
            },
            confirmButton = { if (nativeDialogActions) actions() },
            dismissButton = {}
        )
    }

    // v1.0.56 T11: 分享格式选择底部弹窗
    if (showShareSheet) {
        com.lingion.sleepy.ui.component.PeriodTableShareSheet(
            periodTable = periodTable,
            onDismiss = { showShareSheet = false }
        )
    }

    if (showCopyDialog) {
        val candidate = copyName.trim()
        val nameTaken = candidate.isNotBlank() && TimeTableUtils.isTableNameTaken(
            candidate,
            scheduleState.tables.map { it.name },
            periodTables.map { it.name }
        )
        CopyNameDialog(
            title = stringResource(R.string.period_table_copy_dialog_title),
            name = copyName,
            onNameChange = { copyName = it },
            nameLabel = stringResource(R.string.period_table_name_label),
            nameTaken = nameTaken,
            onDismiss = { showCopyDialog = false },
            onConfirm = {
                scope.launch {
                    val newId = viewModel.copyPeriodTableAs(periodTable.id, candidate)
                    if (newId > 0) {
                        showCopyDialog = false
                        onCopied()
                    }
                }
            },
            tagPrefix = "period_edit_copy",
        )
    }
}
