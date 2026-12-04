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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.component.AccordionHeader
import com.lingion.sleepy.ui.component.AccordionContent
import androidx.compose.foundation.layout.PaddingValues
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.ui.component.DatePickerField
import com.lingion.sleepy.ui.component.PeriodTableOption as TimeSlotEditorPeriodTableOption
import com.lingion.sleepy.ui.component.TimeSlotEditor
import com.lingion.sleepy.ui.screen.schedule.SchedulePolicy
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// Time slot editing uses mutableStateListOf for reactive TextField binding

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EditTableScreen(
    tableId: Long? = null,
    pendingNewTableId: Long? = null,
    onBack: () -> Unit,
    onDiscardPending: () -> Unit = onBack,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    onOpenHoliday: (Long) -> Unit = {},
    onSaveStarted: () -> Boolean = { true },
    onSaveJob: (kotlinx.coroutines.Job) -> Unit = {},
    viewModel: ScheduleViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    // issue#40: 全部时间节次表(换绑选择器数据源 §4.3)
    val allPeriodTables by viewModel.allPeriodTables.collectAsState()
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val validationErrorMessage = stringResource(R.string.edit_table_validation_error)
    val weekCountErrorMessage = stringResource(R.string.edit_table_max_week_error)

    // tableId == null means edit current table
    val liveTable = if (tableId != null) state.tables.find { it.id == tableId } else state.currentTable
    var lastTable by remember(tableId) { mutableStateOf<TimeTableEntity?>(null) }
    SideEffect { liveTable?.let { lastTable = it } }
    // Deletion can publish before the return animation; keep the pending editor intact.
    val table = liveTable ?: lastTable.takeIf { pendingNewTableId != null }

    if (table == null) {
        if (pendingNewTableId != null) {
            com.lingion.sleepy.ui.nav.EditorInitializingPage(R.string.edit_table_title, onDiscardPending)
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

    val editorContent by remember(table.id) {
        viewModel.observeTableEditorContent(table.id)
    }.collectAsState()
    val loadedContent = editorContent?.takeIf { it.tableId == table.id }
    if (loadedContent == null) {
        com.lingion.sleepy.ui.nav.EditorInitializingPage(
            R.string.edit_table_title,
            if (pendingNewTableId != null) onDiscardPending else onBack,
        )
        return
    }

    var name by rememberSaveable(table.id) { mutableStateOf(table.name) }
    var startDate by rememberSaveable(table.id) { mutableStateOf(table.startDate) }
    var maxWeekText by rememberSaveable(table.id) { mutableStateOf(table.maxWeek.toString()) }
    var timeSlotsExpanded by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    // issue#40: 换绑选择(§5.3) — null 起始 = 未动过; 确认时才写 periodTableId。
    // pendingBind != table.periodTableId 时保存流程走换绑分支。
    var pendingBind by rememberSaveable(table.id, table.periodTableId) { mutableStateOf<Long?>(table.periodTableId) }
    // v1.0.56 T6: bindExpanded 已随独立换绑卡拆除 — 绑定入口唯一化(第三 Tab)
    // issue#40 §5.3: 换绑确认弹窗 — 非 null 时弹「确认换绑」, 确认才真正写 periodTableId
    var pendingRebind by remember { mutableStateOf<Long?>(null) }
    // 换绑确认跨越保存按钮与弹窗回调, 暂存待写回的课程表元数据。
    var pendingRebindTable by remember { mutableStateOf<TimeTableEntity?>(null) }
    // 用户在编辑区对目标作息表的节次/智慧节次编辑也一并暂存, 确认时落 target period。
    var pendingRebindPeriod by remember {
        mutableStateOf<com.lingion.sleepy.data.entity.PeriodTableEntity?>(null)
    }

    // 甲案 (设计文档 §2.2): 作息冲突三选项 — 绑定共享作息表时改了作息内容, 保存先弹三选项。
    // 会话状态每次进入编辑页(按 table.id)重建: original = 本次进入时刻的实际生效作息快照。
    var showConflictSheet by remember { mutableStateOf(false) }
    var boundCount by remember { mutableStateOf(0) }
    // 取消撤销作息改动后自增 → slotRows/smartConfig 的 remember 键变化 → 用库中真值重建
    var scheduleEpoch by rememberSaveable { mutableStateOf(0) }
    // A child-page round trip belongs to the same editing session.
    var editSessionStarted by rememberSaveable(table.id) { mutableStateOf(false) }
    val editState = remember(table.id) {
        // The editor can target a different table from the one selected on the home screen.
        // Wait for that table's own data before taking the session's immutable baseline.
        val original = loadedContent.effectivePeriodTable
        if (editSessionStarted) {
            viewModel.editStateFor(table.id, original)
        } else {
            editSessionStarted = true
            viewModel.startEditSession(table.id, original)
        }
    }
    val pendingPolicy by editState.pendingSchedulePolicy.collectAsState()

    // issue#40: 编辑的就是"有效时间表" — 绑定了独立时间节次表时, 节次编辑区
    // 展示/修改的是该时间节次表(多张绑定课表同享), 保存写回 period_tables;
    // 未绑定时行为不变(编辑本表兼容列)。
    // 换绑修复: 有效表跟随 pendingBind(用户在下拉里改选时立即切换编辑区来源),
    // 否则已绑定的表 effectivePeriodTable 恒非空, 保存永远走"写回旧表"分支, 换绑成死代码。
    val effectivePeriodTable = loadedContent.effectivePeriodTable?.takeIf {
        pendingBind != null && it.id == pendingBind
    } ?: allPeriodTables.find { it.id == pendingBind }
    // 2b(用户 2026-10-05): 草稿载体三入口统一 — 未绑定课表用本表兼容列合成载体,
    // 手动改动同样进 editState 草稿(与绑定态一致); 原 effectivePeriodTable != null
    // 守卫把未绑定路径整个跳过 = 手动↔自动同步断链的根因。
    val draftScheduleCarrier = effectivePeriodTable ?: com.lingion.sleepy.data.entity.PeriodTableEntity(
        name = table.name,
        nodesPerDay = table.nodesPerDay,
        timeJson = table.timeJson,
        smartConfigJson = table.smartConfigJson,
    )
    val timeJson = effectivePeriodTable?.timeJson ?: table.timeJson
    val slotRows = rememberSaveable(table.id, effectivePeriodTable?.id, timeJson, scheduleEpoch, saver = TimeSlotRowsSaver) {
        mutableStateListOf<TimeTableUtils.TimeSlotRow>().apply {
            addAll(TimeTableUtils.parseTimeSlotRows(timeJson))
        }
    }
    // v1.0.16 自动模式配置（编辑当前课表时使用）
    // issue#23 Task 4: 已存配置仍能 derive 出当前行 → 原样保留; 否则从当前行重推断;
    // 行不可推断 → 最简默认兜底(旧行为)。
    val smartConfig = rememberSaveable(table.id, effectivePeriodTable?.id, timeJson, scheduleEpoch, stateSaver = SmartPeriodConfigSaver) {
        val stored = com.lingion.sleepy.ui.component.decodeSmartPeriodConfig(
            effectivePeriodTable?.smartConfigJson ?: table.smartConfigJson
        )
        mutableStateOf(
            com.lingion.sleepy.ui.component.resolveAutoPeriodConfig(slotRows.toList(), stored)
                ?: SmartPeriodConfig(
                    totalPeriods = slotRows.size.coerceAtLeast(1),
                    startTime = slotRows.firstOrNull()?.start?.takeIf { it.isNotBlank() } ?: "08:00"
                )
        )
    }
    val editorBaselineTimeJson = rememberSaveable(table.id, effectivePeriodTable?.id, timeJson, scheduleEpoch) {
        TimeTableUtils.buildTimeJsonFromRows(slotRows.toList())
    }
    val editorBaselineConfigJson = rememberSaveable(table.id, effectivePeriodTable?.id, timeJson, scheduleEpoch) {
        Json.encodeToString(smartConfig.value)
    }

    val fieldColors = SleepyTheme.fieldColors()

    var saving by remember { mutableStateOf(false) }
    val beginSave = {
        if (!saving && onSaveStarted()) { saving = true; true } else false
    }
    val handleBack = {
        if (!saving) {
            if (pendingNewTableId != null) onDiscardPending() else onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_table_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), handleBack)
                    } else {
                        IconButton(onClick = handleBack) {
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

            // 基础信息
            item {
                CardSection(stringResource(R.string.edit_table_basic_info), "") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.edit_table_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = SleepyTheme.fieldShape,
                            colors = fieldColors
                        )
                        // 学期开始日期: 手输 + 日历图标弹原生 DatePicker(与导入确认弹窗同款组件)。
                        //   之前是裸 TextField 只能输数字, 用户没法直观改日期。
                        DatePickerField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = stringResource(R.string.edit_table_start_date),
                            modifier = Modifier.fillMaxWidth(),
                            isError = error != null && error != weekCountErrorMessage
                        )
                        TextField(
                            value = maxWeekText,
                            onValueChange = { maxWeekText = it.filter { ch -> ch.isDigit() } },
                            label = { Text(stringResource(R.string.edit_table_max_week)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = error == weekCountErrorMessage,
                            modifier = Modifier.fillMaxWidth(),
                            shape = SleepyTheme.fieldShape,
                            colors = fieldColors
                        )

                    }
                }
            }

            // v1.0.56 T6: 原独立「时间节次表」换绑卡已拆 — 绑定选择收编进下方节次编辑卡
            // 的第三 Tab「作息表」(未绑定/选中语义零变化, pendingBind 保存链原样)

            // 节次时间表（可折叠）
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
                            // v1.0.56 T6: 第三 Tab「作息表」= 原独立换绑卡收编于此(卡已拆,
                            // 未绑定/选中语义零变化, pendingBind 保存链原样)
                            TimeSlotEditor(
                                rows = slotRows.toList(),
                                onRowsChange = { newRows ->
                                    slotRows.clear()
                                    slotRows.addAll(newRows)
                                    com.lingion.sleepy.ui.component.resolveAutoPeriodConfig(newRows, smartConfig.value)
                                        ?.let { smartConfig.value = it }
                                    // 甲案 §2.1: 节次编辑即草稿变化 — 同步进会话状态;
                                    // 策略已登记时会自动失效(invariant ⑤, 下次保存重弹)。
                                    // 2b: 绑定/未绑定同口径(载体 = draftScheduleCarrier)。
                                    editState.updateDraft(
                                        draftScheduleCarrier.copy(
                                            timeJson = TimeTableUtils.buildTimeJsonFromRows(newRows),
                                            smartConfigJson = Json.encodeToString(smartConfig.value),
                                            nodesPerDay = newRows.size.coerceAtLeast(1)
                                        )
                                    )
                                },
                                smartConfig = smartConfig.value,
                                onSmartConfigChange = { newCfg ->
                                    smartConfig.value = newCfg
                                    // 甲案 §2.1: 自动模式配置也属作息草稿 — 变化即同步+旧策略作废
                                    editState.updateDraft(
                                        draftScheduleCarrier.copy(
                                            timeJson = TimeTableUtils.buildTimeJsonFromRows(slotRows.toList()),
                                            smartConfigJson = runCatching {
                                                Json.encodeToString(newCfg)
                                            }.getOrDefault(""),
                                            nodesPerDay = slotRows.size.coerceAtLeast(1)
                                        )
                                    )
                                },
                                periodTableOptions = allPeriodTables.map {
                                    TimeSlotEditorPeriodTableOption(it.id, it.name, it.nodesPerDay)
                                },
                                selectedPeriodTableId = pendingBind,
                                onSelectPeriodTable = { pendingBind = it },
                                dbgTagPrefix = "edit_table_slot"
                            )
                        }
                    }
                }
            }

            item {
                AppearanceNavigationRow(
                    title = stringResource(R.string.settings_holiday_title_rules),
                    tag = "edit_table_holiday",
                    onClick = { onOpenHoliday(table.id) },
                )
            }

            error?.let { msg ->
                item {
                    Text(text = msg, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // 甲案 §4.2: 待执行提醒 — 登记策略后常驻; 「修改」重弹三选项(草稿不丢);
            // 作息草稿再变 → 策略自动作废(updateDraft 内), Banner 随 NONE 消失。
            if (pendingPolicy != SchedulePolicy.NONE) {
                item {
                    PendingPolicyBanner(
                        policy = pendingPolicy,
                        onModify = {
                            scope.launch {
                                boundCount = effectivePeriodTable
                                    ?.let { viewModel.repoTablesBoundToCount(it.id) } ?: 0
                            }
                            showConflictSheet = true
                        }
                    )
                }
            }

            // 保存
            item {
                val onSaveClick: () -> Unit = saveAction@{
                        val maxWeek = maxWeekText.toIntOrNull()
                        if (maxWeek == null || maxWeek < 1) {
                            error = weekCountErrorMessage
                            return@saveAction
                        }
                        if (!startDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                            error = validationErrorMessage
                            return@saveAction
                        }
                        val validation = TimeTableUtils.validatePeriodRows(slotRows.toList())
                        if (validation !is TimeTableUtils.PeriodValidationResult.Valid) {
                            error = validation.errorMessage(context)
                            return@saveAction
                        }
                        // 绑定保持不变时, 有效作息数据尚未加载 = 流还在初始化, 禁止把过期
                        // 兼容列当真值写回共享作息表; 用户主动改绑(含解绑)时编辑区已切到
                        // 目标表/本表数据, 不受此闸限制。
                        val bindChanged = pendingBind != table.periodTableId
                        if (!bindChanged && table.periodTableId != null && effectivePeriodTable == null) {
                            error = context.getString(R.string.edit_table_period_loading)
                            return@saveAction
                        }
                        error = null
                        val smartConfigJson = com.lingion.sleepy.ui.component.encodeMatchingSmartPeriodConfig(
                            slotRows.toList(), smartConfig.value
                        )
                        val newTimeJson = TimeTableUtils.buildTimeJsonFromRows(slotRows.toList())
                        val updated = table.copy(
                            name = name.ifBlank { table.name },
                            startDate = DateUtils.normalizeStartDate(startDate),
                            maxWeek = maxWeek,
                            timeJson = newTimeJson,
                            smartConfigJson = smartConfigJson
                        )
                        if (bindChanged && pendingBind != null) {
                            // issue#40 §5.3: 换绑须先预览确认 — 弹换绑确认框, 确认才写;
                            // 用户在编辑区对目标表的节次编辑一并暂存(确认时落 target period)
                            pendingRebind = pendingBind
                            pendingRebindTable = updated
                            pendingRebindPeriod = effectivePeriodTable?.copy(
                                timeJson = newTimeJson,
                                smartConfigJson = smartConfigJson,
                                nodesPerDay = slotRows.size.coerceAtLeast(1)
                            )
                            return@saveAction
                        }
                        // 甲案 §2.2: 绑定共享作息表时改了作息 → 保存先过三选项闸门。
                        // ①改了作息+无策略 → 弹窗(invariant ②; 选择后再改的策略已被
                        //   updateDraft 自动作废, 自然落回此分支 = invariant ⑤ 重弹)
                        // ②有策略(=选择后未再动作息) → 执行策略(invariant ④)
                        if (!bindChanged && effectivePeriodTable != null) {
                            // Restored text fields can outlive the ViewModel's policy state.
                            // Reconcile actual input before deciding whether shared data may be saved.
                            val inputDraft = effectivePeriodTable.copy(
                                timeJson = newTimeJson,
                                smartConfigJson = smartConfigJson,
                                nodesPerDay = slotRows.size.coerceAtLeast(1),
                            )
                            val inputChanged = newTimeJson != editorBaselineTimeJson ||
                                smartConfigJson != editorBaselineConfigJson
                            if (inputChanged && inputDraft != editState.draftEffectiveSchedule.value) {
                                editState.updateDraft(inputDraft)
                            }
                            val policyForSave = editState.pendingSchedulePolicy.value
                            if (editState.hasScheduleChanged() && policyForSave == SchedulePolicy.NONE) {
                                scope.launch {
                                    boundCount = viewModel.repoTablesBoundToCount(
                                        effectivePeriodTable.id
                                    )
                                }
                                showConflictSheet = true
                                return@saveAction
                            }
                            if (policyForSave != SchedulePolicy.NONE) {
                                if (!beginSave()) return@saveAction
                                viewModel.executePolicyAndSave(
                                    tableId = table.id,
                                    editedTable = updated,
                                    newTimeJson = newTimeJson,
                                    smartConfigJson = smartConfigJson,
                                    nodesPerDay = slotRows.size.coerceAtLeast(1),
                                    onFinish = onSaved
                                )?.let(onSaveJob)
                                return@saveAction
                            }
                        }
                        if (!beginSave()) return@saveAction
                        scope.launch {
                            if (bindChanged) {
                                // 解绑: 元数据+时间域(解绑后兼容列是真值)+periodTableId=null,
                                // 单事务原子完成 — 课程行零改动(issue#40 §5.3)
                                viewModel.updateTableMetadataAndBind(updated, null).also(onSaveJob).join()
                            } else if (effectivePeriodTable != null) {
                                // 未改作息时保留元数据 + 共享作息表的单事务原子双写。
                                // 改了作息的路径已在上面的三选项闸门处理; 走到这里的
                                // hasScheduleChanged()==false, 内容与 X 等值, 等值写无差别。
                                viewModel.updateTableMetadataWithPeriodTable(
                                    updated,
                                    effectivePeriodTable.copy(
                                        timeJson = newTimeJson,
                                        smartConfigJson = smartConfigJson,
                                        nodesPerDay = slotRows.size.coerceAtLeast(1)
                                    )
                                ).also(onSaveJob).join()
                            } else {
                                // issue#28 P3: timeJson 变了课程节次必须自适应(16→12 节后
                                // 课程不能再停在 13-16 节)
                                viewModel.updateTableRemappingCourses(updated).also(onSaveJob).join()
                            }
                            onSaved()
                        }
                }
                SleepyGlassActionButton(
                    onClick = onSaveClick,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)
                ) {
                    Icon(if (glasmioChromeEnabled()) Icons.Rounded.Check else Icons.Outlined.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.edit_table_save))
                }
            }

            // 删除（新建未保存的表不显示此按钮——退出即丢弃; 用户 2026-09-03 指令: 允许删完,
            // 最后一张表也可删 — ScheduleScreen 的真空态(EmptyState)兜底)
            if (pendingNewTableId == null) {
                item {
                    // [intentional custom] 官方 Button 无 error 语义变体; 沿用 errorContainer
                    // 色块 = Sleepy 视觉语言(同 AddCourseScreen 删除键)。
                    SleepyGlassActionButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = colors.error,
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.errorContainer)
                    ) {
                        val deleteTint = if (glasmioChromeEnabled()) Color.Unspecified else colors.onErrorContainer
                        Icon(if (glasmioChromeEnabled()) Icons.Rounded.Delete else Icons.Outlined.Delete, contentDescription = null, tint = deleteTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.edit_table_delete), color = deleteTint)
                    }
                }
            }

        }
    }

    if (showDeleteConfirm) {
        val nativeDialogActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
        val actions: @Composable () -> Unit = {
            com.lingion.sleepy.ui.component.DialogActionButtons(
                confirmText = stringResource(R.string.delete),
                onConfirm = {
                    showDeleteConfirm = false
                    scope.launch {
                        viewModel.deleteTable(table.id)
                        onDeleted()
                    }
                },
                dismissText = stringResource(R.string.cancel),
                onDismiss = { showDeleteConfirm = false },
                destructive = true
            )
        }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            confirmButton = { if (nativeDialogActions) actions() },
            // 防呆: 删表=连带删全部课程, 明示数量让用户知道要失去多少数据
            // 2026-09-16 用户: 裸 TextButton 无边界无色块 — 统一色块按钮行
            title = { Text(stringResource(R.string.edit_table_delete_confirm), color = colors.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            if (loadedContent.courseCount > 0) R.string.edit_table_delete_msg_count
                            else R.string.edit_table_delete_msg,
                            table.name,
                            loadedContent.courseCount
                        ),
                        color = colors.onSurfaceVariant
                    )
                    if (!nativeDialogActions) {
                        Spacer(modifier = Modifier.height(12.dp))
                        actions()
                    }
                }
            }
        )
    }

    // issue#40 §5.3: 换绑确认 — 换绑后本课表按新节次表解释节次时间, 自定义时间课程不受影响
    if (pendingRebind != null) {
        val targetId = pendingRebind
        val nativeDialogActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
        val actions: @Composable () -> Unit = {
            com.lingion.sleepy.ui.component.DialogActionButtons(
                confirmText = stringResource(R.string.period_table_preview_confirm),
                onConfirm = confirm@{
                    if (!beginSave()) return@confirm
                    pendingRebind = null
                    val metadata = pendingRebindTable
                    val periodContent = pendingRebindPeriod
                    pendingRebindTable = null
                    pendingRebindPeriod = null
                    scope.launch {
                        if (metadata != null) {
                            viewModel.updateTableMetadataAndBind(metadata, targetId, periodContent).also(onSaveJob).join()
                        } else {
                            viewModel.bindPeriodTable(table.id, targetId)
                        }
                        onSaved()
                    }
                },
                dismissText = stringResource(R.string.cancel),
                onDismiss = { pendingRebind = null }
            )
        }
        AlertDialog(
            onDismissRequest = { pendingRebind = null },
            title = { Text(stringResource(R.string.period_table_bind_preview_title), color = colors.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.period_table_bind_preview_body),
                        color = colors.onSurfaceVariant
                    )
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

    // 甲案 §4.1: 三选项 BottomSheet — onSelect 只登记策略不写库(§2.2 invariant ③);
    // 「取消」/点外部 = 撤销本次作息改动, 其他字段草稿保留(§2.2 invariant ⑥):
    // 恢复草稿 + 作废策略 + scheduleEpoch 自增让 slotRows/smartConfig 回到库中真值。
    if (showConflictSheet && effectivePeriodTable != null) {
        ScheduleConflictBottomSheet(
            periodTableName = effectivePeriodTable.name,
            boundTableCount = boundCount,
            onSelect = { policy ->
                showConflictSheet = false
                editState.selectPolicy(policy)
            },
            onCancel = {
                showConflictSheet = false
                editState.cancelPolicy()
                scheduleEpoch++
            }
        )
    }
}

@Composable
private fun CardSection(title: String, subtitle: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                colors.surfaceContainer,
                if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.extraLarge,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = SettingsLayout.headingStyle, color = colors.onSurface)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        content()
    }
}

// BindOptionRow 已删(issue#40 §4.3 换绑卡拆除) — 选项行 UI 由 TimeSlotEditor 第三 Tab
// 的 BindChoiceRow 接管(v1.0.56 T6, 样式同构 primaryContainer 色块+对勾)
