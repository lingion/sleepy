package com.lingion.sleepy.ui.screen.widget

import com.lingion.sleepy.ui.component.liquidglass.glassSwitchScrollParent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.widget.WidgetEditViewModel

/**
 * Per-widget edit screen — composed of [WidgetEditSection] rows so future
 * per-widget settings can be added as additional sections without changing
 * this screen's shape.
 */
@Composable
fun WidgetEditScreen(
    widgetId: Int,
    onBack: () -> Unit
) {
    val vm = remember(widgetId) { WidgetEditViewModel(widgetId) }
    val state by vm.state.collectAsState()

    // To add a new section later, append here — the screen picks it up
    // automatically. Each section must implement WidgetEditSection.
    val sections: List<WidgetEditSection> = remember(state.receiverSimpleName) {
        buildList {
            // 预览置顶不变量: 带预览图的分区永远排在所有交互控件之前 —
            // 网格族的预览在 WideGrid 分区, 今日/双日/其余族的预览在 Appearance
            // 分区头部, 两者互斥, 谁承载预览谁先上。
            if (WidgetEditWideGridSection.appliesTo(state.receiverSimpleName)) add(WidgetEditWideGridSection)
            if (WidgetEditAppearanceSection.appliesTo(state.receiverSimpleName)) add(WidgetEditAppearanceSection)
            add(WidgetEditScheduleSection)
            add(WidgetEditAliasSection)
            if (WidgetEditCompactWindowSection.appliesTo(state.receiverSimpleName)) add(WidgetEditCompactWindowSection)
            if (state.receiverSimpleName?.contains("WeekGrid") != true) add(WidgetEditScrollSection)
        }
    }
    val scope = remember(
        widgetId,
        vm,
        state.currentBinding,
        state.availableTables,
        state.useAlias,
        state.receiverSimpleName,
        state.scrollEnabled,
        state.compactTodayFirst,
        state.wideGridSettings,
        state.appearance,
        state.customBackgroundColors,
    ) {
        WidgetEditScope(
            widgetId = widgetId,
            currentBinding = state.currentBinding,
            availableTables = state.availableTables,
            onSelectTable = { vm.setBinding(it) },
            useAlias = state.useAlias,
            onUseAliasChange = { vm.setUseAlias(it) },
            receiverSimpleName = state.receiverSimpleName,
            scrollEnabled = state.scrollEnabled,
            onScrollEnabledChange = { vm.setScrollEnabled(it) },
            compactTodayFirst = state.compactTodayFirst,
            onCompactTodayFirstChange = { vm.setCompactTodayFirst(it) },
            wideGridSettings = state.wideGridSettings,
            onWideGridLabelSideChange = { vm.setWideGridLabelSide(it) },
            appearance = state.appearance,
            onAppearanceChange = { vm.setAppearance(it) },
            customBackgroundColors = state.customBackgroundColors,
            onAddCustomBackgroundColor = { vm.addCustomBackgroundColor(it) },
            onRemoveCustomBackgroundColor = { vm.removeCustomBackgroundColor(it) },
        )
    }

    com.lingion.sleepy.ui.component.SleepySubpageScaffold(
        title = stringResource(R.string.widget_edit_title),
        onBack = onBack,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize().glassSwitchScrollParent(listState),
                contentPadding = PaddingValues(
                    start = SettingsLayout.pageInset,
                    end = SettingsLayout.pageInset,
                    top = padding.calculateTopPadding() + SettingsLayout.pageInset,
                    bottom = padding.calculateBottomPadding() + SettingsLayout.pageInset,
                ),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.sectionGap)
            ) {
                items(sections.size) { idx ->
                    sections[idx].Content(scope)
                }
            }
        }
    }
}
