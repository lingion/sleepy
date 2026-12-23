package com.lingion.sleepy.ui.component.liquidglass

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.BackdropRenderOptions
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.lingion.sleepy.ui.component.ObserveCaptureWindow
import com.lingion.sleepy.ui.component.OpticalCaptureWindow
import com.lingion.sleepy.ui.component.captureNode
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Same-node provider replacement, observed through real effects and production GPU output. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class LiquidGlassDynamicShapeRenderTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var surface: OpticalCaptureWindow

    /** 旧实现会一直沿用第一次的形状; 尺寸不变时只有像素能看出来。 */
    @Test fun retainedConsumerReplacesShapeProviderAtFixedSizeForEffectsAndGpuCorners() {
        val phase = mutableStateOf(0)
        val narrow: Shape = AbsoluteRoundedCornerShape(4.dp)
        val rounded: Shape = AbsoluteRoundedCornerShape(40.dp)
        val receivers = mutableSetOf<BackdropEffectScope>()
        val failures = mutableListOf<String>()
        var density = 0f
        compose.setContent {
            ObserveCaptureWindow { surface = it }
            density = LocalDensity.current.density
            val context = LocalContext.current
            val expectedShape = if (phase.value == 1) rounded else narrow
            val backdrop = rememberCanvasBackdrop {
                drawRect(when (phase.value) { 0 -> Color.Red; 1 -> Color.Green; else -> Color.Blue })
            }
            val options = remember { BackdropRenderOptions(placementLayer = false) }
            Box(Modifier.background(Color.Black).padding(12.dp)) {
                // 形状必须在本次组合里取好; 在 lambda 里直接读 phase 会掩盖旧形状残留。
                Box(Modifier.size(128.dp, 96.dp).drawBehind { phase.value }
                    .drawPlainBackdrop(backdrop = backdrop, shape = { expectedShape }, effects = {
                        receivers += this
                        if (shape !== expectedShape) failures += "effects still see the previous shape"
                        // 不透明白色与红绿蓝来源不同, 可区分完整着色器和退化路径。
                        liquidGlass(context, LiquidGlassStyle(tint = Color.White,
                            contrast = 0.0, blur = 0.0, haze = 0.0, refraction = 0.0, bevel = 1.0,
                            saturation = 1.0, brightness = 1.0, rim = 0.0, endShade = 0.0,
                            dispersion = 0.0, rimBlur = 0.0, hairline = 0.0))
                    }, renderOptions = options).testTag("dynamic-shape-consumer"))
            }
        }
        for (index in 0..2) {
            compose.runOnIdle { phase.value = index }
            val bitmap = compose.captureNode(surface, "dynamic-shape-consumer")
            try { inspectPixels(bitmap, density, index, failures) } finally { bitmap.recycle() }
        }
        assertEquals("the same consumer node must be retained", 1, receivers.size)
        assertTrue("Retained backdrop shape mismatch: ${failures.joinToString()}", failures.isEmpty())
    }

    private fun inspectPixels(bitmap: Bitmap, density: Float, phase: Int, failures: MutableList<String>) {
        val near = floor(7f * density).toInt()
        val right = bitmap.width - 1 - near
        val bottom = bitmap.height - 1 - near
        val corners = listOf(near to near, right to near, right to bottom, near to bottom)
        val inside = listOf(bitmap.width / 2 to bitmap.height / 2, bitmap.width / 2 to near,
            right to bitmap.height / 2, bitmap.width / 2 to bottom, near to bitmap.height / 2)
        (corners + inside).forEach { (x, y) ->
            // 离角 7dp 的点在 4dp 圆角内、在 40dp 圆角外, 两边都有 3dp 以上余量。
            val white = phase != 1 || (x to y) in inside
            val pixel = bitmap.getPixel(x, y)
            val rgb = listOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
            if (!rgb.all { if (white) it >= 240 else it <= 16 }) failures += "phase$phase ($x,$y): expectedWhite=$white rgb=$rgb"
        }
    }
}
