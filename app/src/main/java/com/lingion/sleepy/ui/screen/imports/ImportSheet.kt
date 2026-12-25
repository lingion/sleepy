package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.ui.component.SettingsSectionTitle
import com.lingion.sleepy.ui.component.SleepySubpageScaffold
import com.lingion.sleepy.ui.component.DialogActionButtons
import androidx.compose.foundation.clickable
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context.CLIPBOARD_SERVICE
import android.net.Uri
import com.lingion.sleepy.BuildConfig
import com.lingion.sleepy.console.ui.dbgTag
import kotlinx.coroutines.delay
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.component.liquidglass.GlassSwitch as Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.jw.WakeUpShareClient
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.ConflictLayoutEngine
import com.lingion.sleepy.util.CourseImportPolicy
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.data.parser.ImportText
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.ui.component.DatePickerField
import com.lingion.sleepy.ui.component.liquidglass.GlassControlLayout
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertActionScope
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.NativeGlassAlertActionMetrics
import com.lingion.sleepy.ui.component.liquidglass.nativeGlassAlertActionGroupLayout
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.component.liquidglass.GlasmioPlainDisclosureButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioPlainInfoButton
import com.lingion.sleepy.ui.component.TimeSlotEditor
import com.lingion.sleepy.ui.component.resolveAutoPeriodConfig
import com.lingion.sleepy.ui.component.AccordionHeader
import com.lingion.sleepy.ui.component.AccordionContent
import com.lingion.sleepy.ui.component.SettingsGroupedContent
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import kotlinx.coroutines.launch
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape

