package com.lingion.sleepy.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import io.github.neoruaa.glasmio.core.LocalGlasmioShapes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.glass.GlassSurface
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.theme.SleepyTheme
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlasmioTextStyles
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator

private val LocalSettingsRowsAlreadyInset = compositionLocalOf { false }
// Classic option rows normally sit inside a padded card. A bare group delegates its inset to each row.
internal val LocalMaterialOptionRowInset = compositionLocalOf { 0.dp }

/** Settings-only tokens aligned to Material 3 (8dp grid + List typography) and Glasmio official tokens. */
object SettingsLayout {
    val pageInset = SleepyTheme.Spacing.md
    val cardInset = SleepyTheme.Spacing.md
    val cardGap = SleepyTheme.Spacing.sm
    val sectionGap = SleepyTheme.Spacing.lg
    val headerGap = SleepyTheme.Spacing.xs
    val descriptionGap = SleepyTheme.Spacing.xxs
    val controlGap = SleepyTheme.Spacing.sm
    val minRowHeight = 52.dp
    val dividerInset = SleepyTheme.Spacing.md

    val isGlasmioSettings @Composable get() =
        glasmioChromeEnabled() && LocalGlassHost.current != null

    /** Row padding above and below the text; a trailing Switch must not add to it. */
    val rowInset = SleepyTheme.Spacing.sm

    /** Section label unified with the app-wide Material scale (adapts 1:1 to Android system fontScale). */
    val headingStyle @Composable get() = if (isGlasmioSettings) {
        MaterialTheme.typography.labelLarge.copy(
            color = LocalGlassColors.current.secondaryContent,
            fontWeight = FontWeight.Medium,
        )
    } else {
        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    }

    /** Primary grouped-list row text unified at 14sp (Glasmio XSmall Body / Material bodyMedium, adapts 1:1 to system fontScale). */
    val itemStyle @Composable get() = if (isGlasmioSettings) {
        LocalGlasmioTextStyles.current.body
    } else {
        MaterialTheme.typography.bodyMedium
    }

    /** Title of a card that owns several controls or a paragraph: same size as a row, one step heavier. */
    val cardTitleStyle @Composable get() = itemStyle.copy(fontWeight = FontWeight.SemiBold)

    /** Supporting copy unified at 12sp (Glasmio XSmall Subheadline / Material bodySmall, adapts 1:1 to system fontScale). */
    val descriptionStyle @Composable get() = if (isGlasmioSettings) {
        LocalGlasmioTextStyles.current.subheadline
    } else {
        MaterialTheme.typography.bodySmall
    }

    @Composable
    fun groupShape(): Shape = if (isGlasmioSettings) {
        LocalGlasmioShapes.current.medium
    } else {
        SleepyTheme.shapes.large
    }

    @Composable
    fun groupColor(): Color = MaterialTheme.colorScheme.surfaceContainer

    @Composable
    fun separatorColor(): Color = if (isGlasmioSettings) {
        LocalGlassColors.current.separator
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline)
    }

    @Composable
    fun secondaryContentColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Glasmio's chrome is shared by the dock and settings, but Sleepy keeps its own theme palette.
 * Scope the mapping to settings groups so the grouped cells retain Sleepy's surface hierarchy
 * while the dock and standalone glass controls keep their native Glasmio material colors.
 */
@Composable
private fun SettingsGlassColors() = LocalGlassColors.current.copy(
    accent = MaterialTheme.colorScheme.primary,
    content = MaterialTheme.colorScheme.onSurface,
    secondaryContent = MaterialTheme.colorScheme.onSurfaceVariant,
    container = MaterialTheme.colorScheme.surfaceContainerHigh,
    prominentContainer = MaterialTheme.colorScheme.primaryContainer,
    subtleStroke = MaterialTheme.colorScheme.outlineVariant,
    groupedBackground = MaterialTheme.colorScheme.background,
    elevatedBackground = MaterialTheme.colorScheme.surfaceContainer,
    // Grouped settings retain Glasmio's own hairline color, while their surfaces
    // continue to use Sleepy's theme hierarchy below.
    separator = LocalGlassColors.current.separator,
    tertiaryContent = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SleepyTheme.Alpha.highContent),
    destructive = MaterialTheme.colorScheme.error,
)

