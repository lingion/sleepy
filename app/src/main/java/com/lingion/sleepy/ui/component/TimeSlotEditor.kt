package com.lingion.sleepy.ui.component

import com.lingion.sleepy.ui.theme.noRippleGlassClickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassControlLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * issue#23 Task 4: 进自动模式的配置归一 —— 手动行与智慧节次配置双向同步的纯逻辑。
 *
 * 1) stored 配置仍能 derive 出当前标准行(节点/起止逐行相等) → 原样保留
 *    (保住用户已调好的分组、标签; edge 行不参与比对, 永远留在手动模式);
 * 2) 否则从当前行重新推断(edge 行被排除), stored 作为 previous 传入以按分钟
 *    承接既有分组标签;
 * 3) 行不可推断(畸形/倒序/断号) → 返回 null, 调用方回退最简默认或维持原配置。
 */
fun resolveAutoPeriodConfig(
    rows: List<TimeSlotRow>,
    stored: SmartPeriodConfig?
): SmartPeriodConfig? {
    val standard = rows.filter { it.edgeClass == null }.sortedBy { it.node }
    if (standard.isEmpty() || standard.first().node != 1 ||
        standard.map { it.node } != (1..standard.size).toList()
    ) {
        return TimeTableUtils.inferSmartPeriodConfig(standard, stored)
    }
    if (stored != null) {
        val derived = stored.derive()
        val matches = derived.size == standard.size && derived.withIndex().all { (i, d) ->
            d.node == standard[i].node && d.start == standard[i].start && d.end == standard[i].end
        }
        if (matches) return stored
    }
    return TimeTableUtils.inferSmartPeriodConfig(standard, stored)
}

/** Replace standard rows with automatic output while retaining manual edge rows. */
fun mergeAutoRows(
    existingRows: List<TimeSlotRow>,
    derivedStandardRows: List<TimeSlotRow>
): List<TimeSlotRow> {
    val lastStandardNode = derivedStandardRows.maxOfOrNull { it.node } ?: 0
    val after = existingRows.filter { it.edgeClass == TimeTableUtils.EdgeClass.After }
    // Only move a colliding group. Existing edge gaps and the merged display order
    // remain intact, and reducing the standard count does not pull edges forward.
    val afterShift = if (after.any { it.node in 1..lastStandardNode }) {
        lastStandardNode + 1 - after.minOf { it.node }
    } else 0
    var nextStandard = 0
    val merged = existingRows.mapNotNull { row ->
        when (row.edgeClass) {
            TimeTableUtils.EdgeClass.After -> if (afterShift == 0) row else row.copy(node = row.node + afterShift)
            TimeTableUtils.EdgeClass.Before -> row
            null -> derivedStandardRows.getOrNull(nextStandard++)
        }
    }.toMutableList()
    if (nextStandard < derivedStandardRows.size) {
        merged += derivedStandardRows.drop(nextStandard)
    }
    return merged
}

/** smartConfigJson -> config(null = 空串/损坏); 两处编辑页 seed 共用 */
fun decodeSmartPeriodConfig(json: String?): SmartPeriodConfig? =
    json?.takeIf { it.isNotBlank() }?.let { raw ->
        runCatching { Json.decodeFromString<SmartPeriodConfig>(raw) }.getOrNull()
    }

/** Only persist an automatic config that derives the validated manual rows being saved. */
fun encodeMatchingSmartPeriodConfig(rows: List<TimeSlotRow>, stored: SmartPeriodConfig?): String =
    resolveAutoPeriodConfig(rows, stored)
        ?.takeIf { it.validationError() == null }
        ?.let { Json.encodeToString(it) }
        .orEmpty()

