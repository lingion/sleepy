package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop

internal val LocalGlassHost = compositionLocalOf<GlassHostState?> { null }
internal val LocalGlassDepth = compositionLocalOf { 1f }
internal val LocalGlassSourceContent = compositionLocalOf { false }

/**
 * Explicit source graph: ordinary source segments may be sampled only by later consumers.
 * Native content opts out of live scene recording and supplies a bitmap-only overlay scene.
 * The owning layout must declare depth at a boundary which owns its clip and transforms.
 */
class GlassHostState internal constructor(
    internal val sourceLayer: GraphicsLayer,
    internal val sceneLayer: GraphicsLayer,
    internal val graphicsContext: GraphicsContext,
    internal val captureLayers: Boolean,
) {
    internal var coordinates: LayoutCoordinates? = null
    internal var background by mutableStateOf(Color.Transparent)
    // Native functors must remain in the Window display list, never in retained glass passes.
    internal val nativeScenes = mutableStateListOf<GlassNativeWindowScene>()
    private val sources = mutableListOf<GlassSourceSegment>()
    internal var hasInlineSources by mutableStateOf(false)
        private set

    internal fun removeSource(segment: GlassSourceSegment) {
        sources.remove(segment)
        hasInlineSources = sources.firstOrNull()?.let { it.depth < 1f } == true
    }

    internal fun addSource(segment: GlassSourceSegment) {
        // Maintain stable order at registration instead of sorting for every sampled pane.
        val index = sources.indexOfFirst { it.depth > segment.depth }
        if (index < 0) sources.add(segment) else sources.add(index, segment)
        if (segment.depth < 1f) hasInlineSources = true
    }

    internal var version by mutableIntStateOf(0)
    internal var sceneVersion by mutableIntStateOf(0)
    internal val overlayBackdrop: Backdrop = object : Backdrop {
        override val isCoordinatesDependent = true
        override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
            sceneVersion
            val target = coordinates?.takeIf { it.isAttached } ?: return
            val root = this@GlassHostState.coordinates?.takeIf { it.isAttached } ?: return
            val matrix = Matrix()
            if (transformBetween(root, target, matrix)) {
                withTransform({ transform(matrix) }) { drawLayer(sceneLayer) }
            }
        }
    }
    private val backdrops = mutableMapOf<Float, Backdrop>()
    private val bands = listOf(false, true).flatMap { overlay ->
        listOf(2.5f, 12f, 16f).map { GlassFilterBand(it, overlay) }
    }
    internal val activeBands = mutableStateListOf<GlassFilterBand>()
    private var sceneReaders by mutableIntStateOf(0)
    internal val needsScene: Boolean get() = captureLayers || sceneReaders > 0 || activeBands.any { it.overlay }

    @Composable
    internal fun rememberOverlayBackdrop(): Backdrop {
        DisposableEffect(this) {
            sceneReaders++
            onDispose { sceneReaders-- }
        }
        return overlayBackdrop
    }

    @Composable
    internal fun rememberFilterBand(depth: Float, overlay: Boolean, radiusDp: Float): GlassFilterBand? {
        if (android.os.Build.VERSION.SDK_INT < 31 || (!overlay && depth != 1f)) return null
        val band = bands.firstOrNull { it.overlay == overlay && it.radiusDp == radiusDp } ?: return null
        DisposableEffect(this, band) {
            if (band.retain()) activeBands.add(band)
            onDispose {
                if (band.release(graphicsContext)) activeBands.remove(band)
            }
        }
        return band
    }

    internal fun changed() { Snapshot.withoutReadObservation { version++ } }

    internal fun DrawScope.drawPrefix(depth: Float, target: LayoutCoordinates) {
        version
        drawRect(background)
        for (segment in sources) {
            if (segment.depth >= depth) break
            val source = segment.coordinates?.takeIf { it.isAttached } ?: continue
            val matrix = Matrix()
            if (transformBetween(source, target, matrix)) {
                val visible = try { target.localBoundingBoxOf(source, clipBounds = true) }
                    catch (_: IllegalArgumentException) { null }
                if (visible != null) {
                    clipRect(visible.left, visible.top, visible.right, visible.bottom) {
                        withTransform({ transform(matrix) }) { drawLayer(segment.layer) }
                    }
                } else {
                    // Cross-window coordinates: source owns its recorded clipping boundary.
                    withTransform({ transform(matrix) }) { drawLayer(segment.layer) }
                }
            }
        }
    }

    internal fun backdropAt(depth: Float): Backdrop = backdrops.getOrPut(depth) {
        object : Backdrop {
            override val isCoordinatesDependent = true
            override fun DrawScope.drawBackdrop(
                density: Density, coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                val target = coordinates?.takeIf { it.isAttached } ?: return
                with(this@GlassHostState) { drawPrefix(depth, target) }
            }
        }
    }
}

internal class GlassSourceSegment(val depth: Float, val layer: GraphicsLayer) {
    var coordinates: LayoutCoordinates? = null
}

