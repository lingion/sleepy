package com.lingion.sleepy.ui.screen.imports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag

/**
 * 确认页的排查包入口，默认收起。
 *
 * 页面底部的提示会被确认弹窗挡住，而且几秒后清空，所以导出结果留在本区域内显示。
 */
@Composable
internal fun JwConfirmDiagnostics(
    exporting: Boolean,
    enabled: Boolean,
    status: String?,
    onExport: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var outcome by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(status, enabled) {
        // 开始导入后，页面提示说的是导入进度，不再是导出结果。
        if (!enabled) requested = false
        if (requested && status != null) {
            outcome = status
            requested = false
        }
    }

    Column(Modifier.fillMaxWidth()) {
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth().dbgTag(
                "jw_config_diagnostics_toggle",
                text = stringResource(R.string.jw_diag_success_expand),
                role = "button",
            ),
        ) {
            Text(stringResource(if (expanded) R.string.collapse else R.string.jw_diag_success_expand))
        }
        if (expanded) {
            TextButton(
                onClick = {
                    requested = true
                    onExport()
                },
                enabled = enabled && !exporting,
                modifier = Modifier.fillMaxWidth().dbgTag(
                    "jw_config_diagnostics_export",
                    text = stringResource(R.string.jw_diag_export_btn),
                    role = "button",
                ),
            ) {
                Text(stringResource(R.string.jw_diag_export_btn))
            }
            if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
            outcome?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().dbgTag("jw_config_diagnostics_status", text = it),
                )
            }
        }
    }
}
