package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.ui.component.liquidglass.GlassTextField
import com.lingion.sleepy.ui.component.DialogActionButtons
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.JwShsmuCaptureCalendar
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.ui.component.DatePickerField
import com.lingion.sleepy.ui.component.PeriodTableOption as TimeSlotEditorPeriodTableOption
import com.lingion.sleepy.ui.component.TimeSlotEditor
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.EffectivePeriodResolver
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.usableComboScheduleJson
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Composable
internal fun JwImportSession.ConfigureStage(
    school: JwSchoolInfo,
    allPeriodTables: List<PeriodTableEntity>,
) {
    val colors = MaterialTheme.colorScheme
    val fieldColors = SleepyTheme.fieldColors()
    var confirmError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { requestExit() },
        title = {
            Column {
                Text(activity.getString(R.string.jw_config_title), color = colors.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = activity.getString(R.string.export_course_count, parsedCourses.distinctBy { it.name }.size),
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
                        activity.getString(R.string.jw_thu_skipped_courses, thuSkippedCount),
                        color = colors.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().clip(importNoticeShape()).background(colors.errorContainer).padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                DatePickerField(
                    value = configStartDate,
                    onValueChange = { configStartDate = it; checkpointDraft() },
                    label = activity.getString(R.string.import_week_start),
                    modifier = Modifier.fillMaxWidth(),
                    dbgTag = "jw_date_field",
                    // 只在日期错误时标红; 节次错误标到节次区(2026-09-20 反馈: 节次错也标日期框误导)
                    isError = confirmError != null && (configStartDate.isBlank() ||
                        !Regex("""^\d{4}-\d{2}-\d{2}$""").matches(configStartDate))
                )
                if (parsedDatedCourseOrigin.isNotEmpty()) {
                    Text(activity.getString(R.string.jw_dated_calendar_rebase_hint), style = MaterialTheme.typography.bodySmall)
                }
                GlassTextField(
                    value = configTermWeekText,
                    onValueChange = {
                        configTermWeekText = it
                        configTermWeekCount = it.toIntOrNull() ?: 0
                        checkpointDraft()
                    },
                    label = { Text(activity.getString(R.string.edit_table_max_week)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().dbgTag("jw_weeks_field", role = "textbox"),
                    shape = SleepyTheme.fieldShape,
                    colors = fieldColors
                )
                // 用户可改的导入课表名 — 教务直连此前无任何命名入口,
                // 硬编码成 "教务导入 - {学校名}" 后用户改名要进课表管理.
                // 此次把命名入口放到导入前, 落库前最后一次修改机会.
                GlassTextField(
                    value = configTableName,
                    onValueChange = { configTableName = it; checkpointDraft() },
                    label = { Text(activity.getString(R.string.import_table_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .dbgTag("jw_name_field", text = activity.getString(R.string.import_table_name), role = "textbox"),
                    shape = SleepyTheme.fieldShape,
                    colors = fieldColors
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
                                configTableName.ifBlank { activity.getString(R.string.jw_import_title, school.name) },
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
                JwConfirmDiagnostics(
                    exporting = dumpProgress != null,
                    enabled = !isApplying,
                    status = statusMsg,
                    onExport = { exportDiagnosticDump(school) },
                )
            }
        },
        confirmButton = {
            DialogActionButtons(
                confirmText = activity.getString(R.string.ok),
                // 导入成功会关闭本页，排查包导出完成前不能提交。
                confirmEnabled = !isApplying && dumpProgress == null,
                onConfirm = {
                    if (!isApplying && dumpProgress == null) {
                        confirmConfiguration(school, allPeriodTables) { confirmError = it }
                    }
                },
                dismissText = activity.getString(R.string.cancel),
                onDismiss = { requestExit() },
                dismissEnabled = !isApplying,
                confirmDbgTag = "jw_config_confirm",
                dismissDbgTag = "jw_config_cancel",
            )
        },
    )
}

private fun JwImportSession.confirmConfiguration(
    school: JwSchoolInfo,
    allPeriodTables: List<PeriodTableEntity>,
    setError: (String?) -> Unit,
) {
    val minimumWeeks = parsedCourses.maxOf { it.endWeek }
    val confirmedWeeks = configTermWeekText.toIntOrNull()
    if (confirmedWeeks == null || confirmedWeeks !in minimumWeeks..366) {
        setError(activity.getString(R.string.jw_invalid_semester_weeks, minimumWeeks))
        return
    }
    if (runCatching { java.time.LocalDate.parse(configStartDate) }.isFailure) {
        setError(activity.getString(R.string.start_date_format))
        return
    }
    val confirmedCourses = try {
        if (parsedDatedCourseOrigin.isEmpty()) parsedCourses else
            JwShsmuCaptureCalendar.rebase(parsedCourses, parsedDatedCourseOrigin, configStartDate)
    } catch (e: IllegalArgumentException) {
        setError(e.message)
        return
    } catch (e: IllegalStateException) {
        setError(e.message)
        return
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
        setError(activity.getString(R.string.slot_time_required, missingNode))
        return
    }
    val emptyRows = effectiveRows.filter { it.start.isBlank() || it.end.isBlank() }
    if (emptyRows.isNotEmpty()) {
        setError(activity.getString(R.string.slot_time_required, emptyRows.first().node))
        return
    }
    val invalidRows = effectiveRows.filter {
        !Regex("""^\d{2}:\d{2}$""").matches(it.start) || !Regex("""^\d{2}:\d{2}$""").matches(it.end) || it.start >= it.end
    }
    if (invalidRows.isNotEmpty()) {
        setError(activity.getString(R.string.slot_time_invalid, invalidRows.first().node))
        return
    }
    if (configBindPeriodTableId != null && configBindPeriodTableId!! > 0L && configComboScheduleJson.isNotBlank()) {
        setError(activity.getString(R.string.jw_combo_schedule_bind_conflict))
        return
    }
    val confirmedBaseJson = TimeTableUtils.buildTimeJsonFromRows(effectiveRows)
    if (configComboScheduleJson.isNotBlank()) {
        try {
            EffectivePeriodResolver.validate(confirmedBaseJson, configComboScheduleJson)
        } catch (e: IllegalArgumentException) {
            setError(activity.getString(
                R.string.jw_combo_schedule_invalid,
                e.message ?: activity.getString(R.string.jw_retry_import),
            ))
            return
        }
    }
    setError(null)
    configTimeJson = confirmedBaseJson
    // 落库
    statusMsg = activity.getString(R.string.import_parsing)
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
                jwSchoolSourceJson = JwImportDraftCodec.toSchoolSourceJson(school),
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
                preview = buildImportPreview(result, 0L, activity),
                confirmedStartDateRaw = configStartDate,
                confirmedTableName = configTableName,
                confirmedTimeJson = configTimeJson,
                confirmedSmartConfigJson = Json.encodeToString(configSmartConfig),
                context = activity,
                onImported = { imported = true },
                bindPeriodTableId = configBindPeriodTableId?.takeIf { it > 0 },
                fromConfirmedJwImport = true,
                confirmedComboScheduleJson = configComboScheduleJson,
            )
            if (imported && configComboScheduleJson.isNotBlank() &&
                usableComboScheduleJson(configTimeJson, configComboScheduleJson).isBlank()
            ) {
                // 这里随后会关闭本页，页面提示条来不及显示，只能用系统提示。
                android.widget.Toast.makeText(
                    activity,
                    activity.getString(R.string.jw_combo_schedule_skipped),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
            if (imported) finishOrReport(school)
        } catch (e: Exception) {
            Log.e("JwImport", "import failed", e)
            errorMsg = activity.getString(R.string.jw_parse_failed, e.message ?: "")
            statusMsg = null
        } finally {
            isApplying = false
        }
    }
}
