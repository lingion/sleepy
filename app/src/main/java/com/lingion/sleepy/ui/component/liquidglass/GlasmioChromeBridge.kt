package com.lingion.sleepy.ui.component.liquidglass

import android.os.Build
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding
import com.lingion.sleepy.ui.component.NavDockSpec
import com.lingion.sleepy.ui.component.accordionChevronRotation
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.console.ui.dbgTag
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassDimensions
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioSpacing
import io.github.neoruaa.glasmio.core.IosDynamicTypeSize
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.core.LocalGlasmioLetterSpacing
import io.github.neoruaa.glasmio.core.LocalGlasmioShapes
import io.github.neoruaa.glasmio.core.LocalGlasmioSpacing
import io.github.neoruaa.glasmio.core.LocalGlasmioTextStyles
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.rememberGlasmioTextStyles
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioBarButtonItemBadge
import io.github.neoruaa.glasmio.ui.GlasmioButtonDefaults
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

/** Glasmio Dock & TopBar controls require Android 12 (API 31) and LiquidGlass UI style. */
@Composable
internal fun glasmioChromeEnabled(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocalUiStyle.current == UiStyle.LiquidGlass

private val LocalSleepyGlasmioHosted = staticCompositionLocalOf { false }

/**
 * Provides Glasmio's optical CompositionLocals synced to Sleepy's active MaterialTheme
 * without replacing Sleepy's Material color scheme or typography.
 */
@Composable
internal fun ProvideSleepyGlasmioTheme(
    iconResolver: GlasmioIconResolver = MaterialGlasmioIconResolver,
    content: @Composable () -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val accent = MaterialTheme.colorScheme.primary
    val typography = MaterialTheme.typography
    val glassColors = remember(isDark, accent) { defaultGlassColors(isDark, accent) }
    val appearance = remember { GlassAppearance() }
    val dimensions = remember { GlassDimensions() }
    val shapes = remember { GlasmioShapes() }
    val spacing = remember { GlasmioSpacing() }
    // Unify Glasmio typography baseline with the app's Material scale (XSmall = 14sp body /
    // 12sp subheadline / 12sp footnote / 11sp caption1) and let Android's native sp fontScale
    // handle all system font-size adaptation 1:1 without double-scaling or a 17sp jump.
    val textStyles = rememberGlasmioTextStyles(IosDynamicTypeSize.XSmall, typography, TextUnit.Unspecified)
    CompositionLocalProvider(
        LocalGlassColors provides glassColors,
        LocalGlassAppearance provides appearance,
        LocalGlassDimensions provides dimensions,
        LocalGlasmioShapes provides shapes,
        LocalGlasmioSpacing provides spacing,
        LocalGlasmioTextStyles provides textStyles,
        LocalGlasmioLetterSpacing provides TextUnit.Unspecified,
    ) {
        GlasmioIconProvider(resolver = iconResolver, content = content)
    }
}

/**
 * 液态玻璃下所有路由共用的字号与配色入口。主标签页有悬浮、贴底、侧栏三种外壳，
 * 任何一种漏套主题都会退回库默认的 17sp 正文和浅色分隔线，所以在路由层统一提供。
 */
@Composable
internal fun SleepyGlasmioTypeScale(content: @Composable () -> Unit) {
    if (glasmioChromeEnabled()) {
        ProvideSleepyGlasmioTheme(content = content)
    } else {
        content()
    }
}

internal data class GlasmioDockTabEntry<T>(
    val key: T,
    val label: String,
    val icon: ImageVector,
    val badgeDescription: String? = null,
)

private val DockSymbolSlots = listOf(
    SfSymbol.House,
    SfSymbol.Clock,
    SfSymbol.Settings,
    SfSymbol.PersonFilled,
    SfSymbol.Star,
)

/**
 * Replaces Sleepy's floating Dock with Glasmio's [GlasmioNavigationBar], preserving
 * bottom inset padding and Sleepy's exact Material tab icons via a custom [GlasmioIconResolver].
 */
@Composable
internal fun <T> SleepyGlasmioDockHost(
    tabs: List<GlasmioDockTabEntry<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    pageContent: @Composable () -> Unit,
) {
    val iconMap = remember(tabs) {
        tabs.mapIndexed { index, entry ->
            DockSymbolSlots[index % DockSymbolSlots.size].systemName to entry.icon
        }.toMap()
    }
    val badgeColor = MaterialTheme.colorScheme.primary
    val glasmioItems = remember(tabs, badgeColor) {
        tabs.mapIndexed { index, entry ->
            GlasmioTabItem(
                key = entry.key,
                label = entry.label,
                symbol = DockSymbolSlots[index % DockSymbolSlots.size],
                contentDescription = entry.label,
                badge = entry.badgeDescription?.let { label ->
                    GlasmioBarButtonItemBadge.indicatorBadge(label, backgroundColor = badgeColor)
                },
            )
        }
    }
    val resolver = remember(iconMap) {
        GlasmioIconResolver { systemName ->
            iconMap[systemName] ?: MaterialGlasmioIconResolver.resolve(systemName)
        }
    }
    val compactProgress = remember { mutableFloatStateOf(0f) }
    var dockOverlayPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val dockExtraDp = if (dockOverlayPx > 0) {
        with(density) { dockOverlayPx.toDp() }
    } else NavDockSpec.capsuleHeight + NavDockSpec.bottomFloat

    ProvideSleepyGlasmioTheme(iconResolver = resolver) {
        CompositionLocalProvider(
            LocalNavExtraBottomPadding provides dockExtraDp,
            LocalSleepyGlasmioHosted provides true,
        ) {
            GlasmioBackdropHost(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.statusBars),
                sampledContent = { _ ->
                    Box(Modifier.fillMaxSize()) {
                        pageContent()
                    }
                },
                overlayContent = { backdrop ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { dockOverlayPx = it.height }
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp)
                            .padding(bottom = NavDockSpec.bottomFloat),
                    ) {
                        GlasmioNavigationBar(
                            items = glasmioItems,
                            selectedKey = selectedKey,
                            onSelected = onSelect,
                            onExpand = {},
                            compactProgress = compactProgress,
                            compactSize = 62.dp,
                            modifier = Modifier.testTag("app_navigation_dock"),
                            backdrop = backdrop,
                        )
                    }
                },
            )
        }
    }
}

