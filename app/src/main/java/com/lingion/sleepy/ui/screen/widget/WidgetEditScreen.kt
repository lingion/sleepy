package com.lingion.sleepy.ui.screen.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import com.lingion.sleepy.widget.TodayWidgetReceiver
import com.lingion.sleepy.widget.WidgetBitmapRenderers
import com.lingion.sleepy.widget.WidgetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import com.lingion.sleepy.widget.TodayWidgetAppearance
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import com.lingion.sleepy.ui.component.SettingsLayout
import androidx.compose.foundation.layout.PaddingValues
import com.lingion.sleepy.R
import com.lingion.sleepy.widget.WidgetEditViewModel

/**
 * Per-widget edit screen — composed of [WidgetEditSection] rows so future
 * per-widget settings (e.g. "show week number", "dim past periods") can
 * be added as additional sections without changing this screen's shape.
 *
 * Currently two sections: [WidgetEditScheduleSection] (pick which schedule
 * this widget displays) and [WidgetEditAliasSection] (issue#26 — original
 * name vs alias). Toggling either writes
 * [com.lingion.sleepy.widget.WidgetBindingStore] / AppPrefs and triggers
 * [com.lingion.sleepy.widget.WidgetUpdater.notifyDataChanged] so all 9
 * widget receivers re-read their binding and redraw.
 */
@Composable
fun WidgetEditScreen(
    widgetId: Int,
    onBack: () -> Unit
) {
    val vm = remember(widgetId) { WidgetEditViewModel(widgetId) }
    val state by vm.state.collectAsState()
    val colors = MaterialTheme.colorScheme

    // To add a new section later, append here — the screen picks it up
    // automatically. Each section must implement WidgetEditSection.
    val sections: List<WidgetEditSection> = remember(state.receiverSimpleName) {
        buildList {
            add(WidgetEditScheduleSection)
            add(WidgetEditAliasSection)
            if (WidgetEditCompactWindowSection.appliesTo(state.receiverSimpleName)) add(WidgetEditCompactWindowSection)
            if (WidgetEditWideGridSection.appliesTo(state.receiverSimpleName)) add(WidgetEditWideGridSection)
            if (state.receiverSimpleName?.contains("WeekGrid") != true) add(WidgetEditScrollSection)
        }
    }
    val scope = remember(widgetId, vm, state.currentBinding, state.availableTables, state.useAlias,
        state.receiverSimpleName, state.scrollEnabled, state.compactTodayFirst, state.wideGridSettings) {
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
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.widget_edit_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                contentPadding = PaddingValues(SettingsLayout.pageInset),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.sectionGap)
            ) {
                if (state.receiverSimpleName in setOf(
                    "TodayWidgetReceiver", "TodaySmallWidgetReceiver", "TodayWideWidgetReceiver"
                )) {
                    item {
                        val appearance = state.appearance
                        var opacity by remember(widgetId, appearance.opacity) {
                            mutableIntStateOf(appearance.opacity)
                        }
                        val context = LocalContext.current
                        val previewData by produceState<WidgetData?>(null, widgetId, state.currentBinding) {
                            value = withContext(Dispatchers.IO) {
                                TodayWidgetReceiver.loadDataSync(context, widgetId)
                            }
                        }
                        val preview = remember(previewData, opacity, appearance) {
                            previewData?.let {
                                WidgetBitmapRenderers.renderToday(
                                    context,
                                    it.copy(appearance = appearance.copy(opacity = opacity)),
                                    280f,
                                    110f,
                                    showBackToToday = false
                                ).asImageBitmap()
                            }
                        }
                        Column {
                            preview?.let {
                                Image(
                                    it,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxWidth().background(Color(0xFF30362E))
                                )
                            }
                            Text(stringResource(R.string.widget_background_opacity, opacity))
                            Slider(
                                value = opacity.toFloat(),
                                onValueChange = { opacity = it.roundToInt() },
                                onValueChangeFinished = { vm.setAppearance(appearance.copy(opacity = opacity)) },
                                valueRange = 0f..100f,
                                steps = 99
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = appearance.courseColorMarker,
                                        role = Role.Switch,
                                        onValueChange = { vm.setAppearance(appearance.copy(courseColorMarker = it)) }
                                    )
                                    .padding(SettingsLayout.cardInset),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)
                            ) {
                                Text(
                                    stringResource(R.string.widget_course_color_marker),
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(checked = appearance.courseColorMarker, onCheckedChange = null)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = appearance.showRemainingCourseCapsule,
                                        role = Role.Switch,
                                        onValueChange = {
                                            vm.setAppearance(
                                                appearance.copy(showRemainingCourseCapsule = it)
                                            )
                                        }
                                    )
                                    .padding(SettingsLayout.cardInset),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)
                            ) {
                                Text(
                                    stringResource(R.string.widget_show_remaining_course_capsule),
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = appearance.showRemainingCourseCapsule,
                                    onCheckedChange = null
                                )
                            }
                            TextButton(onClick = { vm.setAppearance(TodayWidgetAppearance()) }) {
                                Text(stringResource(R.string.widget_reset_appearance))
                            }
                        }
                    }
                }
                items(sections.size) { idx ->
                    sections[idx].Content(scope)
                }
            }
        }
    }
}
