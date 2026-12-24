package com.lingion.sleepy.ui.screen.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.DisplayModeOption
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog

/** 适配脚本请求的提示、输入与单选弹窗。 */
@Composable
internal fun JwSgInteractionDialog(host: JwSgAssetInteraction) {
    val shown = host.dialog ?: return
    key(shown.token) {
        var field by remember {
            mutableStateOf(TextFieldValue(shown.input, TextRange(shown.input.length)))
        }
        AlertDialog(
            onDismissRequest = host::cancel,
            title = { Text(shown.title) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs),
                ) {
                    if (shown.message.isNotBlank()) Text(shown.message)
                    if (shown.kind == SgDialogKind.PROMPT) {
                        TextField(
                            value = field,
                            onValueChange = {
                                field = it
                                host.updateInput(it.text)
                            },
                            enabled = !shown.submitting,
                            singleLine = true,
                            shape = SleepyTheme.fieldShape,
                            colors = SleepyTheme.fieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("sg_interaction_input"),
                        )
                    }
                    shown.error?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    shown.items.forEachIndexed { index, item ->
                        DisplayModeOption(
                            label = item,
                            subtitle = "",
                            selected = shown.selectedIndex == index,
                            onClick = { host.select(index) },
                            showTopSeparator = index > 0,
                        )
                    }
                }
            },
            confirmButton = {
                DialogActionButtons(
                    confirmText = shown.confirmText.ifBlank { stringResource(R.string.ok) },
                    onConfirm = host::confirm,
                    confirmEnabled = shown.confirmEnabled,
                    dismissText = stringResource(R.string.cancel),
                    onDismiss = host::cancel,
                    dbgTagPrefix = "sg_interaction",
                )
            },
        )
    }
}
