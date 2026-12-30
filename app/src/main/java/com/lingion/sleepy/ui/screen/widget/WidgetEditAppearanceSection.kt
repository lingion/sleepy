package com.lingion.sleepy.ui.screen.widget

import com.lingion.sleepy.ui.theme.SleepyTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.ColorPickerDialog
import com.lingion.sleepy.ui.component.SettingToggleRow
import com.lingion.sleepy.ui.component.SettingsGroupedContent
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.component.SettingsSectionTitle
import com.lingion.sleepy.ui.component.liquidglass.GlassSlider
import com.lingion.sleepy.ui.component.liquidglass.liquidGlassControlsEnabled
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.CourseColorUtil
import com.lingion.sleepy.widget.TodayWidgetAppearance
import com.lingion.sleepy.widget.TodayWidgetAppearanceCore
import com.lingion.sleepy.widget.TodayWidgetReceiver
import com.lingion.sleepy.widget.TwoDayData
import com.lingion.sleepy.widget.TwoDayWidgetReceiver
import com.lingion.sleepy.widget.WidgetBitmapRenderers
import com.lingion.sleepy.widget.WidgetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Per-widget appearance section shared by the Today and TwoDay widget families:
 * live preview, background opacity, default/custom background color, course color
 * marker style, remaining-course capsule visibility, and reset.
 */
object WidgetEditAppearanceSection : WidgetEditSection {
    override val titleRes: Int = R.string.widget_appearance_section_title

    fun appliesTo(receiverSimpleName: String?): Boolean =
        com.lingion.sleepy.widget.ALL_WIDGET_VARIANTS.any {
            it.receiverClass.simpleName == receiverSimpleName
        }

    internal fun isTwoDay(receiverSimpleName: String?): Boolean =
        receiverSimpleName?.startsWith("TwoDay") == true