/**
 * Hosts standalone full-screen pages (such as [JwImportActivity]) inside a shared
 * [GlasmioBackdropProvider] and [ProvideSleepyGlasmioTheme] so [GlasmioIsolatedIconButton]
 * has a valid non-cyclic backdrop without creating per-button square tiles.
 */
@Composable
internal fun SleepyGlasmioPageHost(
    content: @Composable () -> Unit,
) {
    // The same page moves into or out of the backdrop host when the style changes.
    // Pass the current lambda so navigation callbacks and arguments stay up to date.
    val page = remember { movableContentOf<@Composable () -> Unit> { it() } }
    if (!glasmioChromeEnabled()) {
        page(content)
        return
    }
    val backdrop = rememberLayerBackdrop()
    val surfaceColor = MaterialTheme.colorScheme.background
    val scrollBehavior = androidx.compose.material3.TopAppBarDefaults.pinnedScrollBehavior()
    ProvideSleepyGlasmioTheme {
        CompositionLocalProvider(
            LocalSleepyGlasmioHosted provides true,
            LocalGlasmioPageScrollBehavior provides scrollBehavior,
        ) {
            GlasmioBackdropProvider(backdrop = backdrop) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .layerBackdrop(backdrop)
                            .background(surfaceColor),
                    )
                    page(content)
                }
            }
        }
    }
}

/**
 * Supplies an isolated Glasmio backdrop recording [surfaceColor] for the schedule TopBar so
 * Glasmio controls render consistently both in-app and in standalone layout tests.
 */
