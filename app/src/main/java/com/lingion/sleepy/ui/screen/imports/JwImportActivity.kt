package com.lingion.sleepy.ui.screen.imports

import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftPhase
import com.lingion.sleepy.data.jw.JwImportDraftPeriod
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportReport
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.JwShsmuCaptureCalendar
import com.lingion.sleepy.data.jw.UcasDetailFetch
import com.lingion.sleepy.data.diff.CourseUpdateDiff
import com.lingion.sleepy.data.diff.diffImportedCourses
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.ui.component.DatePickerField
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.PeriodTableOption as TimeSlotEditorPeriodTableOption
import com.lingion.sleepy.ui.component.TimeSlotEditor
import com.lingion.sleepy.ui.component.resolveAutoPeriodConfig
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioPageHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import android.webkit.WebView
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.EffectivePeriodResolver
import com.lingion.sleepy.util.QqJoin
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.usableComboScheduleJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberCoroutineScope
import com.lingion.sleepy.R
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * 教务直连导入主屏
 *
 * 流程：学校选择 → WebView 登录抓 HTML → 解析 → 复用 ImportScreen 现有预览 → 落库
 *
 * HEU 走 WISEDU 金智教务协议；其他学校按学校配置的协议类型选择 parser。
 */
class JwImportActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TARGET_TABLE_ID = "extra_target_table_id"
        const val EXTRA_UPDATE_TABLE = "extra_update_table"
        const val EXTRA_DRAFT_ID = "extra_import_draft_id"
    }

    // configChanges="uiMode" 不重建 Activity → isSystemInDarkTheme() 不 recomposition。
    // 初始值在 onCreate 赋 — 属性初始化器读 resources 会在构造函数阶段执行,
    // 此时 attachBaseContext 未调, resources 访问 NPE → 启动秒崩(v1.0.55 翻车点)。
    private val uiNightModeState: androidx.compose.runtime.MutableState<Int> =
        androidx.compose.runtime.mutableStateOf(Configuration.UI_MODE_NIGHT_UNDEFINED)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        uiNightModeState.value = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uiNightModeState.value =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        enableEdgeToEdge()
        setContent {
            val systemDark = uiNightModeState.value == Configuration.UI_MODE_NIGHT_YES
            val dark = remember(systemDark) {
                AppPrefs.isDarkMode(this@JwImportActivity, systemDark)
            }
            val themeKey by AppPrefs.themeKeyFlow(this@JwImportActivity)
                .collectAsState(initial = AppPrefs.getThemeKey(this@JwImportActivity))
            SleepyThemeProvider(darkTheme = dark, themeKey = themeKey) {
                val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
                val jwViewModel: JwImportViewModel = viewModel()
                val jwSchools by jwViewModel.schools.collectAsState()
                val jwImportState by jwViewModel.importState.collectAsState()
                val scheduleViewModel: ScheduleViewModel = viewModel()
                // v1.0.56 T6: 第三 Tab「作息表」数据源 — 绑定现有作息表直接用
                val allPeriodTables by scheduleViewModel.allPeriodTables.collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()
                val draftRepository = SleepyApp.get().importDraftRepository
                val incomingDraftId = intent.getStringExtra(EXTRA_DRAFT_ID)
                val targetTableId = intent.getLongExtra(EXTRA_TARGET_TABLE_ID, 0L)
                val updateMode = intent.getBooleanExtra(EXTRA_UPDATE_TABLE, false)
                var authorizedUpdateSourceJson by remember { mutableStateOf<String?>(null) }
                var updateSourceChecked by remember(updateMode) { mutableStateOf(!updateMode) }
                LaunchedEffect(updateMode, targetTableId, jwSchools, jwImportState) {
                    if (!updateMode) return@LaunchedEffect
                    if (jwSchools.isEmpty()) {
                        if (jwImportState is JwImportViewModel.ImportState.Error) {
                            updateSourceChecked = true
                            finish()
                        }
                        return@LaunchedEffect
                    }
                    val source = try {
                        val target = SleepyApp.get().repository.getTable(targetTableId)
                        target?.takeIf { it.jwSchoolSourceVerified }?.let {
                            com.lingion.sleepy.data.jw.JwImportDraftCodec.schoolFromSourceJson(
                                it.jwSchoolSourceJson, jwSchools, sourceVerified = true,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    authorizedUpdateSourceJson = source?.let {
                        com.lingion.sleepy.data.jw.JwImportDraftCodec.toSchoolSourceJson(it)
                    }
                    updateSourceChecked = true
                    if (source == null) finish()
                }
                val initialSourceJson = authorizedUpdateSourceJson
                val initialSourceSchool = remember(initialSourceJson, jwSchools) {
                    initialSourceJson?.let {
                        com.lingion.sleepy.data.jw.JwImportDraftCodec.schoolFromSourceJson(
                            it, jwSchools, sourceVerified = true,
                        )
                    }
                }
                // 组合树, 滚动位置/搜索词全部销毁。各 stage 分支内容包独立 key 的
                // SaveableStateProvider(key = stage 类名), WebView 登录返回学校列表时
                // 列表滚动位置与 rememberSaveable 态原样恢复。
                val saveableStateHolder: SaveableStateHolder = rememberSaveableStateHolder()

                var selectedSchool by remember(initialSourceSchool) { mutableStateOf(initialSourceSchool) }
                var catalogNotice by remember(updateMode) {
                    mutableStateOf(initialSourceSchool?.takeIf { !updateMode && it.isUnverified })
                }
                // 2026-10-18 离线回路: 未验证学校导入成功后弹报告弹窗(复制+加QQ群), 已验证学校维持静默 finish
                var reportDialogSchool by remember { mutableStateOf<JwSchoolInfo?>(null) }
                var stage by remember(updateMode, initialSourceSchool) {
                    mutableStateOf<Stage>(
                        if (updateMode && initialSourceSchool != null) Stage.WebViewLogin
                        else Stage.SelectSchool
                    )
                }
                var errorMsg by remember { mutableStateOf<String?>(null) }
                var statusMsg by remember { mutableStateOf<String?>(null) }
                val statusSnackbarHostState = remember { SnackbarHostState() }
                // 排查全量包导出: 错误弹窗点"导出排查全量包"按钮后由 JwCaptureDump 落 zip
                var lastCaptureResult by remember { mutableStateOf<FrameCaptureResult?>(null) }
                var lastDiagnosticSnapshot by remember { mutableStateOf<JwDiagnosticSnapshot?>(null) }
                var webViewForDump by remember { mutableStateOf<WebView?>(null) }
                // 正在解析的抓取，以及仍要读取网页的排查包导出；离开网页时一并取消。
                val captureJob = remember { mutableStateOf<Job?>(null) }
                val liveDumpJob = remember { mutableStateOf<Job?>(null) }
                // 仅排错的学校与 selectedSchool 分开保存：草稿快照读的是后者，排错不能改动它。
                var diagnosticSchool by remember { mutableStateOf<JwSchoolInfo?>(null) }
                var diagnosticCapture by remember { mutableStateOf<JwDiagnosticCapture?>(null) }
                var catalogNoticeForDiagnostics by remember { mutableStateOf(false) }
                // 排查包导出原子进度 (2026-09-21 用户: 每一步在哪+百分之多少, 禁黑箱等待)
                var dumpProgress by remember { mutableStateOf<DiagDumpProgress?>(null) }
                // #27: 红条此前只置不清,报错后必须退出页面才消失。阶段一切换即清零。
                LaunchedEffect(stage) { errorMsg = null }
                var importFinished by remember { mutableStateOf(false) }
                var isApplying by remember { mutableStateOf(false) }
                var importPreview by remember { mutableStateOf<ImportPreview?>(null) }
                var updateDiff by remember { mutableStateOf<CourseUpdateDiff?>(null) }
                // 2026-10-26 用户定令: 加课路(Stage.Preview 仅在 targetTableId>0 时到达)
                // 解析后先逐组勾选, 确认后才进 ImportPreviewDialog。
                var courseSelectionDone by remember { mutableStateOf(false) }
                // 勾选确认后到重建 preview 完成前, 勾选页保持在场, 避免全量数据闪现确认框。
                var courseSelectionApplying by remember { mutableStateOf(false) }
                var thuSkippedCount by remember { mutableIntStateOf(0) }
                var exitDraftState by remember { mutableStateOf(ExitDraftState()) }
                // 解析后的课程暂存 + 配置确认状态
                var parsedCourses by remember { mutableStateOf<List<JwCourse>>(emptyList()) }
                var parsedSchool by remember { mutableStateOf<JwSchoolInfo?>(null) }
                var draftId by remember { mutableStateOf(incomingDraftId) }
                var configStartDate by remember { mutableStateOf("") }
                var parsedDatedCourseOrigin by remember { mutableStateOf("") }
                var shsmuStartReply by remember { mutableStateOf<((String?) -> Unit)?>(null) }
                var configTermWeekCount by remember { mutableIntStateOf(0) }
                var configTermWeekText by remember { mutableStateOf("") }
                var importSourceJson by remember { mutableStateOf("") }
                var configComboScheduleJson by remember { mutableStateOf("") }
                var selectedSgAdapterId by remember { mutableStateOf("") }
                var configTimeJson by remember { mutableStateOf("") }
                var configRows by remember { mutableStateOf(emptyList<TimeTableUtils.TimeSlotRow>()) }
                // issue#28 P2: 自动模式"添加课间"的状态 — 旧代码没传 smartConfig/
                // onSmartConfigChange, 落到默认 no-op 回调, 点击无效。
                // issue#23 T5: 初值统一走共享推断(此刻行还为空 → null → 保底默认);
                // 真正的播种发生在解析出 rows / 草稿恢复两个入口。
                var configSmartConfig by remember {
                    mutableStateOf(
                        TimeTableUtils.inferSmartPeriodConfig(configRows) ?: SmartPeriodConfig()
                    )
                }
                // v1.0.56 T6: 第三 Tab 绑定选择 — null=未绑定(用教务解析出的节次); 落库时同步 periodTableId
                var configBindPeriodTableId by remember { mutableStateOf<Long?>(null) }
                // Fresh capture and restored draft explicitly seed this editable value.
                var configTableName by remember { mutableStateOf("") }

                fun currentDraftSnapshot(): JwImportDraftSnapshot? {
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
                    if (incomingDraftId == null) { finish(); return }
                    val result = reduceExitDraftState(exitDraftState, ExitDraftEvent.RequestExit)
                    exitDraftState = result.state
                    if (result.outcome == ExitDraftOutcome.FinishDirectly) finish()
                }

                suspend fun completeImport() {
                    draftId?.let { draftRepository.delete(it) }
                    importFinished = true
                    exitDraftState = exitDraftState.copy(activeImport = false)
                }

                // 2026-10-18 离线回路: 项目无云端、不上传任何数据 — 导入失败用户会开 issue,
                // 成功却是静默的。unverified 学校成功后先弹报告弹窗(复制文本 + 拉起 QQ 群粘贴),
                // 维护者据此在 school_url_evidence 翻 verified, 下个版本该学校不再出现确认/报告。
                // supported 学校维持原静默 finish, 零额外打扰。
                suspend fun finishOrReport(school: JwSchoolInfo?) {
                    // 导入真正落库后才记「最近导入的学校」— 选校页/登录页的往返不算。
                    // 两条成功路径(新建课表 / 更新已有课表)都从这里收口。
                    if (school != null) AppPrefs.recordRecentJwSchool(this@JwImportActivity, school.stableKey)
                    if (school != null && school.isUnverified) {
                        reportDialogSchool = school
                    } else {
                        completeImport()
                    }
                }

                /** 只写剪贴板, 不拉起任何应用 — 与 [launchQqGroupJoin] 的剪贴板边界互斥(见回路契约测试)。 */
                fun copyTextToClipboard(text: String, label: String) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
                }

                /**
                 * QQ 拉起降级链复用 AboutScreen.joinQqGroup 时序(群资料卡 → 备选形态 → TIM → QQ → 浏览器),
                 * 但**不**像 AboutScreen 那样先复制群号 — 此刻剪贴板装着待粘贴的报告, 覆盖 = 回路断裂。
                 */
                fun launchQqGroupJoin(group: String) {
                    val pm = packageManager
                    val hasTim = runCatching { pm.getPackageInfo("com.tencent.tim", 0) }.isSuccess
                    val hasQq = runCatching { pm.getPackageInfo("com.tencent.mobileqq", 0) }.isSuccess
                    var launched = runCatching {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.groupCardUri(group))))
                    }.isSuccess
                    if (!launched) launched = runCatching {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.groupCardUriAlt(group))))
                    }.isSuccess
                    if (!launched && hasTim) launched = runCatching {
                        pm.getLaunchIntentForPackage("com.tencent.tim")?.let { startActivity(it) } ?: error("no TIM")
                    }.isSuccess
                    if (!launched && hasQq) launched = runCatching {
                        pm.getLaunchIntentForPackage("com.tencent.mobileqq")?.let { startActivity(it) } ?: error("no QQ")
                    }.isSuccess
                    if (!launched) launched = runCatching {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.webFallbackUri(group))))
                    }.isSuccess
                    if (!launched) {
                        statusMsg = getString(R.string.jw_import_report_qq_manual, group)
                    }
                }

                suspend fun applySharedImport(preview: ImportPreview, decision: ImportDecision) {
                    var imported = false
                    applyCourseImport(
                        preview = preview,
                        decision = decision,
                        context = this@JwImportActivity,
                        onImported = { imported = true },
                        onError = { errorMsg = it },
                    )
                    // A rejected append must keep the preview and its recoverable draft.
                    if (imported) finishOrReport(selectedSchool ?: parsedSchool)
                }

                suspend fun applyTableUpdate(preview: ImportPreview) {
                    val diff = updateDiff ?: return
                    SleepyApp.get().repository.updateImportedCourses(
                        targetTableId, diff.merged, preview.parseResult.timeJson
                    )
                    finishOrReport(selectedSchool ?: parsedSchool)
                }
                // 错误弹窗「导出排查全量包」— DOM 可点元素清单点按钮时现抓(页面还在,
                // 弹窗不关页), zip 组装落 IO 线程, 成功即拉系统分享面板(2A 动线)。
                // 每完成一个原子步骤推进一次 dumpProgress — UI 实时显示 步骤 x/n + 百分比。
                fun exportDiagnosticDump(school: JwSchoolInfo?) {
                    if (dumpProgress != null) return
                    val snapshot = lastDiagnosticSnapshot
                    val result = snapshot?.result ?: lastCaptureResult ?: run {
                        statusMsg = getString(R.string.jw_diag_export_failed, "无抓取记录")
                        return
                    }
                    var stepsDone = 0
                    // 宣布-再执行: 卡片永远显示"正在跑"的段。2026-09-22 用户反馈:
                    // 旧 advance-after 惯性下执行第 N 段时卡片仍标第 N-1 段名,
                    // 用户盯着"网络快照"字样却是在跑 30s 重放, 误判死循环。
                    fun entering(stage: DumpStage) {
                        dumpProgress = DiagDumpProgress(stage, stepsDone)
                    }
                    fun leaveStage() { stepsDone++ }
                    if (snapshot != null) {
                        entering(DumpStage.ZipAssembly)
                        val ctx = this
                        scope.launch {
                            val dumpResult = withContext(Dispatchers.IO) {
                                if (school == null) {
                                    JwCaptureDump.DumpResult.Fail("未选择学校")
                                } else {
                                    JwCaptureDump.exportDump(
                                        ctx = ctx,
                                        school = school,
                                        result = snapshot.result,
                                        domInventoryJson = snapshot.domInventoryJson,
                                        cookiesFull = snapshot.cookiesFull,
                                        storageJson = snapshot.storageJson,
                                        linksJson = snapshot.linksJson,
                                        resourceReplayJson = snapshot.resourceReplayJson,
                                        networkLiveJson = snapshot.networkLiveJson,
                                    )
                                }
                            }
                            leaveStage()
                            when (dumpResult) {
                                is JwCaptureDump.DumpResult.Ok -> {
                                    entering(DumpStage.SaveShare)
                                    dumpProgress = null
                                    statusMsg = getString(R.string.jw_diag_export_saved, dumpResult.zipName)
                                    JwCaptureDump.share(ctx, dumpResult.zipName, dumpResult.uri)
                                }
                                is JwCaptureDump.DumpResult.Fail -> {
                                    dumpProgress = null
                                    statusMsg = getString(R.string.jw_diag_export_failed, dumpResult.reason)
                                }
                            }
                        }
                        return
                    }
                    entering(DumpStage.DomInventory)
                    val wv = webViewForDump
                    val ctx = this
                    liveDumpJob.value = scope.launch {
                        // 现场抓取辅助 — 页面还在, 弹窗不关页: DOM 清单 + Storage + Links
                        // 三段 JS 顺序跑 (同 main thread 串行, evaluateJavascript 回调顺序有保)
                        suspend fun evalJs(js: String): String? = wv?.let { webView ->
                            withContext(Dispatchers.Main) {
                                suspendCancellableCoroutine { cont ->
                                    webView.evaluateJavascript(js) { raw ->
                                        if (cont.isActive) cont.resumeWith(
                                            Result.success(
                                                if (raw.isNullOrEmpty() || raw == "null") null
                                                else runCatching {
                                                    org.json.JSONTokener(raw).nextValue().toString()
                                                }.getOrNull()
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        val inventoryJson = evalJs(DOM_INVENTORY_JS)
                        leaveStage()
                        entering(DumpStage.Storage)
                        val storageJson = evalJs(STORAGE_JS)
                        leaveStage()
                        entering(DumpStage.Links)
                        val linksJson = evalJs(LINKS_JS)
                        leaveStage()
                        entering(DumpStage.NetworkSnapshot)
                        // 页面运行时真实 fetch/XHR 记录，和资源重取分开保存。
                        val networkLiveSnapshot = wv?.let { webView ->
                            withContext(Dispatchers.Main) {
                                suspendCancellableCoroutine { cont ->
                                    webView.evaluateJavascript(DIAGNOSTIC_NETWORK_SNAPSHOT_JS) { raw ->
                                        if (cont.isActive) cont.resumeWith(Result.success(raw))
                                    }
                                }
                            }
                        }
                        leaveStage()
                        entering(DumpStage.NetworkReplay)
                        val networkReplayJson = wv?.let { webView ->
                            withContext(Dispatchers.Main) {
                                withTimeoutOrNull(30_000L) {
                                    suspendCancellableCoroutine { cont ->
                                        val bridge = DiagnosticReplayBridge { json ->
                                            webView.removeJavascriptInterface("__sleepyDiagBridge")
                                            if (cont.isActive) cont.resumeWith(Result.success(json))
                                        }
                                        webView.addJavascriptInterface(bridge, "__sleepyDiagBridge")
                                        webView.evaluateJavascript(DIAGNOSTIC_NETWORK_EXPORT_JS, null)
                                        // invokeOnCancellation 在任意线程触发 — WebView API 必须 main.post
                                        cont.invokeOnCancellation {
                                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                runCatching { webView.removeJavascriptInterface("__sleepyDiagBridge") }
                                            }
                                        }
                                    }
                                }.also { webView.removeJavascriptInterface("__sleepyDiagBridge") }
                            }
                        }
                        leaveStage()
                        entering(DumpStage.ResourceReplay)
                        // evaluateJavascript 不等待 Promise; 资源重取通过一次性 JS bridge 回传。
                        val resourceReplayJson = wv?.let { webView ->
                            withContext(Dispatchers.Main) {
                                withTimeoutOrNull(16_000L) {
                                    suspendCancellableCoroutine { cont ->
                                        val bridge = DiagnosticReplayBridge { json ->
                                            webView.removeJavascriptInterface("__sleepyDiagBridge")
                                            if (cont.isActive) cont.resumeWith(Result.success(json))
                                        }
                                        webView.addJavascriptInterface(bridge, "__sleepyDiagBridge")
                                        webView.evaluateJavascript(RESOURCE_REPLAY_JS, null)
                                        // invokeOnCancellation 在任意线程触发 — WebView API 必须 main.post
                                        cont.invokeOnCancellation {
                                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                runCatching { webView.removeJavascriptInterface("__sleepyDiagBridge") }
                                            }
                                        }
                                    }
                                }.also {
                                    // JS has its own 15s deadline; this also covers pages where the
                                    // injected interface is unavailable and no callback can arrive.
                                    webView.removeJavascriptInterface("__sleepyDiagBridge")
                                }
                            }
                        }
                        leaveStage()
                        entering(DumpStage.Cookies)
                        // Cookie 全量值 — CookieManager 主线程约束(部分 ROM), 与 JS 段同在 Main 取
                        val cookiesFull: String? = wv?.let { webView ->
                            withContext(Dispatchers.Main) {
                                runCatching {
                                    android.webkit.CookieManager.getInstance()
                                        .getCookie(webView.url)?.takeIf { it.isNotEmpty() }
                                }.getOrNull()
                            }
                        }
                        leaveStage()
                        // 网页内容已经读完，之后离开网页不影响打包。
                        liveDumpJob.value = null
                        entering(DumpStage.ZipAssembly)
                        val dumpResult = withContext(Dispatchers.IO) {
                            if (school == null) {
                                JwCaptureDump.DumpResult.Fail("未选择学校")
                            } else {
                                JwCaptureDump.exportDump(
                                    ctx, school, result, inventoryJson,
                                    cookiesFull, storageJson, linksJson, resourceReplayJson,
                                    networkReplayJson ?: networkLiveSnapshot
                                )
                            }
                        }
                        leaveStage()
                        when (dumpResult) {
                            is JwCaptureDump.DumpResult.Ok -> {
                                entering(DumpStage.SaveShare)
                                dumpProgress = null
                                statusMsg = getString(R.string.jw_diag_export_saved, dumpResult.zipName)
                                JwCaptureDump.share(ctx, dumpResult.zipName, dumpResult.uri)
                            }
                            is JwCaptureDump.DumpResult.Fail -> {
                                dumpProgress = null
                                statusMsg = getString(R.string.jw_diag_export_failed, dumpResult.reason)
                            }
                        }
                    }
                }

                suspend fun captureSuccessfulDiagnosticSnapshot(
                    result: FrameCaptureResult,
                ): JwDiagnosticSnapshot {
                    val wv = webViewForDump ?: return JwDiagnosticSnapshot(result)
                    suspend fun evalJs(js: String): String? {
                        if (webViewForDump !== wv) return null
                        return try {
                            withContext(Dispatchers.Main) {
                                if (webViewForDump !== wv) return@withContext null
                                suspendCancellableCoroutine { cont ->
                                    wv.evaluateJavascript(js) { raw ->
                                        if (cont.isActive) {
                                            cont.resumeWith(
                                                Result.success(
                                                    if (raw.isNullOrEmpty() || raw == "null") null
                                                    else runCatching {
                                                        org.json.JSONTokener(raw).nextValue().toString()
                                                    }.getOrNull()
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    val inventoryJson = evalJs(DOM_INVENTORY_JS)
                    val storageJson = evalJs(STORAGE_JS)
                    val linksJson = evalJs(LINKS_JS)
                    val networkLiveJson = evalJs(DIAGNOSTIC_NETWORK_SNAPSHOT_JS)
                    val cookiesFull = if (webViewForDump === wv) {
                        try {
                            withContext(Dispatchers.Main) {
                                if (webViewForDump !== wv) {
                                    null
                                } else {
                                    android.webkit.CookieManager.getInstance()
                                        .getCookie(wv.url)?.takeIf { it.isNotEmpty() }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    } else {
                        null
                    }
                    return JwDiagnosticSnapshot(
                        result = result,
                        domInventoryJson = inventoryJson,
                        cookiesFull = cookiesFull,
                        storageJson = storageJson,
                        linksJson = linksJson,
                        networkLiveJson = networkLiveJson,
                    )
                }

                fun handleExitChoice(choice: ExitDraftChoice) {
                    val result = reduceExitDraftState(exitDraftState, ExitDraftEvent.Choose(choice))
                    exitDraftState = result.state
                    when (result.outcome) {
                        ExitDraftOutcome.KeepDraft -> {
                            val snapshot = currentDraftSnapshot()
                            if (snapshot == null) {
                                finish()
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
                                    finish()
                                }
                            }
                        }
                        ExitDraftOutcome.DeleteDraft -> {
                            val id = draftId
                            if (id != null) {
                                scope.launch {
                                    draftRepository.delete(id)
                                    finish()
                                }
                            } else {
                                finish()
                            }
                        }
                        ExitDraftOutcome.None,
                        ExitDraftOutcome.FinishDirectly -> Unit
                    }
                }
                // 学校选择 stage 的系统返回键与顶栏返回同路 — 否则系统返回直接 finish Activity
                // 绕过退出确认(activeImport 已置位时用户误触返回=静默丢进度,issue#39 痛点本体)
                BackHandler(enabled = exitDraftState.activeImport && stage is Stage.SelectSchool) {
                    requestExit()
                }

                LaunchedEffect(incomingDraftId) {
                    val id = incomingDraftId ?: return@LaunchedEffect
                    val snapshot = withContext(Dispatchers.IO) { draftRepository.get(id) }
                    if (snapshot == null) {
                        errorMsg = getString(R.string.import_drafts_empty)
                        return@LaunchedEffect
                    }
                    draftId = id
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
                        getString(R.string.jw_import_title, snapshot.school.name)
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
                            Stage.SelectSchool
                        } else Stage.WebViewLogin
                        JwImportDraftPhase.CONFIGURE_CONFIRM -> Stage.ConfigureConfirm
                    }
                }

                SleepyGlasmioPageHost {
                when {
                    updateMode && !updateSourceChecked -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LinearProgressIndicator()
                        }
                    }

                    importFinished -> {
                        LaunchedEffect(Unit) { finish() }
                    }

                    stage is Stage.Preview && parsedCourses.isNotEmpty() -> {
                        LaunchedEffect(parsedCourses) {
                            // 重新解析即重新勾选: 全量数据变了, 旧的勾选结论作废。
                            courseSelectionDone = false
                            courseSelectionApplying = false
                            try {
                                val repo = SleepyApp.get().repository
                                val targetId = targetTableId
                                val effectiveRows = TimeTableUtils.effectiveRowsForConfirm(
                                    manualRows = configRows,
                                    bindId = configBindPeriodTableId,
                                    tables = repo.getAllPeriodTables().map { it.id to it.timeJson }
                                )
                                configTimeJson = TimeTableUtils.buildTimeJsonFromRows(
                                    effectiveRows.filter { it.start.isNotBlank() && it.end.isNotBlank() }
                                )
                                val builtPreview = buildImportPreview(
                                    parseResult = ScheduleParser.ParseResult(
                                        tableName = configTableName,
                                        startDate = configStartDate,
                                        courses = jwViewModel.toCourseEntities(parsedCourses, targetId, "#FF6750A4"),
                                        timeJson = configTimeJson,
                                        comboScheduleJson = configComboScheduleJson,
                                        nodesPerDay = parsedCourses.maxOf { maxOf(it.startNode, it.endNode) },
                                        maxWeek = maxOf(configTermWeekCount, parsedCourses.maxOf { it.endWeek })
                                    ),
                                    tableId = targetId,
                                    context = this@JwImportActivity
                                )
                                importPreview = builtPreview
                                if (updateMode) {
                                    updateDiff = diffImportedCourses(
                                        builtPreview.existingCourses,
                                        builtPreview.parseResult.courses
                                    )
                                }
                            } catch (e: Exception) {
                                errorMsg = getString(R.string.jw_parse_failed, e.message ?: "")
                            }
                        }
                        BackHandler { requestExit() }
                        importPreview?.let { preview ->
                            if (updateMode) {
                                val diff = updateDiff
                                if (diff != null) {
                                    AlertDialog(
                                        onDismissRequest = { requestExit() },
                                        title = { Text(stringResource(R.string.update_from_jw_title)) },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(stringResource(R.string.update_from_jw_summary, diff.added.size, diff.changed.size, diff.removed.size))
                                                if (diff.added.isEmpty() && diff.changed.isEmpty() && diff.removed.isEmpty()) {
                                                    Text(stringResource(R.string.update_from_jw_no_changes))
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(enabled = !isApplying && (diff.added.isNotEmpty() || diff.changed.isNotEmpty() || diff.removed.isNotEmpty()), onClick = {
                                                if (!isApplying) scope.launch {
                                                    isApplying = true
                                                    try { applyTableUpdate(preview) } catch (e: Exception) { errorMsg = getString(R.string.jw_parse_failed, e.message ?: "") } finally { isApplying = false }
                                                }
                                            }) { Text(stringResource(R.string.update_from_jw_confirm)) }
                                        },
                                        dismissButton = { TextButton(onClick = { requestExit() }) { Text(stringResource(R.string.cancel)) } }
                                    )
                                }
                            } else if (!courseSelectionDone) {
                                // 加课路第一步: 逐组勾选要添加的课程; 确认前不进冲突决策框。
                                CourseSelectionSheet(
                                    parseResult = preview.parseResult,
                                    onDismiss = { requestExit() },
                                    onConfirm = { selectedKeys ->
                                        if (!courseSelectionApplying) {
                                            courseSelectionApplying = true
                                            scope.launch {
                                                try {
                                                    val filtered = preview.parseResult.courses
                                                        .filter { importCourseGroupKey(it) in selectedKeys }
                                                    if (filtered.isEmpty()) {
                                                        errorMsg = getString(R.string.import_selection_empty)
                                                    } else {
                                                        importPreview = buildImportPreview(
                                                            parseResult = preview.parseResult.copy(courses = filtered),
                                                            tableId = targetTableId,
                                                            context = this@JwImportActivity,
                                                        )
                                                        courseSelectionDone = true
                                                    }
                                                } catch (e: Exception) {
                                                    errorMsg = getString(R.string.jw_parse_failed, e.message ?: "")
                                                } finally {
                                                    courseSelectionApplying = false
                                                }
                                            }
                                        }
                                    }
                                )
                            } else {
                            ImportPreviewDialog(
                                preview = preview,
                                parserWarning = if (parsedSchool?.type == JwProtocol.TYPE_THU && thuSkippedCount > 0)
                                    getString(R.string.jw_thu_skipped_courses, thuSkippedCount) else null,
                                onDismiss = { requestExit() },
                                isApplying = isApplying,
                                onExportDiagnostics = {
                                    exportDiagnosticDump(parsedSchool ?: selectedSchool)
                                },
                                dbgTagPrefix = "jw_preview",
                                onApply = { decision ->
                                    if (!isApplying) {
                                        isApplying = true
                                        scope.launch {
                                            try {
                                                applySharedImport(preview, decision)
                                            } catch (e: Exception) {
                                                errorMsg = getString(R.string.jw_parse_failed, e.message ?: "")
                                            } finally {
                                                isApplying = false
                                            }
                                        }
                                    }
                                }
                            )
                            }
                        }
                    }

                    stage is Stage.ConfigureConfirm && parsedCourses.isNotEmpty() -> {
                        val school = parsedSchool
                        if (school == null) {
                            stage = Stage.WebViewLogin
                            parsedCourses = emptyList()
                        } else saveableStateHolder.SaveableStateProvider("ConfigureConfirm") {
                        val colors = MaterialTheme.colorScheme
                        var confirmError by remember { mutableStateOf<String?>(null) }
                        AlertDialog(
                            onDismissRequest = { requestExit() },
                            title = {
                                Column {
                                    Text(getString(R.string.jw_config_title), color = colors.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${parsedCourses.size} ${getString(R.string.import_courses)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (thuSkippedCount > 0) {
                                        Text(
                                            getString(R.string.jw_thu_skipped_courses, thuSkippedCount),
                                            color = colors.onErrorContainer,
                                            modifier = Modifier.fillMaxWidth().background(colors.errorContainer).padding(12.dp)
                                        )
                                    }
                                    DatePickerField(
                                        value = configStartDate,
                                        onValueChange = { configStartDate = it; checkpointDraft() },
                                        label = getString(R.string.import_week_start),
                                        modifier = Modifier.fillMaxWidth(),
                                        dbgTag = "jw_date_field",
                                        // 只在日期错误时标红; 节次错误标到节次区(2026-09-20 反馈: 节次错也标日期框误导)
                                        isError = confirmError != null && (configStartDate.isBlank() ||
                                            !Regex("""^\d{4}-\d{2}-\d{2}$""").matches(configStartDate))
                                    )
                                    if (parsedDatedCourseOrigin.isNotEmpty()) {
                                        Text(getString(R.string.jw_dated_calendar_rebase_hint), style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextField(
                                        value = configTermWeekText,
                                        onValueChange = {
                                            configTermWeekText = it
                                            configTermWeekCount = it.toIntOrNull() ?: 0
                                            checkpointDraft()
                                        },
                                        label = { Text(getString(R.string.edit_table_max_week)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().dbgTag("jw_weeks_field", role = "textbox")
                                    )
                                    // 用户可改的导入课表名 — 教务直连此前无任何命名入口,
                                    // 硬编码成 "教务导入 - {学校名}" 后用户改名要进课表管理.
                                    // 此次把命名入口放到导入前, 落库前最后一次修改机会.
                                    TextField(
                                        value = configTableName,
                                        onValueChange = { configTableName = it; checkpointDraft() },
                                        label = { Text(getString(R.string.jw_table_name_label)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                            .dbgTag("jw_name_field", text = getString(R.string.jw_table_name_label), role = "textbox")
                                    )
                                    if (confirmError != null) {
                                        Text(text = confirmError!!, color = colors.error, style = MaterialTheme.typography.bodySmall)
                                    }
                                    JwSourceSuggestions(importSourceJson)
                                    TimeSlotEditor(
                                        rows = configRows,
                                        onRowsChange = { newRows ->
                                            configRows = newRows
                                            configTimeJson = TimeTableUtils.buildTimeJsonFromRows(newRows)
                                            checkpointDraft()
                                        },
                                        smartConfig = configSmartConfig,
                                        onSmartConfigChange = { configSmartConfig = it; checkpointDraft() },
                                        // v1.0.56 T6: 第三 Tab「作息表」— 选一张现有作息表直接用;
                                        // v1.0.56 T10: id=-1 合成项 = 「本次导入自动建表」(教务解析出的
                                        // 节次将落成独立作息表, 名随课表名, 撞名自动后缀), 默认选中;
                                        // 不选(null) = 节次只作课表内置, 不建独立表
                                        periodTableOptions = buildList {
                                            if (configRows.isNotEmpty()) {
                                                add(TimeSlotEditorPeriodTableOption(
                                                    -1L,
                                                    configTableName.ifBlank { getString(R.string.jw_import_title, school.name) },
                                                    configRows.size
                                                ))
                                            }
                                            addAll(allPeriodTables.map {
                                                TimeSlotEditorPeriodTableOption(it.id, it.name, it.nodesPerDay)
                                            })
                                        },
                                        selectedPeriodTableId = configBindPeriodTableId,
                                        onSelectPeriodTable = { configBindPeriodTableId = it },
                                        dbgTagPrefix = "jw_confirm_slot"
                                    )
                                    // 新建课表走本页而不是导入预览；课程解析有误时，这里是导入前唯一能导出排查包的地方。
                                    JwConfirmDiagnostics(
                                        exporting = dumpProgress != null,
                                        enabled = !isApplying,
                                        status = statusMsg,
                                        onExport = { exportDiagnosticDump(school) },
                                    )
                                }
                            },
                            confirmButton = {
                                // 导入成功会关闭本页，正在打包的排查包就无法分享了。
                                TextButton(enabled = !isApplying && dumpProgress == null,
                                    modifier = Modifier.dbgTag("jw_config_confirm", text = getString(R.string.import_confirm), role = "button"),
                                    onClick = {
                                    if (isApplying) return@TextButton
                                    val minimumWeeks = parsedCourses.maxOf { it.endWeek }
                                    val confirmedWeeks = configTermWeekText.toIntOrNull()
                                    if (confirmedWeeks == null || confirmedWeeks !in minimumWeeks..366) {
                                        confirmError = getString(R.string.jw_invalid_semester_weeks, minimumWeeks)
                                        return@TextButton
                                    }
                                    if (runCatching { java.time.LocalDate.parse(configStartDate) }.isFailure) {
                                        confirmError = getString(R.string.start_date_format)
                                        return@TextButton
                                    }
                                    val confirmedCourses = try {
                                        if (parsedDatedCourseOrigin.isEmpty()) parsedCourses else
                                            JwShsmuCaptureCalendar.rebase(parsedCourses, parsedDatedCourseOrigin, configStartDate)
                                    } catch (e: IllegalArgumentException) {
                                        confirmError = e.message
                                        return@TextButton
                                    } catch (e: IllegalStateException) {
                                        confirmError = e.message
                                        return@TextButton
                                    }
                                    // v1.0.56 T6 修正: 绑了作息表(id>0)时以表的 timeJson 为真源;
                                    // 教务协议没回节次时间 → 手动 rows 全空 → 旧代码误报「第 X 节时间不能为空」(用户反馈 2026-09-20)。
                                    val effectiveRows = TimeTableUtils.effectiveRowsForConfirm(
                                        manualRows = configRows,
                                        bindId = configBindPeriodTableId,
                                        tables = allPeriodTables.map { it.id to it.timeJson }
                                    )
                                    val missingNode = TimeTableUtils.firstMissingCourseNode(
                                        jwViewModel.toCourseEntities(confirmedCourses, 0L, "#FF6750A4"), effectiveRows
                                    )
                                    if (missingNode != null) {
                                        confirmError = getString(R.string.slot_time_required, missingNode)
                                        return@TextButton
                                    }
                                    val emptyRows = effectiveRows.filter { it.start.isBlank() || it.end.isBlank() }
                                    if (emptyRows.isNotEmpty()) {
                                        confirmError = getString(R.string.slot_time_required, emptyRows.first().node)
                                        return@TextButton
                                    }
                                    val invalidRows = effectiveRows.filter {
                                        !Regex("""^\d{2}:\d{2}$""").matches(it.start) || !Regex("""^\d{2}:\d{2}$""").matches(it.end) || it.start >= it.end
                                    }
                                    if (invalidRows.isNotEmpty()) {
                                        confirmError = getString(R.string.slot_time_invalid, invalidRows.first().node)
                                        return@TextButton
                                    }
                                    if (configBindPeriodTableId != null && configBindPeriodTableId!! > 0L && configComboScheduleJson.isNotBlank()) {
                                        confirmError = getString(R.string.jw_combo_schedule_bind_conflict)
                                        return@TextButton
                                    }
                                    val confirmedBaseJson = TimeTableUtils.buildTimeJsonFromRows(effectiveRows)
                                    if (configComboScheduleJson.isNotBlank()) {
                                        try {
                                            EffectivePeriodResolver.validate(confirmedBaseJson, configComboScheduleJson)
                                        } catch (e: IllegalArgumentException) {
                                            confirmError = "组合作息无效：${e.message ?: "请重新导入"}"
                                            return@TextButton
                                        }
                                    }
                                    confirmError = null
                                    configTimeJson = confirmedBaseJson
                                    // 落库
                                    statusMsg = getString(R.string.import_parsing)
                                    isApplying = true
                                    scope.launch {
                                        try {
                                            val result = ScheduleParser.ParseResult(
                                                tableName = configTableName,
                                                startDate = configStartDate,
                                                courses = jwViewModel.toCourseEntities(confirmedCourses, 0L, "#FF6750A4"),
                                                timeJson = configTimeJson,
                                                nodesPerDay = effectiveRows.maxOfOrNull { it.node } ?: 1,
                                                maxWeek = maxOf(configTermWeekCount, confirmedCourses.maxOf { it.endWeek }),
                                                importSourceJson = importSourceJson,
                                                comboScheduleJson = configComboScheduleJson,
                                                jwSchoolSourceJson = com.lingion.sleepy.data.jw.JwImportDraftCodec.toSchoolSourceJson(school),
                                                periodTable = if (configBindPeriodTableId == -1L) {
                                                    ScheduleParser.ParsedPeriodTable(
                                                        sourceId = 0L,
                                                        name = configTableName,
                                                        nodesPerDay = effectiveRows.maxOfOrNull { it.node } ?: 1,
                                                        timeJson = configTimeJson,
                                                    )
                                                } else null,
                                            )
                                            var imported = false
                                            applyNewTableImport(
                                                preview = buildImportPreview(result, 0L, this@JwImportActivity),
                                                confirmedStartDateRaw = configStartDate,
                                                confirmedTableName = configTableName,
                                                confirmedTimeJson = configTimeJson,
                                                confirmedSmartConfigJson = Json.encodeToString(configSmartConfig),
                                                context = this@JwImportActivity,
                                                onImported = { imported = true },
                                                bindPeriodTableId = configBindPeriodTableId?.takeIf { it > 0 },
                                                fromConfirmedJwImport = true,
                                                confirmedComboScheduleJson = configComboScheduleJson,
                                            )
                                            if (imported && configComboScheduleJson.isNotBlank() &&
                                                usableComboScheduleJson(configTimeJson, configComboScheduleJson).isBlank()
                                            ) {
                                                android.widget.Toast.makeText(
                                                    this@JwImportActivity,
                                                    getString(R.string.jw_combo_schedule_skipped),
                                                    android.widget.Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            if (imported) finishOrReport(school)
                                        } catch (e: Exception) {
                                            Log.e("JwImport", "import failed", e)
                                            errorMsg = getString(R.string.jw_parse_failed, e.message ?: "")
                                            statusMsg = null
                                        } finally {
                                            isApplying = false
                                        }
                                    }
                                }) {
                                    Text(getString(R.string.import_confirm))
                                }
                            },
                            dismissButton = {
                                TextButton(enabled = !isApplying, onClick = {
                                    requestExit()
                                }, modifier = Modifier.dbgTag("jw_config_cancel", text = getString(R.string.cancel), role = "button")) {
                                    Text(getString(R.string.cancel))
                                }
                            }
                        )
                        } // end else (school != null) — SaveableStateProvider("ConfigureConfirm")
                    }

                    stage is Stage.SelectSchool -> {
                        saveableStateHolder.SaveableStateProvider("SelectSchool") {
                            SchoolSelectScreen(
                                onSchoolSelected = { school ->
                                    if (!school.canImport || school.isUnverified) {
                                        catalogNoticeForDiagnostics = false
                                        catalogNotice = school
                                        return@SchoolSelectScreen
                                    }
                                    diagnosticSchool = null
                                    selectedSchool = school
                                    selectedSgAdapterId = ""
                                    importSourceJson = ""
                                    exitDraftState = exitDraftState.copy(activeImport = incomingDraftId != null)
                                    stage = Stage.WebViewLogin
                                },
                                onBack = { requestExit() },
                                onDiagnoseSchool = { school ->
                                    if (!school.canImport || school.isUnverified) {
                                        catalogNoticeForDiagnostics = true
                                        catalogNotice = school
                                    } else {
                                        diagnosticSchool = school
                                        stage = Stage.WebViewLogin
                                    }
                                },
                            )
                        }
                    }

                    stage is Stage.WebViewLogin -> {
                        val diagnosing = diagnosticSchool
                        val school = diagnosing ?: selectedSchool
                        if (school == null || !school.canImport) {
                            stage = Stage.SelectSchool
                        } else saveableStateHolder.SaveableStateProvider(
                            if (diagnosing != null) "WebViewDiagnose" else "WebViewLogin"
                        ) {
                            JwWebViewLoginScreen(
                                school = school,
                                diagnosticOnly = diagnosing != null,
                                initialSgAdapterId = if (diagnosing != null) "" else selectedSgAdapterId,
                                onSgAdapterSelected = {
                                    if (diagnosing == null) {
                                        selectedSgAdapterId = it
                                        checkpointDraft()
                                    }
                                },
                                onHtmlCaptured = { html, sch, periods, termStartDate ->
                                    // T6 双层判定：sch.type 已知直接用；空 → HTML/URL 组合兜底
                                    val rawType = sch.type
                                    val effectiveType = rawType?.takeIf { it.isNotBlank() }
                                        ?: jwViewModel.detectProtocol(html, sch.url.ifBlank { null })
                                    Log.d("JwImport", "onHtmlCaptured htmlLen=${html.length} rawType=$rawType effectiveType=$effectiveType periods=${periods.size} termStartDate=$termStartDate")
                                    statusMsg = getString(R.string.import_parsing)
                                    captureJob.value?.cancel()
                                    captureJob.value = scope.launch {
                                        try {
                                            val captureResult = FrameCaptureResult(
                                                selectedFramePath = listOf("(top)"),
                                                html = html,
                                                matchedAnchors = emptyList(),
                                                status = FrameCaptureStatus.OK,
                                            )
                                            lastCaptureResult = captureResult
                                            lastDiagnosticSnapshot = captureSuccessfulDiagnosticSnapshot(captureResult)
                                            // #18 UCAS: 课程格链到跨源详情站 xkcts:8443 (WebView fetch 被 CORS
                                            // 挡)，使用原生 HTTP 逐课补全周次和教室。任一失败由下面的错误路径处理。
                                            var htmlForParse = if (effectiveType == JwProtocol.TYPE_UCAS) {
                                                UcasDetailFetch.enrich(html)
                                            } else html
                                            val isDatedCapture = effectiveType == JwProtocol.TYPE_SHSMU &&
                                                JwShsmuCaptureCalendar.isDatedCapture(htmlForParse)
                                            if (isDatedCapture) {
                                                val existingStart = if (targetTableId > 0L) {
                                                    SleepyApp.get().repository.getTable(targetTableId)?.startDate
                                                        ?: error("Target timetable was not found")
                                                } else null
                                                val selectedStart = existingStart ?: suspendCancellableCoroutine<String?> { cont ->
                                                    shsmuStartReply = { selected ->
                                                        shsmuStartReply = null
                                                        if (cont.isActive) cont.resumeWith(Result.success(selected))
                                                    }
                                                    cont.invokeOnCancellation { shsmuStartReply = null }
                                                } ?: run { statusMsg = null; return@launch }
                                                htmlForParse = JwShsmuCaptureCalendar.bind(
                                                    htmlForParse, selectedStart,
                                                    if (existingStart == null) JwShsmuCaptureCalendar.Basis.USER_CONFIRMED
                                                    else JwShsmuCaptureCalendar.Basis.EXISTING_TABLE,
                                                )
                                            }
                                            val courses = jwViewModel.parseHtml(htmlForParse, effectiveType ?: "", sch)
                                            thuSkippedCount = if (effectiveType == JwProtocol.TYPE_THU)
                                                jwViewModel.lastAttempts.firstOrNull { it.type == JwProtocol.TYPE_THU }
                                                    ?.matchedFeatures?.firstOrNull { it.startsWith("thu:skipped-unsupported=") }
                                                    ?.substringAfter('=')?.toIntOrNull() ?: 0 else 0
                                            Log.d("JwImport", "parseHtml returned ${courses.size} courses")
                                            if (courses.isEmpty()) {
                                                val emptyResult = captureResult.copy(
                                                    status = FrameCaptureStatus.EMPTY_SEMESTER,
                                                )
                                                lastCaptureResult = emptyResult
                                                lastDiagnosticSnapshot = lastDiagnosticSnapshot?.copy(result = emptyResult)
                                                // T9 诊断壳: classify 拿精确分类再选文案
                                                val diag = try {
                                                    JwParseDiagnostics.classify(
                                                        html = html, url = "", school = sch,
                                                        parsersAttempted = jwViewModel.lastDiagAttempts
                                                    )
                                                } catch (e: Exception) { null }
                                                errorMsg = if (effectiveType == JwProtocol.TYPE_THU && thuSkippedCount > 0) {
                                                    getString(R.string.jw_thu_skipped_courses, thuSkippedCount)
                                                } else if (diag != null) {
                                                    DiagMapper.mapImpl(diag, sch, this@JwImportActivity)
                                                } else {
                                                    getString(R.string.jw_err_empty_semester)
                                                }
                                                statusMsg = null
                                                return@launch
                                            }
                                            val completedResult = captureResult.copy(
                                                courseCount = courses.size,
                                            )
                                            lastCaptureResult = completedResult
                                            lastDiagnosticSnapshot = lastDiagnosticSnapshot?.copy(result = completedResult)
                                            // Validate source metadata before replacing a completed capture.
                                            val capturedImportSourceJson = com.lingion.sleepy.data.jw.JwSgSourceMetadata
                                                .capture(htmlForParse, effectiveType)
                                            if (diagnosing != null) {
                                                // 仅排错：到此为止，不写待导入状态、草稿或最近学校。
                                                diagnosticCapture = JwDiagnosticCapture(
                                                    school = sch,
                                                    courses = courses,
                                                    periodCount = com.lingion.sleepy.data.jw.JwSourcePeriods
                                                        .resolve(htmlForParse, effectiveType, sch.name, periods).size,
                                                )
                                                statusMsg = null
                                                return@launch
                                            }
                                            // 不直接落库，进配置确认页
                                            parsedCourses = courses
                                            parsedDatedCourseOrigin = if (isDatedCapture) {
                                                JwShsmuCaptureCalendar.resolve(org.json.JSONObject(htmlForParse))?.toString()
                                                    ?: error("Dated lessons require a confirmed semester start")
                                            } else ""
                                            parsedSchool = sch
                                            configTableName = com.lingion.sleepy.data.jw.JwSourceTableName
                                                .resolve(htmlForParse, effectiveType, sch.name)
                                                ?: getString(R.string.jw_import_title, sch.name)
                                            exitDraftState = exitDraftState.copy(activeImport = incomingDraftId != null)
                                            // 保留来源作息的全部节次；课程超出作息时留空行供用户填写。
                                            val maxNode = courses.maxOf { maxOf(it.startNode, it.endNode) }
                                            val sourcePeriods = com.lingion.sleepy.data.jw.JwSourcePeriods.resolve(
                                                htmlForParse, effectiveType, sch.name, periods)
                                            val newRows = com.lingion.sleepy.data.jw.JwSourcePeriods
                                                .confirmationRows(maxNode, sourcePeriods).map { (node, start, end) ->
                                                    TimeTableUtils.TimeSlotRow(node = node, start = start, end = end)
                                                }
                                            configRows = newRows
                                            // 学期起始日预填: JSON 直连协议 (boya_pp/cqu/chaoxing) 能从
                                            // 接口拿到第一周周一 (如燕大 2026-2027-1 实为 2026-08-31,
                                            // 本地 9 月首一推断会差一周), 用户仍可在确认页修改
                                            configStartDate = com.lingion.sleepy.data.jw.JwSourceCalendar
                                                .resolveStartDate(htmlForParse, effectiveType, termStartDate)
                                            configTermWeekCount = com.lingion.sleepy.data.jw.JwSourceCalendar
                                                .resolveWeekCount(htmlForParse, effectiveType, sch.name)
                                            configTermWeekCount = maxOf(configTermWeekCount, courses.maxOf { it.endWeek })
                                            configTermWeekText = configTermWeekCount.toString()
                                            importSourceJson = capturedImportSourceJson
                                            configComboScheduleJson = if (effectiveType == JwProtocol.TYPE_SG_ASSET) {
                                                runCatching { org.json.JSONObject(htmlForParse).optJSONObject("comboSchedule")?.toString().orEmpty() }
                                                    .getOrDefault("")
                                            } else ""
                                            if (effectiveType == JwProtocol.TYPE_SG_ASSET) {
                                                selectedSgAdapterId = com.lingion.sleepy.data.jw.JwSgSourceMetadata.read(importSourceJson)
                                                    ?.optJSONObject("adapter")?.optString("adapterId").orEmpty()
                                            }
                                            configTimeJson = ""
                                            // issue#23 T5: seed both live confirmation state and draft
                                            // persistence from the same inference result. Incomplete rows
                                            // retain the simple fallback and remain on manual validation.
                                            val inferredSmartConfig =
                                                TimeTableUtils.inferSmartPeriodConfig(newRows)
                                                    ?: SmartPeriodConfig(
                                                        totalPeriods = newRows.size.coerceAtLeast(1),
                                                        startTime = newRows.firstOrNull()?.start?.takeIf { it.isNotBlank() } ?: "08:00"
                                                    )
                                            configSmartConfig = inferredSmartConfig
                                            stage = if (targetTableId > 0L) Stage.Preview else Stage.ConfigureConfirm
                                            configBindPeriodTableId = -1L
                                            statusMsg = null
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Log.e("JwImport", "parseHtml failed", e)
                                            errorMsg = getString(R.string.jw_parse_failed, e.message ?: "") + getString(R.string.jw_parse_failed_hint)
                                            statusMsg = null
                                        }
                                    }
                                },
                                onCaptureError = { result, hint ->
                                    Log.w("JwImport", "capture failed status=${result.status} hint=$hint")
                                    errorMsg = when (result.status) {
                                        FrameCaptureStatus.CROSS_DOMAIN_IFRAME_BLOCKED -> getString(R.string.jw_err_cross_domain_iframe, hint)
                                        FrameCaptureStatus.CONTAINER_EMPTY_AFTER_DELAY -> getString(R.string.jw_err_container_empty_after_delay)
                                        FrameCaptureStatus.IFRAME_NAV_PENDING          -> getString(R.string.jw_err_iframe_nav_pending)
                                        // #18: UCAS SEP 门户页上的导入, LoginScreen 已把 hint 换成
                                        // 精确动线指引 (jw_err_ucas_sep_portal), 非空则优先展示
                                        FrameCaptureStatus.WRONG_PAGE ->
                                            hint.ifBlank { getString(R.string.jw_err_wrong_page) }
                                        FrameCaptureStatus.SESSION_EXPIRED             -> getString(R.string.jw_err_session_expired)
                                        else                                           -> getString(R.string.jw_parse_empty)
                                    }
                                    // 保留 FrameCaptureResult 给 JwErrorDialog 导出按钮
                                    lastCaptureResult = result
                                    lastDiagnosticSnapshot = null
                                    statusMsg = null
                                },
                                onBack = {
                                    // 离开后才解析完的结果不再属于当前页面。
                                    captureJob.value?.cancel()
                                    captureJob.value = null
                                    statusMsg = null
                                    if (diagnosing != null) {
                                        diagnosticSchool = null
                                        diagnosticCapture = null
                                        lastCaptureResult = null
                                        lastDiagnosticSnapshot = null
                                    }
                                    stage = Stage.SelectSchool
                                },
                                onWebViewReady = { wv ->
                                    webViewForDump = wv
                                    lastDiagnosticSnapshot = null
                                },
                                onWebViewDisposed = { wv ->
                                    if (webViewForDump === wv) webViewForDump = null
                                    // 网页销毁后不会再有脚本回调，不取消的话导出进度会一直占着。
                                    liveDumpJob.value?.let { job ->
                                        job.cancel()
                                        liveDumpJob.value = null
                                        dumpProgress = null
                                    }
                                },
                            )
                        } // end SaveableStateProvider("WebViewLogin") (school != null)
                    }
                }
                }

                diagnosticCapture?.let { capture ->
                    JwDiagnosticResultDialog(
                        capture = capture,
                        exporting = dumpProgress != null,
                        status = statusMsg,
                        onExport = { exportDiagnosticDump(capture.school) },
                        onClose = { diagnosticCapture = null },
                    )
                }

                shsmuStartReply?.let { reply ->
                    var firstWeekDate by remember(reply) { mutableStateOf("") }
                    var calendarError by remember(reply) { mutableStateOf(false) }
                    AlertDialog(
                        onDismissRequest = { reply(null) },
                        title = { Text(getString(R.string.import_week_start)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(getString(R.string.jw_dated_calendar_required))
                                DatePickerField(
                                    value = firstWeekDate,
                                    onValueChange = { firstWeekDate = it; calendarError = false },
                                    label = getString(R.string.import_week_start),
                                    modifier = Modifier.fillMaxWidth(),
                                    dbgTag = "jw_shsmu_first_week_date",
                                    isError = calendarError,
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (JwShsmuCaptureCalendar.date(firstWeekDate) == null) calendarError = true
                                else reply(firstWeekDate)
                            }) { Text(getString(R.string.import_confirm)) }
                        },
                        dismissButton = { TextButton(onClick = { reply(null) }) { Text(getString(R.string.cancel)) } },
                    )
                }

                exitDraftState.takeIf { it.confirmationVisible }?.let {
                    ExitDraftConfirmationDialog(
                        onContinue = { handleExitChoice(ExitDraftChoice.Continue) },
                        onKeepDraft = { handleExitChoice(ExitDraftChoice.KeepDraft) },
                        onDeleteDraft = { handleExitChoice(ExitDraftChoice.DeleteDraft) },
                    )
                }

                catalogNotice?.let { school ->
                    val mayTry = school.isUnverified && school.canImport
                    AlertDialog(
                        onDismissRequest = { catalogNotice = null },
                        title = { Text(school.name) },
                        text = { Text(getString(if (mayTry) R.string.jw_catalog_unverified_message else R.string.jw_catalog_pending_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                catalogNotice = null
                                if (mayTry && catalogNoticeForDiagnostics) {
                                    diagnosticSchool = school
                                    stage = Stage.WebViewLogin
                                } else if (mayTry) {
                                    if (selectedSchool?.name != school.name) {
                                        selectedSgAdapterId = ""
                                        importSourceJson = ""
                                    }
                                    selectedSchool = school
                                    exitDraftState = exitDraftState.copy(activeImport = true)
                                    stage = Stage.WebViewLogin
                                }
                            }) { Text(getString(if (mayTry) R.string.jw_catalog_try else R.string.jw_pending_close)) }
                        },
                        dismissButton = {
                            if (mayTry) TextButton(onClick = { catalogNotice = null }) {
                                Text(getString(R.string.jw_pending_close))
                            }
                        },
                    )
                }

                // 2026-10-18 离线回路: 未验证学校导入成功 = 对该校协议适配的一次真人验证。
                // app 不上传任何数据 — 把成功事实压成可粘贴文本, 用户复制后进 QQ 群粘贴,
                // 维护者据此把该条目翻 verified; 下个版本该校不再出现确认/报告弹窗。
                reportDialogSchool?.let { school ->
                    var diagnosticsExpanded by remember(school.stableKey) { mutableStateOf(false) }
                    val qqGroup = getString(R.string.about_qq_group_number)
                    val reportText = JwImportReport.build(
                        school = school,
                        courseCount = parsedCourses.size,
                        versionName = com.lingion.sleepy.BuildConfig.VERSION_NAME,
                        versionCode = com.lingion.sleepy.BuildConfig.VERSION_CODE,
                    )
                    // 完成/点外 = 同一收口: 清弹窗 → scope 里跑 suspend completeImport → importFinished → finish()
                    val closeReportDialog: () -> Unit = {
                        reportDialogSchool = null
                        scope.launch { completeImport() }
                    }
                    val actions: @Composable () -> Unit = {
                        DialogActionButtons(
                            confirmText = getString(R.string.jw_import_report_done),
                            onConfirm = closeReportDialog,
                            thirdText = getString(R.string.jw_import_report_join_qq),
                            onThird = { launchQqGroupJoin(qqGroup) },
                            dismissText = getString(R.string.jw_import_report_copy),
                            onDismiss = { copyTextToClipboard(reportText, "jw_import_report") },
                            dbgTagPrefix = "jw_report",
                        )
                    }
                    AlertDialog(
                        onDismissRequest = closeReportDialog,
                        title = { Text(getString(R.string.jw_import_report_title)) },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp)
                            ) {
                                Text(
                                    text = getString(R.string.jw_import_report_hint, qqGroup),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .dbgTag(
                                            "jw_report_diagnostics_toggle",
                                            text = getString(R.string.jw_diag_success_expand),
                                            role = "button",
                                        ),
                                ) {
                                    Text(
                                        text = getString(
                                            if (diagnosticsExpanded) R.string.collapse
                                            else R.string.jw_diag_success_expand
                                        ),
                                    )
                                }
                                if (diagnosticsExpanded) {
                                    TextButton(
                                        onClick = { exportDiagnosticDump(school) },
                                        enabled = dumpProgress == null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .dbgTag(
                                                "jw_report_diagnostics_export",
                                                text = getString(R.string.jw_diag_export_btn),
                                                role = "button",
                                            ),
                                    ) {
                                        Text(getString(R.string.jw_diag_export_btn))
                                    }
                                    dumpProgress?.let { progress ->
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = getString(
                                                R.string.jw_diag_progress_step,
                                                progress.stepsDone + 1,
                                                progress.totalCount,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        LinearProgressIndicator(
                                            progress = { progress.percent / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                // 报告正文: 等宽感用 surfaceVariant 底色块(全app纯色块禁描线 2026-08-25)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    ) {
                                        Text(
                                            text = reportText,
                                            modifier = Modifier.padding(12.dp),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                                if (!nativeActions) {
                                    Spacer(modifier = Modifier.height(20.dp))
                                    actions()
                                }
                            }
                        },
                        confirmButton = { if (nativeActions) actions() },
                        dismissButton = {}
                    )
                }

                // 错误提示统一 AlertDialog 双按钮 (2026-09-18 用户: 全 app 报错必须是弹窗,
                // 确定 + 导出排查全量包 — 学生把包发给开发者, 免来回截图问诊)
                errorMsg?.let { msg ->
                    val dumpSchool = diagnosticSchool ?: parsedSchool ?: selectedSchool
                    val actions: @Composable () -> Unit = {
                        // 导出(第三位 secondary) / 确定(confirm 位 primary)
                        // #27: 确定只关弹窗, 不退出页面 — 用户改完环境可当场重试
                        DialogActionButtons(
                            confirmText = getString(R.string.jw_err_dismiss),
                            onConfirm = { errorMsg = null },
                            thirdText = getString(R.string.jw_diag_export_btn),
                            onThird = { exportDiagnosticDump(dumpSchool) },
                            dbgTagPrefix = "jw_err",
                        )
                    }
                    AlertDialog(
                        onDismissRequest = { errorMsg = null },
                        title = { Text(getString(R.string.jw_error_dialog_title)) },
                        text = {
                            Column {
                                Text(
                                    text = msg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState()),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!nativeActions) {
                                    Spacer(Modifier.height(20.dp))
                                    actions()
                                }
                                // 点击导出后在同一个错误弹窗内向下展开进度区 — 用户不离开
                                // 当前问题上下文即可看到步骤、阶段文案和百分比。
                                dumpProgress?.let { progress ->
                                    val colors = MaterialTheme.colorScheme
                                    Spacer(Modifier.height(12.dp))
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = colors.surfaceContainerHigh
                                        ),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = getString(
                                                    R.string.jw_diag_progress_step,
                                                    progress.stepsDone + 1,
                                                    progress.totalCount
                                                ),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = stringResource(progress.stage.labelRes),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.onSurface
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            LinearProgressIndicator(
                                                progress = { progress.percent / 100f },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = colors.primary,
                                                trackColor = colors.surfaceContainer
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = getString(
                                                    R.string.jw_diag_progress_percent,
                                                    progress.percent
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = { if (nativeActions) actions() },
                        dismissButton = {}
                    )
                }
                LaunchedEffect(statusMsg) {
                    val msg = statusMsg ?: return@LaunchedEffect
                    statusSnackbarHostState.currentSnackbarData?.dismiss()
                    statusSnackbarHostState.showSnackbar(msg)
                    // Snackbar 自带短时生命周期；结束后清空状态，避免提示永久占据底部。
                    statusMsg = null
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    SnackbarHost(
                        hostState = statusSnackbarHostState,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }

    private sealed class Stage {
        object SelectSchool : Stage()
        object WebViewLogin : Stage()
        object Preview : Stage()
        object ConfigureConfirm : Stage()
    }
}

/**
 * T9: 诊断结果 → 用户文案映射。
 * Activity 实例走 [mapImpl] 带 Context 拉 strings.xml；
 * 纯 JVM 单测走 [mapForTest]，context=null 时用静态拼接（VPN/hint 类提示不依赖资源）。
 */
@androidx.annotation.VisibleForTesting
internal object DiagMapper {

    @JvmStatic
    fun mapForTest(diag: JwParseDiagnostics.Result, school: com.lingion.sleepy.data.jw.JwSchoolInfo): String =
        mapImpl(diag, school, context = null)

    /** 内部实现 — context 非空时用 strings 资源, 为 null 时用内置兜底文案 */
    fun mapImpl(
        diag: JwParseDiagnostics.Result,
        school: com.lingion.sleepy.data.jw.JwSchoolInfo,
        context: android.content.Context?
    ): String {
        val features = diag.matchedFeatures.take(5).joinToString("/")
        fun str(resId: Int, vararg args: Any): String =
            context?.getString(resId, *args)
                ?: when (resId) {
                    R.string.jw_diag_session_expired ->
                        "${school.name} 的会话已过期或未登录。请重新登录后停留到「个人课表」页再点抓取"
                    R.string.jw_diag_no_container ->
                        "${school.name} 的页面未找到课表容器。可能原因：①抓取时机过早课表未加载；②页面为图片课表或跨域 iframe；③教务系统已升级"
                    R.string.jw_diag_header_no_node ->
                        "${school.name} 的课表缺少逐节行头。可能为图片课表或组头合并"
                    R.string.jw_diag_image_cells ->
                        "${school.name} 的课表单元格为图片，无法识别。请改用文件导入或手动添加课程"
                    R.string.jw_diag_empty_semester ->
                        "${school.name} 的页面声明本学期暂无课程。请确认已选对学期"
                    R.string.jw_diag_wrong_protocol ->
                        "${school.name} 的学校标注协议与实际页面不一致。请反馈开发者"
                    R.string.jw_diag_campus_vpn_hint ->
                        "该校教务系统仅校内可访问。若在校外，请先连接校园网或 VPN 后再试"
                    R.string.jw_diag_qz_vpn_hint ->
                        "若强智教务长时间无法加载，多为会话被踢或校外网络限制，请重新登录或换网络"
                    else ->
                        "${school.name} 解析结果为空。诊断特征：$features"
                }
        val catResId = when (diag.category) {
            JwParseDiagnostics.Category.SESSION_EXPIRED -> R.string.jw_diag_session_expired
            JwParseDiagnostics.Category.NO_TABLE_CONTAINER -> R.string.jw_diag_no_container
            JwParseDiagnostics.Category.HEADER_NO_NODE -> R.string.jw_diag_header_no_node
            JwParseDiagnostics.Category.IMAGE_OR_EMPTY_CELLS -> R.string.jw_diag_image_cells
            JwParseDiagnostics.Category.EMPTY_SEMESTER -> R.string.jw_diag_empty_semester
            JwParseDiagnostics.Category.WRONG_PROTOCOL -> R.string.jw_diag_wrong_protocol
            JwParseDiagnostics.Category.UNKNOWN_EMPTY -> R.string.jw_diag_unknown_empty
        }
        // jw_diag_unknown_empty 的 %2$s 回显诊断特征；其余类别只有 %1$s，多余参数会被忽略
        val base = str(catResId, school.name, features)
        // 特殊学校 hint: 临沂大学(校园网限制) / 强智系(会话踢下线) / B 档 985 校(校外多须 VPN/WebVPN)
        val schoolHint = when {
            school.url.contains("jwgl.lyu.edu.cn") ||
            school.url.contains("jwxt.lyu.edu.cn") ||
            // v1.0.46 B 档新 985 校: 教务域名普遍校外受限, 0 课兜底文案易被误读为学期选错
            school.url.contains("jwxt.neu.edu.cn") ||        // 东北大学
            school.url.contains("newxk.urp.seu.edu.cn") ||   // 东南大学
            school.url.contains("xsjw2018.jw.scut.edu.cn") ||// 华南理工大学
            school.url.contains("jxglstu.hfut.edu.cn") ||    // 合肥工业大学
            school.url.contains("zdbk.zju.edu.cn") ||        // 浙江大学
            school.url.contains("jw.ustc.edu.cn") ||         // 中国科学技术大学
            school.url == "https://scu.edu.cn/" ||           // 四川大学 (条目 URL 即门户域)
            school.url.contains("jwms.bit.edu.cn") ||        // 北京理工大学 (legacy URL 兼容)
            school.url.contains("jxzxehallapp.bit.edu.cn") || // 北京理工大学 (现行 URL)
            school.url.contains("csujwc.its.csu.edu.cn") ||  // 中南大学
            school.url.contains("jwxt.whut.edu.cn") ||       // 武汉理工大学 (登录后偶发限流, 提示换网络)
            // 2026-09 211 批量收录: 海外探测超时率高/域名校内受限的新校, 0 课兜底文案易误读为学期选错
            school.url.contains("jwxt.scnu.edu.cn") ||       // 华南师范大学
            school.url.contains("hdjw.hnu.edu.cn") ||        // 湖南大学 (Njw2017)
            school.url.contains("jw.ruc.edu.cn") ||          // 中国人民大学 (Njw2017)
            school.url.contains("jw.dhu.edu.cn") ||          // 东华大学
            school.url.contains("jw.ahu.edu.cn") ||          // 安徽大学 (supwisdom 新版)
            school.url.contains("jwxt.cumtb.edu.cn") ||      // 矿大北京 (supwisdom 新版)
            school.url.contains("jwxt.ybu.edu.cn") ||        // 延边大学
            school.url.contains("jwgl.shzu.edu.cn") ||       // 石河子大学
            school.url.contains("eams.uestc.edu.cn") ||      // 电子科技大学 (经典 EAMS, 202 鉴权)
            school.url.contains("eams.sufe.edu.cn") ||       // 上海财经大学 (经典 EAMS)
            school.url.contains("jwglnew.hunnu.edu.cn") ||   // 湖南师范大学 (经典 EAMS, iframe)
            school.url.contains("aao-eas.nuaa.edu.cn") ||    // 南京航空航天大学 (经典 EAMS)
            school.url.contains("jwgl.gzhmu.edu.cn") ->      // 广州医科大学 (强智, 教务域公网不解析, 校外须 VPN/WebVPN)
                str(R.string.jw_diag_campus_vpn_hint)
            school.type in setOf(
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_CRAZY,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_BR,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_WITH_NODE,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_OLD
            ) -> str(R.string.jw_diag_qz_vpn_hint)
            else -> ""
        }
        val hintPart = if (schoolHint.isNotBlank()) "\n\n$schoolHint" else ""
        return base + hintPart
    }
}