/** Set captureLayers only when an external reader needs both the raw prefix and complete scene. */
@Composable
fun rememberGlassHostState(captureLayers: Boolean = false): GlassHostState {
    val source = rememberGraphicsLayer()
    val scene = rememberGraphicsLayer()
    val context = LocalGraphicsContext.current
    return remember(source, scene, context, captureLayers) {
        GlassHostState(source, scene, context, captureLayers)
    }
}

@Composable
fun GlassHost(
    modifier: Modifier = Modifier,
    state: GlassHostState? = null,
    enabled: Boolean = true,
    background: Color = androidx.compose.material3.MaterialTheme.colorScheme.background,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = if (enabled) state ?: rememberGlassHostState() else null
    host?.background = background
    CompositionLocalProvider(
        LocalGlassHost provides host,
        LocalGlassMaterialBackdrop provides null,
    ) {
        Box(if (host == null) modifier else modifier.recordGlassHost(host), content = content)
    }
}

// Observe demand in the draw phase. Opening a popup must wake an otherwise static page.
private fun Modifier.recordGlassHost(state: GlassHostState): Modifier =
    onGloballyPositioned { state.coordinates = it }.drawWithContent {
        val bands = state.activeBands.toList()
        val root = state.coordinates
        if (state.needsScene && root?.isAttached == true) {
            val native = state.nativeScenes.lastOrNull()
            if (native == null) {
                recordGlassLayer(state.sceneLayer) { this@drawWithContent.drawContent() }
                drawLayer(state.sceneLayer)
            } else {
                // Never record native functors. Only completed pixels enter the popup scene.
                drawContent()
                recordGlassLayer(state.sceneLayer) {
                    drawRect(state.background)
                    native.drawWindow(this, root)
                }
            }
            Snapshot.withoutReadObservation { state.sceneVersion++ }
        } else {
            drawContent()
        }
        if (root?.isAttached != true || (!state.captureLayers && bands.isEmpty())) return@drawWithContent
        // A constant background is invariant under a clamped Gaussian blur.
        val hasSources = state.hasInlineSources
        if (state.captureLayers || (hasSources && bands.any { !it.overlay })) {
            state.background // Invalidate the prefix on theme changes, not on its own draw writes.
            recordGlassLayer(state.sourceLayer) {
                Snapshot.withoutReadObservation { with(state) { drawPrefix(1f, root) } }
            }
        }
        Snapshot.withoutReadObservation {
            bands.forEach { it.update(this@drawWithContent, state, hasSources) }
        }
    }

/**
 * Declare pane-free ordinary drawing. Place this boundary outside its own clip/opacity so the
 * recorded segment retains that compositing. Sources must never contain optical consumers.
 */
@Composable
fun GlassBackground(
    depth: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    require(depth.isFinite()) { "Source depth must be finite" }
    check(!LocalGlassSourceContent.current) { "Nested glass sources would record content twice" }
    val host = LocalGlassHost.current
    val sourceModifier = if (host == null) modifier else modifier.recordGlassBackground(host, depth)
    CompositionLocalProvider(LocalGlassSourceContent provides (host != null)) {
        Box(sourceModifier, content = content)
    }
}

@Composable
private fun Modifier.recordGlassBackground(host: GlassHostState, depth: Float): Modifier {
    val layer = rememberGraphicsLayer()
    val segment = remember(host, depth, layer) { GlassSourceSegment(depth, layer) }
    DisposableEffect(host, segment) {
        host.addSource(segment)
        host.changed()
        onDispose { host.removeSource(segment); host.changed() }
    }
    return onGloballyPositioned { segment.coordinates = it }.drawWithContent {
        recordGlassLayer(layer) { this@drawWithContent.drawContent() }
        drawLayer(layer)
        host.changed()
    }
}

internal fun transformBetween(producer: LayoutCoordinates, consumer: LayoutCoordinates, output: Matrix): Boolean {
    output.reset()
    return try {
        consumer.transformFrom(producer, output)
        true
    } catch (_: IllegalArgumentException) {
        val origin = consumer.screenToLocal(producer.localToScreen(Offset.Zero))
        val x = consumer.screenToLocal(producer.localToScreen(Offset(1f, 0f)))
        val y = consumer.screenToLocal(producer.localToScreen(Offset(0f, 1f)))
        if (listOf(origin.x, origin.y, x.x, x.y, y.x, y.y).any { !it.isFinite() }) return false
        output[0, 0] = x.x - origin.x; output[0, 1] = x.y - origin.y
        output[1, 0] = y.x - origin.x; output[1, 1] = y.y - origin.y
        output[3, 0] = origin.x; output[3, 1] = origin.y
        true
    }
}

/** A popup publishes its complete scene for later popup windows, never for itself. */
internal val LocalGlassPopupScene = compositionLocalOf<GlassHostState?> { null }
internal val LocalGlassOverlaySamplingHost = compositionLocalOf<GlassHostState?> { null }

internal fun Modifier.recordGlassPopupScene(state: GlassHostState): Modifier =
    recordGlassHost(state)