@Composable
internal fun SleepyGlasmioTopBarHost(
    surfaceColor: Color,
    content: @Composable () -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    ProvideSleepyGlasmioTheme {
        CompositionLocalProvider(LocalSleepyGlasmioHosted provides true) {
            GlasmioBackdropProvider(backdrop = backdrop) {
                Box {
                    Box(
                        Modifier
                            .matchParentSize()
                            .layerBackdrop(backdrop)
                            .background(surfaceColor),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
internal fun GlasmioScheduleIconButton(
    icon: ImageVector,
    tag: String,
    contentDescription: String?,
    scale: Float,
    onClick: () -> Unit,
) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    GlasmioIconButton(
        onClick = onClick,
        size = 36.dp * scale,
        groupSurfaceSeparation = { 0f },
        modifier = Modifier.dbgTag(tag, role = "button"),
    ) {
        Icon(icon, contentDescription, Modifier.size(20.dp * scale), tint = tint)
    }
}

@Composable
internal fun GlasmioDisclosureChevron(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp,
    tint: Color = LocalGlassColors.current.tertiaryContent,
    contentDescription: String? = null,
) {
    SfIcon(
        systemName = "chevron.down",
        contentDescription = contentDescription,
        modifier = modifier.accordionChevronRotation(expanded),
        size = size,
        tint = tint,
    )
}

/** The disclosure control stays a plain native chevron; surrounding actions keep Glasmio glass. */
@Composable
internal fun GlasmioPlainDisclosureButton(
    expanded: Boolean,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlasmioDisclosureChevron(
            expanded = expanded,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = .38f),
            size = 20.dp,
        )
    }
}

@Composable
internal fun GlasmioIsolatedIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = LocalGlassDimensions.current.iconButtonSize,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconModifier: Modifier = Modifier,
) {
    // Reuse the page's shared Glasmio backdrop. Creating a per-button source here and
    // painting MaterialTheme.background into its bounds produced a visible square tile
    // behind every icon, especially obvious in dark mode.
    if (!LocalSleepyGlasmioHosted.current) {
        SleepyGlasmioTopBarHost(surfaceColor = MaterialTheme.colorScheme.surfaceContainer) {
            GlasmioIconButton(
                onClick = onClick,
                modifier = modifier,
                size = size,
                groupSurfaceSeparation = { 0f },
            ) {
                Icon(icon, contentDescription, iconModifier.size(iconSize), tint = tint)
            }
        }
        return
    }
    GlasmioIconButton(
        onClick = onClick,
        modifier = modifier,
        size = size,
        groupSurfaceSeparation = { 0f },
    ) {
        Icon(icon, contentDescription, iconModifier.size(iconSize), tint = tint)
    }
}

@Composable
internal fun GlasmioProminentActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlasmioButtonSize = GlasmioButtonSize.Large,
    emphasis: GlassEmphasis = GlassEmphasis.Prominent,
    tintColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit,
) {
    val targetHeight = when (size) {
        GlasmioButtonSize.Small -> GlasmioButtonDefaults.SmallHeight
        GlasmioButtonSize.Medium -> GlasmioButtonDefaults.MediumHeight
        GlasmioButtonSize.Large -> GlasmioButtonDefaults.LargeHeight
    }
    if (!LocalSleepyGlasmioHosted.current) {
        SleepyGlasmioTopBarHost(surfaceColor = MaterialTheme.colorScheme.surfaceContainer) {
            GlasmioProminentActionButton(
                onClick = onClick,
                modifier = modifier,
                enabled = enabled,
                size = size,
                emphasis = emphasis,
                tintColor = tintColor,
                content = content,
            )
        }
        return
    }
    // The library sizes labels at 16 to 17sp; the app's buttons read 14sp in both themes.
    val label: @Composable RowScope.() -> Unit = {
        ProvideTextStyle(LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 20.sp)) { content() }
    }
    if (tintColor != Color.Unspecified) {
        val isDark = LocalDarkTheme.current
        val overrideColors = remember(isDark, tintColor) { defaultGlassColors(isDark, tintColor) }
        CompositionLocalProvider(LocalGlassColors provides overrideColors) {
            GlasmioButton(
                onClick = onClick,
                modifier = modifier.heightIn(min = targetHeight),
                enabled = enabled,
                emphasis = emphasis,
                size = size,
                content = label,
            )
        }
    } else {
        GlasmioButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = targetHeight),
            enabled = enabled,
            emphasis = emphasis,
            size = size,
            content = label,
        )
    }
}

@Composable
internal fun SleepyGlassActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
    size: GlasmioButtonSize = GlasmioButtonSize.Large,
    tintColor: Color = Color.Unspecified,
    shape: Shape? = glassButtonShape(SleepyTheme.Buttons.shape),
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val resolvedShape = shape ?: SleepyTheme.Buttons.shape
    if (glasmioChromeEnabled()) {
        GlasmioProminentActionButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            size = size,
            emphasis = if (tonal) GlassEmphasis.Regular else GlassEmphasis.Prominent,
            tintColor = tintColor,
            content = content,
        )
    } else if (tonal) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = resolvedShape,
            colors = colors ?: ButtonDefaults.filledTonalButtonColors(),
            contentPadding = contentPadding,
            content = content,
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = resolvedShape,
            colors = colors ?: ButtonDefaults.buttonColors(),
            contentPadding = contentPadding,
            content = content,
        )
    }
}

@Composable
internal fun GlasmioScheduleCapsule(
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    onClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val pressed = interactionSource?.collectIsPressedAsState()?.value == true
    val liftScale by animateFloatAsState(
        targetValue = if (onClick == null && pressed) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "GlasmioScheduleCapsuleLift",
    )
    GlassSurface(
        modifier = modifier.graphicsLayer {
            if (liftScale != 1f) {
                scaleX = liftScale
                scaleY = liftScale
            }
        },
        shape = CircleShape,
        emphasis = if (prominent) GlassEmphasis.Prominent else GlassEmphasis.Regular,
        onClick = onClick,
        content = content,
    )
}