/**
 * The one surface primitive used by every Liquid Glass settings group.
 *
 * Glasmio owns the continuous 26dp group shape and the row separator context. Keeping this
 * decision here prevents individual settings screens from drifting back to Material cards.
 */
@Composable
fun SettingsGroupedList(content: @Composable ColumnScope.() -> Unit) =
    SettingsGroupedList(allowOverflow = false, content = content)

@Composable
fun SettingsGroupedList(
    allowOverflow: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (SettingsLayout.isGlasmioSettings) {
        CompositionLocalProvider(LocalGlassColors provides SettingsGlassColors()) {
            if (allowOverflow) {
                Column(
                    Modifier.fillMaxWidth().background(SettingsLayout.groupColor(), SettingsLayout.groupShape()),
                ) {
                    GlasmioGroupedList(framed = false) { content() }
                }
            } else {
                GlasmioGroupedList { content() }
            }
        }
    } else {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SettingsLayout.groupShape())
                .background(SettingsLayout.groupColor()),
        ) {
            CompositionLocalProvider(LocalMaterialOptionRowInset provides SettingsLayout.cardInset) { content() }
        }
    }
}

/**
 * A transparent Liquid Glass backplate for content that is richer than a normal settings
 * group. The regular [SettingsGroupedList] intentionally keeps Sleepy's surfaceContainer
 * hierarchy; this primitive is for places such as location recommendations where the user
 * explicitly sees the scene through one shared frosted surface.
 */
@Composable
fun SettingsGlassBackplate(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (SettingsLayout.isGlasmioSettings) {
        CompositionLocalProvider(LocalGlassColors provides SettingsGlassColors()) {
            GlassSurface(
                // Glasmio paints its exterior material shadow outside the surface outline.
                // This standalone backplate owns that outline so the shadow cannot leave a
                // rectangular texture below the rounded glass.
                modifier = modifier.clip(SettingsLayout.groupShape()),
                shape = SettingsLayout.groupShape(),
                contentAlignment = Alignment.TopStart,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = content,
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(SettingsLayout.groupShape())
                .background(SettingsLayout.groupColor()),
            content = content,
        )
    }
}

/**
 * The grouped-list material used by a virtualized row. Glasmio keeps the continuous corner
 * contour on the first and last rows while allowing long lists to compose one row at a time.
 */
@Composable
fun SettingsGroupedRowSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (SettingsLayout.isGlasmioSettings) {
        CompositionLocalProvider(LocalGlassColors provides SettingsGlassColors()) {
            Box(
                modifier = modifier.glasmioGroupedListBackground(shape),
                content = content,
            )
        }
    } else {
        Box(
            modifier = modifier
                .clip(SettingsLayout.groupShape())
                .background(SettingsLayout.groupColor()),
            content = content,
        )
    }
}

/** Page title of a main tab. Every main tab with a title starts with this one, at the page inset. */
@Composable
fun MainTabTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onBackground,
    )
}

/** The only section title in the app: both styles share the inset, size, gap and secondary color. */
@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsLayout.cardInset)
            .padding(bottom = SettingsLayout.headerGap),
        style = SettingsLayout.headingStyle,
        color = SettingsLayout.secondaryContentColor(),
    )
}

/** Description of the group right above it. The gap to whatever follows belongs to the parent. */
@Composable
fun SettingsFooter(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (LocalSettingsRowsAlreadyInset.current) 0.dp else SettingsLayout.cardInset)
            .padding(top = SettingsLayout.headerGap),
        style = SettingsLayout.descriptionStyle,
        color = SettingsLayout.secondaryContentColor(),
    )
}

