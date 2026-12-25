package com.lingion.sleepy.ui.screen.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.jw.JwImportReport
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.JwShsmuCaptureCalendar
import com.lingion.sleepy.ui.component.DatePickerField
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.QqJoin

@Composable
internal fun JwImportSession.ImportDialogs() {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    diagnosticCapture?.let { capture ->
        JwDiagnosticResultDialog(
            capture = capture,
            exporting = dumpProgress != null,
            status = statusMsg,
            onExport = { exportDiagnosticDump(capture.school) },
            onClose = { diagnosticCapture = null },
        )
    }
    shsmuStartReply?.let { StartDateDialog(it) }

    exitDraftState.takeIf { it.confirmationVisible }?.let {
        ExitDraftConfirmationDialog(
            onContinue = { handleExitChoice(ExitDraftChoice.Continue) },
            onKeepDraft = { handleExitChoice(ExitDraftChoice.KeepDraft) },
            onDeleteDraft = { handleExitChoice(ExitDraftChoice.DeleteDraft) },
        )
    }

    catalogNotice?.let { CatalogNotice(it) }
    reportDialogSchool?.let { ReportDialog(it, nativeActions) }
    errorMsg?.let { ErrorDialog(it, nativeActions) }
}

@Composable
private fun JwImportSession.StartDateDialog(reply: (String?) -> Unit) {
    var firstWeekDate by remember(reply) { mutableStateOf("") }
    var calendarError by remember(reply) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { reply(null) },
        title = { Text(activity.getString(R.string.import_week_start)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(activity.getString(R.string.jw_dated_calendar_required))
                DatePickerField(
                    value = firstWeekDate,
                    onValueChange = { firstWeekDate = it; calendarError = false },
                    label = activity.getString(R.string.import_week_start),
                    modifier = Modifier.fillMaxWidth(),
                    dbgTag = "jw_shsmu_first_week_date",
                    isError = calendarError,
                )
            }
        },
        confirmButton = {
            DialogActionButtons(
                confirmText = activity.getString(R.string.ok),
                onConfirm = {
                    if (JwShsmuCaptureCalendar.date(firstWeekDate) == null) calendarError = true
                    else reply(firstWeekDate)
                },
                dismissText = activity.getString(R.string.cancel),
                onDismiss = { reply(null) },
            )
        },
    )
}

@Composable
private fun JwImportSession.CatalogNotice(school: JwSchoolInfo) {
    val mayTry = school.isUnverified && school.canImport
    AlertDialog(
        onDismissRequest = { catalogNotice = null },
        title = { Text(school.name) },
        text = { Text(activity.getString(if (mayTry) R.string.jw_catalog_unverified_message else R.string.jw_catalog_pending_message)) },
        confirmButton = {
            DialogActionButtons(
                confirmText = activity.getString(if (mayTry) R.string.jw_catalog_try else R.string.jw_pending_close),
                onConfirm = {
                    catalogNotice = null
                    if (mayTry && catalogNoticeForDiagnostics) {
                        diagnosticSchool = school
                        stage = JwImportStage.WebViewLogin
                    } else if (mayTry) {
                        if (selectedSchool?.name != school.name) {
                            selectedSgAdapterId = ""
                            importSourceJson = ""
                        }
                        selectedSchool = school
                        exitDraftState = exitDraftState.copy(activeImport = incomingDraftId != null)
                        stage = JwImportStage.WebViewLogin
                    }
                },
                dismissText = if (mayTry) activity.getString(R.string.jw_pending_close) else null,
                onDismiss = { catalogNotice = null },
            )
        },
    )
}