    internal fun isToday(receiverSimpleName: String?): Boolean =
        receiverSimpleName?.startsWith("Today") == true

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(scope: WidgetEditScope) {
        if (!appliesTo(scope.receiverSimpleName)) return

        val context = LocalContext.current
        val appearance = scope.appearance
        val twoDayMode = isTwoDay(scope.receiverSimpleName)
        val standardPreview = isToday(scope.receiverSimpleName) || twoDayMode
        val wideGridPreview = WidgetEditWideGridSection.appliesTo(scope.receiverSimpleName)
        val sharedPreview = standardPreview || wideGridPreview
        val continuousGlassInput = liquidGlassControlsEnabled()
        val themeKey by remember(context) { AppPrefs.themeKeyFlow(context) }
            .collectAsState(initial = AppPrefs.getThemeKey(context))

        val currentAppearance by rememberUpdatedState(appearance)
        val onAppearanceChange by rememberUpdatedState(scope.onAppearanceChange)
        var opacity by remember(scope.widgetId) {
            mutableIntStateOf(appearance.opacity)
        }
        // 幽灵基线锚进页时刻, 绝不接落库 setter (对齐 DisplaySlider 契约):
        // 拖动即落库会让 appearance.opacity 跟着当前值跑, 基线必须独立采样一次。
        val opacityBaseline = remember(scope.widgetId) {
            com.lingion.sleepy.widget.TodayWidgetAppearanceStore.read(context, scope.widgetId).opacity
        }
        var showColorPicker by remember { mutableStateOf(false) }

        val liveAppearance = remember(appearance, opacity) {
            appearance.copy(opacity = opacity)
        }
        val previewTodayData by produceState<WidgetData?>(
            null, scope.widgetId, scope.currentBinding, scope.useAlias, twoDayMode
        ) {
            value = if (twoDayMode) null else withContext(Dispatchers.IO) {
                WidgetAppearancePreview.loadToday(context, scope.widgetId)
            }
        }
        val previewTwoDayData by produceState<TwoDayData?>(
            null, scope.widgetId, scope.currentBinding, scope.useAlias, twoDayMode
        ) {
            value = if (!twoDayMode) null else withContext(Dispatchers.IO) {
                WidgetAppearancePreview.loadTwoDay(context, scope.widgetId)
            }
        }
        val otherPreviewBitmap by produceState<android.graphics.Bitmap?>(
            null, scope.widgetId, scope.currentBinding, scope.useAlias, scope.receiverSimpleName, liveAppearance, themeKey
        ) {
            value = if (sharedPreview) null else withContext(Dispatchers.IO) {
                WidgetAppearancePreview.loadOtherBitmap(
                    context, scope.widgetId, scope.receiverSimpleName.orEmpty(), liveAppearance)
            }
        }

        val previewSize = remember(scope.widgetId) {
            WidgetAppearancePreview.previewSizeDp(context, scope.widgetId, 280, 120)
        }
        val previewBitmap = remember(
            previewSize,
            previewTodayData,
            previewTwoDayData,
            otherPreviewBitmap,
            liveAppearance,
            themeKey,
            twoDayMode,
            scope.scrollEnabled
        ) {
            if (wideGridPreview) {
                null
            } else if (!standardPreview) {
                otherPreviewBitmap?.asImageBitmap()
            } else if (twoDayMode) {
                previewTwoDayData?.let { data ->
                    val inputs = TwoDayWidgetReceiver.computeTwoDayWindowInputs(
                        context = context,
                        data = data,
                        hDp = previewSize.second,
                        nowMin = TodayWidgetReceiver.currentNowMin(),
                        showCapsule = liveAppearance.showRemainingCourseCapsule,
                        forceScroll = scope.scrollEnabled
                    )
                    WidgetBitmapRenderers.renderTwoDay(
                        context = context,
                        data = data.copy(appearance = liveAppearance),
                        wDp = previewSize.first,
                        hDp = previewSize.second,
                        visibleByCol = inputs.visibleByCol,
                        footerTexts = inputs.footerTexts,
                        statusByCol = inputs.statusByCol
                    ).asImageBitmap()
                }
            } else {
                previewTodayData?.let { data ->
                    WidgetBitmapRenderers.renderToday(
                        context = context,
                        data = data.copy(appearance = liveAppearance),
                        wDp = previewSize.first,
                        hDp = previewSize.second,
                        showBackToToday = false
                    ).asImageBitmap()
                }
            }
        }

        val selectedBgHex = TodayWidgetAppearanceCore.normalizeHex(appearance.backgroundColorHex)
        val removableHex = selectedBgHex?.takeIf { hex ->
            scope.customBackgroundColors.any { it.equals(hex, ignoreCase = true) }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionTitle(stringResource(titleRes))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)
            ) {
                previewBitmap?.let { bitmap ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SettingsLayout.groupShape())
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(SettingsLayout.cardInset),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = stringResource(R.string.widget_wide_grid_preview),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widget-appearance-preview")
                        )
                    }
                }

                SettingsGroupedList {
                    SettingsGroupedContent(
                        verticalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)
                    ) {
                        Text(
                            text = stringResource(R.string.widget_background_opacity, opacity),
                            style = SettingsLayout.itemStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        GlassSlider(
                            value = opacity.toFloat(),
                            onValueChange = { value ->
                                val rounded = value.roundToInt().coerceIn(0, 100)
                                opacity = rounded
                                val latest = currentAppearance
                                if (rounded != latest.opacity) {
                                    onAppearanceChange(latest.copy(opacity = rounded))
                                }
                            },
                            onValueChangeFinished = {
                                val committed = opacity.coerceIn(0, 100)
                                val latest = currentAppearance
                                if (committed != latest.opacity) {
                                    onAppearanceChange(latest.copy(opacity = committed))
                                }
                            },
                            valueRange = 0f..100f,
                            steps = if (continuousGlassInput) 0 else 99,
                            initialValue = opacityBaseline.toFloat(),
                            ghostEpsilon = 0.5f,
                            ghostTag = "widget-opacity-slider-ghost",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widget-opacity-slider")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = SettingsLayout.dividerInset),
                        color = SettingsLayout.separatorColor()
                    )

                    SettingsGroupedContent(
                        verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap)
                        ) {
                            Text(
                                text = stringResource(R.string.widget_background_color),
                                style = SettingsLayout.itemStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = selectedBgHex ?: stringResource(R.string.widget_background_color_default),
                                style = SettingsLayout.descriptionStyle,
                                color = SettingsLayout.secondaryContentColor()
                            )
                            if (removableHex != null) {
                                IconButton(
                                    onClick = { scope.onRemoveCustomBackgroundColor(removableHex) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("widget-remove-custom-color")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.widget_remove_custom_color),
                                        tint = SettingsLayout.secondaryContentColor(),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DefaultThemeSwatch(
                                selected = selectedBgHex == null,
                                onClick = {
                                    scope.onAppearanceChange(appearance.copy(backgroundColorHex = null))
                                }
                            )

                            val swatches = remember(scope.customBackgroundColors) {
                                (TodayWidgetAppearanceCore.PRESET_BACKGROUND_HEXES + scope.customBackgroundColors).distinct()
                            }
                            swatches.forEach { hex ->
                                val argb = TodayWidgetAppearanceCore.parseHexRgb(hex) ?: return@forEach
                                val selected = selectedBgHex.equals(hex, ignoreCase = true)
                                ColorSwatchCircle(
                                    color = Color(argb),
                                    hex = hex,
                                    selected = selected,
                                    onClick = {
                                        val nextOpacity = if (appearance.opacity == 0) 85 else appearance.opacity
                                        opacity = nextOpacity
                                        scope.onAppearanceChange(
                                            appearance.copy(
                                                opacity = nextOpacity,
                                                backgroundColorHex = hex
                                            )
                                        )
                                    }
                                )
                            }

                            AddCustomColorButton(
                                onClick = { showColorPicker = true }
                            )
                        }
                    }

                    if (standardPreview) {
                    SettingToggleRow(
                        label = stringResource(R.string.widget_course_color_marker),
                        checked = appearance.courseColorMarker,
                        onCheckedChange = { checked ->
                            scope.onAppearanceChange(appearance.copy(courseColorMarker = checked))
                        },
                        dbg = "widget_course_marker"
                    )

                    SettingToggleRow(
                        label = stringResource(R.string.widget_show_remaining_course_capsule),
                        checked = appearance.showRemainingCourseCapsule,
                        onCheckedChange = { checked ->
                            scope.onAppearanceChange(appearance.copy(showRemainingCourseCapsule = checked))
                        },
                        dbg = "widget_capsule"
                    )
                    }

                    SettingsListRow(
                        title = stringResource(R.string.widget_reset_appearance),
                        onClick = {
                            opacity = 100
                            scope.onAppearanceChange(TodayWidgetAppearance())
                        },
                        showDisclosure = false,
                        titleColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("widget-reset-appearance")
                    )
                }
            }
        }

        if (showColorPicker) {
            val defaultPickerHex = TodayWidgetAppearanceCore.formatRgbHex(
                MaterialTheme.colorScheme.surface.toArgb()
            )
            ColorPickerDialog(
                initialHex = selectedBgHex ?: defaultPickerHex,
                titleRes = R.string.widget_background_color_custom,
                onConfirm = { pickedHex ->
                    showColorPicker = false
                    scope.onAddCustomBackgroundColor(pickedHex)
                },
                onDismiss = { showColorPicker = false }
            )
        }
    }
}

@Composable
private fun DefaultThemeSwatch(
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.widget_background_color_default)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHighest)
            .then(
                if (selected) Modifier.border(2.dp, colors.primary, CircleShape)
                else Modifier
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("widget-bg-swatch-default"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) Icons.Outlined.Check else Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ColorSwatchCircle(
    color: Color,
    hex: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val checkTint = if (CourseColorUtil.luminance(color) < 0.5f) Color.White else Color.Black
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (selected) Modifier.border(2.dp, primary, CircleShape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = hex }
            .testTag("widget-bg-swatch-$hex"),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = stringResource(R.string.sleepy_selected),
                tint = checkTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddCustomColorButton(
    onClick: () -> Unit
) {
    val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val description = stringResource(R.string.widget_add_custom_color)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("widget-bg-swatch-add"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = strokeColor.copy(alpha = SleepyTheme.Alpha.inactive),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            )
        }
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = strokeColor,
            modifier = Modifier.size(18.dp)
        )
    }
}
