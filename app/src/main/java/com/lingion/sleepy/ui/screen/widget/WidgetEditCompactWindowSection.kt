package com.lingion.sleepy.ui.screen.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R

/**
 * 2026-09-15 用户定稿: 三天窗口档位从管理页外卡挪进「· 小」变体的二级编辑页,
 * 每个实例各管各的。只有 compact 脸会轮换三天, 故仅
 * WeekListSmall / WeekViewSmall 两个 receiver 显示本节; 未知族隐藏
 * (档位对其它变体无效果, 显示出来只会误导)。
 */
object WidgetEditCompactWindowSection : WidgetEditSection {
    override val titleRes: Int = R.string.widget_edit_compact_title

    /** 纯函数门控 — 单测锁死, 防止族名漂移。 */
    fun appliesTo(receiverSimpleName: String?): Boolean =
        receiverSimpleName == "WeekListSmallWidgetReceiver" ||
            receiverSimpleName == "WeekViewSmallWidgetReceiver"

    @Composable
    override fun Content(scope: WidgetEditScope) {
        if (!appliesTo(scope.receiverSimpleName)) return

        Column(modifier = Modifier.fillMaxWidth()) {
            com.lingion.sleepy.ui.component.SettingsSectionTitle(stringResource(titleRes))
            com.lingion.sleepy.ui.component.SettingsGroupedList {
                com.lingion.sleepy.ui.component.DisplayModeOption(
                    label = stringResource(R.string.widget_edit_compact_today_first),
                    subtitle = "",
                    selected = scope.compactTodayFirst,
                    showTopSeparator = false,
                    onClick = { scope.onCompactTodayFirstChange(true) },
                )
                com.lingion.sleepy.ui.component.DisplayModeOption(
                    label = stringResource(R.string.widget_edit_compact_today_second),
                    subtitle = "",
                    selected = !scope.compactTodayFirst,
                    onClick = { scope.onCompactTodayFirstChange(false) },
                )
            }
        }
    }
}
