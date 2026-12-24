package com.lingion.sleepy.ui.screen.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.HolidayRangeOps
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayContext
import com.lingion.sleepy.util.WeekDisplayResolver
import com.lingion.sleepy.util.HolidayTransferEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import com.lingion.sleepy.util.AppClock

/** Data for a table editor, independent of the timetable selected on the home screen. */
data class TableEditorContent(
    val tableId: Long,
    val courseCount: Int,
    val effectivePeriodTable: PeriodTableEntity?,
)

data class ScheduleState(
    val tables: List<TimeTableEntity> = emptyList(),
    val selectedTableId: Long? = null,
    val courses: List<CourseEntity> = emptyList(),
    val currentWeek: Int = 1,
    val selectedWeek: Int = 1,
    val weekDisplayContext: WeekDisplayContext? = null,
    val todayDisplayContext: WeekDisplayContext? = null,
    /** true = 用户手动选周；false = 跟随自动展示周。 */
    val weekSelectionManual: Boolean = false,
    /** false=首次加载(本周), true=用户/系统已选定周 — 课程变更时 selectedWeek 不再被重置 */
    val initialWeekSettled: Boolean = false,
    val nodesPerDay: Int = 12,
    val selectedCourseId: Long? = null,
    val showCourseDialog: Boolean = false,
    val error: String? = null,
    /** issue#40: 当前表绑定的独立时间节次表(null=未绑定/悬空, 渲染回退旧兼容列) */
    val effectivePeriodTable: com.lingion.sleepy.data.entity.PeriodTableEntity? = null,
    /** issue#44: 当前表的调休映射; 切换课表/写盘后由 VM 刷新 */
    val transfers: List<HolidayTransferEntry> = emptyList()
) {
    val currentWeekCourses: List<CourseEntity>
        get() = courses.filter { it.inWeek(selectedWeek) }
            .let { list ->
                val tj = effectiveRenderTimeJson
                if (tj == null) list else list.map { c -> c.normalizeNode(tj) }
            }

    /** 原始行(库内数据, timeJson 兼容列可能过期) */
    val currentTable: TimeTableEntity?
        get() = tables.find { it.id == selectedTableId }

    val displayMaxWeek: Int
        get() = currentTable?.let { table ->
            maxOf(1, table.maxWeek, transfers.filter {
                DateUtils.semesterStatus(table.startDate, table.maxWeek, it.sourceDate) == DateUtils.SemesterStatus.IN_RANGE
            }.maxOfOrNull { DateUtils.currentWeek(table.startDate, it.targetDate) } ?: table.maxWeek)
        } ?: 20

    internal fun withWeekRange(
        tables: List<TimeTableEntity> = this.tables,
        transfers: List<HolidayTransferEntry> = this.transfers,
    ): ScheduleState {
        val updated = copy(tables = tables, transfers = transfers)
        val week = selectedWeek.coerceIn(1, updated.displayMaxWeek)
        return if (week == selectedWeek) updated else updated.copy(selectedWeek = week)
    }

    /** issue#40: 水合后的当前表 — 节次时间域一律从这里读, 不得直接读 currentTable.timeJson */
    val effectiveCurrentTable: TimeTableEntity? by lazy {
        currentTable?.hydratedWith(effectivePeriodTable)
    }

    /** Resolve the schedule that is effective on a specific calendar date. */
    fun effectiveTableFor(date: LocalDate): TimeTableEntity? =
        currentTable?.hydratedWith(effectivePeriodTable, date)

    /** Format-only display input; real clocks and persisted data remain unchanged. */
    val effectiveRenderTimeJson: String?
        get() = effectiveCurrentTable?.timeJson?.let { TimeTableUtils.sanitizeTimeJsonForDisplay(it) }

    /** Diagnose the effective stored schedule without substituting editor defaults. */
    val periodValidation: TimeTableUtils.PeriodValidationResult?
        get() = effectiveCurrentTable?.timeJson?.let { TimeTableUtils.validateTimeJson(it) }

    val hasPeriodConflict: Boolean
        get() = periodValidation?.let { it !is TimeTableUtils.PeriodValidationResult.Valid } ?: false

    /** issue#44: 给定日期实际应"按星期几取课"; 补班日=sourceDate 星期, 放假日=无课(null), 未命中=自然星期 */
    fun courseDateFor(date: LocalDate): LocalDate? =
        com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.courseDateForDate(date, transfers)

    fun courseDayFor(date: LocalDate): Int? =
        com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.courseDayForDate(date, transfers)

    /** issue#44 正向查(仅课表页 daySwap 用): 放假日 → targetDate 星期; 未命中=自然星期 */
    fun transferDayFor(date: LocalDate): Int =
        com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.effectiveDayOfWeek(date, transfers)
}