/**
 * 节次编辑器 v1.0.16+ / v1.0.56 三 Tab
 *
 * 顶部 Tab 切换：
 *  - [Mode.Manual] 手动模式：原 TimeSlotEditor，逐节编辑 start/end
 *  - [Mode.Auto]   自动模式：智慧节次，三个字段 + break 分组卡片
 *  - [Mode.PeriodTable] 作息表模式(v1.0.56)：绑定一张现成作息表直接用。
 *    仅当调用方传入 [periodTableOptions] 时出现(不传=旧两 Tab, 兼容既有调用)。
 *
 * 调用方持有 rows（手动模式），config（自动模式），切换模式时通过
 * [onRowsChange]/[onConfigChange] 通知。应用自动模式后通过 [onApplyAuto]
 * 把生成的 rows 回填给手动模式。
 *
 * v1.0.56 作息表 Tab 语义:
 *  - [selectedPeriodTableId] null = 未绑定(用解析出的/本表的内置节次), 非 null = 绑定该表;
 *    选中态完全由调用方持有(确认时才落库/落 preview 值), 组件内零写库。
 *  - [onSelectPeriodTable] 点选项行回调(null = 选"未绑定")。
 *  - [excludePeriodTableId] 作息表编辑页用: 列表中排除自己(禁自引用)。
 */
@Composable
fun TimeSlotEditor(
    rows: List<TimeSlotRow>,
    onRowsChange: (List<TimeSlotRow>) -> Unit,
    smartConfig: SmartPeriodConfig = SmartPeriodConfig(),
    onSmartConfigChange: (SmartPeriodConfig) -> Unit = {},
    reorderEnabled: Boolean = false,
    courses: List<com.lingion.sleepy.data.entity.CourseEntity> = emptyList(),
    modifier: Modifier = Modifier,
    periodTableOptions: List<PeriodTableOption> = emptyList(),
    selectedPeriodTableId: Long? = null,
    onSelectPeriodTable: (Long?) -> Unit = {},
    excludePeriodTableId: Long? = null,
    // 调试台语义身份前缀: 传 prefix → Tab=<prefix>_mode#i、加行=<prefix>_add、
    // 行=<prefix>_row#i、删行=<prefix>_row#i_delete、起止=<prefix>_row#i_start/_end、
    // 作息绑定=<prefix>_bind_none/_bind#<id>; null = 不打标, 既有调用点零影响
    dbgTagPrefix: String? = null
) {
    var mode by remember { mutableStateOf(Mode.Manual) }

    // Bug 2 fix: 自动模式下，smartConfig 一旦变化就立刻 derive 出 rows 同步给上层，
    // 否则保存时 timeJson 用的还是旧的手动 rows，导致"保存的不是自动模式数据"。
    LaunchedEffect(mode, smartConfig) {
        if (mode == Mode.Auto && smartConfig.validationError() == null) {
            onRowsChange(mergeAutoRows(rows, smartConfig.derive()))
        }
    }

    // issue#23 Task 4: 手动→自动切换时, 若现有配置已经对应当前手动行则原样保留,
    // 否则从当前手动行重新推断 —— 禁进自动即重置为全新默认配置。
    val switchToAuto = {
        val resolved = resolveAutoPeriodConfig(rows, smartConfig)
            ?: smartConfig.takeIf { it.validationError() == null }
            ?: SmartPeriodConfig()
        onSmartConfigChange(resolved)
        mode = Mode.Auto
    }

    Column(modifier = modifier) {
        // ===== Tab 切换 =====
        ModeTabSwitch(
            current = mode,
            onChange = { next -> if (next == Mode.Auto) switchToAuto() else mode = next },
            hasPeriodTableTab = periodTableOptions.isNotEmpty() || selectedPeriodTableId != null,
            dbgTagPrefix = dbgTagPrefix
        )
        Spacer(Modifier.height(8.dp))

        when (mode) {
            Mode.Manual -> ManualTimeSlotEditor(
                rows = rows,
                onRowsChange = onRowsChange,
                reorderEnabled = reorderEnabled,
                courses = courses,
                dbgTagPrefix = dbgTagPrefix
            )
            Mode.Auto -> SmartPeriodEditor(
                config = smartConfig,
                onConfigChange = onSmartConfigChange,
                dbgTagPrefix = dbgTagPrefix?.let { "${it}_auto" }
            )
            Mode.PeriodTable -> PeriodTableBindTab(
                options = periodTableOptions.filterNot { it.id == excludePeriodTableId },
                selectedId = selectedPeriodTableId,
                onSelect = onSelectPeriodTable,
                dbgTagPrefix = dbgTagPrefix
            )
        }
    }
}

