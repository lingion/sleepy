package com.lingion.sleepy.ui.screen.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R

/**
 * issue#26 课程别名 — widget 编辑页「课程名显示」节。
 *
 * 全局一档: 所有小组件共享同一开关(渲染器无 widgetId, 渲染时读 AppPrefs —
 * 与 colorless/separator/vertPunct 同先例)。
 */
object WidgetEditAliasSection : WidgetEditSection {
    override val titleRes: Int = R.string.widget_edit_section_alias

    @Composable
    override fun Content(scope: WidgetEditScope) {
        Column(modifier = Modifier.fillMaxWidth()) {
            com.lingion.sleepy.ui.component.SettingsSectionTitle(stringResource(titleRes))
            com.lingion.sleepy.ui.component.SettingsGroupedList {
                com.lingion.sleepy.ui.component.DisplayModeOption(
                    label = stringResource(R.string.settings_name_original),
                    subtitle = "",
                    selected = !scope.useAlias,
                    showTopSeparator = false,
                    onClick = { scope.onUseAliasChange(false) },
                )
                com.lingion.sleepy.ui.component.DisplayModeOption(
                    label = stringResource(R.string.settings_name_alias),
                    subtitle = "",
                    selected = scope.useAlias,
                    onClick = { scope.onUseAliasChange(true) },
                )
            }
        }
    }
}
