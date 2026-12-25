package com.lingion.sleepy.ui.screen.imports

import android.app.Activity
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.diff.CourseUpdateDiff
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftPeriod
import com.lingion.sleepy.data.jw.JwImportDraftPhase
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.ui.component.resolveAutoPeriodConfig
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class JwImportStage { SelectSchool, WebViewLogin, Preview, ConfigureConfirm }

/**
 * 一次导入共享的编辑状态。随页面组合销毁，切换阶段时保留草稿和正在执行的任务。
 * 不放进 ViewModel，避免在 Activity 重建后保留旧的 Activity 和 WebView。
 */
internal class JwImportSession(
    val activity: JwImportActivity,
    val scope: CoroutineScope,
    val jwViewModel: JwImportViewModel,
    val incomingDraftId: String?,
    var targetTableId: Long,
    val updateMode: Boolean,
    initialSourceSchool: JwSchoolInfo?,
) {
    private val draftRepository = SleepyApp.get().importDraftRepository

    var selectedSchool by mutableStateOf(initialSourceSchool)
    var catalogNotice by mutableStateOf(initialSourceSchool?.takeIf { !updateMode && it.isUnverified })
    var reportDialogSchool by mutableStateOf<JwSchoolInfo?>(null)
    var stage by mutableStateOf<JwImportStage>(
        if (updateMode && initialSourceSchool != null) JwImportStage.WebViewLogin
        else JwImportStage.SelectSchool
    )
    var errorMsg by mutableStateOf<String?>(null)
    var statusMsg by mutableStateOf<String?>(null)
    // 排查全量包导出: 错误弹窗点"导出排查全量包"按钮后由 JwCaptureDump 落 zip
    var lastCaptureResult by mutableStateOf<FrameCaptureResult?>(null)
    var lastDiagnosticSnapshot by mutableStateOf<JwDiagnosticSnapshot?>(null)
    var webViewForDump by mutableStateOf<WebView?>(null)
    // 返回时取消未完成的抓取。网页销毁只中止还依赖网页回调的导出。
    var captureJob: Job? = null
    var liveDumpJob: Job? = null
    // 草稿快照使用 selectedSchool，排错不能覆盖正式导入的学校。
    var diagnosticSchool by mutableStateOf<JwSchoolInfo?>(null)
    var diagnosticCapture by mutableStateOf<JwDiagnosticCapture?>(null)
    var catalogNoticeForDiagnostics by mutableStateOf(false)
    // 排查包导出原子进度 (2026-09-21 用户: 每一步在哪+百分之多少, 禁黑箱等待)
    var dumpProgress by mutableStateOf<DiagDumpProgress?>(null)

    var importFinished by mutableStateOf(false)
    var isApplying by mutableStateOf(false)
    var importPreview by mutableStateOf<ImportPreview?>(null)
    var updateDiff by mutableStateOf<CourseUpdateDiff?>(null)
    // 2026-10-26 用户定令: 加课路(JwImportStage.Preview 仅在 targetTableId>0 时到达)
    // 解析后先逐组勾选, 确认后才进 ImportPreviewDialog。
    var courseSelectionDone by mutableStateOf(false)
    // 勾选确认后到重建 preview 完成前, 勾选页保持在场, 避免全量数据闪现确认框。
    var courseSelectionApplying by mutableStateOf(false)
    var thuSkippedCount by mutableIntStateOf(0)
    var exitDraftState by mutableStateOf(ExitDraftState())

    // 解析后的课程暂存 + 配置确认状态
    var parsedCourses by mutableStateOf<List<JwCourse>>(emptyList())
    var parsedSchool by mutableStateOf<JwSchoolInfo?>(null)
    var draftId by mutableStateOf(incomingDraftId)
    var configStartDate by mutableStateOf("")
    var parsedDatedCourseOrigin by mutableStateOf("")
    var shsmuStartReply by mutableStateOf<((String?) -> Unit)?>(null)
    var configTermWeekCount by mutableIntStateOf(0)
    var configTermWeekText by mutableStateOf("")
    var importSourceJson by mutableStateOf("")
    var configComboScheduleJson by mutableStateOf("")
    var selectedSgAdapterId by mutableStateOf("")
    var configTimeJson by mutableStateOf("")
    var configRows by mutableStateOf(emptyList<TimeTableUtils.TimeSlotRow>())
    var configSmartConfig by mutableStateOf(SmartPeriodConfig())
    // v1.0.56 T6: 第三 Tab 绑定选择 — null=未绑定(用教务解析出的节次); 落库时同步 periodTableId
    var configBindPeriodTableId by mutableStateOf<Long?>(null)
    // Fresh capture and restored draft explicitly seed this editable value.
    var configTableName by mutableStateOf("")

    private fun currentDraftSnapshot(): JwImportDraftSnapshot? {
        val school = selectedSchool ?: parsedSchool ?: return null
        return JwImportDraftSnapshot(
            school = school,
            courses = parsedCourses,
            periods = configRows.map { JwImportDraftPeriod(it.node, it.start, it.end) },
            termStartDate = configStartDate,
            datedCourseOrigin = parsedDatedCourseOrigin,
            // Unvalidated editor text remains recoverable without violating the numeric draft domain.
            termWeekCount = configTermWeekCount.takeIf { it in 0..366 } ?: 0,
            termWeekText = configTermWeekText,
            importSourceJson = importSourceJson,
            comboScheduleJson = configComboScheduleJson,
            selectedSgAdapterId = selectedSgAdapterId,
            tableName = configTableName,
            targetTableId = targetTableId.coerceAtLeast(0L),
            smartConfigJson = Json.encodeToString(configSmartConfig),
            phase = if (parsedCourses.isEmpty()) {
                JwImportDraftPhase.WEBVIEW_LOGIN
            } else {
                JwImportDraftPhase.CONFIGURE_CONFIRM
            },
        )
    }

    fun checkpointDraft() {
        val id = draftId ?: return
        val snapshot = currentDraftSnapshot() ?: return
        scope.launch { draftRepository.update(id, snapshot) }
    }

    fun requestExit() {
        if (isApplying) return
        // 更新已有课表可以随时重新发起，不为它留草稿
        if (updateMode) { activity.finish(); return }
        val result = reduceExitDraftState(exitDraftState, ExitDraftEvent.RequestExit)
        exitDraftState = result.state
        if (result.outcome == ExitDraftOutcome.FinishDirectly) activity.finish()
    }

    fun completeImport() {
        importFinished = true
    }

    // 2026-10-18 离线回路: 项目无云端、不上传任何数据 — 导入失败用户会开 issue,
    // 成功却是静默的。unverified 学校成功后先弹报告弹窗(复制文本 + 拉起 QQ 群粘贴),
    // 维护者据此在 school_url_evidence 翻 verified, 下个版本该学校不再出现确认/报告。
    // supported 学校维持原静默 finish, 零额外打扰。
    suspend fun finishOrReport(school: JwSchoolInfo?) {
        // 草稿入口据此关闭添加页；停在报告弹窗时离开也算写入成功
        activity.setResult(Activity.RESULT_OK)
        // 导入真正落库后才记「最近导入的学校」— 选校页/登录页的往返不算。
        // 两条成功路径(新建课表 / 更新已有课表)都从这里收口。
        if (school != null) AppPrefs.recordRecentJwSchool(activity, school.stableKey)
        // 课程已经写入，先清掉草稿；停在报告弹窗时离开也不会留下能重复导入的草稿
        draftId?.let { draftRepository.delete(it) }
        draftId = null
        exitDraftState = exitDraftState.copy(activeImport = false)
        if (school != null && school.isUnverified) {
            reportDialogSchool = school
        } else {
            completeImport()
        }
    }

    fun handleExitChoice(choice: ExitDraftChoice) {
        val result = reduceExitDraftState(exitDraftState, ExitDraftEvent.Choose(choice))
        exitDraftState = result.state
        when (result.outcome) {
            ExitDraftOutcome.KeepDraft -> {
                val snapshot = currentDraftSnapshot()
                if (snapshot == null) {
                    activity.finish()
                } else {
                    scope.launch {
                        if (draftId == null) {
                            draftId = draftRepository.save(
                                snapshot,
                                sourceType = "jw",
                                sourceUrl = snapshot.school.url,
                            )
                        } else {
                            draftRepository.update(draftId!!, snapshot)
                        }
                        activity.finish()
                    }
                }
            }
            ExitDraftOutcome.DeleteDraft -> {
                val id = draftId
                if (id != null) {
                    scope.launch {
                        draftRepository.delete(id)
                        activity.finish()
                    }
                } else {
                    activity.finish()
                }
            }
            ExitDraftOutcome.None,
            ExitDraftOutcome.FinishDirectly -> Unit
        }
    }

    suspend fun restoreDraft() {
        val id = incomingDraftId ?: return
        val snapshot = withContext(Dispatchers.IO) { draftRepository.get(id) }
        if (snapshot == null) {
            errorMsg = activity.getString(R.string.import_drafts_empty)
            return
        }
        draftId = id
        // 目标课表已被删除时改为新建课表，避免写进不存在的课表
        targetTableId = snapshot.targetTableId.takeIf { tableId ->
            tableId > 0L && SleepyApp.get().repository.getTable(tableId) != null
        } ?: 0L
        parsedSchool = snapshot.school
        selectedSchool = snapshot.school
        parsedCourses = snapshot.courses
        configStartDate = snapshot.termStartDate
        parsedDatedCourseOrigin = snapshot.datedCourseOrigin
        configTermWeekCount = snapshot.termWeekCount
        configTermWeekText = snapshot.termWeekText
            ?: snapshot.termWeekCount.takeIf { it > 0 }?.toString()
            ?: snapshot.courses.maxOfOrNull { it.endWeek }?.toString().orEmpty()
        configTermWeekCount = configTermWeekText.toIntOrNull() ?: 0
        importSourceJson = snapshot.importSourceJson
        configComboScheduleJson = snapshot.comboScheduleJson
        selectedSgAdapterId = snapshot.selectedSgAdapterId
        configTableName = snapshot.tableName.ifBlank {
            activity.getString(R.string.jw_import_title, snapshot.school.name)
        }
        configRows = snapshot.periods.map {
            TimeTableUtils.TimeSlotRow(it.node, it.start, it.end)
        }
        configTimeJson = TimeTableUtils.buildTimeJsonFromRows(configRows)
        // issue#23 T5: 草稿已存配置仍能 derive 出恢复的行 → 原样保留;
        // 缺失/损坏 → 从恢复行重推断; 行不可推断(不完整/畸形) → 保底默认,
        // TimeSlotEditor 内保持手动模式 + 既有校验兜底, 不写猜测值。
        val restoredStored = snapshot.smartConfigJson.takeIf { it.isNotBlank() }
            ?.let { runCatching { Json.decodeFromString<SmartPeriodConfig>(it) }.getOrNull() }
        configSmartConfig = resolveAutoPeriodConfig(
            configRows, restoredStored
        ) ?: SmartPeriodConfig(
            totalPeriods = configRows.size.coerceAtLeast(1),
            startTime = configRows.firstOrNull()?.start?.takeIf { it.isNotBlank() } ?: "08:00"
        )
        // v1.0.56 T10: 默认选中「本次导入自动建作息表」(合成 id=-1)
        configBindPeriodTableId = -1L
        exitDraftState = exitDraftState.copy(activeImport = true)
        stage = when (snapshot.phase) {
            JwImportDraftPhase.WEBVIEW_LOGIN -> if (snapshot.requiresSchoolConfirmation) {
                catalogNotice = snapshot.school
                JwImportStage.SelectSchool
            } else JwImportStage.WebViewLogin
            JwImportDraftPhase.CONFIGURE_CONFIRM ->
                if (targetTableId > 0L) JwImportStage.Preview else JwImportStage.ConfigureConfirm
        }
    }
}