// TimeSlotEditorManualOnly 死包装已删（全库零调用; 导入场景直接用 TimeSlotEditor(mode=Manual)）

enum class Mode { Manual, Auto, PeriodTable }

/** v1.0.56 作息表 Tab 选项 — 调用方从 VM 流映射, 组件不触库 */
data class PeriodTableOption(val id: Long, val name: String, val nodesPerDay: Int)

@Composable
private fun ModeTabSwitch(
    current: Mode,
    onChange: (Mode) -> Unit,
    hasPeriodTableTab: Boolean,
    dbgTagPrefix: String? = null
) {
    // 2026-08-25 用户指令: 全 app 统一色块禁描线 — M3 SegmentedButton 是描边风格,
    // 换项目统一的 SegmentedSwitcher (主页周视图/网格同款)
    val modes = if (hasPeriodTableTab) Mode.entries else listOf(Mode.Manual, Mode.Auto)
    SegmentedSwitcher(
        options = modes.map {
            it to stringResource(
                when (it) {
                    Mode.Manual -> R.string.mode_manual
                    Mode.Auto -> R.string.mode_auto
                    Mode.PeriodTable -> R.string.period_tables_tab
                }
            )
        },
        selected = current,
        onSelect = onChange,
        dbgTagPrefix = dbgTagPrefix?.let { "${it}_mode" },
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

/**
 * v1.0.56 作息表 Tab 内容: 未绑定选项 + 全部作息表列表。
 * 选中态=primaryContainer 色块+对勾(与 EditTableScreen 换绑卡同构, 禁描边规则)。
 * maxHeight 限制防弹窗内挤爆; 列表可滚动。
 */
@Composable
private fun PeriodTableBindTab(
    options: List<PeriodTableOption>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    dbgTagPrefix: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 未绑定 = 不绑, 用解析出的/本表内置节次
        BindChoiceRow(
            title = stringResource(R.string.period_table_unbound),
            selected = selectedId == null,
            onClick = { onSelect(null) },
            tag = dbgTagPrefix?.let { "${it}_bind_none" }
        )
        options.forEach { opt ->
            BindChoiceRow(
                title = opt.name,
                subtitle = stringResource(R.string.period_table_nodes_count, opt.nodesPerDay),
                selected = selectedId == opt.id,
                onClick = { onSelect(opt.id) },
                tag = dbgTagPrefix?.let { "${it}_bind#${opt.id}" }
            )
        }
    }
}

/** 选中态=primaryContainer 色块+对勾(UI 纯色块禁描边规则, 与换绑卡 BindOptionRow 同构) */
@Composable
private fun BindChoiceRow(title: String, selected: Boolean, onClick: () -> Unit, subtitle: String? = null, tag: String? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.medium)
            .background(if (selected) colors.primaryContainer else colors.surface)
            .noRippleGlassClickable(onClick)
            .then(tag?.let { Modifier.dbgTag(it, text = title, role = "radio") } ?: Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ManualTimeSlotEditor(
    rows: List<TimeSlotRow>,
    onRowsChange: (List<TimeSlotRow>) -> Unit,
    reorderEnabled: Boolean,
    courses: List<com.lingion.sleepy.data.entity.CourseEntity>,
    dbgTagPrefix: String? = null,
    modifier: Modifier = Modifier
) {
    var displayRows by remember { mutableStateOf(rows) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var invalidTarget by remember { mutableStateOf(false) }
    var targetIndex by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val rowGapPx = with(density) { ROW_GAP_DP.toPx() }
    // Animatable: 弹簧驱动 dragOffset, 修 P1 rubber-banding + P3 瞬移无回弹
    val dragOffsetY = remember { Animatable(0f) }
    // MD3E 规格 (Task 5): settle/取消 = fastSpatial (回弹落定性格),
    // 非法弹回/边界冻结 = defaultSpatial (收稳不弹)。pointerInput 启动时捕获。
    val motion = MaterialTheme.motionScheme
    val settleSpec = motion.fastSpatialSpec<Float>()
    val returnSpec = motion.defaultSpatialSpec<Float>()
    val rowHostSpec = motion.defaultSpatialSpec<IntSize>()
    val rowExpand = sleepyExpandSpecs()
    val rowHeightPx = remember { mutableStateOf(1f) }
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val invalidMsg = stringResource(R.string.timeslot_drop_invalid)
    LaunchedEffect(rows) { if (draggingIndex == null) displayRows = rows }
    val colors = MaterialTheme.colorScheme
    // 入场动画只给列表出现之后新增的行; 首次出现的行直接按完整高度显示
    val rowsShown = remember { booleanArrayOf(false) }

    BoxWithConstraints(modifier = modifier) {
        // 置位必须和各行处在同一子组合: 外层的 SideEffect 会早于测量阶段的首批行执行
        SideEffect { if (displayRows.isNotEmpty()) rowsShown[0] = true }
        val compactRows = maxWidth < (240 * LocalDensity.current.fontScale).dp
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (compactRows) 4.dp else 12.dp).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.n_periods, rows.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                // 2026-09-16 用户: 裸 TextButton 无边界无色块 — 小号色块按钮
                Button(
                    onClick = { onRowsChange(TimeTableUtils.appendEmptyRow(rows)) },
                    modifier = dbgTagPrefix?.let { Modifier.dbgTag("${it}_add", role = "button") }
                        ?: Modifier.testTag("timeslot-add-row"),
                    shape = glassButtonShape(SleepyTheme.shapes.medium),
                    contentPadding = PaddingValues(horizontal = if (compactRows) 8.dp else 24.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    ),
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_period), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            if (reorderEnabled) {
                Text(
                    text = stringResource(R.string.timeslot_longpress_to_reorder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
                )
            }

            // Rows — animateContentSize: 增删行时面板高度平滑过渡
            // (行在普通 Column, 无 lazy 列表 → animateItem() 不适用, 计划宣告的 fallback)。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(rowHostSpec)
                    .background(colors.surfaceContainerLow, SleepyTheme.shapes.large)
                    .padding(if (compactRows) 4.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(ROW_GAP_DP)
            ) rowsColumn@{
                displayRows.forEachIndexed { index, row ->
                    val isDragging = draggingIndex == index
                    val isDropTarget = !isDragging &&
                        targetIndex != null &&
                        targetIndex == index &&
                        reorderEnabled
                    val dropInvalid = isDragging && invalidTarget
                    val stateDesc = when {
                        dropInvalid -> stringResource(R.string.timeslot_drop_invalid)
                        isDragging -> stringResource(R.string.timeslot_reorder_in_progress)
                        isDropTarget -> stringResource(R.string.timeslot_row_drop_target)
                        else -> ""
                    }
                    val longPressLabel = stringResource(R.string.timeslot_longpress_to_reorder)
                    val courseNodeLabel = stringResource(R.string.course_node_format, index + 1)
                    // 入场配方 (官方 "普通列表里新项的动画" 模式): remember 槽位按组合位置
                    // 记忆 — 末尾增行只有新槽位首播展开入场 (首批行不播, 否则首帧整表高度为零); 中间删行时后续行落在既有
                    // 槽位 (state 已是 true) → 不重播, 高度收拢交给宿主 animateContentSize。
                    val rowVisible = remember { MutableTransitionState(!rowsShown[0]).apply { targetState = true } }
                    this@rowsColumn.AnimatedVisibility(
                        visibleState = rowVisible,
                        enter = rowExpand.enter,
                        exit = rowExpand.exit,
                        // zIndex 随拖拽态上浮: 行现在是 AV 的子节点, 兄弟行的绘制次序由
                        // AV (宿主 Column 的直接子节点) 决定 — 层级必须挂在 AV 上,
                        // 挂进行内部 (TimeSlotRowItem) 只在单子树内生效, 拖起卡片会被后续行盖住。
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .testTag("timeslot-row"),
                    ) {
                    val rowLongPress = Modifier.pointerInput(index, reorderEnabled) {
                        if (!reorderEnabled) return@pointerInput
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingIndex = index
                                targetIndex = index
                                invalidTarget = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                coroutineScope.launch { dragOffsetY.snapTo(0f) }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    dragOffsetY.animateTo(0f, settleSpec)
                                    draggingIndex = null
                                    targetIndex = null
                                    invalidTarget = false
                                    displayRows = rows
                                }
                            },
                            onDragEnd = {
                                val from = draggingIndex
                                val to = targetIndex
                                // 2026-10-06 实测发现 race: LaunchedEffect(rows) 在 onRowsChange 后
                                // 因 rows key 变(toList 新对象)再次触发, 此时若 draggingIndex 仍非 null,
                                // 会再次跑条件检查; 而 coroutine 内异步设 null → LaunchedEffect 之后又跑一遍
                                // 把 displayRows 重置回外部 rows. 修法: 同步设 draggingIndex=null + displayRows.
                                if (from != null && to != null && to != from &&
                                    TimeTableUtils.canReorderTimeSlot(displayRows, from, to, courses)
                                ) {
                                    val reordered = TimeTableUtils.reorderTimeSlotRows(displayRows, from, to)
                                    draggingIndex = null
                                    targetIndex = null
                                    invalidTarget = false
                                    displayRows = reordered
                                    onRowsChange(reordered)
                                    coroutineScope.launch {
                                        dragOffsetY.animateTo(0f, settleSpec)
                                        snackbarHostState.showSnackbar(
                                            message = invalidMsg,
                                            duration = androidx.compose.material3.SnackbarDuration.Short
                                        )
                                    }
                                } else {
                                    draggingIndex = null
                                    targetIndex = null
                                    invalidTarget = false
                                    displayRows = rows
                                    coroutineScope.launch {
                                        dragOffsetY.animateTo(0f, returnSpec)
                                    }
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val from = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                if (invalidTarget) {
                                    // 冻结: 不再累加 amount.y, 不再换槽 (修 P1 rubber-banding)
                                    return@detectDragGesturesAfterLongPress
                                }
                                coroutineScope.launch {
                                    val newOffset = (dragOffsetY.value + amount.y)
                                        .coerceIn(-1e6f, 1e6f)
                                    dragOffsetY.snapTo(newOffset)
                                }
                                val rowPitch = (rowHeightPx.value + rowGapPx).coerceAtLeast(1f)
                                val to = (from + (dragOffsetY.value / rowPitch).toInt())
                                    .coerceIn(displayRows.indices)
                                targetIndex = to
                                val nowInvalid = !TimeTableUtils.canReorderTimeSlot(displayRows, from, to, courses)
                                if (nowInvalid && !invalidTarget) {
                                    haptic.performHapticFeedback(HapticFeedbackType.Reject)
                                    // 冻结: 弹簧 snap 到 (to - from) 行偏 — 边界位停止跟随手指
                                    coroutineScope.launch {
                                        dragOffsetY.animateTo(
                                            (to - from) * rowPitch,
                                            returnSpec
                                        )
                                    }
                                }
                                invalidTarget = nowInvalid
                            }
                        )
                    }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val conflictMsg = TimeTableUtils.findConflictForSlot(displayRows, row.node)?.errorMessage(context)
                    // A completed card can change slots; discard the old slot's remembered picker clocks.
                    key(row.node, row.start, row.end, row.edgeClass) {
                    TimeSlotRowItem(
                        compact = compactRows,
                        row = row,
                        canDelete = displayRows.size > 1,
                        isBlank = row.start.isBlank() && row.end.isBlank(),
                        conflictMsg = conflictMsg,
                        reorderEnabled = reorderEnabled,
                        isDragging = isDragging,
                        isDropTarget = isDropTarget,
                        dropInvalid = dropInvalid,
                        longPressModifier = rowLongPress,
                        offsetY = dragOffsetY.value,
                        rowTag = dbgTagPrefix?.let { "${it}_row#$index" },
                        startTag = dbgTagPrefix?.let { "${it}_row#${index}_start" },
                        endTag = dbgTagPrefix?.let { "${it}_row#${index}_end" },
                        deleteTag = dbgTagPrefix?.let { "${it}_row#${index}_delete" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(0, dragOffsetY.value.toInt()) }
                            .onSizeChanged { size -> if (size.height > 0) rowHeightPx.value = size.height.toFloat() }
                            .semantics(mergeDescendants = true) {
                                contentDescription = courseNodeLabel
                                stateDescription = stateDesc
                                if (reorderEnabled) {
                                    onLongClick(label = longPressLabel) { true }
                                }
                            },
                        onStartChange = { newStart ->
                            onRowsChange(TimeTableUtils.updateManualRowTime(displayRows, row.node, start = newStart))
                        },
                        onEndChange = { newEnd ->
                            onRowsChange(TimeTableUtils.updateManualRowTime(displayRows, row.node, end = newEnd))
                        },
                        onDelete = { onRowsChange(TimeTableUtils.removeAndRenumber(displayRows, row.node)) }
                    )
                    }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun TimeSlotRowItem(
    compact: Boolean,
    row: TimeSlotRow,
    canDelete: Boolean,
    isBlank: Boolean,
    conflictMsg: String? = null,
    reorderEnabled: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    dropInvalid: Boolean,
    longPressModifier: Modifier,
    offsetY: Float,
    startTag: String? = null,
    endTag: String? = null,
    deleteTag: String? = null,
    rowTag: String? = null,
    modifier: Modifier = Modifier,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // MD3E (Task 5): 色彩族互换 (错误容器/主容器/空白/面) 走 defaultEffects 缓动,
    // 高度 0↔6dp 走 defaultSpatial — 拖起/落下不再硬切。
    val containerColor by animateColorAsState(
        targetValue = when {
            dropInvalid -> colors.errorContainer
            conflictMsg != null -> colors.errorContainer.copy(alpha = SleepyTheme.Alpha.placeholder)
            isDragging -> colors.primaryContainer
            isBlank -> colors.secondaryContainer  // 空白行特权视觉: 整卡浅色
            else -> colors.surface
        },
        animationSpec = motion.defaultEffectsSpec(),
    )
    val rowShape = SleepyTheme.shapes.medium
    val dragElevation by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 0.dp,
        animationSpec = motion.defaultSpatialSpec(),
    )
    val dropBorderModifier = if (isDropTarget) Modifier.border(
        width = 2.dp,
        color = colors.primary,
        shape = rowShape
    ) else Modifier
    val blankHint = if (isBlank) stringResource(R.string.timeslot_row_blank_hint) else ""
    val nodeLabel = stringResource(R.string.course_node_format, row.node)
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // 目标槽插入指示线 (顶部 2dp 横条)
        if (isDropTarget) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.primary)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(dragElevation, rowShape)
                .clip(rowShape)
                .background(containerColor)
                .then(dropBorderModifier)
                .then(if (reorderEnabled) longPressModifier else Modifier)
                .then(
                    rowTag?.let {
                        Modifier.dbgTag(
                            it,
                            text = stringResource(R.string.course_node_format, row.node),
                            clickable = false
                        )
                    } ?: Modifier
                )
                .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (compact) row.node.toString() else nodeLabel,
                modifier = Modifier.width(if (compact) 20.dp else 44.dp)
                    .semantics { contentDescription = nodeLabel },
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                color = if (dropInvalid) colors.onErrorContainer else colors.onSurface
            )
            TimePickerField(
                value = row.start,
                onValueChange = onStartChange,
                label = stringResource(R.string.start_label),
                compact = true,
                dbgTag = startTag,
                modifier = Modifier.weight(1f)
            )
            TimePickerField(
                value = row.end,
                onValueChange = onEndChange,
                label = stringResource(R.string.end_label),
                compact = true,
                dbgTag = endTag,
                modifier = Modifier.weight(1f)
            )
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(GlassControlLayout.touchTarget)
                        .then(deleteTag?.let { Modifier.dbgTag(it, role = "button") }
                            ?: Modifier.testTag("timeslot-delete"))
                ) {
                    Icon(
                        Icons.Outlined.RemoveCircleOutline,
                        contentDescription = stringResource(R.string.delete_period),
                        tint = if (dropInvalid) colors.onErrorContainer else colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(Modifier.width(GlassControlLayout.touchTarget))
            }
        }
        // 空白行注脚 + 目标槽提示
        if (isBlank && blankHint.isNotEmpty()) {
            Text(
                text = blankHint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            )
        }
        if (conflictMsg != null) {
            Text(
                text = conflictMsg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            )
        }
        if (isDropTarget) {
            Text(
                text = stringResource(R.string.timeslot_row_drop_target),
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            )
        }
    }
}

private val ROW_GAP_DP = 10.dp
