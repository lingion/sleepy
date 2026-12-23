package com.lingion.sleepy.ui.component.liquidglass

import android.graphics.Bitmap
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.kyant.backdrop.BackdropRenderOptions
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.lingion.sleepy.ui.component.ObserveCaptureWindow
import com.lingion.sleepy.ui.component.OpticalCaptureWindow
import com.lingion.sleepy.ui.component.captureNode
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** PixelCopy reads committed HWUI output: a software Canvas cannot prove RenderEffect behavior. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class LiquidGlassHazeRenderTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var surface: OpticalCaptureWindow

    private fun DrawScope.checkerboard(cellPx: Float) {
        var row = 0
        var y = 0f
        while (y < size.height) {
            var column = 0
            var x = 0f
            while (x < size.width) {
                drawRect(if ((row + column) % 2 == 0) Color.Black else Color.White,
                    Offset(x, y), Size(cellPx, cellPx))
                x += cellPx
                column++
            }
            y += cellPx
            row++
        }
    }

    private fun luma(pixel: Int): Float =
        (android.graphics.Color.red(pixel) + android.graphics.Color.green(pixel) + android.graphics.Color.blue(pixel)) / 3f

    private fun mean(bitmap: Bitmap, x0: Int, y0: Int, width: Int, height: Int): Float {
        var sum = 0f
        for (y in y0 until y0 + height) for (x in x0 until x0 + width) sum += luma(bitmap.getPixel(x, y))
        return sum / (width * height)
    }

    private fun highFrequency(bitmap: Bitmap, x0: Int, y0: Int, width: Int, height: Int): Float {
        var sum = 0f
        for (y in y0 until y0 + height) for (x in x0 until x0 + width - 1) {
            sum += abs(luma(bitmap.getPixel(x + 1, y)) - luma(bitmap.getPixel(x, y)))
        }
        return sum / ((width - 1) * height)
    }

    /** 贴着窗口原点时图集偏移最容易算错, 两个位置都要看。 */
    @Test fun hazeReadsTheBlurredSlotAndRestoresTheClearSourceAtBothPlacements() {
        val inset = mutableStateOf(80)
        val haze = mutableStateOf(0.0)
        val placementLayer = mutableStateOf(true)
        compose.setContent {
            ObserveCaptureWindow { surface = it }
            val context = LocalContext.current
            val backdrop = rememberCanvasBackdrop {
                checkerboard(4.dp.toPx())
            }
            Box(Modifier.padding(start = inset.value.dp, top = inset.value.dp)) {
            Box(Modifier.size(144.dp, 96.dp).background(Color.White).drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    liquidGlass(context, LiquidGlassStyle(
                        tint = Color.Transparent, blur = 0.0, haze = haze.value, hazeBlur = 8.0,
                        refraction = 0.0, bevel = 1.0, saturation = 1.0, brightness = 1.0,
                        rim = 0.0, endShade = 0.0, dispersion = 0.0, rimBlur = 0.0, hairline = 0.0,
                    ))
                },
                renderOptions = remember(placementLayer.value) { BackdropRenderOptions(placementLayer = placementLayer.value) },
            ).testTag("material"))
            }
        }
        for (dp in listOf(80, 0)) {
            compose.runOnIdle { inset.value = dp }
            val clear = compose.captureNode(surface, "material")
            compose.runOnIdle { haze.value = .72 }
            val hazy = compose.captureNode(surface, "material")
            compose.runOnIdle { placementLayer.value = false }
            compose.captureNode(surface, "material")
            compose.runOnIdle { placementLayer.value = true }
            compose.runOnIdle { haze.value = 0.0 }
            val restored = compose.captureNode(surface, "material")
            val margin = clear.height / 4
            val width = clear.width - margin * 2
            val height = clear.height - margin * 2
            val clearFrequency = highFrequency(clear, margin, margin, width, height)
            val hazeFrequency = highFrequency(hazy, margin, margin, width, height)
            val clearMean = mean(clear, margin, margin, width, height)
            val hazeMean = mean(hazy, margin, margin, width, height)
            val diagnostics = "clearFrequency=$clearFrequency hazeFrequency=$hazeFrequency clearMean=$clearMean hazeMean=$hazeMean " +
                "dimensions=${clear.width}x${clear.height} region=$margin,$margin,$width,$height"
            assertTrue("production haze must lower high-frequency detail: clear=$clearFrequency haze=$hazeFrequency",
                clearFrequency > 10f && hazeFrequency < clearFrequency * .45f)
            assertTrue("haze sampling must retain the backdrop's average luminance: $diagnostics", abs(hazeMean - clearMean) < 16f)
            var worstDifference = 0f
            for (y in margin until margin + height) for (x in margin until margin + width) {
                worstDifference = maxOf(worstDifference, abs(luma(clear.getPixel(x, y)) - luma(restored.getPixel(x, y))))
            }
            assertTrue("haze=0 must restore unchanged clear sampling, difference=$worstDifference", worstDifference <= 1f)
        }
    }
}
