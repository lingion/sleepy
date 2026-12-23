package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathIterator
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kyant.shapes.Capsule
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 悬浮导航底板: 裁剪轮廓、着色器里的精确轮廓、光学缓存三者必须始终描述同一个形状。
 * androidx.graphics.path 只有设备上的原生库, 本机单元测试读不了路径段。 */
@RunWith(AndroidJUnit4::class)
class DockPlatterContourTest {
    @Test fun everyKyantSegmentReachesTheExactUniformsWithoutChangingTheClip() {
        val sizeDp = Size(287.25f, 61.75f)
        for (density in listOf(1f, 2.975f)) for (direction in LayoutDirection.entries) {
            val sizePx = sizeDp * density
            val fixture = fixture(DockPlatterShape(), sizePx, density, direction)
            val original = Capsule().createOutline(sizePx, direction, Density(density)) as Outline.Generic
            val points = segments(fixture.outline.path)
            assertEquals("附加光学信息不能改动裁剪路径", segments(original.path), points)
            val packed = checkNotNull(fixture.exact.pack(density))
            assertEquals(listOf(16f, 2f, LINE_MASK.toFloat()), listOf(packed[4], packed[6], packed[7]))
            assertEquals(points.first().second.map { it / density }, packed.take(2))
            val drawn = points.drop(1)
            assertEquals(16, drawn.size)
            drawn.forEachIndexed { index, (type, values) ->
                val end = 8 + index * 8 + 6
                assertEquals("第 $index 段是否直线", type != PathSegment.Type.Cubic, LINE_MASK and (1 shl index) != 0)
                // Close 没有坐标, 它代表回到起点的那条顶边
                val expected = if (type == PathSegment.Type.Close) packed.take(2) else values.map { it / density }
                assertEquals("第 $index 段", expected, packed.slice(end - expected.size until end))
            }
            val uniforms = uniforms(fixture)
            assertEquals("必须走精确轮廓, 不能退回圆角矩形", 4f, uniforms.getValue("uOutlined")[0], 0f)
            assertArrayEquals(packed, uniforms.getValue("uExact1"), 0f)
        }
    }

    @Test fun cachedOpticsAreReusedOnlyForTheirOwnOutlineAndGeometry() {
        val shape = DockPlatterShape()
        val size = Size(753.5f, 170.5f)
        val first = fixture(shape, size, 2.75f)
        val radial = checkNotNull(first.cache.matchingProfile(first.cache.path, first.exact))
        val again = fixture(shape, size, 2.75f)
        assertSame(first.outline, again.outline)
        assertSame(first.cache, again.cache)
        assertSame(radial, again.cache.matchingProfile(again.cache.path, again.exact))
        val glow = LiquidGlassGlow(Offset(76f, 28f), reach = 90.0, strength = 0.7, wash = 0.15)
        assertSameUniforms(uniforms(first, glow = glow), uniforms(first, glow = glow, cached = first.cache))
        assertFalse("缓存不能冻结按压光斑", uniforms(first, cached = first.cache).getValue("uGlow")
            .contentEquals(uniforms(first, glow = glow, cached = first.cache).getValue("uGlow")))

        for ((name, changed) in listOf(
            "尺寸" to fixture(shape, Size(849.75f, 170.5f), 2.75f), "密度" to fixture(shape, size, 2f),
            "方向" to fixture(shape, size, 2.75f, LayoutDirection.Rtl),
        )) {
            assertNotSame(name, first.cache, changed.cache)
            val bounds = changed.cache.path.getBounds()
            assertEquals(name, changed.sizePx.width / changed.density, bounds.width, .001f)
            assertEquals(name, bounds.center, checkNotNull(changed.cache.matchingProfile(changed.cache.path, changed.exact)).center)
        }
        fixture(shape, Size(900f, 170.5f), 2.75f) // 超出容量, 最早的一份被淘汰
        val recreated = fixture(shape, size, 2.75f)
        assertNotSame(first.cache, recreated.cache)
        assertSameUniforms(uniforms(first), uniforms(recreated, cached = recreated.cache))

        // 别人的路径或描述拿不到这份缓存, 结果与不带缓存一致
        val foreign = fixture(DockPlatterShape(), size, 2.75f)
        val copy = Path().apply { addPath(first.cache.path) }
        assertNull(shape.exactContoursFor(Outline.Generic(first.outline.path)))
        assertNull(first.cache.matchingProfile(first.cache.path, null))
        assertSameUniforms(uniforms(first, outline = copy), uniforms(first, outline = copy, cached = first.cache))
        assertSameUniforms(uniforms(first, exact = listOf(foreign.exact)),
            uniforms(first, exact = listOf(foreign.exact), cached = first.cache))
    }

