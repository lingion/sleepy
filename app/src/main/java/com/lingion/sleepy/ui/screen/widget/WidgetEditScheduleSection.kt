package com.lingion.sleepy.ui.screen.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R

/**
 * "Schedule" section — pick which schedule this widget displays.
 *
 * Empty tables are filtered out by [WidgetEditScope] so
 * we never offer to bind to a table that would render "请先创建课表".
 */
object WidgetEditScheduleSection : WidgetEditSection {
    override val titleRes: Int = R.string.widget_edit_section_schedule

    @Composable
    override fun Content(scope: WidgetEditScope) {
        Column(modifier = Modifier.fillMaxWidth()) {
            com.lingion.sleepy.ui.component.SettingsSectionTitle(stringResource(titleRes))
            com.lingion.sleepy.ui.component.SettingsGroupedList {
                com.lingion.sleepy.ui.component.DisplayModeOption(
                    label = stringResource(R.string.widget_edit_default_label),
                    subtitle = "",
                    selected = scope.currentBinding == null,
                    showTopSeparator = false,
                    onClick = { scope.onSelectTable(null) },
                )
                scope.availableTables.forEach { table ->
                    com.lingion.sleepy.ui.component.DisplayModeOption(
                        label = table.name,
                        subtitle = "",
                        selected = scope.currentBinding == table.id,
                        onClick = { scope.onSelectTable(table.id) },
                    )
                }
            }
        }
    }
}
