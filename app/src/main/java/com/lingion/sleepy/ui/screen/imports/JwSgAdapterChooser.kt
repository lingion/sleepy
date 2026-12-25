package com.lingion.sleepy.ui.screen.imports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.lingion.sleepy.ui.component.DialogActionButtons
import com.lingion.sleepy.ui.component.DisplayModeOption
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog

/** Multiple declarations require an explicit choice before opening the selected login URL. */
@Composable
internal fun JwSgAdapterChooser(
    title: String,
    entries: List<JwSgAssetBridge.SchoolEntry>,
    onDismiss: () -> Unit,
    onSelected: (JwSgAssetBridge.SchoolEntry) -> Unit,
) {
    var selected by remember { mutableStateOf(-1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                entries.forEachIndexed { index, entry ->
                    DisplayModeOption(
                        label = entry.adapterName,
                        subtitle = entry.importUrl,
                        selected = selected == index,
                        onClick = { selected = index },
                        showTopSeparator = index > 0,
                    )
                }
            }
        },
        confirmButton = {
            DialogActionButtons(
                confirmText = stringResource(R.string.ok),
                onConfirm = { entries.getOrNull(selected)?.let(onSelected) },
                confirmEnabled = selected in entries.indices,
                dismissText = stringResource(R.string.cancel),
                onDismiss = onDismiss,
                dbgTagPrefix = "sg_adapter",
            )
        },
    )
}