    @Test fun unmeasuredAndRoundPlattersHaveNoExactContour() {
        val shape = DockPlatterShape()
        for (size in listOf(Size.Unspecified, Size.Zero, Size(-1f, 62f))) {
            assertNull("$size", shape.opticalPath(size, LayoutDirection.Ltr, Density(1f)))
        }
        for (density in listOf(Float.NaN, 0f)) {
            assertNull("$density", shape.opticalPath(Size(274f, 62f), LayoutDirection.Ltr, Density(density)))
        }
        val circle = shape.createOutline(Size(62f, 62f), LayoutDirection.Ltr, Density(1f))
        assertTrue(circle is Outline.Rounded)
        assertNull(shape.exactContoursFor(circle))
        assertNull(shape.opticalPath(Size(62f, 62f), LayoutDirection.Ltr, Density(1f)))
    }

    @Test fun pathReaderKeepsLinesAndRejectsShapesTheShaderCannotDescribe() {
        fun shape(vararg points: Pair<Float, Float>, close: Boolean = true) = Path().apply {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
            if (close) close()
        }
        fun polygon(vertices: Int) = shape(*Array(vertices) {
            val angle = it * 2.0 * Math.PI / vertices
            (50.0 + 45.0 * cos(angle)).toFloat() to (50.0 + 45.0 * sin(angle)).toFloat()
        })
        val box = arrayOf(0f to 0f, 100f to 0f, 100f to 50f, 0f to 50f)
        for ((path, count) in listOf(shape(*box) to 4, polygon(17) to 17)) {
            val packed = checkNotNull(checkNotNull(LiquidGlassExactContour.fromPath(path)).pack(1f))
            assertEquals(listOf(count.toFloat(), ((1 shl count) - 1).toFloat()), listOf(packed[4], packed[7]))
        }
        for ((name, path) in listOf(
            "超过容量" to polygon(18), "逆时针" to shape(*box.reversedArray()), "未闭合" to shape(*box, close = false),
            "两块" to shape(*box).apply { addPath(shape(120f to 0f, 220f to 0f, 220f to 50f, 120f to 50f)) },
            "二次曲线" to Path().apply { moveTo(0f, 0f); quadraticTo(50f, -10f, 100f, 0f); lineTo(100f, 50f); lineTo(0f, 50f); close() },
            "圆锥曲线" to Path().apply { addOval(Rect(0f, 0f, 100f, 50f)) },
        )) assertNull(name, LiquidGlassExactContour.fromPath(path))
    }

    private class Fixture(val sizePx: Size, val density: Float, val outline: Outline.Generic,
        val cache: LiquidGlassCachedOutlineProfile, val exact: LiquidGlassExactContour)

    private fun fixture(shape: DockPlatterShape, sizePx: Size, density: Float, direction: LayoutDirection = LayoutDirection.Ltr): Fixture {
        val outline = shape.createOutline(sizePx, direction, Density(density)) as Outline.Generic
        return Fixture(sizePx, density, outline, checkNotNull(shape.opticalProfile(sizePx, direction, Density(density))),
            checkNotNull(shape.exactContoursFor(outline)).single())
    }

    private fun uniforms(f: Fixture, cached: LiquidGlassCachedOutlineProfile? = null, glow: LiquidGlassGlow = LiquidGlassGlow.None,
        outline: Path = f.cache.path, exact: List<LiquidGlassExactContour> = listOf(f.exact),
    ): Map<String, FloatArray> = LiquidGlassShader.build(
        size = f.sizePx / f.density, corners = LiquidGlassCornerRadii(31f, 31f, 31f, 31f), style = LiquidGlassStyle(Color.White),
        glow = glow, density = f.density, atlasSizePx = f.sizePx,
        sampling = LiquidGlassShader.sampling(Offset.Zero, f.density, Rect(Offset.Zero, f.sizePx)),
        outline = outline, exactContours = exact, cachedOutlineProfile = cached,
    )

    private fun assertSameUniforms(expected: Map<String, FloatArray>, actual: Map<String, FloatArray>) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (name, values) -> assertArrayEquals(name, values, actual.getValue(name), 0f) }
    }

    /** 每段的类型与新增坐标(不含起点)。 */
    private fun segments(path: Path): List<Pair<PathSegment.Type, List<Float>>> {
        val iterator = PathIterator(path, PathIterator.ConicEvaluation.AsConic)
        val points = FloatArray(8)
        return buildList {
            while (iterator.hasNext()) {
                val type = iterator.next(points)
                add(type to when (type) {
                    PathSegment.Type.Move -> points.slice(0..1)
                    PathSegment.Type.Line -> points.slice(2..3)
                    PathSegment.Type.Cubic -> points.slice(2..7)
                    PathSegment.Type.Close -> emptyList()
                    else -> error("Kyant 胶囊换了线段类型: $type")
                })
            }
        }
    }

    private companion object { const val LINE_MASK = 0x8888 }
}
