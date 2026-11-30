package com.lingion.sleepy.ui.component.liquidglass

import android.os.Build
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding
import com.lingion.sleepy.ui.component.NavDockSpec
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.console.ui.dbgTag
import io.github.neoruaa.glasmio.core.GlasmioMotion
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassDimensions
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioSpacing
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
import io.github.neoruaa.glasmio.ui.GlasmioButtonDefaults
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

/** Glasmio Dock & TopBar controls require Android 12 (API 31) and LiquidGlass UI style. */
@Composable
internal fun glasmioChromeEnabled(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocalUiStyle.current == UiStyle.LiquidGlass

internal fun <T> glasmioSpring() = GlasmioMotion.spring<T>()

/**
 * Sleepy's adapter for Glasmio's navigation contract. The published UI artifact
 * contains the bar but not the scaffold scroll helper, so this keeps the same
 * single target, .8 damping / .3 response spring and shared nested-scroll clock.
 */
@Stable
internal class SleepyGlasmioNavigationScrollState {
    var isCompact by mutableStateOf(false)
        private set
    var compactProgress: State<Float> = mutableFloatStateOf(0f)
        internal set
    var scrollHintProgress: State<Float> = mutableFloatStateOf(0f)
        internal set

    private var enabled = false
    private var distance = 0f
    private var tracking = false
    private var scrollState: ScrollableState? = null
    private val expandDistancePx = 64f

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
            if (!tracking) {
                tracking = true
                distance = 0f
            }
            distance = (distance - available.y).coerceAtLeast(0f)
            if (available.y < 0f && distance >= expandDistancePx) isCompact = true
            if (available.y > 0f && scrollState?.canScrollBackward != true) {
                isCompact = false
                distance = 0f
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            finishGesture()
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            finishGesture()
            return Velocity.Zero
        }
    }

    fun bind(scrollState: ScrollableState?, enabled: Boolean) {
        this.scrollState = scrollState
        this.enabled = enabled && scrollState != null
        if (!this.enabled) finishGesture()
    }

    fun expand() {
        isCompact = false
        distance = 0f
        tracking = false
    }

    fun finishGesture() {
        tracking = false
        distance = 0f
    }
}

@Composable
internal fun rememberSleepyGlasmioNavigationScrollState(
    scrollState: ScrollableState?,
    enabled: Boolean = true,
): SleepyGlasmioNavigationScrollState {
    val state = remember { SleepyGlasmioNavigationScrollState() }
    SideEffect { state.bind(scrollState, enabled) }
    LaunchedEffect(state, scrollState, enabled) {
        snapshotFlow { scrollState?.isScrollInProgress == true }.collect { scrolling ->
            if (!scrolling) state.finishGesture()
        }
    }
    state.compactProgress = animateFloatAsState(
        targetValue = if (state.isCompact) 1f else 0f,
        animationSpec = spring(dampingRatio = .8f, stiffness = 438.649f),
        label = "GlasmioNavigationCompact",
    )
    state.scrollHintProgress = state.compactProgress
    return state
}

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
    val textStyles = rememberGlasmioTextStyles(null, typography, TextUnit.Unspecified)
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

internal data class GlasmioDockTabEntry<T>(
    val key: T,
    val label: String,
    val icon: ImageVector,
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
    navigationScrollState: SleepyGlasmioNavigationScrollState? = null,
    pageContent: @Composable () -> Unit,
) {
    val iconMap = remember(tabs) {
        tabs.mapIndexed { index, entry ->
            DockSymbolSlots[index % DockSymbolSlots.size].systemName to entry.icon
        }.toMap()
    }
    val glasmioItems = remember(tabs) {
        tabs.mapIndexed { index, entry ->
            GlasmioTabItem(
                key = entry.key,
                label = entry.label,
                symbol = DockSymbolSlots[index % DockSymbolSlots.size],
                contentDescription = entry.label,
            )
        }
    }
    val resolver = remember(iconMap) {
        GlasmioIconResolver { systemName ->
            iconMap[systemName] ?: MaterialGlasmioIconResolver.resolve(systemName)
        }
    }
    val compactProgress = navigationScrollState?.compactProgress
        ?: remember { mutableFloatStateOf(0f) }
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
                            onExpand = { navigationScrollState?.expand() },
                            compactProgress = compactProgress,
                            compactSize = 62.dp,
                            modifier = Modifier
                                .testTag("app_navigation_dock")
                                .then(
                                    navigationScrollState?.let {
                                        Modifier.graphicsLayer {
                                            val scale = 1f - .05f * it.scrollHintProgress.value
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                    } ?: Modifier
                                ),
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
    if (!glasmioChromeEnabled()) {
        content()
        return
    }
    val backdrop = rememberLayerBackdrop()
    val surfaceColor = MaterialTheme.colorScheme.background
    ProvideSleepyGlasmioTheme {
        CompositionLocalProvider(LocalSleepyGlasmioHosted provides true) {
            GlasmioBackdropProvider(backdrop = backdrop) {
                Box(Modifier.fillMaxSize()) {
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
    GlasmioPlainIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        size = 44.dp * scale,
        iconSize = 20.dp * scale,
        tint = tint,
        modifier = Modifier.dbgTag(tag, role = "button"),
    )
}

/** A native icon hit target without a painted glass surface. */
@Composable
internal fun GlasmioPlainIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(
        modifier = modifier
            .size(if (size < 44.dp) 44.dp else size)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = .38f),
        )
    }
}

/** The iOS disclosure glyph, kept as a plain control rather than a glass disc. */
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
        SfIcon(
            systemName = if (expanded) "chevron.up" else "chevron.down",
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
    size: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    GlasmioPlainIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        size = size,
        iconSize = iconSize,
        tint = tint,
    )
}

@Composable
internal fun GlasmioProminentActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlasmioButtonSize = GlasmioButtonSize.Large,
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
                tintColor = tintColor,
                content = content,
            )
        }
        return
    }
    if (tintColor != Color.Unspecified) {
        val isDark = LocalDarkTheme.current
        val overrideColors = remember(isDark, tintColor) { defaultGlassColors(isDark, tintColor) }
        CompositionLocalProvider(LocalGlassColors provides overrideColors) {
            GlasmioButton(
                onClick = onClick,
                modifier = modifier.heightIn(min = targetHeight),
                enabled = enabled,
                emphasis = GlassEmphasis.Prominent,
                size = size,
                content = content,
            )
        }
    } else {
        GlasmioButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = targetHeight),
            enabled = enabled,
            emphasis = GlassEmphasis.Prominent,
            size = size,
            content = content,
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