// 2026-10-18 离线回路: 未验证学校导入成功 = 对该校协议适配的一次真人验证。
// app 不上传任何数据 — 把成功事实压成可粘贴文本, 用户复制后进 QQ 群粘贴,
// 维护者据此把该条目翻 verified; 下个版本该校不再出现确认/报告弹窗。
@Composable
private fun JwImportSession.ReportDialog(school: JwSchoolInfo, nativeActions: Boolean) {
    var diagnosticsExpanded by remember(school.stableKey) { mutableStateOf(false) }
    val outcome = rememberDialogOutcome(statusMsg, school.stableKey)
    val qqGroup = activity.getString(R.string.about_qq_group_number)
    val reportText = JwImportReport.build(
        school = school,
        courseCount = parsedCourses.size,
        versionName = com.lingion.sleepy.BuildConfig.VERSION_NAME,
        versionCode = com.lingion.sleepy.BuildConfig.VERSION_CODE,
    )
    // 完成/点外 = 同一收口: 清弹窗 → completeImport → importFinished → activity.finish()
    val closeReportDialog: () -> Unit = {
        reportDialogSchool = null
        completeImport()
    }
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = activity.getString(R.string.jw_import_report_done),
            onConfirm = closeReportDialog,
            thirdText = activity.getString(R.string.jw_import_report_join_qq),
            onThird = {
                outcome.expect()
                launchQqGroupJoin(qqGroup)
            },
            dismissText = activity.getString(R.string.jw_import_report_copy),
            onDismiss = { copyTextToClipboard(reportText, "jw_import_report") },
            dbgTagPrefix = "jw_report",
        )
    }
    AlertDialog(
        onDismissRequest = closeReportDialog,
        title = { Text(activity.getString(R.string.jw_import_report_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                Text(
                    text = activity.getString(R.string.jw_import_report_hint, qqGroup),
                    style = MaterialTheme.typography.bodyMedium,
                )
                outcome.message?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.dbgTag("jw_report_status", text = it, clickable = false),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .dbgTag(
                            "jw_report_diagnostics_toggle",
                            text = activity.getString(R.string.jw_diag_success_expand),
                            role = "button",
                        ),
                ) {
                    Text(
                        text = activity.getString(
                            if (diagnosticsExpanded) R.string.collapse
                            else R.string.jw_diag_success_expand
                        ),
                    )
                }
                if (diagnosticsExpanded) {
                    TextButton(
                        onClick = {
                            outcome.expect()
                            exportDiagnosticDump(school)
                        },
                        enabled = dumpProgress == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .dbgTag(
                                "jw_report_diagnostics_export",
                                text = activity.getString(R.string.jw_diag_export_btn),
                                role = "button",
                            ),
                    ) {
                        Text(activity.getString(R.string.jw_diag_export_btn))
                    }
                    dumpProgress?.let { progress ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = activity.getString(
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
                Spacer(modifier = Modifier.height(12.dp))
                // 报告正文: 等宽感用 surfaceVariant 底色块(全app纯色块禁描线 2026-08-25)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 提示行占高时缩小正文框，经典样式的底部按钮不被挤出弹窗。
                        .weight(1f, fill = false)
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
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (!nativeActions) {
                    Spacer(modifier = Modifier.height(16.dp))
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
@Composable
private fun JwImportSession.ErrorDialog(msg: String, nativeActions: Boolean) {
    val dumpSchool = diagnosticSchool ?: parsedSchool ?: selectedSchool
    val outcome = rememberDialogOutcome(statusMsg, msg)
    val actions: @Composable () -> Unit = {
        // 导出(第三位 secondary) / 确定(confirm 位 primary)
        // #27: 确定只关弹窗, 不退出页面 — 用户改完环境可当场重试
        DialogActionButtons(
            confirmText = activity.getString(R.string.jw_err_dismiss),
            onConfirm = { errorMsg = null },
            thirdText = activity.getString(R.string.jw_diag_export_btn),
            onThird = {
                outcome.expect()
                exportDiagnosticDump(dumpSchool)
            },
            dbgTagPrefix = "jw_err",
        )
    }
    AlertDialog(
        onDismissRequest = { errorMsg = null },
        title = { Text(activity.getString(R.string.jw_error_dialog_title)) },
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
                // 点击导出后在同一个错误弹窗内向下展开进度区 — 用户不离开
                // 当前问题上下文即可看到步骤、阶段文案和百分比。
                dumpProgress?.let { progress ->
                    val colors = MaterialTheme.colorScheme
                    Spacer(Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = colors.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = activity.getString(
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
                                text = activity.getString(
                                    R.string.jw_diag_progress_percent,
                                    progress.percent
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                outcome.message?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.dbgTag("jw_err_status", text = it, clickable = false),
                    )
                }
                if (!nativeActions) {
                    Spacer(Modifier.height(16.dp))
                    actions()
                }
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {}
    )
}

/** 只写剪贴板, 不拉起任何应用 — 与 [launchQqGroupJoin] 的剪贴板边界互斥(见回路契约测试)。 */
private fun JwImportSession.copyTextToClipboard(text: String, label: String) {
    val cm = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}

/**
 * QQ 拉起降级链复用 AboutScreen.joinQqGroup 时序(群资料卡 → 备选形态 → TIM → QQ → 浏览器),
 * 但**不**像 AboutScreen 那样先复制群号 — 此刻剪贴板装着待粘贴的报告, 覆盖 = 回路断裂。
 */
private fun JwImportSession.launchQqGroupJoin(group: String) {
    val pm = activity.packageManager
    val hasTim = runCatching { pm.getPackageInfo("com.tencent.tim", 0) }.isSuccess
    val hasQq = runCatching { pm.getPackageInfo("com.tencent.mobileqq", 0) }.isSuccess
    var launched = runCatching {
        activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.groupCardUri(group))))
    }.isSuccess
    if (!launched) launched = runCatching {
        activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.groupCardUriAlt(group))))
    }.isSuccess
    if (!launched && hasTim) launched = runCatching {
        pm.getLaunchIntentForPackage("com.tencent.tim")?.let { activity.startActivity(it) } ?: error("no TIM")
    }.isSuccess
    if (!launched && hasQq) launched = runCatching {
        pm.getLaunchIntentForPackage("com.tencent.mobileqq")?.let { activity.startActivity(it) } ?: error("no QQ")
    }.isSuccess
    if (!launched) launched = runCatching {
        activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QqJoin.webFallbackUri(group))))
    }.isSuccess
    if (!launched) {
        statusMsg = activity.getString(R.string.jw_import_report_qq_manual, group)
    }
}
