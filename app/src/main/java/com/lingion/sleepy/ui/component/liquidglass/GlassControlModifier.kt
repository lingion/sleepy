package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.BackdropRenderOptions
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min

/** Separate scope for a single optical pane shared by multiple actions. */
internal val LocalGlassGrouped = androidx.compose.runtime.compositionLocalOf { false }

enum class GlassMaterialRole { Regular, Menu, Alert, Sheet }

/** Popup windows paint locally while sampling the parent window's glass-free scene. */
internal val LocalGlassOverlay = androidx.compose.runtime.compositionLocalOf { false }

/** A dropdown already owns the placement layer for its complete content tree. */
internal val LocalGlassPlacementLayer = androidx.compose.runtime.compositionLocalOf { true }

/** Shares one lens's raw pointer lifetime with its larger, fixed touch target. */
class GlassControlInteraction internal constructor(prominent: Boolean) {
    internal val motion = GlassPressMotion(prominent)
    internal var rawPressOrigin by mutableStateOf(Offset.Zero)
    internal var pointerId: PointerId? = null
    internal var accepted = false
    internal var bodySize = IntSize.Zero
    internal var bodyOffset by mutableStateOf(Offset.Zero)
    internal val origin: Offset get() = rawPressOrigin - bodyOffset
}

/** Observes without consuming; click and scroll handlers retain gesture ownership. */
internal fun Modifier.observeGlassControlPointers(
    interaction: GlassControlInteraction,
    enabled: Boolean,
    grouped: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    gestureFilter: (Offset, IntSize) -> Boolean = { _, _ -> true },
): Modifier = pointerInput(interaction, enabled, grouped, interactionSource, gestureFilter) {
    if (!enabled) return@pointerInput
    val motion = interaction.motion
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (interaction.pointerId == null) {
                    val pointer = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                    if (!gestureFilter(pointer.position, size)) continue
                    interaction.pointerId = pointer.id
                    interaction.rawPressOrigin = pointer.position
                    interaction.accepted = !grouped || interactionSource == null
                    if (interaction.accepted) motion.press()
                } else {
                    val pointer = event.changes.firstOrNull { it.id == interaction.pointerId } ?: continue
                    if (pointer.pressed) {
                        if (interaction.accepted) {
                            val body = interaction.bodySize.takeIf { it.width > 0 && it.height > 0 } ?: size
                            motion.drag(pointer.position - interaction.rawPressOrigin, min(body.width, body.height).toFloat())
                        }
                    } else {
                        if (interaction.accepted) motion.release()
                        interaction.pointerId = null
                        interaction.accepted = false
                    }
                }
            }
        }
    } finally {
        if (interaction.accepted) motion.release()
        interaction.pointerId = null
        interaction.accepted = false
    }
}

/** Adds optical material without owning clicks or introducing a second semantic node.
 * [backdropOverride] lets a glass control sample a scene supplied outside a [GlassHost] subtree.
 */
