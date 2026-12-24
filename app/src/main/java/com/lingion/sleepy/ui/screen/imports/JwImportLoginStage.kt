package com.lingion.sleepy.ui.screen.imports

import android.util.Log
import androidx.compose.runtime.Composable
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.JwShsmuCaptureCalendar
import com.lingion.sleepy.data.jw.UcasDetailFetch
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@Composable
internal fun JwImportSession.LoginStage(school: JwSchoolInfo, diagnosticOnly: Boolean) {
    JwWebViewLoginScreen(
        school = school,
        diagnosticOnly = diagnosticOnly,
        initialSgAdapterId = if (diagnosticOnly) "" else selectedSgAdapterId,
        onSgAdapterSelected = {
            if (!diagnosticOnly) {
                selectedSgAdapterId = it
                checkpointDraft()
            }
        },
        onHtmlCaptured = { html, sch, periods, termStartDate ->
            onHtmlCaptured(html, sch, periods, termStartDate, diagnosticOnly)
        },
        onCaptureError = this::onCaptureError,
        onBack = {
            captureJob?.cancel()
            captureJob = null
            statusMsg = null
            if (diagnosticOnly) {
                diagnosticSchool = null
                diagnosticCapture = null
                catalogNoticeForDiagnostics = false
                lastCaptureResult = null
                lastDiagnosticSnapshot = null
            }
            stage = JwImportStage.SelectSchool
        },
        onWebViewReady = { wv ->
            webViewForDump = wv
            lastDiagnosticSnapshot = null
        },
        onWebViewDisposed = { wv ->
            if (webViewForDump === wv) webViewForDump = null
            // 网页销毁后不会再有脚本回调，必须释放导出进度。
            liveDumpJob?.let { job ->
                job.cancel()
                liveDumpJob = null
                dumpProgress = null
            }
        },
    )
}

private fun JwImportSession.onHtmlCaptured(
    html: String,
    sch: JwSchoolInfo,
    periods: List<Triple<Int, String, String>>,
    termStartDate: String,
    diagnosticOnly: Boolean,
) {
    // T6 双层判定：sch.type 已知直接用；空 → HTML/URL 组合兜底
    val rawType = sch.type
    val effectiveType = rawType?.takeIf { it.isNotBlank() }
        ?: jwViewModel.detectProtocol(html, sch.url.ifBlank { null })
    Log.d("JwImport", "onHtmlCaptured htmlLen=${html.length} rawType=$rawType effectiveType=$effectiveType periods=${periods.size} termStartDate=$termStartDate")
    statusMsg = activity.getString(R.string.import_parsing)
    captureJob?.cancel()
    captureJob = scope.launch {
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
                    activity.getString(R.string.jw_thu_skipped_courses, thuSkippedCount)
                } else if (diag != null) {
                    DiagMapper.mapImpl(diag, sch, activity)
                } else {
                    activity.getString(R.string.jw_err_empty_semester)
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
            if (diagnosticOnly) {
                // 仅显示排错结果，不写待导入状态、草稿或最近学校。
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
                ?: activity.getString(R.string.jw_import_title, sch.name)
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
            stage = if (targetTableId > 0L) JwImportStage.Preview else JwImportStage.ConfigureConfirm
            configBindPeriodTableId = -1L
            statusMsg = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("JwImport", "parseHtml failed", e)
            errorMsg = activity.getString(R.string.jw_parse_failed, e.message ?: "") + activity.getString(R.string.jw_parse_failed_hint)
            statusMsg = null
        }
    }
}

private fun JwImportSession.onCaptureError(result: FrameCaptureResult, hint: String) {
    Log.w("JwImport", "capture failed status=${result.status} hint=$hint")
    errorMsg = when (result.status) {
        FrameCaptureStatus.CROSS_DOMAIN_IFRAME_BLOCKED -> activity.getString(R.string.jw_err_cross_domain_iframe, hint)
        FrameCaptureStatus.CONTAINER_EMPTY_AFTER_DELAY -> activity.getString(R.string.jw_err_container_empty_after_delay)
        FrameCaptureStatus.IFRAME_NAV_PENDING          -> activity.getString(R.string.jw_err_iframe_nav_pending)
        // #18: UCAS SEP 门户页上的导入, LoginScreen 已把 hint 换成
        // 精确动线指引 (jw_err_ucas_sep_portal), 非空则优先展示
        FrameCaptureStatus.WRONG_PAGE ->
            hint.ifBlank { activity.getString(R.string.jw_err_wrong_page) }
        FrameCaptureStatus.SESSION_EXPIRED             -> activity.getString(R.string.jw_err_session_expired)
        else                                           -> activity.getString(R.string.jw_parse_empty)
    }
    // 保留 FrameCaptureResult 给 JwErrorDialog 导出按钮
    lastCaptureResult = result
    lastDiagnosticSnapshot = null
    statusMsg = null
}