/** Insets rich custom content so text and controls clear a grouped surface's rounded corners. */
@Composable
fun SettingsGroupedContent(
    horizontalInset: androidx.compose.ui.unit.Dp = SettingsLayout.cardInset,
    verticalInset: androidx.compose.ui.unit.Dp = SettingsLayout.rowInset,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SettingsLayout.cardGap),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalInset, vertical = verticalInset),
        verticalArrangement = verticalArrangement,
    ) {
        CompositionLocalProvider(
            LocalSettingsRowsAlreadyInset provides true,
            LocalMaterialOptionRowInset provides 0.dp,
        ) { content() }
    }
}

/** Custom rows inside padded content already start at the text edge. */
@Composable
internal fun SettingsRowDivider(horizontalInset: Dp = 0.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = horizontalInset),
        thickness = if (SettingsLayout.isGlasmioSettings) Dp.Hairline else 1.dp,
        color = SettingsLayout.separatorColor(),
    )
}

/** For tap-only rows, reject a drag even if it returns to its origin or only moves on up.
 * Leave all movement to scrolling parents and draggable children. */
internal fun Modifier.cancelSettingsRowSwipe(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        var dragged = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > slop) dragged = true
            if (!change.pressed) {
                if (dragged) change.consume()
                break
            }
            // A scroll or drag already claimed this gesture and cancelled the click.
            awaitPointerEvent(PointerEventPass.Final)
            if (change.isConsumed) break
        }
    }
}

private fun Modifier.settingsRowClick(enabled: Boolean, role: Role, onClick: () -> Unit): Modifier {
    val row = if (enabled && (role == Role.Button || role == Role.RadioButton)) cancelSettingsRowSwipe() else this
    return row.clickable(enabled = enabled, role = role, onClick = onClick)
}

/** Standard settings row. In Liquid Glass mode Glasmio owns row height and separator geometry. */
@Composable
fun SettingsListRow(
    title: String,
    subtitle: String? = null,
    detail: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    showTopSeparator: Boolean = true,
    showDisclosure: Boolean = onClick != null && trailing == null,
    titleColor: Color = Color.Unspecified,
    onClickRole: Role = Role.Button,
    toggleableState: ToggleableState? = null,
    modifier: Modifier = Modifier,
    subtitleMaxLines: Int = Int.MAX_VALUE,
) {
    if (SettingsLayout.isGlasmioSettings) {
        SettingsPreferenceEntry(
            title = title,
            description = subtitle?.takeIf { it.isNotBlank() },
            descriptionMaxLines = subtitleMaxLines,
            leading = leading,
            onClick = onClick,
            enabled = enabled,
            showTopSeparator = showTopSeparator,
            modifier = modifier,
            trailing = if (!detail.isNullOrBlank() || trailing != null || showDisclosure) {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        if (!detail.isNullOrBlank()) {
                            Text(detail, style = SettingsLayout.itemStyle, color = SettingsLayout.secondaryContentColor())
                        }
                        trailing?.invoke()
                        if (showDisclosure) {
                            Box(Modifier.width(16.dp).heightIn(min = 22.dp), contentAlignment = Alignment.Center) {
                                io.github.neoruaa.glasmio.icons.SfIcon(
                                    "chevron.forward",
                                    contentDescription = null,
                                    modifier = Modifier.requiredSize(22.dp).testTag("settings-disclosure"),
                                    size = 22.dp,
                                    fontSize = 17.sp,
                                    weight = FontWeight(590),
                                    tint = LocalGlassColors.current.tertiaryContent,
                                    fontFeatureSettings = "'ss15' 1",
                                    fitGlyphToBounds = false,
                                )
                            }
                        }
                    }
                }
            } else null,
            titleColor = titleColor,
            onClickRole = onClickRole,
            toggleableState = toggleableState,
        )
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            if (showTopSeparator) SettingsRowDivider(SettingsLayout.dividerInset)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (toggleableState != null) Modifier.semantics {
                        this.toggleableState = toggleableState
                    } else Modifier)
                    .then(if (onClick != null) Modifier.settingsRowClick(enabled, onClickRole, onClick) else Modifier)
                    .heightIn(min = SettingsLayout.minRowHeight)
                    .alpha(if (enabled) 1f else SleepyTheme.Alpha.disabled)
                    .padding(horizontal = SettingsLayout.cardInset, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsLayout.controlGap),
            ) {
                leading?.invoke()
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap),
                ) {
                    Text(
                        text = title,
                        style = SettingsLayout.itemStyle,
                        color = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else titleColor,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = SettingsLayout.descriptionStyle,
                            color = SettingsLayout.secondaryContentColor(),
                            maxLines = subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        style = SettingsLayout.descriptionStyle,
                        color = SettingsLayout.secondaryContentColor(),
                    )
                }
                trailing?.invoke()
                if (showDisclosure) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SettingsLayout.secondaryContentColor().copy(alpha = SleepyTheme.Alpha.inactive),
                        modifier = Modifier.size(20.dp).testTag("settings-disclosure"),
                    )
                }
            }
        }
    }
}