@Composable
fun Modifier.glassControl(
    shape: Shape = CircleShape,
    tint: Color? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    grouped: Boolean = false,
    registerPane: Boolean = true,
    role: GlassMaterialRole = GlassMaterialRole.Regular,
    interactionSource: MutableInteractionSource? = null,
    placementLayer: Boolean = true,
    pressedContentAlpha: Float = 1f,
    exportedBackdrop: LayerBackdrop? = null,
    sharedInteraction: GlassControlInteraction? = null,
    backdropOverride: Backdrop? = null,
    pointerGestureFilter: (Offset, IntSize) -> Boolean = { _, _ -> true },
): Modifier {
    check(!LocalGlassSourceContent.current) { "An optical consumer cannot be recorded as an ordinary source" }
    val host = LocalGlassHost.current
    val consumerDepth = LocalGlassDepth.current
    val isOverlay = LocalGlassOverlay.current
    if (LocalUiStyle.current != UiStyle.LiquidGlass || (host == null && backdropOverride == null) || LocalGlassGrouped.current) return this
    val context = LocalContext.current
    val dark = LocalDarkTheme.current
    val colors = MaterialTheme.colorScheme
    val material = if ((enabled || selected) && (tint != null || selected)) LiquidGlassStyle.tinted(colors, tint ?: colors.primary, dark)
        else when (role) {
            GlassMaterialRole.Regular -> LiquidGlassStyle.regular(colors, dark)
            GlassMaterialRole.Menu -> LiquidGlassStyle.menu(colors, dark)
            GlassMaterialRole.Alert -> LiquidGlassStyle.alert(colors, dark).let {
                if (dark) it else it.copy(blur = 8.0, edgeFrostWidth = 1.1, edgeFrostBlur = 26.0)
            }
            GlassMaterialRole.Sheet -> LiquidGlassStyle.sheet(dark).let {
                if (dark) it else it.copy(blur = 10.0)
            }
        }
    val rim = when (role) {
        GlassMaterialRole.Regular -> null
        GlassMaterialRole.Menu -> LiquidGlassRim.menu(dark)
        GlassMaterialRole.Alert -> LiquidGlassRim.alert(dark).let {
            if (dark) it else it.copy(side = 0.0, corner = 0.0, flat = 0.06,
                minimumShine = 0.08, screenMinimumShine = true, analyticStroke = true)
        }
        GlassMaterialRole.Sheet -> LiquidGlassRim.sheet()
    }
    val samplingHost = if (isOverlay) LocalGlassOverlaySamplingHost.current ?: host else host
    // A global filter contains only its host's prefix. Reusing it inside a
    // material scope would skip that parent backing and expose the scene below.
    val inheritedMaterial = LocalGlassMaterialBackdrop.current
    // An edge that is clearer than the body needs a genuinely clearer input.
    // Selecting the body's prefiltered band cannot undo its Gaussian blur.
    val radiusSampling = (!dark && (role == GlassMaterialRole.Alert || role == GlassMaterialRole.Sheet)) ||
        material.rimBlur < 0.0
    val minimumBlurDp = (material.blur + min(material.rimBlur, 0.0)).coerceAtLeast(0.0).toFloat()
    val filterBand = if (backdropOverride == null && inheritedMaterial == null) {
        samplingHost?.rememberFilterBand(consumerDepth, isOverlay, minimumBlurDp)
    } else null
    val scene = if (backdropOverride == null) rememberGlassSamplingBackdrop() else null
    val backdrop = remember(samplingHost, scene, filterBand, backdropOverride) {
        backdropOverride ?: filterBand?.backdrop(checkNotNull(samplingHost)) ?: checkNotNull(scene)
    }
    val contentPlacementLayer = placementLayer && LocalGlassPlacementLayer.current
    val renderOptions = remember(contentPlacementLayer) {
        if (contentPlacementLayer) BackdropRenderOptions.Default else BackdropRenderOptions(placementLayer = false)
    }
    // Static carriers (fields, sheets, menus) have no pointer or spring work.
    val interaction = sharedInteraction ?: if (enabled) {
        remember(tint != null || selected) { GlassControlInteraction(tint != null || selected) }
    } else null
    val pane = if (interaction == null) this else withGlassPressMotion(
        interaction, enabled, grouped, sharedInteraction != null, interactionSource, pointerGestureFilter,
    )
    return pane
        .drawPlainBackdrop(
            renderOptions = renderOptions,
            backdrop = backdrop,
            exportedBackdrop = exportedBackdrop,
            shape = { shape },
            effects = {
                liquidGlass(
                    context = context,
                    style = material,
                    sampledBlurPx = if (filterBand?.ready == true) {
                        if (radiusSampling) androidBlurRadiusToSigma(minimumBlurDp * density)
                        else minimumBlurDp * density
                    } else 0f,
                    inputBlurPx = if (radiusSampling) androidBlurRadiusToSigma(minimumBlurDp * density) else null,
                    outline = if (size.width > 0f && size.height > 0f && size.width.isFinite() && size.height.isFinite())
                        (shape.createOutline(size, layoutDirection, this) as? androidx.compose.ui.graphics.Outline.Generic)?.path?.let { pxPath ->
                            androidx.compose.ui.graphics.Path().apply {
                                addPath(pxPath)
                                transform(androidx.compose.ui.graphics.Matrix().apply { scale(1f / density, 1f / density) })
                            }
                        } else null,
                    dualContours = if (shape is LiquidGlassDualContourShape &&
                        size.width > 0f && size.height > 0f && size.width.isFinite() && size.height.isFinite()) {
                        val contours = shape.createOpticalContours(size, layoutDirection, this)
                        fun inDp(path: androidx.compose.ui.graphics.Path) = androidx.compose.ui.graphics.Path().apply {
                            addPath(path)
                            transform(androidx.compose.ui.graphics.Matrix().apply { scale(1f / density, 1f / density) })
                        }
                        inDp(contours.first) to inDp(contours.second)
                    } else null,
                    rim = rim,
                    glow = if (interaction == null) LiquidGlassGlow.None else LiquidGlassGlow(
                        center = interaction.origin / density,
                        reach = (28f + 3f * interaction.motion.lift.value.coerceIn(0f, 1f)).toDouble(),
                        strength = (0.06f * interaction.motion.lift.value.coerceIn(0f, 1f)).toDouble(),
                        wash = (0.7f * interaction.motion.lift.value.coerceIn(0f, 1f)).toDouble(),
                    ),
                )
            },
            onDrawFront = {
                if (rim != null && (!rim.analyticStroke || android.os.Build.VERSION.SDK_INT < 33) &&
                    size.width > 0f && size.height > 0f) {
                    // liquid_glass.dart LiquidGlassRim.paintLine: exterior black hairline.
                    val radius = when (shape) {
                        is FlClashGlassShape -> shape.radiusDp * density
                        else -> size.minDimension / 2f
                    }.coerceAtMost(size.minDimension / 2f)
                    val across = (radius / size.width).coerceAtMost(0.4f)
                    val gradient = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = rim.side.toFloat()),
                        across / 4f to Color.Black.copy(alpha = rim.corner.toFloat()),
                        across to Color.Black.copy(alpha = rim.flat.toFloat()),
                        (1f - across) to Color.Black.copy(alpha = rim.flat.toFloat()),
                        (1f - across / 4f) to Color.Black.copy(alpha = rim.corner.toFloat()),
                        1f to Color.Black.copy(alpha = rim.side.toFloat()),
                    )
                    when (val outline = shape.createOutline(size, layoutDirection, this)) {
                        is androidx.compose.ui.graphics.Outline.Generic -> drawPath(outline.path, gradient, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5f * density))
                        is androidx.compose.ui.graphics.Outline.Rounded -> {
                            val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(outline.roundRect) }
                            drawPath(path, gradient, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5f * density))
                        }
                        else -> drawRect(gradient, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5f * density))
                    }
                }
            },
            onDrawSurface = {
                // API33 shader includes the tint; lower APIs must remain legible without
                // pretending their blur/vibrancy path provides equivalent refraction.
                if (android.os.Build.VERSION.SDK_INT < 33) drawRect(material.tint)
            },
        )
        // This layer follows the optical draw node, so only the foreground fades.
        // Menus, sheets and grouped panes retain the default fully opaque content.
        .then(if (interaction != null && pressedContentAlpha < 1f) Modifier.graphicsLayer {
            alpha = glassPressedContentAlpha(pressedContentAlpha, interaction.motion.lift.value)
        } else Modifier)
}

