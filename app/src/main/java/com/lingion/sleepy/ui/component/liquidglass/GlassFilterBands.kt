package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.Backdrop

/** One host/prefix/sigma resource, never a per-button fullscreen blur. */
internal class GlassFilterBand(
    val radiusDp: Float,
    val overlay: Boolean,
) {
    private class Layers(context: GraphicsContext) {
        val filtered = context.createGraphicsLayer()
        val published = context.createGraphicsLayer().apply {
            compositingStrategy = CompositingStrategy.Offscreen
        }
        var density = 0f
        var version = -1
        var background = Color.Unspecified
        var direction = LayoutDirection.Ltr
    }

    private var users = 0
    private var layers by mutableStateOf<Layers?>(null)
    internal val hasLayers get() = layers != null
    var ready by mutableStateOf(false)
        private set

    fun retain(): Boolean = ++users == 1

    fun release(context: GraphicsContext): Boolean {
        check(users > 0)
        if (--users != 0) return false
        ready = false
        releaseLayers(context)
        return true
    }

    private fun releaseLayers(context: GraphicsContext) {
        val pair = layers ?: return
        context.releaseGraphicsLayer(pair.published)
        context.releaseGraphicsLayer(pair.filtered)
        layers = null
    }

    fun update(scope: DrawScope, host: GlassHostState, hasSources: Boolean) {
        if (scope.size.width <= 0f || scope.size.height <= 0f) return
        if (!overlay && !hasSources) {
            releaseLayers(host.graphicsContext)
            ready = true
            return
        }
        val version = if (overlay) host.sceneVersion else host.version
        val source = if (overlay) host.sceneLayer else host.sourceLayer
        val pair = layers ?: Layers(host.graphicsContext).also { layers = it }
        val filtered = pair.filtered
        val published = pair.published
        if (pair.density != scope.density) {
            pair.density = scope.density
            val radius = radiusDp * scope.density
            filtered.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        } else if (pair.version == version && published.size == source.size &&
            pair.background == host.background && pair.direction == scope.layoutDirection
        ) {
            return
        }
        with(scope) {
            recordGlassLayer(filtered) { drawLayer(source) }
            recordGlassLayer(published) { drawLayer(filtered) }
        }
        pair.version = version
        pair.background = host.background
        pair.direction = scope.layoutDirection
        ready = true
    }

    fun backdrop(host: GlassHostState): Backdrop = object : Backdrop {
        override val isCoordinatesDependent = true
        override fun DrawScope.drawBackdrop(
            density: Density, coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?,
        ) {
            val published = layers?.published
            if (!ready || published == null) {
                val raw = if (overlay) host.overlayBackdrop else host.backdropAt(1f)
                with(raw) { drawBackdrop(density, coordinates, layerBlock) }
                return
            }
            if (overlay) host.sceneVersion else host.version
            val root = host.coordinates?.takeIf { it.isAttached } ?: return
            val target = coordinates?.takeIf { it.isAttached } ?: return
            val matrix = Matrix()
            if (transformBetween(root, target, matrix)) {
                withTransform({ transform(matrix) }) { drawLayer(published) }
            }
        }
    }
}
