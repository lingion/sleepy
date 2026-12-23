package com.lingion.sleepy.ui.screen.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog

/** 一次仅排错抓取的结果，只用于显示，不落库。 */
internal data class JwDiagnosticCapture(
    val school: JwSchoolInfo,
    val courses: List<JwCourse>,
    val periodCount: Int,
)

/** 逐条列出解析结果，方便用户对照教务网页，再决定是否导出排查包。 */
@Composable
internal fun JwDiagnosticResultDialog(
    capture: JwDiagnosticCapture,
    exporting: Boolean,
    status: String?,
    onExport: () -> Unit,
    onClose: () -> Unit,
) {
    // 页面底部的提示会被弹窗挡住，导出结果在弹窗内另存一份。
    var requested by remember(capture) { mutableStateOf(false) }
    var outcome by remember(capture) { mutableStateOf<String?>(null) }
    LaunchedEffect(status) {
        if (requested && status != null) {
            outcome = status
            requested = false
        }
    }
    val days = stringArrayResource(R.array.day_names)
    val missing = stringResource(R.string.jw_diag_result_missing)
    val odd = stringResource(R.string.week_odd)
    val even = stringResource(R.string.week_even)
    val details = capture.courses.map { course ->
        val parity = when (course.type) {
            1 -> " $odd"
            2 -> " $even"
            else -> ""
        }
        stringResource(
            R.string.jw_diag_result_course,
            course.name,
            days.getOrElse(course.day - 1) { course.day.toString() },
            course.startNode,
            course.endNode,
            "${course.startWeek}-${course.endWeek}$parity",
            course.teacher.ifBlank { missing },
            course.room.ifBlank { missing },
        )
    }.joinToString("\n\n")

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.jw_diag_result_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.jw_diag_result_summary, capture.courses.size, capture.periodCount))
                Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        details,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.dbgTag("jw_diag_result", text = details, clickable = false),
                    )
                }
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                outcome?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.dbgTag("jw_diag_result_status", text = it, clickable = false),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    requested = true
                    onExport()
                },
                enabled = !exporting,
                modifier = Modifier.dbgTag(
                    "jw_diag_result_export",
                    text = stringResource(R.string.jw_diag_export_btn),
                    role = "button",
                ),
            ) { Text(stringResource(R.string.jw_diag_export_btn)) }
        },
        dismissButton = {
            TextButton(
                onClick = onClose,
                modifier = Modifier.dbgTag(
                    "jw_diag_result_close",
                    text = stringResource(R.string.jw_pending_close),
                    role = "button",
                ),
            ) { Text(stringResource(R.string.jw_pending_close)) }
        },
    )
}
