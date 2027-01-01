package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyTheme

/** Keep the host alive across style changes so an active message keeps its timeout and result. */
@Composable
internal fun GlassSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data ->
        if (!liquidGlassControlsEnabled()) {
            Snackbar(data)
            return@SnackbarHost
        }
        val colors = MaterialTheme.colorScheme
        val shape = SleepyTheme.glassCardShape
        val visuals = data.visuals
        // One stationary pane for the whole message, including any action and close targets.
        Row(
            Modifier.padding(12.dp).widthIn(max = 560.dp)
                .glassControl(shape = shape, enabled = false, role = GlassMaterialRole.Menu)
                .background(colors.inverseSurface.copy(alpha = .82f), shape)
                // Like a non-clickable Surface, take the hit without consuming child button events.
                .pointerInput(Unit) {}
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                visuals.message, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 6.dp, vertical = 12.dp),
                color = colors.inverseOnSurface, style = MaterialTheme.typography.bodyMedium,
            )
            visuals.actionLabel?.let { label ->
                TextButton(onClick = data::performAction) { Text(label, color = colors.inversePrimary) }
            }
            if (visuals.withDismissAction) {
                IconButton(onClick = data::dismiss) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = colors.inverseOnSurface)
                }
            }
        }
    }
}
