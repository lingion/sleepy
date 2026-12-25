package com.lingion.sleepy.ui.screen.schedule

import androidx.compose.foundation.layout.Column
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.DialogActionButtons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog

/** A window-centered dialog, independent of the week label's toolbar position. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleWeekPicker(
    currentWeek: Int,
    maxWeek: Int,
    onDismiss: () -> Unit,
    onSelectWeek: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val actions: @Composable () -> Unit = {
        DialogActionButtons(
            confirmText = stringResource(R.string.cancel),
            onConfirm = onDismiss,
            confirmSecondary = true,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.dbgTag("schedule_week_dialog"),
        title = { Text(stringResource(R.string.schedule_jump_week)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FlowRow(
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                        .dbgTag("schedule_week_grid", clickable = false),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..maxWeek).forEach { week ->
                        val selected = week == currentWeek
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape)
                                .background(if (selected) colors.primary else colors.surfaceContainerHigh)
                                .selectable(selected = selected, role = Role.RadioButton) { onSelectWeek(week) }
                                .dbgTag("schedule_week#$week", text = week.toString(), role = "button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                week.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) colors.onPrimary else colors.onSurface,
                            )
                        }
                    }
                }
                if (!nativeActions) actions()
            }
        },
        confirmButton = { if (nativeActions) actions() },
        dismissButton = {},
    )
}
