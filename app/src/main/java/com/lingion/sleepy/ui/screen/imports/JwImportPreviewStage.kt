package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.ui.component.DialogActionButtons
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.diff.diffImportedCourses
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch

@Composable
internal fun JwImportSession.PreviewStage() {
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
                context = activity
            )
            importPreview = builtPreview
            if (updateMode) {
                updateDiff = diffImportedCourses(
                    builtPreview.existingCourses,
                    builtPreview.parseResult.courses
                )
            }
        } catch (e: Exception) {
            errorMsg = activity.getString(R.string.jw_parse_failed, e.message ?: "")
        }
    }
    BackHandler { requestExit() }
    val preview = importPreview ?: return
    when {
        updateMode -> UpdateDialog(preview)
        !courseSelectionDone -> CourseSelectionSheet(
            parseResult = preview.parseResult,
            onDismiss = ::requestExit,
            onConfirm = { selectedKeys -> selectCourses(preview, selectedKeys) },
        )
        else -> ImportPreviewDialog(
            preview = preview,
            parserWarning = if (parsedSchool?.type == JwProtocol.TYPE_THU && thuSkippedCount > 0)
                activity.getString(R.string.jw_thu_skipped_courses, thuSkippedCount) else null,
            onDismiss = ::requestExit,
            isApplying = isApplying,
            onExportDiagnostics = { exportDiagnosticDump(parsedSchool ?: selectedSchool) },
            diagnosticStatus = statusMsg,
            dbgTagPrefix = "jw_preview",
            onApply = { decision -> applyPreview { applySharedImport(preview, decision) } },
        )
    }
}

@Composable
private fun JwImportSession.UpdateDialog(preview: ImportPreview) {
    val diff = updateDiff ?: return
    val hasChanges = diff.added.isNotEmpty() || diff.changed.isNotEmpty() || diff.removed.isNotEmpty()
    AlertDialog(
        onDismissRequest = ::requestExit,
        title = { Text(stringResource(R.string.update_from_jw_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.update_from_jw_summary, diff.added.size, diff.changed.size, diff.removed.size))
                if (!hasChanges) Text(stringResource(R.string.update_from_jw_no_changes))
            }
        },
        confirmButton = {
            DialogActionButtons(
                confirmText = stringResource(
                    if (isApplying) R.string.import_applying else R.string.update_from_jw_confirm
                ),
                confirmEnabled = !isApplying && hasChanges,
                dismissEnabled = !isApplying,
                onConfirm = { applyPreview { applyTableUpdate(preview) } },
                dismissText = stringResource(R.string.cancel),
                onDismiss = ::requestExit,
            )
        },
    )
}

private fun JwImportSession.selectCourses(preview: ImportPreview, selectedKeys: Set<String>) {
    if (courseSelectionApplying) return
    courseSelectionApplying = true
    scope.launch {
        try {
            val filtered = preview.parseResult.courses
                .filter { importCourseGroupKey(it) in selectedKeys }
            if (filtered.isEmpty()) {
                errorMsg = activity.getString(R.string.import_selection_empty)
            } else {
                importPreview = buildImportPreview(
                    parseResult = preview.parseResult.copy(courses = filtered),
                    tableId = targetTableId,
                    context = activity,
                )
                courseSelectionDone = true
            }
        } catch (e: Exception) {
            errorMsg = activity.getString(R.string.jw_parse_failed, e.message ?: "")
        } finally {
            courseSelectionApplying = false
        }
    }
}

private fun JwImportSession.applyPreview(apply: suspend () -> Unit) {
    if (isApplying) return
    isApplying = true
    scope.launch {
        try {
            apply()
        } catch (e: Exception) {
            errorMsg = activity.getString(R.string.jw_parse_failed, e.message ?: "")
        } finally {
            isApplying = false
        }
    }
}

private suspend fun JwImportSession.applySharedImport(preview: ImportPreview, decision: ImportDecision) {
    var imported = false
    applyCourseImport(
        preview = preview,
        decision = decision,
        context = activity,
        onImported = { imported = true },
        onError = { errorMsg = it },
    )
    // A rejected append must keep the preview and its recoverable draft.
    if (imported) finishOrReport(selectedSchool ?: parsedSchool)
}

private suspend fun JwImportSession.applyTableUpdate(preview: ImportPreview) {
    val diff = updateDiff ?: return
    SleepyApp.get().repository.updateImportedCourses(
        targetTableId, diff.merged, preview.parseResult.timeJson
    )
    finishOrReport(selectedSchool ?: parsedSchool)
}
