package com.lingion.sleepy.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlasmioTextStyles
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle

/** Settings-only tokens; previews and the app's global typography keep their own styles. */
object SettingsLayout {
    val pageInset = 16.dp
    val cardInset = 16.dp
    val cardGap = 12.dp
    val sectionGap = 22.dp
    val headerGap = 8.dp
    val descriptionGap = 3.dp
    val controlGap = 12.dp
    val minRowHeight = 52.dp
    val groupRadius = 26.dp
    val dividerInset = 16.dp
    val dividerAlpha = .58f

    val isGlasmioSettings @Composable get() =
        LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null

    /** iOS grouped-list section label, backed by Glasmio's semantic text scale. */
    val headingStyle @Composable get() = if (isGlasmioSettings) {
        LocalGlasmioTextStyles.current.subheadline.copy(
            color = LocalGlassColors.current.secondaryContent,
            fontWeight = FontWeight.Medium,
        )
    } else {
        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    }

    /** Primary grouped-list row text. Glasmio maps this to iOS Body. */
    val itemStyle @Composable get() = if (isGlasmioSettings) {
        LocalGlasmioTextStyles.current.body
    } else {
        MaterialTheme.typography.bodyMedium
    }

    /** Supporting copy maps to iOS Subheadline rather than a tiny Material caption. */
    val descriptionStyle @Composable get() = if (isGlasmioSettings) {
        LocalGlasmioTextStyles.current.subheadline
    } else {
        MaterialTheme.typography.bodySmall
    }

    @Composable
    fun groupShape(): Shape = if (isGlasmioSettings) {
        FlClashGlassShape(groupRadius.value)
    } else {
        SleepyTheme.shapes.large
    }

    @Composable
    fun groupColor(): Color = if (isGlasmioSettings) {
        LocalGlassColors.current.groupedBackground
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    @Composable
    fun separatorColor(): Color = if (isGlasmioSettings) {
        LocalGlassColors.current.separator.copy(alpha = dividerAlpha)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline)
    }

    @Composable
    fun secondaryContentColor(): Color = if (isGlasmioSettings) {
        LocalGlassColors.current.secondaryContent
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * The one surface primitive used by every Liquid Glass settings group.
 *
 * Glasmio owns the continuous 26dp group shape and the row separator context. Keeping this
 * decision here prevents individual settings screens from drifting back to Material cards.
 */
@Composable
fun SettingsGroupedList(content: @Composable ColumnScope.() -> Unit) {
    if (SettingsLayout.isGlasmioSettings) {
        GlasmioGroupedList { content() }
    } else {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SettingsLayout.groupShape())
                .background(SettingsLayout.groupColor()),
        ) { content() }
    }
}

/** A settings section title with Glasmio's measured 39dp geometry in Liquid Glass mode. */
@Composable
fun SettingsSectionTitle(title: String) {
    if (SettingsLayout.isGlasmioSettings) {
        GlasmioSectionTitle(title)
    } else {
        SectionHeader(title)
    }
}

/** Glasmio's standard descriptive footer, placed below its grouped list. */
@Composable
fun SettingsFooter(text: String) {
    if (SettingsLayout.isGlasmioSettings) {
        GlasmioGroupedTableFooter(text)
    } else {
        androidx.compose.material3.Text(
            text = text,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            style = SettingsLayout.descriptionStyle,
            color = SettingsLayout.secondaryContentColor(),
        )
    }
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
    modifier: Modifier = Modifier,
) {
    if (SettingsLayout.isGlasmioSettings) {
        GlasmioListRow(
            title = title,
            subtitle = subtitle?.takeIf { it.isNotBlank() },
            detail = detail,
            leading = leading,
            trailing = trailing,
            onClick = onClick,
            enabled = enabled,
            showTopSeparator = showTopSeparator,
            showDisclosure = showDisclosure,
            titleColor = titleColor,
            modifier = modifier,
        )
    } else {
        androidx.compose.foundation.layout.Row(
            modifier = modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            leading?.invoke()
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(title, style = SettingsLayout.itemStyle, color = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else titleColor)
                if (!subtitle.isNullOrBlank()) androidx.compose.material3.Text(subtitle, style = SettingsLayout.descriptionStyle, color = SettingsLayout.secondaryContentColor())
            }
            if (!detail.isNullOrBlank()) androidx.compose.material3.Text(detail, style = SettingsLayout.itemStyle, color = SettingsLayout.secondaryContentColor())
            trailing?.invoke()
        }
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