/** A content-aware Glasmio preference row for settings with long copy or embedded controls. */
@Composable
fun SettingsPreferenceEntry(
    title: String,
    description: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    showTopSeparator: Boolean = true,
    titleColor: Color = Color.Unspecified,
    onClickRole: Role = Role.Button,
    toggleableState: ToggleableState? = null,
    modifier: Modifier = Modifier,
    descriptionMaxLines: Int = Int.MAX_VALUE,
) {
    if (SettingsLayout.isGlasmioSettings) {
        val colors = LocalGlassColors.current
        val hasDescription = !description.isNullOrBlank()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .then(if (toggleableState != null) Modifier.semantics {
                    this.toggleableState = toggleableState
                } else Modifier)
                // 内嵌控件的行自己不可点: 挂上 clickable 会把控件文字并进一个「已停用的按钮」, 读屏分不出选项。
                .then(if (onClick != null || content == null) Modifier.settingsRowClick(
                    enabled = enabled && onClick != null,
                    role = onClickRole,
                    onClick = onClick ?: {},
                ) else Modifier)
                .padding(horizontal = if (LocalSettingsRowsAlreadyInset.current) 0.dp else 16.dp),
        ) {
            if (leading != null) {
                Box(Modifier.alpha(if (enabled) 1f else SleepyTheme.Alpha.disabled)) { leading() }
                Spacer(Modifier.width(12.dp))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SettingsLayout.minRowHeight)
                    .glasmioGroupedListSeparator(colors.separator, visible = showTopSeparator)
                    .alpha(if (enabled) 1f else SleepyTheme.Alpha.disabled),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap),
                    // Only the text owns vertical insets, so a 48dp switch never makes the row taller.
                    modifier = Modifier.weight(1f).padding(vertical = SettingsLayout.rowInset),
                ) {
                    Text(
                        text = title,
                        style = SettingsLayout.itemStyle,
                        color = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else titleColor,
                    )
                    if (hasDescription) {
                        Text(
                            text = description.orEmpty(),
                            style = SettingsLayout.descriptionStyle,
                            color = colors.secondaryContent,
                            maxLines = descriptionMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    content?.invoke()
                }
                if (trailing != null) {
                    Spacer(Modifier.width(12.dp))
                    trailing()
                }
            }
        }
    } else {
        SettingsListRow(
            title = title,
            subtitle = description,
            subtitleMaxLines = descriptionMaxLines,
            leading = leading,
            trailing = trailing,
            onClick = onClick,
            enabled = enabled,
            showTopSeparator = showTopSeparator,
            titleColor = titleColor,
            onClickRole = onClickRole,
            toggleableState = toggleableState,
            modifier = modifier,
        )
        content?.invoke()
    }
}

/** The parent supplies cardGap; this adds only the remaining section gap. */
@Composable
fun SettingsSection(
    title: String,
    first: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (first) 0.dp else SettingsLayout.sectionGap - SettingsLayout.cardGap),
    ) {
        SettingsSectionTitle(title)
        content()
    }
}

fun LazyListScope.settingsSection(
    @StringRes titleRes: Int,
    first: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    item { SettingsSection(stringResource(titleRes), first, content) }
}