class ScheduleViewModel : ViewModel() {

    internal val presentationCache = SchedulePresentationCache()

    private val repo: ScheduleRepository = SleepyApp.get().repository

    private val _state = MutableStateFlow(ScheduleState())
    val state: StateFlow<ScheduleState> = _state.asStateFlow()

    /** issue#40: 全部独立时间节次表(管理页列表) */
    val allPeriodTables = repo.observeAllPeriodTables()
        .stateIn(
            viewModelScope,
            kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    private data class TableEditorSubscription(
        val content: StateFlow<TableEditorContent?>,
        val job: Job,
    )
    private val tableEditorContents = mutableMapOf<Long, TableEditorSubscription>()

    // Keep a loaded editor's first frame available after child-page navigation. Continue
    // observing while it is hidden so a return never seeds a session from stale data.
    fun observeTableEditorContent(tableId: Long): StateFlow<TableEditorContent?> =
        tableEditorContents.getOrPut(tableId) {
            val job = SupervisorJob(viewModelScope.coroutineContext[Job])
            val content = combine(
                repo.observeCourses(tableId),
                repo.observeEffectivePeriodTable(tableId),
            ) { courses, periodTable -> TableEditorContent(tableId, courses.size, periodTable) }
                .stateIn(CoroutineScope(viewModelScope.coroutineContext + job), SharingStarted.Eagerly, null)
            TableEditorSubscription(content, job)
        }.content

    private val editorCreations = mutableMapOf<String, com.lingion.sleepy.ui.nav.EditorCreation>()

    internal fun newTableEditorCreation(requestId: String, restoredId: Long?, fallbackId: Long?) =
        editorCreations.getOrPut(requestId) {
            com.lingion.sleepy.ui.nav.EditorCreation(viewModelScope, restoredId,
                create = {
                    val id = createEmptyTable(commitSelection = false, notifyWidgets = false)
                    // The editor must never render a transient "not found" while Room catches up.
                    state.first { state -> state.tables.any { it.id == id } }
                    id
                },
                discard = { discardNewTableAndAwait(it, fallbackId) },
            )
        }

    internal fun newPeriodEditorCreation(requestId: String, restoredId: Long?) =
        editorCreations.getOrPut(requestId) {
            com.lingion.sleepy.ui.nav.EditorCreation(viewModelScope, restoredId,
                create = {
                    val id = insertPeriodTable(name = SleepyApp.get().getString(R.string.period_table_new))
                    allPeriodTables.first { tables -> tables.any { it.id == id } }
                    id
                },
                discard = { id ->
                    repo.deletePeriodTable(id, onlyIfUnbound = true)
                    allPeriodTables.first { tables -> tables.none { it.id == id } }
                },
            )
        }

    internal fun releaseEditorCreation(requestId: String) { editorCreations.remove(requestId) }

    /** Whether the user has explicitly selected a table (vs auto-picking default on load) */
    private var manualSelectDone = false

    /**
     * 当前在 observe 课程的协程。切换表时必须先 cancel 上一个，
     * 否则多个协程同时往 state.courses 写，后启动的会被后 emit 的旧协程覆盖，
     * 导致"显示成另一张表"的 bug。
     */
    private var coursesJob: Job? = null

    /**
     * 甲案 (设计文档 §2.1): 每张课表一个作息编辑会话状态, 按 tableId 缓存。
     * EditTableScreen 打开时经 [editStateFor] 拿到; 弹窗/再次保存逻辑全走它。
     * 表被删除时对应条目一并清理 (见 removeEditState), 避免长会话堆积。
     */
    private val editStates = mutableMapOf<Long, ScheduleEditPolicyState>()

    /**
     * 取 (必要时建) 该课表的作息编辑会话状态。
     * 同会话内 recomposition 反复调用返回同一实例 (策略/草稿得以存活)。
     * 进入编辑页时须走 [startEditSession] 重建, 保证 original 是"本次进入"的快照。
     */
    fun editStateFor(tableId: Long, originalEffectiveSchedule: PeriodTableEntity?): ScheduleEditPolicyState =
        editStates.getOrPut(tableId) {
            ScheduleEditPolicyState(tableId, originalEffectiveSchedule)
        }

    /**
     * 开始一次新的编辑会话 (EditTableScreen 每次进入调用一次, 按 tableId keyed):
     * originalEffectiveSchedule = 进入编辑時刻的实际生效作息快照
     * (绑定 → 水合源 periodTable; 未绑定 → null)。旧会话残留策略一并作废。
     */
    fun startEditSession(tableId: Long, originalEffectiveSchedule: PeriodTableEntity?): ScheduleEditPolicyState {
        val state = ScheduleEditPolicyState(tableId, originalEffectiveSchedule)
        editStates[tableId] = state
        return state
    }

    /** 该课表当前是否有已登记未执行的策略 (UI 待执行提醒 banner 依据)。 */
    fun hasPendingPolicy(tableId: Long): Boolean =
        editStates[tableId]?.let { it.pendingSchedulePolicy.value != SchedulePolicy.NONE } == true

    /** 表删除/退出编辑时清理会话状态, 防止跨会话残留策略。 */
    fun removeEditState(tableId: Long) {
        editStates.remove(tableId)
    }

    /** 甲案 §4.1: 弹窗"另有 N 张课表绑定"提示 — 绑定到指定作息表的课表数。 */
    suspend fun repoTablesBoundToCount(periodTableId: Long): Int =
        repo.getTablesBoundTo(periodTableId).size

    /**
     * 甲案 (设计文档 §3.1-§3.3, §3.5): 执行已登记的作息策略 + 完成普通保存。
     * 三选项共用同一份草稿源 (§3.4) = 用户编辑后的 draftEffectiveSchedule。
     * 全程 UndoManager 批内 = 单撤回单元(§7: 绑定关系+作息内容一次回退)。
     * 策略执行完清 pendingSchedulePolicy — 下次保存不再弹窗(invariant ④)。
     *
     * @param editedTable 普通字段(名称/日期/周次)+本表节次兼容列写值, 由 UI 层构建
     * @param onFinish 普通保存(策略写库)完成后的 UI 回调(导航返回)
     */
    fun executePolicyAndSave(
        tableId: Long,
        editedTable: TimeTableEntity,
        newTimeJson: String,
        smartConfigJson: String,
        nodesPerDay: Int,
        onFinish: () -> Unit = {}
    ): Job? {
        val editState = editStates[tableId] ?: return null
        val policy = editState.pendingSchedulePolicy.value
        val draft = editState.draftEffectiveSchedule.value
        if (policy == SchedulePolicy.NONE || draft == null) return null
        return viewModelScope.launch {
            com.lingion.sleepy.data.undo.UndoManager.beginBatch()
            try {
                // 解绑/改绑/写课程要么全部生效要么全部回滚
                val saved = repo.atomically {
                    val current = repo.getTable(tableId) ?: return@atomically false
                    // Capture the schedule courses currently reference before either policy
                    // changes the binding. The compatibility snapshot can be a different day.
                    val previousTimeJson = current.hydratedWith(repo.effectivePeriodTable(tableId)).timeJson
                    when (policy) {
                        SchedulePolicy.DETACH_COPY -> {
                            // ① 写本表内置作息(兼容列) + 解绑; X 与其他绑定课表零改动
                            // bindPeriodTable 内部走 restoredForUnbind 会把兼容列回滚到旧快照,
                            // 所以先 updateTable 写入新内置作息, 再解绑会把快照值覆盖回去 —
                            // 顺序必须反过来: 先解绑(恢复快照)再写内置列(草稿), 写入在最后保赢。
                            repo.bindPeriodTable(tableId, null)
                            repo.updateTableRemappingCourses(
                                editedTable.copy(
                                    periodTableId = null,
                                    preBindSnapshotJson = "",
                                    timeJson = newTimeJson,
                                    smartConfigJson = smartConfigJson,
                                    nodesPerDay = nodesPerDay
                                ),
                                previousTimeJson = previousTimeJson
                            )
                        }
                        SchedulePolicy.CREATE_NEW -> {
                            // ② 按课表名新建独立作息表(全局唯一名顺延, §3.2) + 改绑; X 零改动
                            val newId = insertPeriodTableWithUniqueName(
                                name = current.name,
                                defaultName = current.name,
                                timeJson = newTimeJson,
                                nodesPerDay = nodesPerDay,
                                smartConfigJson = smartConfigJson
                            )
                            repo.bindPeriodTable(tableId, newId)
                            repo.updateTableRemappingCourses(
                                editedTable.copy(
                                    periodTableId = newId,
                                    timeJson = newTimeJson,
                                    smartConfigJson = smartConfigJson,
                                    nodesPerDay = nodesPerDay
                                ),
                                previousTimeJson = previousTimeJson
                            )
                        }
                        SchedulePolicy.SYNC -> {
                            // ③ 写回共享作息表 X, 保持绑定; 全部绑定课表读到新作息
                            val boundId = current.periodTableId
                            if (boundId != null) {
                                repo.updatePeriodTable(
                                    draft.copy(
                                        id = boundId,
                                        timeJson = newTimeJson,
                                        smartConfigJson = smartConfigJson,
                                        nodesPerDay = nodesPerDay
                                    )
                                )
                                repo.updateTable(editedTable)
                            }
                        }
                        SchedulePolicy.NONE -> { /* unreachable */ }
                    }
                    true
                }
                if (!saved) return@launch
                editState.selectPolicy(SchedulePolicy.NONE)
                onFinish()
            } finally {
                com.lingion.sleepy.data.undo.UndoManager.endBatch()
            }
        }
    }

    init {
        loadTables()
        observeNearestBusyDayPrefs()
    }

    private fun observeNearestBusyDayPrefs() {
        viewModelScope.launch {
            AppPrefs.changeBus.collect { key ->
                if (key == AppPrefs.KEY_NEAREST_BUSY_DAY) {
                    recalculateWeekDisplay(resetManualSelection = true)
                }
            }
        }
    }

    private fun loadTables() {
        viewModelScope.launch {
            combine(
                repo.observeAllTables(),
                kotlinx.coroutines.flow.flowOf(LocalDate.now(AppClock))
            ) { tables, _ -> tables }
                .collect { tables ->
                    // A child page keeps its row; only an actual deletion ends its cache.
                    val existingIds = tables.mapTo(hashSetOf()) { it.id }
                    tableEditorContents.keys.filterNot { it in existingIds }.forEach { id ->
                        tableEditorContents.remove(id)?.job?.cancel()
                    }
                    if (tables.isEmpty()) {
                        // 没有课表就老实空着，不强行造占位表。
                        // selectedTableId = null，UI 走空态。
                        AppPrefs.clearCurrentTableId(SleepyApp.get())
                        _state.update {
                            it.copy(
                                tables = emptyList(),
                                selectedTableId = null,
                                weekDisplayContext = null,
                                weekSelectionManual = false
                            )
                        }
                        return@collect
                    }
                    val previous = _state.value
                    val prefTableId = AppPrefs.getCurrentTableId(SleepyApp.get())
                    val targetId = if (!manualSelectDone && prefTableId != null && tables.any { it.id == prefTableId }) {
                        prefTableId
                    } else {
                        resolveSelectedTableId(
                            tables = tables,
                            selectedTableId = previous.selectedTableId,
                            previousDefaultTableId = previous.tables.find { it.isDefault }?.id,
                            preserveSelection = manualSelectDone,
                        )
                    } ?: return@collect
                    _state.update {
                        val changed = it.selectedTableId != targetId
                        it.copy(
                            selectedTableId = targetId,
                            initialWeekSettled = if (changed) false else it.initialWeekSettled,
                            weekSelectionManual = if (changed) false else it.weekSelectionManual,
                            weekDisplayContext = if (changed) null else it.weekDisplayContext,
                        ).withWeekRange(tables, AppPrefs.getHolidayTransfers(SleepyApp.get(), targetId))
                    }
                    loadCourses(targetId)
                }
        }
    }

    private fun loadCourses(tableId: Long) {
        // 取消旧协程，避免多个 observeCourses 同时写 state.courses 互相覆盖
        coursesJob?.cancel()
        coursesJob = viewModelScope.launch {
            // issue#40: 课程流与绑定时间节次表流合并 — 时间节次表改动会 emit 新值,
            // 所有绑定课表立即按新作息解释节次(设计 §5.2 立即全部同步), 课程行不重算
            combine(
                repo.observeCourses(tableId),
                repo.observeEffectivePeriodTable(tableId)
            ) { courses, periodTable -> courses to periodTable }
                .collect { (courses, periodTable) ->
                    _state.update { st ->
                        val rawTable = st.tables.find { it.id == tableId }
                        // 水合: 绑定存在时 nodesPerDay/timeJson/smartConfigJson 以时间节次表为准
                        val table = rawTable?.hydratedWith(periodTable)
                        val now = LocalDateTime.now(AppClock)
                        val app = SleepyApp.get()
                        val trigger = AppPrefs.getNearestBusyDayTrigger(app)
                        val displayContext = table?.let {
                            WeekDisplayResolver.resolve(
                                startDate = it.startDate,
                                maxWeek = it.maxWeek,
                                now = now,
                                courses = courses,
                                timeJson = it.timeJson,
                                enabled = AppPrefs.isNearestBusyDayEnabledForSchedule(app),
                                transfers = st.transfers,
                                trigger = trigger
                            )
                        }
                        val todayContext = table?.let {
                            WeekDisplayResolver.resolve(
                                startDate = it.startDate,
                                maxWeek = it.maxWeek,
                                now = now,
                                courses = courses,
                                timeJson = it.timeJson,
                                enabled = AppPrefs.isNearestBusyDayEnabledForToday(app),
                                transfers = st.transfers,
                                trigger = trigger
                            )
                        }
                        val week = displayContext?.actualWeek ?: 1
                        // v7.10.16s: 只更新真实周(currentWeek, 供"回到本周"), 不再重置 selectedWeek —
                        // 用户在第 x 周编辑/删课, 保存回来仍停在 x 周(此前被拽回真实周=跳回第一周体验)。
                        // 首次加载(initial=true)仍落真实周, 保持原行为
                        st.copy(
                            courses = courses,
                            currentWeek = week,
                            selectedWeek = when {
                                !st.initialWeekSettled -> displayContext?.targetWeek ?: week
                                !st.weekSelectionManual -> displayContext?.targetWeek ?: week
                                else -> st.selectedWeek
                            },
                            weekDisplayContext = displayContext,
                            todayDisplayContext = todayContext,
                            initialWeekSettled = true,
                            nodesPerDay = table?.nodesPerDay ?: 12,
                            effectivePeriodTable = periodTable
                        )
                    }
                    // 课程数据变更后刷新所有 widget
                    try {
                        com.lingion.sleepy.widget.WidgetUpdater.notifyDataChanged(
                            com.lingion.sleepy.SleepyApp.get()
                        )
                    } catch (_: Exception) {}
                }
        }
    }

    fun selectTable(id: Long) {
        manualSelectDone = true
        val app = SleepyApp.get()
        AppPrefs.setCurrentTableId(app, id)
        // 切表 = 新学期语境, 周选择回到该表真实周(initialWeekSettled 复位, loadCourses 重新落周)
        _state.update {
            it.copy(
                selectedTableId = id,
                initialWeekSettled = false,
                weekSelectionManual = false,
                weekDisplayContext = null
            ).withWeekRange(transfers = AppPrefs.getHolidayTransfers(app, id))
        }
        loadCourses(id)
        // 切表后同步数据库 isDefault，使小组件与流体云严格跟随 App 当前选中表
        viewModelScope.launch {
            try {
                repo.setDefault(id)
                app.notificationScheduler.reconcileActiveFluidCloud()
                com.lingion.sleepy.widget.WidgetUpdater.notifyDataChanged(app)
            } catch (_: Exception) {}
        }
    }

    /**
     * v7.10.15 创建课表副本 — 全量复制表配置+课程, 新副本不接管默认表也不切选中,
     * 使用命名弹窗确认的名称，写入前再次校验空白和全局重名。
     * v7.10.16w: 建表+插课是一个撤回动作 — beginBatch 保首快照, 撤回一次整步回退
     * (此前两步写两次覆盖快照, 撤回只删掉课程行留下空表壳)。
     */
    suspend fun duplicateTable(id: Long, newName: String): Long {
        val name = newName.trim()
        if (name.isBlank()) return -2L
        val source = repo.getTable(id) ?: return -1L
        if (com.lingion.sleepy.util.TimeTableUtils.isTableNameTaken(
                name,
                repo.getAllTables().map { it.name },
                repo.getAllPeriodTables().map { it.name }
            )
        ) return -2L
        val courses = repo.getCourses(id)
        com.lingion.sleepy.data.undo.UndoManager.beginBatch()
        val newId = try {
            val newId = repo.insertTable(
                source.copy(
                    id = 0, name = name, isDefault = false, createdAt = System.currentTimeMillis(),
                    reminderOverride = null, jwSchoolSourceJson = "", jwSchoolSourceVerified = false,
                )
            )
            if (courses.isNotEmpty()) {
                // groupId 整组映射到新 UUID — 同一门课的节次共享新组 ID, 副本内仍可整组编辑
                val groupMap = courses.associate { it.groupId to java.util.UUID.randomUUID().toString() }
                repo.insertCourses(courses.map { it.copy(id = 0, groupId = groupMap[it.groupId] ?: it.groupId, tableId = newId) })
            }
            newId
        } finally {
            com.lingion.sleepy.data.undo.UndoManager.endBatch()
        }
        com.lingion.sleepy.widget.WidgetUpdater.notifyDataChanged(com.lingion.sleepy.SleepyApp.get())
        return newId
    }

    /** Create a new empty table with auto-generated name.
     *  @param commitSelection if true (default), immediately switches the selected table
     *         to the new one. If false, the table is inserted but selection is not changed —
     *         useful when the caller plans to either roll back the new table or commit the
     *         selection later. */
    suspend fun createEmptyTable(commitSelection: Boolean = true, notifyWidgets: Boolean = true): Long {
        val existingNames = _state.value.tables.map { it.name }
        var index = _state.value.tables.size + 1
        var name = com.lingion.sleepy.SleepyApp.get().getString(R.string.default_table_with_num, index)
        while (name in existingNames) { index++; name = com.lingion.sleepy.SleepyApp.get().getString(R.string.default_table_with_num, index) }
        val now = LocalDate.now(AppClock)
        val lastWeekMonday = now.with(java.time.DayOfWeek.MONDAY).minusWeeks(1)
        // 没有任何表时，新表自动 isDefault = true，避免出现"无默认表"
        val isFirstTable = _state.value.tables.isEmpty()
        val table = TimeTableEntity(
            name = name,
            startDate = lastWeekMonday.toString(),
            isDefault = isFirstTable
        )
        val id = repo.insertTable(table)
        // insertTable already establishes the first/default table.
        if (commitSelection) {
            // 创建后立刻把 state 切到新表，并加载新课程。
            // 否则 loadTables 协程 observeAllTables emit 会因为 manualSelectDone=true + selectedTableId!=null
            // 继续保留旧表选择，导致 UI 显示"默认课表"而非用户新建的课表。
            manualSelectDone = true
            AppPrefs.setCurrentTableId(SleepyApp.get(), id)
            _state.update {
                it.copy(selectedTableId = id)
                    .withWeekRange(transfers = AppPrefs.getHolidayTransfers(SleepyApp.get(), id))
            }
            loadCourses(id)
        } else {
            // 不切选中：仅通知 widget 刷新（observeAllTables 会带回新表，但不切 selectedTableId）
        }
        // Uncommitted editor rows do not need to refresh home-screen widgets.
        if (notifyWidgets) {
            try {
                com.lingion.sleepy.widget.WidgetUpdater.notifyDataChanged(SleepyApp.get())
            } catch (_: Exception) {}
        }
        return id
    }

    /** 修改共享时间节次表内容；标准课保持节次绑定，边缘编号顺延时迁移其引用。 */
    fun updatePeriodTableContent(table: com.lingion.sleepy.data.entity.PeriodTableEntity): Job =
        viewModelScope.launch { repo.savePeriodTable(table) }

    /** issue#40: 换绑课程表的时间节次表(只写 periodTableId, 课程行零改动) */
    fun bindPeriodTable(timeTableId: Long, periodTableId: Long?) {
        viewModelScope.launch { repo.bindPeriodTable(timeTableId, periodTableId) }
    }

    /** issue#40: 复制时间节次表, 返回新副本 id (-1 = 源不存在) */
    suspend fun copyPeriodTable(sourceId: Long): Long = repo.copyPeriodTable(sourceId)

    /**
     * v1.0.56 T8: 复制作息表预填名 — 原名参与全局唯一名顺延(原名2/3/4…),
     * 原名本身不占位(复制期间源表仍在, 建议名永远 ≠ 源名, 无需排除源自身)。
     */
    suspend fun suggestPeriodTableCopyName(sourceId: Long): String? {
        val src = repo.getAllPeriodTables().firstOrNull { it.id == sourceId } ?: return null
        val courseNames = repo.getAllTables().map { it.name }
        val periodNames = repo.getAllPeriodTables().map { it.name }
        return com.lingion.sleepy.util.TimeTableUtils.suggestUniqueName(
            src.name, courseNames, periodNames
        )
    }

    /**
     * v1.0.56 T8: 按用户确认的名字建副本(编辑弹窗确认后才落库)。
     * 返回新副本 id; 名字为空回退源名。撞名由调用方先查(guard 已在 repo 层无, UI 层实时标错)。
     */
    suspend fun copyPeriodTableAs(sourceId: Long, newName: String): Long {
        val src = repo.getPeriodTable(sourceId) ?: return -1L
        val courseNames = repo.getAllTables().map { it.name }
        val periodNames = repo.getAllPeriodTables().map { it.name }
        if (newName.isNotBlank() && com.lingion.sleepy.util.TimeTableUtils.isTableNameTaken(
                newName, courseNames, periodNames
            )
        ) return -2L
        return repo.copyPeriodTableAs(sourceId, newName.ifBlank { src.name })
    }

    /** issue#40: 全库课程(保存预览用) — 预览须覆盖所有绑定表的课, state.courses 只装当前选中表 */
    suspend fun getAllCourses(): List<com.lingion.sleepy.data.entity.CourseEntity> = repo.getAllCourses()

    /** 删除作息表，并将各绑定课表切换为内容相同的内置作息。 */
    suspend fun deletePeriodTable(id: Long): Boolean = repo.deletePeriodTable(id)

    /**
     * issue#40: 丢弃一个从未保存过的新建时间节次表(创建即落库的残留清理)。
     * 与课表侧 [discardNewTable] 同语义 — 用户在编辑页点了返回(=放弃), 该空行
     * 不应遗留在管理页列表里。如果已被其他课表绑定则保留。
     */
    fun discardNewPeriodTable(id: Long) {
        viewModelScope.launch { repo.deletePeriodTable(id, onlyIfUnbound = true) }
    }

    /** issue#40: 新建空白时间节次表 */
    suspend fun insertPeriodTable(
        name: String,
        timeJson: String = com.lingion.sleepy.util.TimeTableUtils.DEFAULT_TIME_JSON,
        nodesPerDay: Int = 12,
        smartConfigJson: String = ""
    ): Long = repo.insertPeriodTable(
        com.lingion.sleepy.data.entity.PeriodTableEntity(
            name = name, nodesPerDay = nodesPerDay,
            timeJson = timeJson, smartConfigJson = smartConfigJson
        )
    )

    /**
     * v1.0.56 T7: 新建作息表(自动唯一命名) — 全局唯一名(课表∪作息表)顺延,
     * 空 name 走默认名「新建作息表」参与顺延。新建入口(管理页卡/管理页按钮)统一走这里。
     */
    suspend fun insertPeriodTableWithUniqueName(
        name: String,
        defaultName: String,
        timeJson: String = com.lingion.sleepy.util.TimeTableUtils.DEFAULT_TIME_JSON,
        nodesPerDay: Int = 12,
        smartConfigJson: String = ""
    ): Long {
        val courseNames = repo.getAllTables().map { it.name }
        val periodNames = repo.getAllPeriodTables().map { it.name }
        val unique = com.lingion.sleepy.util.TimeTableUtils.suggestUniqueName(
            name, courseNames, periodNames, defaultName = defaultName
        )
        return insertPeriodTable(unique, timeJson, nodesPerDay, smartConfigJson)
    }

    /** v1.0.56 T9: 全局唯一名预填用 — 一次性取全部课表名 */
    suspend fun getAllTableNamesOnce(): List<String> = repo.getAllTables().map { it.name }

    /** v1.0.56 T9: 全局唯一名预填用 — 一次性取全部作息表名 */
    suspend fun getAllPeriodTableNamesOnce(): List<String> = repo.getAllPeriodTables().map { it.name }

    fun updateTable(table: TimeTableEntity) {
        viewModelScope.launch { repo.updateTable(table) }
    }

    /** 2026-09-23 症状3修复: 仅写课程表元数据, 不动绑定关系。 */
    fun updateTableMetadata(table: TimeTableEntity, writeTimeDomain: Boolean = false) {
        viewModelScope.launch { repo.updateTableMetadata(table, writeTimeDomain) }
    }

    /** 2026-09-23 症状3修复: 元数据 + 共享作息表内容, 单事务原子双写。 */
    fun updateTableMetadataWithPeriodTable(
        table: TimeTableEntity,
        periodTable: com.lingion.sleepy.data.entity.PeriodTableEntity
    ): Job = viewModelScope.launch { repo.updateTableMetadataWithPeriodTable(table, periodTable) }

    /** 2026-09-23 症状3修复: 元数据 + 换绑/解绑(+目标作息表内容), 单事务原子完成。 */
    fun updateTableMetadataAndBind(
        table: TimeTableEntity,
        periodTableId: Long?,
        periodContent: com.lingion.sleepy.data.entity.PeriodTableEntity? = null
    ): Job = viewModelScope.launch { repo.updateTableMetadataAndBind(table, periodTableId, periodContent) }

    /** issue#28 P3: 保存课表编辑 — timeJson 变更时课程节次按绝对时间自适应 */
    fun updateTableRemappingCourses(table: TimeTableEntity): Job =
        viewModelScope.launch { repo.updateTableRemappingCourses(table) }

    fun deleteTable(id: Long) {
        viewModelScope.launch {
            repo.deleteTable(id)
            manualSelectDone = false
        }
    }

    /** Discard a newly-created table that was never saved by the user.
     *  Deletes the table and reverts selection to the previous default table. */
    fun discardNewTable(newId: Long, fallbackId: Long?) {
        viewModelScope.launch { discardNewTableAndAwait(newId, fallbackId) }
    }

    private suspend fun discardNewTableAndAwait(newId: Long, fallbackId: Long?) {
        repo.deleteTable(newId)
        manualSelectDone = false
        val remaining = repo.observeAllTables().first().filter { it.id != newId }
        val targetId = fallbackId?.takeIf { id -> remaining.any { it.id == id } }
            ?: remaining.find { it.isDefault }?.id
            ?: remaining.firstOrNull()?.id
        if (targetId != null) selectTable(targetId)
        // Keep the editor visible until the parent can render the cleaned list.
        state.first { value -> value.tables.none { it.id == newId } }
    }

    fun changeWeek(week: Int) {
        // 防呆: 下限 1, 上限 maxWeek — 之前只有下限, 右箭头可以无限翻出学期范围外
        val maxWeek = _state.value.displayMaxWeek
        if (week < 1 || week > maxWeek) return
        _state.update { it.copy(selectedWeek = week, weekSelectionManual = true) }
    }

    fun refreshWeekDisplay() {
        recalculateWeekDisplay(resetManualSelection = false)
    }

    private fun recalculateWeekDisplay(resetManualSelection: Boolean = false) {
        val current = _state.value
        val table = current.effectiveCurrentTable ?: return
        val now = LocalDateTime.now(AppClock)
        val app = SleepyApp.get()
        val trigger = AppPrefs.getNearestBusyDayTrigger(app)
        val context = WeekDisplayResolver.resolve(
            startDate = table.startDate,
            maxWeek = table.maxWeek,
            now = now,
            courses = current.courses,
            timeJson = table.timeJson,
            enabled = AppPrefs.isNearestBusyDayEnabledForSchedule(app),
            transfers = current.transfers,
            trigger = trigger
        )
        val todayContext = WeekDisplayResolver.resolve(
            startDate = table.startDate,
            maxWeek = table.maxWeek,
            now = now,
            courses = current.courses,
            timeJson = table.timeJson,
            enabled = AppPrefs.isNearestBusyDayEnabledForToday(app),
            transfers = current.transfers,
            trigger = trigger
        )
        _state.update {
            val manual = if (resetManualSelection) false else it.weekSelectionManual
            val selected = if (manual) it.selectedWeek else context.targetWeek
            it.copy(
                currentWeek = context.actualWeek,
                weekDisplayContext = context,
                todayDisplayContext = todayContext,
                selectedWeek = selected,
                weekSelectionManual = manual,
            )
        }
    }

    /**
     * v7.10.16 撤回最近一次数据改动(导入/加课/编辑/删课/删表/建表...)。
     * 返回 false = 没有可撤回的操作(调用方 toast 提示)。
     */
    suspend fun undoLastChange(): Boolean {
        val ok = repo.restoreLastSnapshot()
        if (ok) manualSelectDone = false   // 恢复后选中态交回 default 表
        return ok
    }

    /**
     * 2026-09-21 用户令: 取消最近一次撤回(单级 redo)。
     * 返回 false = 没有可取消的撤回(调用方 toast 提示)。
     */
    suspend fun redoLastUndo(): Boolean {
        val ok = repo.redoLastUndo()
        if (ok) manualSelectDone = false   // 恢复后选中态交回 default 表(与 undo 同语义)
        return ok
    }

    fun openCourse(id: Long) {
        _state.update { it.copy(selectedCourseId = id, showCourseDialog = true) }
    }

    fun dismissCourseDialog() {
        _state.update { it.copy(showCourseDialog = false) }
    }

    /**
     * issue#44: 设置页保存调休映射后, 通知 VM 重新拉当前表的映射。
     * 现有 courses 列表不需重查, 只需刷新 dayFor() 的真源, 一次 reload 即生效。
     */
    fun refreshTransfer() {
        val id = _state.value.selectedTableId ?: return
        _state.update { it.withWeekRange(transfers = AppPrefs.getHolidayTransfers(SleepyApp.get(), id)) }
        recalculateWeekDisplay()
    }

    fun addEmptyCourse() {
        viewModelScope.launch {
            val tableId = _state.value.selectedTableId
                ?: createEmptyTable()  // 没课表就先生成一张，再加课
            val empty = CourseEntity(
                groupId = java.util.UUID.randomUUID().toString(),
                tableId = tableId,
                courseName = com.lingion.sleepy.SleepyApp.get().getString(com.lingion.sleepy.R.string.new_course),
                teacher = "",
                room = "",
                day = DateUtils.todayDayOfWeek(),
                startNode = 1,
                step = 1,
                startWeek = _state.value.currentWeek,
                endWeek = _state.value.currentWeek + 16,
                color = "#FF6750A4"
            )
            val id = repo.insertCourse(empty)
            openCourse(id)
        }
    }

    fun updateCourse(course: CourseEntity) {
        viewModelScope.launch { repo.updateCourse(course) }
    }

    fun deleteCourse(id: Long) {
        viewModelScope.launch {
            repo.deleteCourse(id)
            dismissCourseDialog()
        }
    }
}