/** 全屏导入入口：新建课表或向指定课表添加课程。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTableScreen(
    onBack: () -> Unit,
    onCreateNewTable: () -> Unit,
    onJwImportRequested: () -> Unit,
    onImported: () -> Unit,
    targetTableId: Long = 0L,
    addingCourses: Boolean = false,
    viewModel: ScheduleViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val colors = MaterialTheme.colorScheme
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cannotReadFileMessage = stringResource(R.string.cannot_read_file)
    val readFailedFormat = stringResource(R.string.read_failed)
    val importSuccessMessage = stringResource(R.string.import_success)
    val defaultTableName = stringResource(R.string.default_table_name)

    var textExpanded by rememberSaveable { mutableStateOf(false) }
    var inputText by rememberSaveable { mutableStateOf("") }
    var detailFormat by remember { mutableStateOf<ImportFormat?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    // 非空 = 用户在预览里选了覆盖, 正在核对名称、日期和作息
    var replaceDecision by remember { mutableStateOf<ImportDecision?>(null) }
    var confirmedTableName by remember { mutableStateOf("") }
    var confirmedStartDate by remember { mutableStateOf("") }
    var confirmedTimeJson by remember { mutableStateOf("") }
    // 第三 Tab「作息表」的选择随新课表一起保存。
    var confirmedBindPeriodTableId by remember { mutableStateOf<Long?>(null) }
    // v1.0.56 T9: 纯作息导入 — 解析结果只有作息表没课程时, 走独立确认框(只建作息表)
    var purePeriodName by remember { mutableStateOf("") }
    val allPeriodTables by viewModel.allPeriodTables.collectAsState(initial = emptyList())
    var importJustApplied by remember { mutableStateOf(false) }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    var showExistingTables by remember { mutableStateOf(false) }
    // 2026-10-26 用户定令: 加课模式每条导入路径解析后先进入逐组勾选界面。
    var pendingSelection by remember { mutableStateOf<ImportPreview?>(null) }
    // 外部打开的内容先问写到哪里: 新建, 还是追加到这张当前课表
    var externalImport by remember { mutableStateOf<Pair<ImportPreview, TimeTableEntity>?>(null) }
    val canImport = !isLoading && (!addingCourses || state.tables.any { it.id == targetTableId })
    val aiPromptText = stringResource(R.string.ai_prompt_text)
    val aiPromptCopiedMsg = stringResource(R.string.import_ai_copied)

    // 从 JwImportActivity 外部导入返回时: 若成功新建课表/加课则自动关闭当前添加页; 若中途返回则停留在当前添加页
    var jwImportLaunched by rememberSaveable { mutableStateOf(false) }
    var showDrafts by rememberSaveable { mutableStateOf(false) }
    val initialTableCount = rememberSaveable { state.tables.size }
    val initialCourseCount = rememberSaveable { state.courses.size }
    LaunchedEffect(state.tables.size, state.courses.size) {
        if (jwImportLaunched) {
            if (!addingCourses && state.tables.size > initialTableCount) {
                onImported()
            } else if (addingCourses && state.courses.size > initialCourseCount) {
                onImported()
            }
        }
    }
    // 草稿可能写进另一张课表或新课表，不能靠当前课表的数量判断，以导入页返回的结果为准
    val draftImport = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onImported()
    }

    fun commitPreview(value: ImportPreview) {
        confirmedStartDate = value.parseResult.startDate.ifBlank { java.time.LocalDate.now(AppClock).toString() }
        confirmedTableName = value.parseResult.tableName.ifBlank { defaultTableName }
        confirmedTimeJson = TimeTableUtils.mergeMostComplete(
            currentJson = "",
            incomingJson = value.parseResult.timeJson,
            requiredNodeCount = maxOf(value.parseResult.nodesPerDay,
                value.parseResult.courses.maxOfOrNull { it.startNode + it.step - 1 } ?: 0)
        )
        confirmedBindPeriodTableId = null
        replaceDecision = null
        preview = value
    }

    suspend fun startReplace(value: ImportPreview, decision: ImportDecision) {
        val repo = SleepyApp.get().repository
        val table = repo.getTable(value.targetTableId)
        if (table == null) {
            errorMsg = context.getString(R.string.manage_no_table)
            return
        }
        val prefill = replacePrefill(value.parseResult, table, repo.effectivePeriodTable(table.id))
        confirmedTableName = prefill.tableName
        confirmedStartDate = prefill.startDate
        confirmedTimeJson = prefill.timeJson
        confirmedBindPeriodTableId = prefill.bindPeriodTableId
        replaceDecision = decision
    }

    fun acceptPreview(value: ImportPreview?) {
        value ?: return
        if (value.targetTableId == 0L) {
            commitPreview(value)
        } else if (value.parseResult.courses.isEmpty()) {
            errorMsg = context.getString(R.string.import_content_empty)
        } else {
            pendingSelection = value
        }
    }

    suspend fun acceptExternalPreview(value: ImportPreview?) {
        val current = if (value == null || value.parseResult.courses.isEmpty()) null
            else externalAppendTarget(context, viewModel.state.value.selectedTableId)
        if (value != null && current != null) externalImport = value to current else acceptPreview(value)
    }

    // 外部 app (文件管理器 / 其他课表 app) 通过 Intent 打开 json 时,
    // MainActivity 已把课表文本挂到 companion.pendingImportText;
    // 这里读到则自动触发 paste 路径 buildImportPreview, 弹预览对话框。
    // 一次性消费: 读完即清空 companion 字段。
    // 用 pendingImportText 引用做 key, 这样 ImportReceiverActivity 后续塞 text 进来会重新触发
    androidx.compose.runtime.LaunchedEffect(com.lingion.sleepy.MainActivity.pendingImportText) {
        val text = com.lingion.sleepy.MainActivity.pendingImportText
        // 加课页打开时收到外部内容, 留给随后打开的添加课表页处理
        if (!addingCourses && !text.isNullOrBlank()) {
            com.lingion.sleepy.MainActivity.pendingImportText = null
            // 清空会改变本 effect 的 key 并取消它, 解析放到页面自己的协程里做
            scope.launch {
                isLoading = true
                try {
                    val p = buildImportPreview(text, targetTableId, context) { msg -> errorMsg = msg }
                    acceptExternalPreview(p)
                } catch (e: Throwable) {
                    android.util.Log.e("Sleepy", "pending import preview failed", e)
                    errorMsg = readFailedFormat.format(e.message)
                } finally {
                    isLoading = false
                }
            }
        }
    }

    // 仅 debug: 监听 SharedPreferences 里 "debug_import_text" key, 若非空则自动触发 paste 路径 buildImportPreview
    // 用于 adb 自动化验证 (不需要 UI 点击): run-as com.lingion.sleepy.debug sh -c 'cat > shared_prefs/debug_import.xml <<EOF ... EOF'
    if (BuildConfig.DEBUG) {
        LaunchedEffect(Unit) {
            val ctx = context.applicationContext
            val prefs = ctx.getSharedPreferences("debug_import", Context.MODE_PRIVATE)
            val text = prefs.getString("pending_text", null)
            if (!text.isNullOrBlank()) {
                prefs.edit().remove("pending_text").apply()
                isLoading = true
                try {
                    val p = buildImportPreview(text, targetTableId, context) { msg -> errorMsg = msg }
                    acceptExternalPreview(p)
                } catch (e: Exception) {
                    errorMsg = readFailedFormat.format(e.message)
                } finally {
                    isLoading = false
                }
            }
        }
    }

    // 「用本应用打开」读取失败的原因, 走与文件选择器相同的报错弹窗
    androidx.compose.runtime.LaunchedEffect(com.lingion.sleepy.MainActivity.pendingImportError) {
        com.lingion.sleepy.MainActivity.pendingImportError?.let {
            errorMsg = it
            com.lingion.sleepy.MainActivity.pendingImportError = null
        }
    }

    val fieldColors = SleepyTheme.fieldColors()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                isLoading = true
                try {
                    val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)?.use(ImportText::read)
                            ?: throw Exception(cannotReadFileMessage)
                    }
                    acceptPreview(buildImportPreview(text, targetTableId, context) { msg -> errorMsg = msg })
                    // 保持页面，预览对话框依赖这里的 preview 状态。
                } catch (e: ImportText.TooLargeException) {
                    errorMsg = context.getString(R.string.import_file_too_large, ImportText.MAX_MEGABYTES)
                } catch (e: Exception) {
                    errorMsg = readFailedFormat.format(e.message)
                } finally {
                    isLoading = false
                }
            }
        }
    }

    // 2026-09-18 用户: 报错必须统一弹窗(不再是 Snackbar 一闪即逝) — 文件导入场景
    // 无 WebView/dump 可导, 单确定按钮。成功/状态类提示仍走 snackbar 不动。
    if (errorMsg != null) {
        AlertDialog(
            onDismissRequest = { errorMsg = null },
            title = { Text(stringResource(R.string.jw_error_dialog_title)) },
            text = {
                Text(
                    text = errorMsg!!,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                DialogActionButtons(
                    confirmText = stringResource(R.string.jw_err_dismiss),
                    onConfirm = { errorMsg = null },
                    confirmDbgTag = "import_err_dismiss",
                )
            },
        )
    }

    if (showDrafts) {
        ImportDraftSheet(
            onDismiss = { showDrafts = false },
            onRestore = { id ->
                showDrafts = false
                // 只由返回结果关闭页面，避免与上面的数量判断重复关闭
                jwImportLaunched = false
                draftImport.launch(
                    Intent(context, JwImportActivity::class.java).putExtra(JwImportActivity.EXTRA_DRAFT_ID, id),
                )
            },
        )
    }

    SleepySubpageScaffold(
        title = stringResource(if (addingCourses) R.string.add_course_title else R.string.create_table_title),
        onBack = onBack,
        backDbgTag = "import_back",
        modifier = Modifier.fillMaxSize().imePadding(),
        snackbarHost = { SnackbarHost(hostState = snackbar) },
        actions = { ImportDraftsButton(onClick = { showDrafts = true }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = SettingsLayout.pageInset,
                    end = SettingsLayout.pageInset,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                )
        ) {
            val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
            if (SettingsLayout.isGlasmioSettings) {
                ImportMethodsGrouped(
                    addingCourses = addingCourses,
                    canImport = canImport,
                    hasTargetTable = state.tables.any { it.id == targetTableId },
                    textExpanded = textExpanded,
                    onToggleText = { textExpanded = !textExpanded },
                    inputText = inputText,
                    onInputTextChange = { inputText = it },
                    isLoading = isLoading,
                    nativeActions = nativeActions,
                    onParse = {
                        scope.launch {
                            isLoading = true
                            try {
                                val p = buildImportPreview(inputText, targetTableId, context) { msg -> errorMsg = msg }
                                if (p != null) acceptPreview(p)
                            } catch (e: Exception) {
                                errorMsg = readFailedFormat.format(e.message)
                            } finally {
                                isLoading = false
                            }
                        }
                    },
                    onExistingTables = { showExistingTables = true },
                    onJwImport = {
                        jwImportLaunched = true
                        onJwImportRequested()
                    },
                    onAi = {
                        copyAiPrompt(context, aiPromptText)
                        scope.launch { snackbar.showSnackbar(aiPromptCopiedMsg) }
                    },
                    onManual = onCreateNewTable,
                    onFile = {
                        filePicker.launch(arrayOf("application/json", "text/plain", "text/csv", "text/html", "*/*"))
                    },
                )
            } else Column(
                modifier = if (isLiquidGlass) {
                    Modifier
                        .fillMaxWidth()
                        .clip(SleepyTheme.glassCardShape)
                        .background(colors.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
            if (addingCourses) {
                ImportMethodRow(
                    icon = if (isLiquidGlass) Icons.Rounded.ContentCopy else Icons.Outlined.ContentCopy,
                    label = stringResource(R.string.add_course_from_existing),
                    enabled = canImport,
                    dbgTag = "import_existing",
                    onClick = { showExistingTables = true }
                )
                if (!state.tables.any { it.id == targetTableId }) {
                    Text(stringResource(R.string.manage_no_table_hint), color = colors.onSurfaceVariant)
                }
            }
            // 2026-10-26 用户定令: 子页面形态下「（将作为新课表创建）」提示行多余, 删除。
            // 键 import_new_table_hint 保留 — 预览对话框标题区仍引用它。

            // 行 1：教务直连
            ImportMethodRow(
                icon = if (isLiquidGlass) Icons.Rounded.QrCode2 else Icons.Outlined.QrCode2,
                label = stringResource(R.string.import_jw),
                enabled = canImport,
                dbgTag = "import_jw",
                onClick = {
                    jwImportLaunched = true
                    onJwImportRequested()
                }
            )

            // 行 2：从文本导入（可折叠）
            ImportMethodRow(
                icon = if (isLiquidGlass) Icons.Rounded.Description else Icons.Outlined.Description,
                label = stringResource(R.string.import_paste),
                expanded = textExpanded,
                enabled = canImport,
                dbgTag = "import_paste",
                onClick = { textExpanded = !textExpanded }
            )
            AccordionContent(expanded = textExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 56.dp, top = 4.dp, bottom = 8.dp, end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .dbgTag("import_paste_field", role = "textbox"),
                        placeholder = { Text(stringResource(R.string.import_paste_hint), color = colors.onSurfaceVariant) },
                        enabled = !isLoading,
                        shape = SleepyTheme.fieldShape,
                        colors = fieldColors
                    )
                    SleepyGlassActionButton(
                        onClick = {
                            scope.launch {
                                isLoading = true
                                try {
                                    val p = buildImportPreview(inputText, targetTableId, context) { msg -> errorMsg = msg }
                                    if (p != null) {
                                        acceptPreview(p)
                                        // 预览对话框叠在当前页面上显示。
                                    }
                                } catch (e: Exception) {
                                    errorMsg = readFailedFormat.format(e.message)
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                            .then(if (nativeActions) Modifier else Modifier.height(SleepyTheme.Buttons.regularHeight))
                            .dbgTag("import_parse", role = "button"),
                        enabled = canImport && inputText.isNotBlank(),
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                    ) {
                        Text(
                            text = if (isLoading) stringResource(R.string.import_parsing) else stringResource(R.string.import_preview),
                            style = if (nativeActions) LocalTextStyle.current else MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // AI 转换课表: 复制提示词 → 用户连同课表发给自选的 AI → 把回复粘贴到上方「粘贴课表文本」
            ImportMethodRow(
                icon = if (isLiquidGlass) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome,
                label = stringResource(R.string.import_ai_title),
                subtitle = stringResource(R.string.import_ai_subtitle),
                enabled = canImport,
                dbgTag = "import_ai",
                onClick = {
                    copyAiPrompt(context, aiPromptText)
                    scope.launch { snackbar.showSnackbar(aiPromptCopiedMsg) }
                }
            )

            // 手动入口行(2026-10-26 用户定令): 由底部通栏大按钮改为与其他路径一致的方法行,
            // 位置固定在「粘贴课表文本」折叠块之后、「从文件导入」之前。
            // 加课模式 = 手动添加课程(跳课程录入页); 新建模式 = 新建空白课表。
            ImportMethodRow(
                icon = if (isLiquidGlass) Icons.Rounded.Add else Icons.Outlined.Add,
                label = stringResource(if (addingCourses) R.string.add_course_manual else R.string.manage_create_blank_table),
                enabled = canImport,
                dbgTag = "import_manual",
                onClick = onCreateNewTable
            )

            // 行 3：从文件导入
            ImportMethodRow(
                icon = if (isLiquidGlass) Icons.Rounded.FileUpload else Icons.Outlined.FileUpload,
                label = stringResource(R.string.import_file),
                enabled = canImport,
                dbgTag = "import_file",
                onClick = {
                    // OpenDocument() 接受 MIME 数组, 让 picker 只显示 json / 文本文件
                    filePicker.launch(arrayOf("application/json", "text/plain", "text/csv", "text/html", "*/*"))
                }
            )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 支持的导入类型
            if (SettingsLayout.isGlasmioSettings) {
                SupportedFormatsGrouped(onDetail = { detailFormat = it })
            } else Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                    .background(colors.surfaceContainer)
                    .padding(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.import_supported_formats),
                    style = SettingsLayout.cardTitleStyle,
                    color = colors.onSurface,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                FormatRow(
                    name = stringResource(R.string.format_plain),
                    desc = stringResource(R.string.format_plain_desc),
                    dbgTag = "import_format#PLAIN",
                    onDetail = { detailFormat = ImportFormat.PLAIN }
                )
                FormatRow(
                    name = stringResource(R.string.format_wakeup_share),
                    desc = stringResource(R.string.format_wakeup_desc),
                    dbgTag = "import_format#WAKEUP_SHARE",
                    onDetail = { detailFormat = ImportFormat.WAKEUP_SHARE }
                )
                FormatRow(
                    name = stringResource(R.string.format_wakeup_json),
                    desc = stringResource(R.string.format_json_desc),
                    dbgTag = "import_format#WAKEUP_JSON",
                    onDetail = { detailFormat = ImportFormat.WAKEUP_JSON }
                )
                FormatRow(
                    name = stringResource(R.string.format_ics),
                    desc = stringResource(R.string.format_ics_desc),
                    dbgTag = "import_format#ICS",
                    onDetail = { detailFormat = ImportFormat.ICS }
                )
                FormatRow(
                    name = stringResource(R.string.format_csv),
                    desc = stringResource(R.string.format_csv_desc),
                    dbgTag = "import_format#CSV",
                    onDetail = { detailFormat = ImportFormat.CSV }
                )
                FormatRow(
                    name = stringResource(R.string.format_html),
                    desc = stringResource(R.string.format_html_desc),
                    dbgTag = "import_format#HTML",
                    onDetail = { detailFormat = ImportFormat.HTML }
                )
            }

            // 2026-10-26 用户定令: 原底部通栏大按钮改方法行, 移入上方路径列表(行位 356)。
            Spacer(modifier = Modifier.height(24.dp))
        }

        // 导入成功提示: 不再跳编辑课表页(假保存闸), 用 snackbar 明示已落库
        LaunchedEffect(preview, importJustApplied) {
            if (preview == null && importJustApplied) {
                importJustApplied = false
                snackbar.showSnackbar(importSuccessMessage)
            }
        }
    }

    // 格式详情弹窗 ("支持格式"每行 ⓘ 点开)
    detailFormat?.let { fmt ->
        FormatDetailDialog(format = fmt, onDismiss = { detailFormat = null })
    }

    // 预览对话框
    preview?.let { currentPreview ->
        // v1.0.56 T9: 纯作息导入(只有 P 区块/节次, 零课程) — 不进课程确认框,
        // 弹独立命名框(预填全局唯一名, 用户可改), 确认只建作息表不建空课表。
        val isPurePeriod = currentPreview.parseResult.courses.isEmpty() &&
            currentPreview.parseResult.periodTable != null
        if (isPurePeriod) {
            val pt = currentPreview.parseResult.periodTable
            androidx.compose.runtime.LaunchedEffect(currentPreview) {
                // 预填名 = 源名参与全局唯一名顺延(课程表∪作息表), 后缀 2/3 预览即可见
                val courseNames = viewModel.getAllTableNamesOnce()
                val periodNames = viewModel.getAllPeriodTableNamesOnce()
                purePeriodName = TimeTableUtils.suggestUniqueName(pt.name, courseNames, periodNames)
            }
            val candidate = purePeriodName.trim()
            val nameTaken = candidate.isNotBlank() && TimeTableUtils.isTableNameTaken(
                candidate,
                state.tables.map { it.name },
                allPeriodTables.map { it.name }
            )
            val purePeriodActions: @Composable () -> Unit = {
                DialogActionButtons(
                    confirmText = stringResource(R.string.period_table_import_confirm),
                    onConfirm = {
                        if (isLoading) return@DialogActionButtons
                        isLoading = true
                        scope.launch {
                            try {
                                applyPurePeriodImport(
                                    name = candidate,
                                    parsed = pt,
                                    onImported = { preview = null; importJustApplied = true; onImported() },
                                    onError = { msg -> errorMsg = msg }
                                )
                            } finally {
                                isLoading = false
                            }
                        }
                    },
                    dismissText = stringResource(R.string.cancel),
                    onDismiss = { if (!isLoading) preview = null },
                    dbgTagPrefix = "import_pure_period",
                    confirmEnabled = !isLoading && candidate.isNotBlank() && !nameTaken
                )
            }
            AlertDialog(
                onDismissRequest = { if (!isLoading) preview = null },
                title = { Text(stringResource(R.string.period_table_import_title), color = colors.onSurface) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.period_table_import_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                        TextField(
                            value = purePeriodName,
                            onValueChange = { purePeriodName = it },
                            label = { Text(stringResource(R.string.period_table_name_label)) },
                            singleLine = true,
                            isError = nameTaken,
                            supportingText = if (nameTaken) {
                                { Text(stringResource(R.string.period_table_name_taken)) }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                                .dbgTag("import_pure_period_field", role = "textbox"),
                            shape = SleepyTheme.fieldShape,
                            colors = SleepyTheme.fieldColors()
                        )
                        if (!nativeActions) {
                            Spacer(modifier = Modifier.height(12.dp))
                            purePeriodActions()
                        }
                    }
                },
                confirmButton = { if (nativeActions) purePeriodActions() },
                dismissButton = {}
            )
            return@let
        }
        val replacing = replaceDecision
        if (currentPreview.targetTableId == 0L || replacing != null) {
            ImportConfirmDialog(
                startDate = confirmedStartDate,
                tableName = confirmedTableName,
                timeJson = confirmedTimeJson,
                showTableName = true,
                isApplying = isLoading,
                parseResult = currentPreview.parseResult,
                onTableNameChange = { confirmedTableName = it },
                onStartDateChange = { confirmedStartDate = it },
                onTimeJsonChange = { confirmedTimeJson = it },
                // 覆盖时取消只退回预览, 可以改成追加
                onDismiss = { if (!isLoading) { if (replacing != null) replaceDecision = null else preview = null } },
                replaceTargetName = replacing?.let { currentPreview.targetTableName },
                periodTableOptions = allPeriodTables.map {
                    com.lingion.sleepy.ui.component.PeriodTableOption(it.id, it.name, it.nodesPerDay)
                },
                selectedPeriodTableId = confirmedBindPeriodTableId,
                onSelectPeriodTable = { confirmedBindPeriodTableId = it },
                periodTableTimeJsonById = allPeriodTables.associate { it.id to it.timeJson },
                onConfirm = {
                    if (!isLoading) {
                        isLoading = true
                        scope.launch {
                            try {
                                if (replacing != null) applyTableReplace(
                                    preview = currentPreview,
                                    confirmedStartDateRaw = confirmedStartDate,
                                    confirmedTableName = confirmedTableName,
                                    confirmedTimeJson = confirmedTimeJson,
                                    backupOriginal = replacing.backupOriginal,
                                    context = context,
                                    bindPeriodTableId = confirmedBindPeriodTableId,
                                    onImported = { preview = null; importJustApplied = true; onImported() },
                                    onError = { errorMsg = it },
                                ) else applyNewTableImport(
                                    preview = currentPreview,
                                    confirmedStartDateRaw = confirmedStartDate,
                                    confirmedTableName = confirmedTableName,
                                    confirmedTimeJson = confirmedTimeJson,
                                    context = context,
                                    bindPeriodTableId = confirmedBindPeriodTableId,
                                    onImported = { preview = null; importJustApplied = true; onImported() },
                                )
                            } catch (e: Exception) {
                                errorMsg = readFailedFormat.format(e.message)
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                }
            )
        } else {
            ImportPreviewDialog(
                preview = currentPreview,
                onDismiss = { if (!isLoading) preview = null },
                isApplying = isLoading,
                allowReplace = true,
                dbgTagPrefix = "import_preview",
                onApply = { decision ->
                    if (!isLoading) {
                        isLoading = true
                        scope.launch {
                            try {
                                if (decision.replaceCurrent) startReplace(currentPreview, decision)
                                else applyCourseImport(
                                    preview = currentPreview,
                                    decision = decision,
                                    context = context,
                                    onImported = { preview = null; importJustApplied = true; onImported() },
                                    onError = { errorMsg = it },
                                )
                            } catch (e: Exception) {
                                errorMsg = readFailedFormat.format(e.message)
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                }
            )
        }
    }

    externalImport?.let { (value, current) ->
        ExternalImportTargetDialog(
            tableName = current.name,
            onNewTable = {
                externalImport = null
                acceptPreview(value)
            },
            onAppend = {
                externalImport = null
                scope.launch {
                    try {
                        acceptPreview(buildImportPreview(value.parseResult, current.id, context))
                    } catch (e: Exception) {
                        errorMsg = readFailedFormat.format(e.message)
                    }
                }
            },
            onDismiss = { externalImport = null },
        )
    }

    // 2026-10-26 用户定令: 加课模式解析后先勾选, 确认才进 ImportPreviewDialog。
    pendingSelection?.let { staged ->
        CourseSelectionSheet(
            parseResult = staged.parseResult,
            onDismiss = { pendingSelection = null },
            onConfirm = { selectedKeys ->
                pendingSelection = null
                val filtered = staged.parseResult.courses.filter { importCourseGroupKey(it) in selectedKeys }
                // 勾选为空 = 全部取消 → 提示而非静默回到空预览
                if (filtered.isEmpty()) {
                    errorMsg = context.getString(R.string.import_selection_empty)
                } else {
                    scope.launch {
                        commitPreview(buildImportPreview(staged.parseResult.copy(courses = filtered), staged.targetTableId, context))
                    }
                }
            }
        )
    }

    if (showExistingTables) {
        val sources = state.tables.filter { it.id != targetTableId }
        AlertDialog(
            onDismissRequest = { showExistingTables = false },
            title = { Text(stringResource(R.string.add_course_from_existing)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (sources.isEmpty()) Text(stringResource(R.string.add_course_no_source))
                    sources.forEach { source ->
                        TextButton(
                            enabled = !isLoading,
                            onClick = {
                                isLoading = true
                                scope.launch {
                                    try {
                                        val repo = SleepyApp.get().repository
                                        val table = repo.getTable(source.id)
                                            ?: error(context.getString(R.string.manage_no_table))
                                        val effective = table.hydratedWith(repo.effectivePeriodTable(source.id))
                                        val courses = repo.getCourses(source.id)
                                        if (courses.isEmpty()) {
                                            errorMsg = context.getString(R.string.import_content_empty)
                                        } else {
                                            acceptPreview(buildImportPreview(
                                                ScheduleParser.ParseResult(
                                                    tableName = effective.name,
                                                    startDate = effective.startDate,
                                                    courses = courses,
                                                    timeJson = effective.timeJson,
                                                    nodesPerDay = effective.nodesPerDay,
                                                    maxWeek = effective.maxWeek,
                                                    groupIdsAuthoritative = true,
                                                ), targetTableId, context
                                            ))
                                            showExistingTables = false
                                        }
                                    } catch (e: Exception) {
                                        errorMsg = readFailedFormat.format(e.message)
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                                .dbgTag("import_source", text = source.name, role = "button")
                        ) { Text(source.name) }
                    }
                }
            },
            confirmButton = {
                DialogActionButtons(
                    confirmText = stringResource(R.string.cancel),
                    onConfirm = { showExistingTables = false },
                    confirmDbgTag = "import_source_cancel",
                    confirmSecondary = true,
                )
            },
        )
    }

}

@Composable
private fun ImportMethodsGrouped(
    addingCourses: Boolean,
    canImport: Boolean,
    hasTargetTable: Boolean,
    textExpanded: Boolean,
    onToggleText: () -> Unit,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    isLoading: Boolean,
    nativeActions: Boolean,
    onParse: () -> Unit,
    onExistingTables: () -> Unit,
    onJwImport: () -> Unit,
    onAi: () -> Unit,
    onManual: () -> Unit,
    onFile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val leadingIcon: @Composable (ImageVector) -> Unit = { icon ->
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
    }

    Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)) {
        SettingsGroupedList {
            var first = true
            if (addingCourses) {
                SettingsListRow(
                    title = stringResource(R.string.add_course_from_existing),
                    leading = { leadingIcon(Icons.Rounded.ContentCopy) },
                    onClick = onExistingTables,
                    enabled = canImport,
                    showTopSeparator = !first,
                    modifier = Modifier.dbgTag("import_existing", text = stringResource(R.string.add_course_from_existing), role = "button"),
                )
                first = false
            }
            SettingsListRow(
                title = stringResource(R.string.import_jw),
                leading = { leadingIcon(Icons.Rounded.QrCode2) },
                onClick = onJwImport,
                enabled = canImport,
                showTopSeparator = !first,
                modifier = Modifier.dbgTag("import_jw", text = stringResource(R.string.import_jw), role = "button"),
            )
            first = false
            SettingsListRow(
                title = stringResource(R.string.import_paste),
                leading = { leadingIcon(Icons.Rounded.Description) },
                trailing = {
                    GlasmioPlainDisclosureButton(
                        expanded = textExpanded,
                        contentDescription = stringResource(if (textExpanded) R.string.collapse else R.string.expand),
                        onClick = onToggleText,
                        tint = colors.onSurfaceVariant,
                    )
                },
                onClick = onToggleText,
                enabled = canImport,
                showTopSeparator = true,
                showDisclosure = false,
                modifier = Modifier.dbgTag("import_paste", text = stringResource(R.string.import_paste), role = "button"),
            )
            if (textExpanded) {
                SettingsGroupedContent(horizontalInset = SettingsLayout.cardInset, verticalInset = 16.dp) {
                    TextField(
                        value = inputText,
                        onValueChange = onInputTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .dbgTag("import_paste_field", role = "textbox"),
                        placeholder = { Text(stringResource(R.string.import_paste_hint), color = colors.onSurfaceVariant) },
                        enabled = !isLoading,
                        shape = SleepyTheme.fieldShape,
                        colors = SleepyTheme.fieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    SleepyGlassActionButton(
                        onClick = onParse,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (nativeActions) Modifier else Modifier.height(SleepyTheme.Buttons.regularHeight))
                            .dbgTag("import_parse", role = "button"),
                        enabled = canImport && inputText.isNotBlank(),
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                    ) {
                        Text(
                            text = if (isLoading) stringResource(R.string.import_parsing) else stringResource(R.string.import_preview),
                            style = if (nativeActions) LocalTextStyle.current else MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            SettingsListRow(
                title = stringResource(R.string.import_ai_title),
                subtitle = stringResource(R.string.import_ai_subtitle),
                leading = { leadingIcon(Icons.Rounded.AutoAwesome) },
                onClick = onAi,
                enabled = canImport,
                showTopSeparator = true,
                modifier = Modifier.dbgTag("import_ai", text = stringResource(R.string.import_ai_title), role = "button"),
            )
            SettingsListRow(
                title = stringResource(if (addingCourses) R.string.add_course_manual else R.string.manage_create_blank_table),
                leading = { leadingIcon(Icons.Rounded.Add) },
                onClick = onManual,
                enabled = canImport,
                showTopSeparator = true,
                modifier = Modifier.dbgTag("import_manual", role = "button"),
            )
            SettingsListRow(
                title = stringResource(R.string.import_file),
                leading = { leadingIcon(Icons.Rounded.FileUpload) },
                onClick = onFile,
                enabled = canImport,
                showTopSeparator = true,
                modifier = Modifier.dbgTag("import_file", text = stringResource(R.string.import_file), role = "button"),
            )
        }
        if (addingCourses && !hasTargetTable) {
            Text(
                text = stringResource(R.string.manage_no_table_hint),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                style = SettingsLayout.descriptionStyle,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SupportedFormatsGrouped(onDetail: (ImportFormat) -> Unit) {
    val rows = listOf(
        Triple(R.string.format_plain, R.string.format_plain_desc, ImportFormat.PLAIN),
        Triple(R.string.format_wakeup_share, R.string.format_wakeup_desc, ImportFormat.WAKEUP_SHARE),
        Triple(R.string.format_wakeup_json, R.string.format_json_desc, ImportFormat.WAKEUP_JSON),
        Triple(R.string.format_ics, R.string.format_ics_desc, ImportFormat.ICS),
        Triple(R.string.format_csv, R.string.format_csv_desc, ImportFormat.CSV),
        Triple(R.string.format_html, R.string.format_html_desc, ImportFormat.HTML),
    )
    Column {
        SettingsSectionTitle(stringResource(R.string.import_supported_formats))
        SettingsGroupedList {
            rows.forEachIndexed { index, (name, description, format) ->
                SettingsListRow(
                    title = stringResource(name),
                    subtitle = stringResource(description),
                    trailing = {
                        GlasmioPlainInfoButton(
                            contentDescription = stringResource(R.string.format_detail_content_desc),
                            onClick = { onDetail(format) },
                            modifier = Modifier,
                        )
                    },
                    showTopSeparator = index > 0,
                    showDisclosure = false,
                    modifier = Modifier.dbgTag("import_format#${format.name}", text = stringResource(name), role = "button"),
                )
            }
        }
    }
}

@Composable
private fun ImportMethodRow(
    icon: ImageVector,
    label: String,
    expanded: Boolean? = null,
    subtitle: String? = null,
    trailing: ImageVector? = null,
    enabled: Boolean = true,
    dbgTag: String? = null,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    if (expanded != null) {
        AccordionHeader(
            expanded = expanded,
            onToggle = onClick,
            enabled = enabled,
            modifier = Modifier.clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                .then(dbgTag?.let { Modifier.dbgTag(it, text = label, role = "button") } ?: Modifier),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ImportMethodIcon(icon)
                Text(
                    text = label,
                    style = SettingsLayout.itemStyle,
                    color = colors.onSurface,
                    modifier = Modifier.padding(start = SleepyTheme.Spacing.sm),
                )
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .then(dbgTag?.let { Modifier.dbgTag(it, text = label, role = "button") } ?: Modifier)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ImportMethodIcon(icon)
        Column(
            modifier = Modifier.weight(1f).padding(start = SleepyTheme.Spacing.sm)
        ) {
            Text(
                text = label,
                style = SettingsLayout.itemStyle,
                color = colors.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Icon(trailing, contentDescription = null, tint = colors.onSurfaceVariant)
        } else if (LocalUiStyle.current == UiStyle.LiquidGlass) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant.copy(alpha = SleepyTheme.Alpha.inactive))
        }
    }
}

@Composable
private fun ImportMethodIcon(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(40.dp)
            .then(
                if (LocalUiStyle.current == UiStyle.LiquidGlass) Modifier
                else Modifier
                    .clip(SleepyTheme.shapes.medium)
                    .background(colors.primaryContainer)
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (LocalUiStyle.current == UiStyle.LiquidGlass) colors.primary else colors.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 把 AI 转换课表提示词放进系统剪贴板。转义已在 strings.xml 原文中处理, 这里不做二次替换。 */
internal fun copyAiPrompt(context: Context, prompt: String) {
    val cm = context.getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("prompt", prompt))
}

@Composable
private fun FormatRow(name: String, desc: String, dbgTag: String? = null, onDetail: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val nameStyle = SettingsLayout.itemStyle
    val descriptionStyle = MaterialTheme.typography.bodySmall
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        val nameWidth = with(density) {
            textMeasurer.measure(name, style = nameStyle, softWrap = false, maxLines = 1).size.width.toDp()
        }
        val minimumNameWidth = with(density) {
            name.split(' ').maxOf { word ->
                textMeasurer.measure(word, style = nameStyle, softWrap = false, maxLines = 1).size.width.toDp()
            }
        }
        val bulletWidth = with(density) {
            textMeasurer.measure("•", style = descriptionStyle, softWrap = false, maxLines = 1).size.width.toDp()
        }
        val minimumDescriptionWidth = with(density) {
            textMeasurer.measure(desc, style = descriptionStyle, softWrap = false, maxLines = 1)
                .size.width.toDp().coerceAtMost((descriptionStyle.fontSize * 4f).toDp())
        }
        val regularNameWidth = (maxWidth - bulletWidth - GlassControlLayout.touchTarget - 24.dp) * .45f
        val regularInlineFits = minimumNameWidth <= regularNameWidth
        val compactInlineFits = maxWidth >= bulletWidth + nameWidth + minimumDescriptionWidth +
            GlassControlLayout.touchTarget + 12.dp
        val stackText = !regularInlineFits && !compactInlineFits
        val nameText: @Composable (Modifier) -> Unit = { modifier ->
            Text(text = name, style = nameStyle, color = colors.onSurface, modifier = modifier)
        }
        val descriptionText: @Composable (Modifier) -> Unit = { modifier ->
            Text(text = desc, style = descriptionStyle, color = colors.onSurfaceVariant, modifier = modifier)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (regularInlineFits) 8.dp else 4.dp),
        ) {
            Text(
                text = "•",
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary,
            )
            if (stackText) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    nameText(Modifier.fillMaxWidth())
                    descriptionText(Modifier.fillMaxWidth())
                }
            } else if (regularInlineFits) {
                nameText(Modifier.weight(.9f))
                descriptionText(Modifier.weight(1.1f))
            } else {
                nameText(Modifier.width(nameWidth))
                descriptionText(Modifier.weight(1f))
            }
            val detailModifier = Modifier
                .then(dbgTag?.let { Modifier.dbgTag(it, text = name, role = "button") } ?: Modifier)
            if (glasmioChromeEnabled()) {
                GlasmioPlainInfoButton(
                    contentDescription = stringResource(R.string.format_detail_content_desc),
                    onClick = onDetail,
                    modifier = detailModifier,
                )
            } else {
                IconButton(
                    onClick = onDetail,
                    modifier = detailModifier,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.format_detail_content_desc),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** 导入格式标识 — 对应"支持格式"列表的 6 行, 详情弹窗按它取 strings */
private enum class ImportFormat {
    WAKEUP_SHARE, WAKEUP_JSON, ICS, CSV, HTML, PLAIN
}

/**
 * 格式详情弹窗 — "支持格式"每行 ⓘ 点开。
 *
 * 文案全部来自 strings.xml (与 ScheduleParser 实际行为一一对应, 改解析器必须同步改文案):
 *  - 什么时候用: format_*_when
 *  - 识别要求:   format_*_spec (string-array, 逐条)
 *  - 示例:       format_*_example (monospace 块)
 * 纯文本格式额外带 "AI 转换课表" 区: 可复制 Prompt, 让豆包等 AI 生成纯文本。
 */
@Composable
private fun FormatDetailDialog(format: ImportFormat, onDismiss: () -> Unit) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val aiPromptText = stringResource(R.string.ai_prompt_text)

    val titleRes = when (format) {
        ImportFormat.WAKEUP_SHARE -> R.string.format_wakeup_share
        ImportFormat.WAKEUP_JSON -> R.string.format_wakeup_json
        ImportFormat.ICS -> R.string.format_ics
        ImportFormat.CSV -> R.string.format_csv
        ImportFormat.HTML -> R.string.format_html
        ImportFormat.PLAIN -> R.string.format_plain
    }
    val whenRes = when (format) {
        ImportFormat.WAKEUP_SHARE -> R.string.format_wakeup_share_when
        ImportFormat.WAKEUP_JSON -> R.string.format_wakeup_json_when
        ImportFormat.ICS -> R.string.format_ics_when
        ImportFormat.CSV -> R.string.format_csv_when
        ImportFormat.HTML -> R.string.format_html_when
        ImportFormat.PLAIN -> R.string.format_plain_when
    }
    val specRes = when (format) {
        ImportFormat.WAKEUP_SHARE -> R.array.format_wakeup_share_spec
        ImportFormat.WAKEUP_JSON -> R.array.format_wakeup_json_spec
        ImportFormat.ICS -> R.array.format_ics_spec
        ImportFormat.CSV -> R.array.format_csv_spec
        ImportFormat.HTML -> R.array.format_html_spec
        ImportFormat.PLAIN -> R.array.format_plain_spec
    }
    val exampleRes = when (format) {
        ImportFormat.WAKEUP_SHARE -> R.string.format_wakeup_share_example
        ImportFormat.WAKEUP_JSON -> R.string.format_wakeup_json_example
        ImportFormat.ICS -> R.string.format_ics_example
        ImportFormat.CSV -> R.string.format_csv_example
        ImportFormat.HTML -> R.string.format_html_example
        ImportFormat.PLAIN -> R.string.format_plain_example
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = { Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(whenRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.format_help_spec),
                    style = SettingsLayout.cardTitleStyle,
                    color = colors.onSurface
                )
                stringArrayResource(specRes).forEach { item ->
                    Row {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.format_help_example),
                    style = SettingsLayout.cardTitleStyle,
                    color = colors.onSurface
                )
                Text(
                    text = stringResource(exampleRes),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = colors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                        .background(colors.surfaceContainer)
                        .padding(12.dp)
                )
                // 纯文本独有: AI 转换课表 Prompt (可复制)
                if (format == ImportFormat.PLAIN) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                            .background(colors.primaryContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_prompt_title),
                            style = SettingsLayout.cardTitleStyle,
                            color = colors.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.ai_prompt_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onPrimaryContainer
                        )
                        Text(
                            text = aiPromptText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = colors.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                                .background(colors.surfaceContainer)
                                .padding(10.dp)
                        )
                        var promptCopied by remember { mutableStateOf(false) }
                        LaunchedEffect(promptCopied) {
                            if (promptCopied) {
                                delay(2000)
                                promptCopied = false
                            }
                        }
                        GlassAlertActionScope {
                            Button(
                                onClick = {
                                    copyAiPrompt(context, aiPromptText)
                                    promptCopied = true
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .then(if (nativeActions) Modifier.heightIn(min = SleepyTheme.Buttons.regularHeight)
                                        else Modifier.height(SleepyTheme.Buttons.regularHeight))
                                    .dbgTag("import_copy_prompt", role = "button"),
                                shape = if (nativeActions) null else SleepyTheme.Buttons.shape,
                                colors = if (nativeActions) null else ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = if (nativeActions) LocalContentColor.current else colors.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(if (promptCopied) R.string.copied else R.string.copy_prompt), color = if (nativeActions) Color.Unspecified else colors.onPrimary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActionButtons(
                confirmText = stringResource(R.string.jw_err_dismiss),
                onConfirm = onDismiss,
                confirmDbgTag = "import_format_close",
            )
        },
    )
}

// --- shared types / dialogs (copied from ImportScreen to keep sheet self-contained) ---

internal data class CourseConflict(
    val incoming: CourseEntity,
    val existing: CourseEntity
)

internal data class ImportPreview(
    val targetTableId: Long,
    val targetTableName: String,
    val parseResult: ScheduleParser.ParseResult,
    val existingCourses: List<CourseEntity>,
    val conflicts: List<CourseConflict>,
    // issue#22: 同 groupId 多地点提示 — 不阻塞导入,只让用户心里有数
    val multiLocationWarnings: List<String> = emptyList(),
    val effectiveTimeJson: String = "",
) {
    // 三项指标按课程门数计; 部分时段冲突的课程同时计入冲突和可追加
    val incomingCount: Int get() = courseCount(parseResult.courses)
    val conflictCount: Int get() = courseCount(conflicts.map { it.incoming })
    val cleanCount: Int get() = courseCount(parseResult.courses - conflicts.map { it.incoming }.toSet())

    private fun courseCount(rows: List<CourseEntity>): Int =
        com.lingion.sleepy.ui.screen.mine.groupCoursesForList(rows).size
}

internal data class ImportDecision(
    val backupOriginal: Boolean = true,
    val appendConflicts: Boolean = false,
    val replaceCurrent: Boolean = false,
)

/** What the confirm dialog starts from when an import replaces [table]. */
internal data class ReplacePrefill(
    val tableName: String,
    val startDate: String,
    val timeJson: String,
    val bindPeriodTableId: Long?,
)

/**
 * Imported values win; whatever the import does not declare keeps the timetable's own value.
 * A bound bell schedule stays bound unless the import declares different slots.
 */
internal fun replacePrefill(
    parsed: ScheduleParser.ParseResult, table: TimeTableEntity, bound: PeriodTableEntity?
): ReplacePrefill {
    val declared = parsed.timeJson.isNotBlank()
    val keepBound = bound?.takeIf {
        val rows = TimeTableUtils.parseTimeSlotRows(parsed.timeJson)
        // A seasonal schedule also matches through today's times, which is what a timetable copied inside the app carries.
        !declared || rows == TimeTableUtils.parseTimeSlotRows(it.timeJson) ||
            rows == TimeTableUtils.parseTimeSlotRows(it.effectiveTimeJson())
    }
    return ReplacePrefill(
        tableName = parsed.tableName.takeUnless { it.isBlank() || ScheduleParser.TableField.NAME in parsed.undeclared } ?: table.name,
        startDate = parsed.startDate.takeUnless { it.isBlank() || ScheduleParser.TableField.START_DATE in parsed.undeclared } ?: table.startDate,
        timeJson = keepBound?.timeJson ?: TimeTableUtils.mergeMostComplete(
            currentJson = if (declared) "" else table.timeJson,
            incomingJson = parsed.timeJson,
            requiredNodeCount = maxOf(parsed.nodesPerDay, parsed.courses.maxOfOrNull { it.startNode + it.step - 1 } ?: 0)
        ),
        bindPeriodTableId = keepBound?.id,
    )
}

/** An import that does not state its week count can lengthen the timetable, never shorten it. */
internal fun replacedMaxWeek(parsed: ScheduleParser.ParseResult, currentMaxWeek: Int): Int {
    val declared = parsed.maxWeek.takeIf { it > 0 && ScheduleParser.TableField.MAX_WEEK !in parsed.undeclared }
    return maxOf(declared ?: currentMaxWeek, parsed.courses.maxOfOrNull { it.endWeek } ?: 0)
}

@Composable
internal fun ImportPreviewDialog(
    preview: ImportPreview,
    parserWarning: String? = null,
    onDismiss: () -> Unit,
    onApply: (ImportDecision) -> Unit,
    isApplying: Boolean = false,
    onExportDiagnostics: (() -> Unit)? = null,
    // 页面级提示，导出排查包的结果要在弹窗内另显示一份
    diagnosticStatus: String? = null,
    // 教务导入已有独立的更新流程, 只有文件和文本导入提供覆盖
    allowReplace: Boolean = false,
    // 调试台语义身份前缀: <prefix>_backup/_append/_replace/_dismiss/_apply; null = 不打标
    dbgTagPrefix: String? = null
) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    // Prevent repeated submissions while the selected import is being saved.
    var backupOriginal by rememberSaveable(preview.targetTableId) { mutableStateOf(true) }
    var appendConflicts by rememberSaveable(preview.targetTableId) { mutableStateOf(false) }
    var replaceCurrent by rememberSaveable(preview.targetTableId) { mutableStateOf(false) }
    var diagnosticsExpanded by rememberSaveable(preview.targetTableId) { mutableStateOf(false) }
    val decision = ImportDecision(backupOriginal, appendConflicts, replaceCurrent)
    val apply = { if (!isApplying) onApply(decision) }
    // 覆盖后原课程全部移除, 冲突数量和冲突列表不再有意义
    val comparesExisting = preview.targetTableId != 0L && !replaceCurrent
    val overlapDays = remember(preview, appendConflicts, comparesExisting) {
        newlyOverlappedDays(preview, appendConflicts, comparesExisting)
    }
    val exportOutcome = rememberDialogOutcome(diagnosticStatus, preview.targetTableId)
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.import_preview_title), style = MaterialTheme.typography.titleLarge)
                if (preview.targetTableId == 0L) {
                    Text(
                        text = stringResource(R.string.import_new_table_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.import_target_table, preview.targetTableName),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (parserWarning != null) {
                    Text(parserWarning, color = colors.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().clip(importNoticeShape()).background(colors.errorContainer).padding(12.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewMetricCard(
                        label = stringResource(R.string.import_courses),
                        value = preview.incomingCount.toString(),
                        bg = colors.primaryContainer,
                        fg = colors.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (comparesExisting) {
                        PreviewMetricCard(
                            label = stringResource(R.string.import_conflicts),
                            value = preview.conflictCount.toString(),
                            bg = if (preview.conflictCount > 0) colors.errorContainer else colors.secondaryContainer,
                            fg = if (preview.conflictCount > 0) colors.onErrorContainer else colors.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        PreviewMetricCard(
                            label = stringResource(R.string.import_appendable),
                            value = preview.cleanCount.toString(),
                            bg = colors.tertiaryContainer,
                            fg = colors.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                        .background(colors.surfaceContainer)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewInfoRow(stringResource(R.string.import_table_name), preview.parseResult.tableName)
                    PreviewInfoRow(stringResource(R.string.import_start_date), preview.parseResult.startDate)
                    if (comparesExisting) {
                        PreviewInfoRow(
                            stringResource(R.string.import_suggestion),
                            when {
                                preview.conflictCount == 0 -> stringResource(R.string.import_no_conflict)
                                else -> stringResource(R.string.import_conflict_count, preview.conflictCount)
                            }
                        )
                    }
                }
                if (preview.multiLocationWarnings.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                            .background(colors.secondaryContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.import_multi_location_warning),
                            style = SettingsLayout.cardTitleStyle,
                            color = colors.onSecondaryContainer
                        )
                        preview.multiLocationWarnings.take(5).forEach { warning ->
                            Text(
                                text = "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                        if (preview.multiLocationWarnings.size > 5) {
                            Text(
                                text = stringResource(
                                    R.string.more_unexpanded,
                                    preview.multiLocationWarnings.size - 5
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                    }
                }
                if (comparesExisting && preview.conflicts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                            .background(colors.surfaceContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.import_conflicts),
                            style = SettingsLayout.cardTitleStyle,
                            color = colors.onSurface
                        )
                        preview.conflicts.take(3).forEach { conflict ->
                            Text(
                                text = "• ${conflict.incoming.courseName} ↔ ${conflict.existing.courseName}（${DateUtils.localizedDay(conflict.incoming.day, LocalContext.current)} ${conflict.incoming.shortNodeString(LocalContext.current)}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        if (preview.conflicts.size > 3) {
                            Text(
                                text = stringResource(R.string.import_conflict_more, preview.conflicts.size - 3),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                // 防呆: 输入里有行没解析成功 → 明确告诉用户哪些行被跳过, 不静默丢
                val dropped = preview.parseResult.droppedLines
                if (dropped.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                            .background(colors.errorContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.import_dropped_title, dropped.size),
                            style = SettingsLayout.cardTitleStyle,
                            color = colors.onErrorContainer
                        )
                        Text(
                            text = stringResource(R.string.import_dropped_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onErrorContainer
                        )
                        dropped.take(3).forEach { line ->
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onErrorContainer
                            )
                        }
                        if (dropped.size > 3) {
                            Text(
                                text = stringResource(R.string.more_unexpanded, dropped.size - 3),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onErrorContainer
                            )
                        }
                    }
                }
                // sleepy-v1 (§7.3): 表级提示(非行级) — T行钳制/节点抬升/chk不符/n=不符/二次表头
                val warnings = preview.parseResult.warnings
                if (warnings.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
                            .background(colors.secondaryContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.import_warnings_title),
                            style = SettingsLayout.cardTitleStyle,
                            color = colors.onSecondaryContainer
                        )
                        warnings.take(4).forEach { line ->
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                        if (warnings.size > 4) {
                            Text(
                                text = stringResource(R.string.more_unexpanded, warnings.size - 4),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                    }
                }
                OverlapNoticeCard(overlapDays)
                onExportDiagnostics?.let { exportDiagnostics ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(
                            onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                            modifier = Modifier
                                .fillMaxWidth()
                                .dbgTag(
                                    "import_preview_diagnostics_toggle",
                                    text = stringResource(R.string.jw_diag_success_expand),
                                    role = "button",
                                ),
                        ) {
                            Text(
                                stringResource(
                                    if (diagnosticsExpanded) R.string.collapse
                                    else R.string.jw_diag_success_expand
                                )
                            )
                        }
                        if (diagnosticsExpanded) {
                            TextButton(
                                onClick = {
                                    exportOutcome.expect()
                                    exportDiagnostics()
                                },
                                enabled = !isApplying,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .dbgTag(
                                        "import_preview_diagnostics_export",
                                        text = stringResource(R.string.jw_diag_export_btn),
                                        role = "button",
                                    ),
                            ) {
                                Text(stringResource(R.string.jw_diag_export_btn))
                            }
                            exportOutcome.message?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.dbgTag("import_preview_diagnostics_status", text = it, clickable = false),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            // AlertDialog reserves its action area before measuring the scrollable details.
            // Keep import choices here so conflicts and warnings cannot scroll them out of view.
            val options: @Composable () -> Unit = {
                ImportOptionSwitch(
                    title = stringResource(R.string.import_backup_original),
                    subtitle = stringResource(R.string.import_backup_original_sub),
                    checked = backupOriginal,
                    enabled = !isApplying,
                    dbgTag = dbgTagPrefix?.let { "${it}_backup" },
                    onCheckedChange = { backupOriginal = it },
                )
                ImportOptionSwitch(
                    title = stringResource(R.string.import_append_conflicts_option),
                    subtitle = stringResource(R.string.import_append_conflicts_option_sub),
                    checked = appendConflicts,
                    // Nothing is left to conflict with once the timetable is replaced.
                    enabled = !isApplying && !replaceCurrent,
                    dbgTag = dbgTagPrefix?.let { "${it}_append" },
                    onCheckedChange = { appendConflicts = it },
                )
                if (allowReplace) ImportOptionSwitch(
                    title = stringResource(R.string.import_replace_current),
                    subtitle = stringResource(R.string.import_replace_current_sub),
                    checked = replaceCurrent,
                    enabled = !isApplying,
                    dbgTag = dbgTagPrefix?.let { "${it}_replace" },
                    onCheckedChange = { replaceCurrent = it },
                )
            }
            val buttons: @Composable () -> Unit = {
                DialogActionButtons(
                    confirmText = stringResource(R.string.ok),
                    onConfirm = apply,
                    confirmEnabled = !isApplying,
                    dismissText = stringResource(R.string.cancel),
                    onDismiss = onDismiss,
                    dismissEnabled = !isApplying,
                    dbgTagPrefix = dbgTagPrefix,
                    confirmDbgTag = dbgTagPrefix?.let { "${it}_apply" },
                )
            }
            if (nativeActions) {
                Column(Modifier.nativeGlassAlertActionGroupLayout().fillMaxWidth()) {
                    if (preview.targetTableId != 0L) {
                        Column(
                            Modifier.padding(
                                start = NativeGlassAlertActionMetrics.inset,
                                end = NativeGlassAlertActionMetrics.inset,
                                top = NativeGlassAlertActionMetrics.inset,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) { options() }
                    }
                    buttons()
                }
            } else Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (preview.targetTableId != 0L) options()
                buttons()
            }
        },
        dismissButton = {}
    )
}

@Composable
private fun ImportOptionSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    dbgTag: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = SettingsLayout.itemStyle, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = dbgTag?.let { Modifier.dbgTag(it, text = title, role = "switch") } ?: Modifier
        )
    }
}

@Composable
private fun PreviewMetricCard(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large)
            .background(bg)
            .padding(vertical = 12.dp, horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = SleepyTheme.Alpha.highContent))
        Text(text = value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = fg)
    }
}

@Composable
private fun PreviewInfoRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
    }
}

@Composable
private fun ImportConfirmDialog(
    startDate: String,
    tableName: String,
    timeJson: String,
    showTableName: Boolean,
    isApplying: Boolean,
    parseResult: ScheduleParser.ParseResult,
    onTableNameChange: (String) -> Unit,
    onStartDateChange: (String) -> Unit,
    onTimeJsonChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    // v1.0.56 T6: 第三 Tab「作息表」— 绑定现有作息表直接用; null=未绑定(用解析出的节次)
    periodTableOptions: List<com.lingion.sleepy.ui.component.PeriodTableOption> = emptyList(),
    selectedPeriodTableId: Long? = null,
    onSelectPeriodTable: (Long?) -> Unit = {},
    // id -> timeJson, 绑表时确认校验/落库以表 timeJson 为真源 (用户反馈 2026-09-20 误报修复)
    periodTableTimeJsonById: Map<Long, String> = emptyMap(),
    // 非空 = 覆盖这张课表, 说明和确认按钮换成覆盖的措辞
    replaceTargetName: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val context = LocalContext.current
    val fieldColors = SleepyTheme.fieldColors()
    val startDateRequiredMessage = stringResource(R.string.import_start_date_required)
    val startDateFormatMessage = stringResource(R.string.start_date_format)
    var rows by remember(timeJson) {
        mutableStateOf(TimeTableUtils.parseTimeSlotRows(timeJson))
    }
    // issue#28 P2: 自动模式状态必须真实持有并回传 — 旧代码没传 smartConfig/
    // onSmartConfigChange, 落到默认 no-op, "添加课间"点了没有任何反应。
    // issue#23 T5: 初值 = 共享推断从导入解析出的行播种(45 分钟主时长 + 混合时长组
    // 一并识别, 与 EditTableScreen/PeriodTableEditScreen 同规); 行不可推断
    // (缺时间/畸形/断号) → 最简默认兜底, TimeSlotEditor 保持手动模式 + 既有校验。
    var smartConfig by remember {
        mutableStateOf(
            resolveAutoPeriodConfig(rows.toList(), null)
                ?: SmartPeriodConfig(
                    totalPeriods = rows.size.coerceAtLeast(1),
                    startTime = rows.firstOrNull()?.start?.takeIf { it.isNotBlank() } ?: "08:00"
                )
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val overlapTimeJson = selectedPeriodTableId?.let { periodTableTimeJsonById[it] } ?: timeJson
    val overlapDays = remember(parseResult, overlapTimeJson) {
        ConflictLayoutEngine.daysWithHiddenLayers(parseResult.courses, overlapTimeJson)
    }
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(
                if (replaceTargetName != null) R.string.import_replace_current else R.string.ok
            ),
            destructive = replaceTargetName != null,
            confirmEnabled = !isApplying,
            onConfirm = {
                if (isApplying) return@DialogActionButtons
                if (startDate.isBlank()) {
                    errorMsg = startDateRequiredMessage
                    return@DialogActionButtons
                }
                val dateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")
                if (!dateRegex.matches(startDate) || runCatching { java.time.LocalDate.parse(startDate) }.isFailure) {
                    errorMsg = startDateFormatMessage
                    return@DialogActionButtons
                }
                // v1.0.56 T6 修正: 绑了作息表(id>0)时以表的 timeJson 为真源;
                // 旧代码无条件校验手动 rows, 解析源没回节次时间 → 误报「第 X 节时间不能为空」(用户反馈 2026-09-20)
                val effectiveRows = TimeTableUtils.effectiveRowsForConfirm(
                    manualRows = rows,
                    bindId = selectedPeriodTableId,
                    tables = periodTableTimeJsonById.map { it.key to it.value }
                )
                val timeError = importPeriodValidationError(context, parseResult.courses, effectiveRows)
                if (timeError != null) {
                    errorMsg = timeError
                    return@DialogActionButtons
                }
                errorMsg = null
                onTimeJsonChange(TimeTableUtils.buildTimeJsonFromRows(effectiveRows))
                onConfirm()
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = { if (!isApplying) onDismiss() },
            dbgTagPrefix = "import_confirm_dialog"
        )
    }
    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = { Text(stringResource(R.string.import_confirm_title), color = colors.onSurface) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.export_course_count, com.lingion.sleepy.ui.screen.mine.groupCoursesForList(parseResult.courses).size))
                if (parseResult.droppedLines.isNotEmpty()) {
                    ImportNoticeCard(
                        title = stringResource(R.string.import_dropped_title, parseResult.droppedLines.size),
                        lines = parseResult.droppedLines,
                        limit = 3,
                        container = colors.errorContainer,
                        content = colors.onErrorContainer,
                    )
                }
                OverlapNoticeCard(overlapDays)
                if (parseResult.warnings.isNotEmpty()) {
                    ImportNoticeCard(
                        title = stringResource(R.string.import_warnings_title),
                        lines = parseResult.warnings,
                        limit = 4,
                        container = colors.secondaryContainer,
                        content = colors.onSecondaryContainer,
                    )
                }
                Text(
                    text = replaceTargetName?.let { stringResource(R.string.import_replace_body, it) }
                        ?: stringResource(R.string.import_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                if (showTableName) {
                    TextField(
                        value = tableName,
                        onValueChange = onTableNameChange,
                        label = { Text(stringResource(R.string.import_table_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                            .dbgTag("import_name_field", role = "textbox"),
                        shape = SleepyTheme.fieldShape,
                        colors = fieldColors
                    )
                }
                DatePickerField(
                    value = startDate,
                    onValueChange = onStartDateChange,
                    label = stringResource(R.string.import_week_start),
                    modifier = Modifier.fillMaxWidth(),
                    dbgTag = "import_date_field",
                    // 只在日期错误时标红; 节次错误标到节次区(2026-09-20 反馈: 节次错也标日期框误导)
                    isError = errorMsg != null && (startDate.isBlank() ||
                        !Regex("""^\d{4}-\d{2}-\d{2}$""").matches(startDate))
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                // 只由弹窗正文滚动; 再套一层限高滚动会让节次区和正文抢手势
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeSlotEditor(
                        rows = rows,
                        onRowsChange = { newRows ->
                            rows = newRows
                            onTimeJsonChange(TimeTableUtils.buildTimeJsonFromRows(newRows))
                        },
                        smartConfig = smartConfig,
                        onSmartConfigChange = { smartConfig = it },
                        // v1.0.56 T6: 第三 Tab「作息表」
                        periodTableOptions = periodTableOptions,
                        selectedPeriodTableId = selectedPeriodTableId,
                        onSelectPeriodTable = onSelectPeriodTable,
                        dbgTagPrefix = "import_confirm_slot"
                    )
                }
                if (!nativeActions) {
                    Spacer(modifier = Modifier.height(12.dp))
                    actions()
                }
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {}
    )
}

/** 导入流程提示块的圆角, 与预览卡片一致。 */
@Composable
internal fun importNoticeShape() =
    if (LocalUiStyle.current == UiStyle.LiquidGlass) SleepyTheme.glassCardShape else SleepyTheme.shapes.large

/** 写入后才会超过默认显示层数的星期; 当前课表原本就超过的不重复提示。 */
internal fun newlyOverlappedDays(
    preview: ImportPreview,
    appendConflicts: Boolean,
    comparesExisting: Boolean,
): List<Int> {
    val incoming = preview.parseResult.courses
    val timeJson = preview.effectiveTimeJson
    if (!comparesExisting) return ConflictLayoutEngine.daysWithHiddenLayers(incoming, timeJson)
    val existing = preview.existingCourses
    val added = CourseImportPolicy.selectIncoming(incoming, existing, appendConflicts, timeJson)
    return ConflictLayoutEngine.daysWithHiddenLayers(existing + added, timeJson) -
        ConflictLayoutEngine.daysWithHiddenLayers(existing, timeJson).toSet()
}

@Composable
private fun OverlapNoticeCard(days: List<Int>) {
    if (days.isEmpty()) return
    val context = LocalContext.current
    val separator = stringResource(R.string.course_detail_name_separator)
    ImportNoticeCard(
        title = stringResource(R.string.import_overlap_title),
        lines = listOf(
            stringResource(
                R.string.import_overlap_body,
                days.joinToString(separator) { DateUtils.localizedDay(it, context) },
            )
        ),
        limit = 1,
        container = MaterialTheme.colorScheme.secondaryContainer,
        content = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

/** 确认弹窗里的提示块: 最多列 [limit] 行, 其余只报条数。 */
@Composable
private fun ImportNoticeCard(
    title: String,
    lines: List<String>,
    limit: Int,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(importNoticeShape()).background(container).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = SettingsLayout.cardTitleStyle, color = content)
        lines.take(limit).forEach {
            Text("• $it", style = MaterialTheme.typography.bodySmall, color = content)
        }
        if (lines.size > limit) {
            Text(
                stringResource(R.string.more_unexpanded, lines.size - limit),
                style = MaterialTheme.typography.labelSmall,
                color = content
            )
        }
    }
}

private suspend fun buildImportPreview(
    text: String,
    tableId: Long,
    context: android.content.Context,
    onError: (String) -> Unit
): ImportPreview? {
    if (text.isBlank()) {
        onError(context.getString(R.string.import_content_empty))
        return null
    }
    // WakeUP 分享口令 → 拾光 wake_up.js v6.1.70 等价在线协议链(两段官方 POST)。
    // looksLikeShareCode 窄窗判别 — JSON/ICS/HTML/纯文本等离线形态不可能命中, 不与既有解析通路抢入口;
    // 口令、签名与 token 不落日志。
    val payload = if (WakeUpShareClient.looksLikeShareCode(text)) {
        runCatching { WakeUpShareClient.fetchScheduleJson(text) }
            .getOrElse {
                onError(context.getString(R.string.import_failed, it.message))
                return null
            }
    } else {
        text
    }
    // 新建入口使用 0L；加课入口始终携带用户进入页面时的目标 ID。
    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        ScheduleParser.parse(payload, tableId)
    }
    return result.fold(
        onSuccess = { parseResult ->
            buildImportPreview(parseResult, tableId, context)
        },
        onFailure = { e ->
            onError(context.getString(R.string.import_failed, e.message))
            null
        }
    )
}

internal suspend fun buildImportPreview(
    parseResult: ScheduleParser.ParseResult,
    tableId: Long,
    context: android.content.Context
): ImportPreview {
    val repo = SleepyApp.get().repository
    val existingTable = if (tableId == 0L) null else repo.getTable(tableId)
    if (tableId != 0L && existingTable == null) error(context.getString(R.string.manage_no_table))
    val bound = existingTable?.let { repo.effectivePeriodTable(tableId) }
    val effective = existingTable?.hydratedWith(bound)
    val effectiveTimeJson = com.lingion.sleepy.util.CourseImportPolicy.timeJsonForAppend(
        effective?.timeJson ?: "", parseResult.timeJson,
        maxOf(parseResult.nodesPerDay, parseResult.courses.maxOfOrNull { it.startNode + it.step - 1 } ?: 0),
        bound = bound != null,
    )
    val existingCourses = if (tableId == 0L) emptyList() else repo.getCourses(tableId)
    // issue#22: 同 groupId 多地点提示文案 — 按 (groupId) 聚合,
    // 有 ≥2 个非空不同地点时给一句提示,导入后会作为独立节次展示
    val multiLocWarnings = mutableListOf<String>()
    parseResult.courses.groupBy { it.groupId }.forEach { (gid, cs) ->
        if (gid.isBlank()) return@forEach
        val distinctRooms = cs.map { it.room.trim() }.distinct().filter { it.isNotEmpty() }
        if (distinctRooms.size >= 2) {
            multiLocWarnings += context.getString(
                R.string.import_multi_location_warning_detail,
                cs.first().courseName,
                distinctRooms.size
            )
        }
    }
    return createImportPreview(
        targetTableId = tableId,
        targetTableName = existingTable?.name ?: context.getString(R.string.manage_current_table),
        parseResult = parseResult,
        existingCourses = existingCourses,
        multiLocationWarnings = multiLocWarnings,
        effectiveTimeJson = effectiveTimeJson,
    )
}

internal fun createImportPreview(
    parseResult: ScheduleParser.ParseResult,
    targetTableId: Long,
    targetTableName: String,
    existingCourses: List<CourseEntity>,
    multiLocationWarnings: List<String> = emptyList(),
    effectiveTimeJson: String = "",
): ImportPreview = ImportPreview(
    targetTableId = targetTableId,
    targetTableName = targetTableName,
    parseResult = parseResult,
    existingCourses = existingCourses,
    conflicts = parseResult.courses.mapNotNull { incoming ->
        existingCourses.firstOrNull { existing -> com.lingion.sleepy.util.CourseImportPolicy.conflicts(incoming, existing, effectiveTimeJson) }
            ?.let { CourseConflict(incoming, it) }
    },
    multiLocationWarnings = multiLocationWarnings,
    effectiveTimeJson = effectiveTimeJson,
)

/**
 * The timetable shown on the home page; null when there is nothing to append to.
 * The saved selection only covers a cold start: it goes stale when an import makes another timetable the default.
 */
internal suspend fun externalAppendTarget(context: Context, shownTableId: Long? = null): TimeTableEntity? {
    val repo = SleepyApp.get().repository
    return shownTableId?.let { repo.getTable(it) }
        ?: com.lingion.sleepy.util.AppPrefs.getCurrentTableId(context)?.let { repo.getTable(it) }
        ?: repo.getDefaultTable()
}

@Composable
internal fun ExternalImportTargetDialog(
    tableName: String,
    onNewTable: () -> Unit,
    onAppend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(R.string.create_table_title),
            onConfirm = onNewTable,
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
            thirdText = stringResource(R.string.import_external_append),
            onThird = onAppend,
            thirdDestructive = false,
            dbgTagPrefix = "import_external",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_external_title)) },
        text = {
            Column {
                Text(stringResource(R.string.import_external_body, tableName))
                if (!nativeActions) {
                    Spacer(Modifier.height(20.dp))
                    actions()
                }
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}

internal suspend fun applyCourseImport(
    preview: ImportPreview,
    decision: ImportDecision,
    context: Context,
    onImported: () -> Unit,
    onError: (String) -> Unit,
) {
    val repo = SleepyApp.get().repository
    val target = repo.getTable(preview.targetTableId)
    if (target == null) {
        onError(context.getString(R.string.manage_no_table))
        return
    }
    val bound = repo.effectivePeriodTable(preview.targetTableId)
    val effective = target.hydratedWith(bound)
    val timeJson = com.lingion.sleepy.util.CourseImportPolicy.timeJsonForAppend(
        effective.timeJson, preview.parseResult.timeJson,
        maxOf(preview.parseResult.nodesPerDay, preview.parseResult.courses.maxOfOrNull { it.startNode + it.step - 1 } ?: 0),
        bound != null,
    )
    val accepted = com.lingion.sleepy.util.CourseImportPolicy.selectIncoming(
        preview.parseResult.courses, repo.getCourses(preview.targetTableId), decision.appendConflicts, timeJson
    )
    val missingNode = TimeTableUtils.firstMissingCourseNode(accepted, TimeTableUtils.parseTimeSlotRows(timeJson))
    if (missingNode != null) {
        onError(context.getString(R.string.slot_time_required, missingNode))
        return
    }
    val added = repo.appendImportedCourses(
        tableId = preview.targetTableId,
        incoming = preview.parseResult.courses,
        incomingTimeJson = preview.parseResult.timeJson,
        incomingNodes = preview.parseResult.nodesPerDay,
        backupOriginal = decision.backupOriginal,
        appendConflicts = decision.appendConflicts,
        authoritativeGroups = preview.parseResult.groupIdsAuthoritative,
        backupName = context.getString(R.string.import_backup_name, target.name),
    )
    if (added == 0) onError(context.getString(R.string.import_all_conflict)) else onImported()
}

/**
 * v1.0.56 T9: 纯作息导入 — 只建一张作息表, 不建空课表。
 * 名字已由确认框查重; 落库前再走 suggestUniqueName 兜底(同屏并发导入等边缘)。
 */
private suspend fun applyPurePeriodImport(
    name: String,
    parsed: ScheduleParser.ParsedPeriodTable,
    onImported: () -> Unit,
    onError: (String) -> Unit
) {
    val repo = SleepyApp.get().repository
    com.lingion.sleepy.data.undo.UndoManager.beginBatch()
    try {
        val courseNames = repo.getAllTables().map { it.name }
        val periodNames = repo.getAllPeriodTables().map { it.name }
        val unique = TimeTableUtils.suggestUniqueName(name, courseNames, periodNames)
        repo.insertPeriodTable(
            PeriodTableEntity(
                name = unique,
                nodesPerDay = parsed.nodesPerDay.coerceAtLeast(1),
                timeJson = parsed.timeJson
            )
        )
        onImported()
    } catch (e: Exception) {
        onError(e.message ?: "import failed")
    } finally {
        com.lingion.sleepy.data.undo.UndoManager.endBatch()
    }
}

/** The timetable described by the confirm dialog, with its private bell schedule unless one is bound. */
private fun confirmedImportTable(
    preview: ImportPreview,
    confirmedStartDateRaw: String,
    confirmedTableName: String,
    confirmedTimeJson: String,
    context: Context,
    bindPeriodTableId: Long?,
    confirmedSmartConfigJson: String = "",
    confirmedComboScheduleJson: String = "",
    fromConfirmedJwImport: Boolean = false,
): Pair<TimeTableEntity, PeriodTableEntity?> {
    val nodes = TimeTableUtils.parseTimeSlotRows(confirmedTimeJson).maxOfOrNull { it.node }
        ?: preview.parseResult.nodesPerDay.coerceAtLeast(1)
    val tableName = confirmedTableName.trim().ifBlank { context.getString(R.string.default_table_name) }
    val importedPeriod = com.lingion.sleepy.util.importedPeriodTableDraft(
        bindingId = bindPeriodTableId,
        name = preview.parseResult.periodTable?.name?.takeIf { it.isNotBlank() } ?: tableName,
        confirmedTimeJson = confirmedTimeJson,
        comboScheduleJson = confirmedComboScheduleJson,
    )?.copy(nodesPerDay = nodes, smartConfigJson = confirmedSmartConfigJson)
    return TimeTableEntity(
        name = tableName,
        startDate = DateUtils.normalizeStartDate(confirmedStartDateRaw),
        maxWeek = maxOf(preview.parseResult.maxWeek, preview.parseResult.courses.maxOfOrNull { it.endWeek } ?: 20),
        nodesPerDay = nodes,
        timeJson = confirmedTimeJson,
        smartConfigJson = confirmedSmartConfigJson,
        importSourceJson = preview.parseResult.importSourceJson,
        jwSchoolSourceJson = preview.parseResult.jwSchoolSourceJson,
        jwSchoolSourceVerified = fromConfirmedJwImport && preview.parseResult.jwSchoolSourceJson.isNotBlank(),
        periodTableId = bindPeriodTableId,
    ) to importedPeriod
}

/** Replace the timetable the preview points at; the user has confirmed name, start date and bell schedule. */
internal suspend fun applyTableReplace(
    preview: ImportPreview,
    confirmedStartDateRaw: String,
    confirmedTableName: String,
    confirmedTimeJson: String,
    backupOriginal: Boolean,
    context: Context,
    onImported: () -> Unit,
    onError: (String) -> Unit,
    bindPeriodTableId: Long? = null,
) {
    val repo = SleepyApp.get().repository
    val target = repo.getTable(preview.targetTableId)
    if (target == null) {
        onError(context.getString(R.string.manage_no_table))
        return
    }
    val (table, period) = confirmedImportTable(
        preview, confirmedStartDateRaw, confirmedTableName, confirmedTimeJson, context, bindPeriodTableId
    )
    repo.replaceTableWithImport(
        tableId = target.id,
        imported = table.copy(maxWeek = replacedMaxWeek(preview.parseResult, target.maxWeek)),
        courses = preview.parseResult.courses,
        periodTable = period,
        bindPeriodTableId = bindPeriodTableId,
        keepGroups = preview.parseResult.groupIdsAuthoritative,
        backupName = if (backupOriginal) context.getString(R.string.import_backup_name, target.name) else null,
    )
    onImported()
}

/** New-table imports cannot modify an existing timetable. */
internal suspend fun applyNewTableImport(
    preview: ImportPreview,
    confirmedStartDateRaw: String,
    confirmedTableName: String,
    confirmedTimeJson: String,
    context: Context,
    onImported: () -> Unit,
    bindPeriodTableId: Long? = null,
    confirmedSmartConfigJson: String = "",
    confirmedComboScheduleJson: String = "",
    fromConfirmedJwImport: Boolean = false,
) {
    val repo = SleepyApp.get().repository
    val (table, importedPeriod) = confirmedImportTable(
        preview, confirmedStartDateRaw, confirmedTableName, confirmedTimeJson, context, bindPeriodTableId,
        confirmedSmartConfigJson, confirmedComboScheduleJson, fromConfirmedJwImport
    )
    repo.importNewTable(
        table = table,
        courses = preview.parseResult.courses,
        periodTable = importedPeriod,
        bindPeriodTableId = bindPeriodTableId,
        keepGroups = preview.parseResult.groupIdsAuthoritative,
    )
    onImported()
}
