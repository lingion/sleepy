package com.lingion.sleepy.ui.screen.imports

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import com.lingion.sleepy.ui.component.liquidglass.GlassSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioPageHost
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import kotlinx.coroutines.CancellationException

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

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.lingion.sleepy.util.LocaleHelper.wrapDefault(newBase))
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
                com.lingion.sleepy.console.DebugBannerHost { ImportScreen() }
            }
        }
    }

    @Composable
    private fun ImportScreen() {
        val jwViewModel: JwImportViewModel = viewModel()
        val jwSchools by jwViewModel.schools.collectAsState()
        val jwImportState by jwViewModel.importState.collectAsState()
        val scheduleViewModel: ScheduleViewModel = viewModel()
        // v1.0.56 T6: 第三 Tab「作息表」数据源 — 绑定现有作息表直接用
        val allPeriodTables by scheduleViewModel.allPeriodTables.collectAsState(initial = emptyList())
        val scope = rememberCoroutineScope()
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
                    JwImportDraftCodec.schoolFromSourceJson(
                        it.jwSchoolSourceJson, jwSchools, sourceVerified = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            authorizedUpdateSourceJson = source?.let {
                JwImportDraftCodec.toSchoolSourceJson(it)
            }
            updateSourceChecked = true
            if (source == null) finish()
        }
        val initialSourceJson = authorizedUpdateSourceJson
        val initialSourceSchool = remember(initialSourceJson, jwSchools) {
            initialSourceJson?.let {
                JwImportDraftCodec.schoolFromSourceJson(
                    it, jwSchools, sourceVerified = true,
                )
            }
        }
        val session = remember(jwViewModel, initialSourceSchool, incomingDraftId, targetTableId, updateMode) {
            JwImportSession(
                activity = this@JwImportActivity,
                scope = scope,
                jwViewModel = jwViewModel,
                incomingDraftId = incomingDraftId,
                targetTableId = targetTableId,
                updateMode = updateMode,
                initialSourceSchool = initialSourceSchool,
            )
        }
        session.ImportContent(updateSourceChecked, allPeriodTables)
    }
}

@Composable
private fun JwImportSession.ImportContent(
    updateSourceChecked: Boolean,
    allPeriodTables: List<PeriodTableEntity>,
) {
    // 返回选校页时，恢复搜索词和滚动位置。
    val saveableStateHolder = rememberSaveableStateHolder()
    // #27: 红条此前只置不清,报错后必须退出页面才消失。阶段一切换即清零。
    LaunchedEffect(stage) { errorMsg = null }
    // 学校选择 stage 的系统返回键与顶栏返回同路 — 否则系统返回直接 finish Activity
    // 绕过退出确认(activeImport 已置位时用户误触返回=静默丢进度,issue#39 痛点本体)
    BackHandler(enabled = exitDraftState.activeImport && stage == JwImportStage.SelectSchool) {
        requestExit()
    }
    LaunchedEffect(this) { restoreDraft() }

    SleepyGlasmioPageHost {
        when {
            updateMode && !updateSourceChecked -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            importFinished -> {
                LaunchedEffect(Unit) { activity.finish() }
            }

            stage == JwImportStage.Preview && parsedCourses.isNotEmpty() -> PreviewStage()

            stage == JwImportStage.ConfigureConfirm && parsedCourses.isNotEmpty() -> {
                val school = parsedSchool
                if (school == null) {
                    stage = JwImportStage.WebViewLogin
                    parsedCourses = emptyList()
                } else saveableStateHolder.SaveableStateProvider("ConfigureConfirm") {
                    ConfigureStage(school, allPeriodTables)
                }
            }

            stage == JwImportStage.SelectSchool -> {
                saveableStateHolder.SaveableStateProvider("SelectSchool") {
                    SelectSchoolStage()
                }
            }

            stage == JwImportStage.WebViewLogin -> {
                val diagnosing = diagnosticSchool
                val school = diagnosing ?: selectedSchool
                if (school == null || !school.canImport) {
                    stage = JwImportStage.SelectSchool
                } else saveableStateHolder.SaveableStateProvider(
                    if (diagnosing != null) "WebViewDiagnose" else "WebViewLogin"
                ) {
                    LoginStage(school, diagnosticOnly = diagnosing != null)
                }
            }
        }
    }

    ImportDialogs()
    ImportStatus()
}

@Composable
private fun JwImportSession.SelectSchoolStage() {
    SchoolSelectScreen(
        onSchoolSelected = { school ->
            diagnosticSchool = null
            catalogNoticeForDiagnostics = false
            if (!school.canImport || school.isUnverified) {
                catalogNotice = school
                return@SchoolSelectScreen
            }
            selectedSchool = school
            selectedSgAdapterId = ""
            importSourceJson = ""
            exitDraftState = exitDraftState.copy(activeImport = incomingDraftId != null)
            stage = JwImportStage.WebViewLogin
        },
        onBack = { requestExit() },
        onDiagnoseSchool = { school ->
            if (!school.canImport || school.isUnverified) {
                catalogNoticeForDiagnostics = true
                catalogNotice = school
            } else {
                diagnosticSchool = school
                stage = JwImportStage.WebViewLogin
            }
        },
    )
}

@Composable
private fun JwImportSession.ImportStatus() {
    val statusSnackbarHostState = remember { SnackbarHostState() }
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
        GlassSnackbarHost(
            hostState = statusSnackbarHostState,
            modifier = Modifier.navigationBarsPadding().imePadding().padding(16.dp)
        )
    }
}
