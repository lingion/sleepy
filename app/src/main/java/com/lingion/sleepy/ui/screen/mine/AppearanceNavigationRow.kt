package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.ui.component.cancelSettingsRowSwipe
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable

@Composable
internal fun AppearanceNavigationRow(
    title: String,
    tag: String,
    onClick: () -> Unit,
) {
    if (SettingsLayout.isGlasmioSettings) {
        SettingsGroupedList {
            SettingsListRow(
                title = title,
                onClick = onClick,
                showTopSeparator = false,
                modifier = Modifier.dbgTag(tag, text = title, role = "button"),
            )
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, SleepyTheme.shapes.medium)
            .cancelSettingsRowSwipe().noRippleClickable(onClick)
            .dbgTag(tag, text = title, role = "button")
            .heightIn(min = SettingsLayout.minRowHeight)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = SettingsLayout.itemStyle,
            color = colors.onSurface,
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
        )
    }
}
