package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Kotlin 装配的 uniform 与 AGSL 声明之间的契约；任何一侧单独改动都只会在运行时抛异常或静默画错。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiquidGlassShaderContractTest {
    private val sampleStyle = LiquidGlassStyle(
        tint = Color(0x33FFFFFF), contrast = .2, blur = 2.5, haze = .4, refraction = 60.0, bevel = 20.0,
        saturation = 1.5, brightness = 1.0, rim = .6, rimWidth = 1.3, hairline = .12,
    )
    private val sampling = LiquidGlassShader.sampling(
        originPx = Offset(12f, 8f), texelsPerDp = 2f, clampPx = Rect(0f, 0f, 320f, 64f),
    )

    private fun build(
        style: LiquidGlassStyle = sampleStyle,
        outline: Path? = null,
        goo: LiquidGlassShader.Goo? = null,
        rim: LiquidGlassRim? = null,
        haze: Boolean = false,
    ): Map<String, FloatArray> = LiquidGlassShader.build(
        size = Size(120f, 40f),
        corners = LiquidGlassCornerRadii(12f, 12f, 12f, 12f),
        style = style,
        originPx = Offset(30f, 400f),
        density = 2.75f,
        stretch = 1f,
        atlasSizePx = Size(320f, 64f),
        sampling = sampling,
        hazeSampling = if (haze) sampling else null,
        outline = outline,
        goo = goo,
        rim = rim,
        veil = Color(0x11223344),
    )

    /** 除 [names] 外，两次装配的其余 uniform 必须逐位相同。 */
    private fun assertOnlyChanged(expected: Map<String, FloatArray>, actual: Map<String, FloatArray>, vararg names: String) {
        assertEquals(expected.keys, actual.keys)
        expected.filterKeys { it !in names }.forEach { (name, values) ->
            assertArrayEquals(name, values, actual.getValue(name), 0f)
        }
    }

    @Test
    fun declaredUniformsSizeTableAndPackedValuesAgree() {
        val agsl = RuntimeEnvironment.getApplication().assets
            .open("shaders/liquid_glass.agsl").bufferedReader().use { it.readText() }
        val declared = Regex(
            """^uniform\s+(float2|float3|float4|float)\s+(\w+)\s*(?:\[\s*(\d+)\s*])?\s*;""", RegexOption.MULTILINE,
        ).findAll(agsl).associate { match ->
            val (type, name, length) = match.destructured
            name to (type.removePrefix("float").ifEmpty { "1" }.toInt() * (length.ifEmpty { "1" }.toInt()))
        }
        assertTrue(declared.isNotEmpty())
        assertEquals(declared, LiquidGlassShader.SIZES)
        build().forEach { (name, values) -> assertEquals(name, declared[name], values.size) }
    }

    @Test
    fun frameAndLookValuesKeepTheirPackedOrder() {
        val values = build()
        mapOf(
            "uFrame" to floatArrayOf(-30f / 2.75f, -400f / 2.75f, 1f / 2.75f, 1f / 2.75f),
            "uShape" to floatArrayOf(120f, 40f, 20f, 2.5f),
            "uOptics" to floatArrayOf(60f, 1.5f, 1f),
            "uLight" to floatArrayOf(.6f, 1.3f, 0f),
            "uTint" to floatArrayOf(1f, 1f, 1f, .2f),
        ).forEach { (name, expected) -> assertArrayEquals(name, expected, values.getValue(name), 1e-6f) }
        assertEquals(.12f, values.getValue("uEdge")[0], 1e-6f)
        assertEquals("contrast shares uGlow", .2f, values.getValue("uGlow")[3], 1e-6f)
        assertEquals("side hairline falls back to hairline", .12f, values.getValue("uRim")[3], 1e-6f)
        assertEquals("straight alpha", 0x11 / 255f, values.getValue("uVeil")[3], 1e-6f)
    }

    @Test
    fun samplingMapsPaneDpOntoTexturePixelsAndHazeHasItsOwnSentinel() {
        val scale = floatArrayOf(-6f, -4f, .5f, .5f)
        val clamp = floatArrayOf(.5f, .5f, 319.5f, 63.5f)
        assertArrayEquals(scale + clamp, sampling, 1e-6f)
        val present = build(haze = true)
        assertArrayEquals(scale, present.getValue("uHazeSample"), 1e-6f)
        assertArrayEquals(clamp, present.getValue("uHazeClamp"), 1e-6f)
        assertEquals(.4f, present.getValue("uHaze").single(), 1e-6f)
        val absent = build()
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), absent.getValue("uHazeSample"), 0f)
        assertArrayEquals(FloatArray(4), absent.getValue("uHazeClamp"), 0f)
        assertEquals(0f, absent.getValue("uHaze").single(), 0f)
    }

    /** 着色器里会除以这些宽度：非有限、非正或转成 Float 后塌缩的值必须整组归零。 */
    @Test
    fun optionalProfilesBindOnlyTheirOwnUniformsAndInvalidSupportsAreDisabled() {
        val baseline = build()
        fun check(name: String, vararg cases: Pair<LiquidGlassStyle, FloatArray>) {
            assertArrayEquals("$name defaults off", FloatArray(baseline.getValue(name).size), baseline.getValue(name), 0f)
            cases.forEachIndexed { index, (style, expected) ->
                val actual = build(style)
                assertArrayEquals("$name case $index", expected, actual.getValue(name), 0f)
                assertOnlyChanged(baseline, actual, name, "${name}Blend")
            }
        }
        val off = floatArrayOf(0f, 0f)

        fun dispersion(width: Double, blend: Double = 1.0) =
            sampleStyle.copy(dispersionProfile = LiquidGlassDispersionProfile(width, blend))
        check("uDispersionProfile",
            dispersion(6.5) to floatArrayOf(6.5f, 1f), dispersion(64.0, .25) to floatArrayOf(32f, .25f),
            dispersion(-1.0) to off, dispersion(Double.NaN) to off, dispersion(Double.POSITIVE_INFINITY) to off,
            dispersion(1e-10) to off, dispersion(6.5, Double.NaN) to floatArrayOf(6.5f, 0f))

        fun shoulder(width: Double, blend: Double = 1.0) =
            sampleStyle.copy(refractionShoulder = LiquidGlassRefractionShoulder(width, blend))
        check("uRefractionShoulder",
            shoulder(7.5, .5) to floatArrayOf(7.5f, .5f), shoulder(0.0) to off, shoulder(1e-10) to off,
            shoulder(Double.NaN) to off, shoulder(Double.POSITIVE_INFINITY) to off,
            shoulder(7.5, Double.NaN) to off, shoulder(7.5, Double.NEGATIVE_INFINITY) to off)

        fun edgeFrost(width: Double, blur: Double) = sampleStyle.copy(edgeFrostWidth = width, edgeFrostBlur = blur)
        check("uEdgeFrost",
            edgeFrost(1.5, 14.0) to floatArrayOf(1.5f, 14f), edgeFrost(100.0, 100.0) to floatArrayOf(8f, 32f),
            edgeFrost(-1.0, -1.0) to off, edgeFrost(Double.NaN, Double.POSITIVE_INFINITY) to off)

        fun lateral(gain: Double) = sampleStyle.copy(lateralRefractionGain = gain)
        check("uLateralRefractionGain",
            lateral(.45) to floatArrayOf(.45f), lateral(1.0) to floatArrayOf(.5f), lateral(-1.0) to floatArrayOf(0f),
            lateral(Double.NaN) to floatArrayOf(0f), lateral(Double.POSITIVE_INFINITY) to floatArrayOf(0f))

        val band = LiquidGlassFrostBand(1.5, 7.0, .5, 1.1)
        val bound = sampleStyle.copy(frostBand = band)
        check("uFrostBand", bound to floatArrayOf(1.5f, 7f, .5f, 1.1f),
            *listOf(band.copy(startDp = -1.0), band.copy(endDp = 33.0), band.copy(endDp = 1.6),
                band.copy(featherDp = Double.MIN_VALUE), band.copy(blurDp = Double.NaN),
                band.copy(blend = Double.POSITIVE_INFINITY),
            ).map { sampleStyle.copy(frostBand = it) to FloatArray(4) }.toTypedArray())
        assertEquals(1f, build(bound).getValue("uFrostBandBlend").single(), 0f)
        assertEquals(0f, baseline.getValue("uFrostBandBlend").single(), 0f)
    }

    @Test
    fun analyticStrokeOptInKeepsEveryOtherUniformAndFadesWithTheRim() {
        val rim = LiquidGlassRim(side = .2, corner = .1, flat = .06, shine = .16)
        val baseline = build(rim = rim)
        assertArrayEquals(FloatArray(4), baseline.getValue("uContourStroke"), 0f)
        val analytic = build(rim = rim.copy(analyticStroke = true))
        assertArrayEquals(floatArrayOf(.2f, .1f, .06f), analytic.getValue("uContourStroke").copyOf(3), 0f)
        assertOnlyChanged(baseline, analytic, "uContourStroke")
        val gone = build(rim = rim.copy(analyticStroke = true).scale(0.0))
        assertArrayEquals(FloatArray(3), gone.getValue("uContourStroke").copyOf(3), 0f)
    }

    @Test
    fun onlyTheSheetFloorBrightensTheUnlitSideOfTheRim() {
        assertTrue(build(rim = LiquidGlassRim.sheet()).getValue("uShineLit").last() > 0f)
        for (dark in listOf(false, true)) for (rim in listOf(LiquidGlassRim.menu(dark), LiquidGlassRim.alert(dark))) {
            assertEquals("dark=$dark", 0f, build(rim = rim).getValue("uShineLit").last(), 0f)
        }
    }

    @Test
    fun outlineAndGooSelectTheirOwnContourPath() {
        val path = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, 120f, 40f), CornerRadius(8f, 8f))) }
        val goo = LiquidGlassShader.Goo(listOf(Rect(0f, 0f, 60f, 40f)), listOf(.5), 12.0)
        assertEquals(listOf(0f, 1f, 2f), listOf(build(), build(outline = path), build(outline = path, goo = goo))
            .map { it.getValue("uOutlined").single() })
    }

    @Test
    fun dockSlotsKeepFullResolutionAndFitTheAllocatedShortAxis() {
        val pane = Size(822f, 186f)
        val atlas = LiquidGlassShader.hazeAtlas(pane, Offset.Zero, 46.8f, 0f)
        assertEquals(pane, atlas.clearBoundsPx.size)
        assertEquals(pane, atlas.hazeBoundsPx.size)
        assertEquals(atlas.clearBoundsPx.bottom, atlas.hazeBoundsPx.top, 0f)
        assertTrue(atlas.hazeBoundsPx.right <= atlas.sizePx.width)
        assertTrue(atlas.hazeBoundsPx.bottom <= atlas.sizePx.height)
        assertTrue("Gaussian needs its surrounding source before packing", atlas.paddingPx >= 46.8f * 3f)
        assertTrue("short-axis packing must avoid a second Dock-width allocation", atlas.sizePx.width < pane.width * 1.5f)
    }

    @Test
    fun hazeAccountsForBlurAlreadyHeldByTheSourceWithoutBlurringClear() {
        val atlas = LiquidGlassShader.hazeAtlas(Size(64f, 160f), Offset(7f, 11f), 10f, 6f)
        assertEquals(8f, atlas.remainingBlurPx, 0f)
        assertEquals(Offset(7f + atlas.paddingPx, 11f + atlas.paddingPx), atlas.sourceOriginPx)
        assertEquals(atlas.clearBoundsPx.right, atlas.hazeBoundsPx.left, 0f)
        val clear = LiquidGlassShader.sampling(Offset.Zero, 2f, atlas.clearBoundsPx)
        val haze = LiquidGlassShader.sampling(atlas.hazeBoundsPx.topLeft, 2f, atlas.hazeBoundsPx)
        assertEquals(0f, clear[0], 0f)
        assertEquals(-atlas.hazeBoundsPx.left / 2f, haze[0], 0f)
        assertEquals(clear[2], haze[2], 0f)
    }
}