@Composable
private fun Modifier.withGlassPressMotion(
    interaction: GlassControlInteraction,
    enabled: Boolean,
    grouped: Boolean,
    shared: Boolean,
    interactionSource: MutableInteractionSource?,
    pointerGestureFilter: (Offset, IntSize) -> Boolean,
): Modifier {
    val motion = interaction.motion
    val density = LocalDensity.current.density
    val pressed = interactionSource?.collectIsPressedAsState()?.value == true
    LaunchedEffect(motion, enabled, pressed) {
        if (!enabled) {
            interaction.accepted = false
            motion.reset()
        } else if (pressed) {
            // A shared pane only lifts for an enabled child. Once accepted, a
            // click cancellation must not end the raw pointer's optical drag.
            if (interaction.pointerId != null) interaction.accepted = true
            motion.press()
        } else if (interaction.pointerId == null || !interaction.accepted) {
            motion.release()
        }
    }
    LaunchedEffect(motion) {
        val durationScale = coroutineContext[MotionDurationScale]
        runActiveFrameLoop({ motion.isRunning }) { dt ->
            val scale = durationScale?.scaleFactor ?: 1f
            if (scale <= 0f) motion.finish() else motion.tick(dt / scale)
        }
    }
    return this
        // Observe in the fixed layout coordinates, before the painted layer
        // moves. Leave click/scroll ownership to the existing gesture handlers.
        .then(if (!shared) Modifier.observeGlassControlPointers(
            interaction, enabled, grouped, interactionSource, pointerGestureFilter,
        ) else Modifier)
        .graphicsLayer {
            val growth = 16f * density / size.maxDimension.coerceAtLeast(1f)
            val swell = 1f + motion.lift.value * growth
            val pull = Offset(motion.pullX.value, motion.pullY.value)
            scaleX = swell * (1f + abs(pull.x) / size.width.coerceAtLeast(1f) * 0.5f)
            scaleY = swell * (1f + abs(pull.y) / size.height.coerceAtLeast(1f) * 0.5f)
            translationX = pull.x
            translationY = pull.y
        }
}

/** Visual contrast fit to captured iOS 26.5 button glyphs, not an Apple opacity constant. */
internal fun glassPressedContentAlpha(heldAlpha: Float, lift: Float): Float =
    (1f + (heldAlpha.coerceIn(0f, 1f) - 1f) * lift.coerceIn(0f, 1f)).coerceIn(0f, 1f)

/** Original backgrounds disappear only when an actual glass host is available. */
@Composable
fun controlFill(classic: Color): Color =
    if (LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null) Color.Transparent else classic
