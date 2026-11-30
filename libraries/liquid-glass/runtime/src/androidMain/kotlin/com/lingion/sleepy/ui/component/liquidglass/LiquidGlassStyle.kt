package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.shadow.Shadow
import material.Hct

/** Explicit experimental pane-luma thresholds; they are not measured UIKit constants. */
data class DockToneThresholds(val low: Double, val high: Double) {
    init {
        require(low.isFinite() && high.isFinite() && low in 0.0..1.0 && high in 0.0..1.0)
        require(high.toFloat() > low.toFloat()) { "Dock tone thresholds must remain ordered in float32" }
    }
}

/** Explicit low-tone candidate in linear sRGB; the high branch keeps its gamma affine response. */
data class DockDarkLowToneResponse(
    val linearIntercept: Double,
    val linearGain: Double,
    val transition: DockToneThresholds,
    val blend: Double = 1.0,
) {
    init {
        require(linearIntercept.isFinite() && linearIntercept in 0.0..1.0)
        require(linearGain.isFinite() && linearGain in 0.0..8.0)
        require(blend.isFinite() && blend in 0.0..1.0)
    }
}

/**
 * Signed material-space bright rim, decaying directly from the actual contour.
 * Coefficients are explicit calibration inputs, not a white highlight or a
 * physical thickness. The existing angular facing remains an uncalibrated
 * extension away from the measured straight top edge.
 */
data class DockBrightRimResponse(
    val widthDp: Double,
    val intercept: Double,
    val lumaGain: Double,
    val chromaGain: Double,
    val blend: Double = 1.0,
    /** Explicit continuous angular candidate; zero keeps the inherited rim. */
    val angularBlend: Double = 0.0,
    /** Multiplies nx*ny in 1 + gain*nx*ny; bounded to keep the lobe nonnegative. */
    val normalCrossGain: Double = 0.0,
    /** Finite half-cosine contour response; zero preserves the linear candidate. */
    val cosineBlend: Double = 0.0,
    /** Fixed C1 shoulder (1 - t^3)^2 on actual edge/widthDp; zero retains the old profile. */
    val cubicShoulderBlend: Double = 0.0,
    /** Opt-in bounded log-odds composition in the shared signed-rim path; zero keeps additive. */
    val logitBlend: Double = 0.0,
    /** Experimental signed attenuation with a bounded positive headroom response. */
    val headroomBlend: Double = 0.0,
) {
    init {
        require(widthDp.isFinite() && widthDp in .001..8.0)
        require(listOf(intercept, lumaGain, chromaGain).all { it.isFinite() && it in -8.0..8.0 })
        require(blend.isFinite() && blend in 0.0..1.0)
        require(angularBlend.isFinite() && angularBlend in 0.0..1.0)
        require(normalCrossGain.isFinite() && normalCrossGain in -2.0..2.0)
        require(cosineBlend.isFinite() && cosineBlend in 0.0..1.0)
        require(cubicShoulderBlend.isFinite() && cubicShoulderBlend in 0.0..1.0)
        require(logitBlend.isFinite() && logitBlend in 0.0..1.0)
        require(headroomBlend.isFinite() && headroomBlend in 0.0..1.0)
    }
}

/**
 * Opt-in Dock body response: T(Y) + chromaGain * (RGB - Y), before the existing rim.
 * Fixed bright/dark probes use brightWeight 1/0. Adaptive blending requires explicit
 * thresholds and uses the pane's existing sampleBehind taps, not the local pixel luma.
 * Dark chroma gain is deliberately required: the flat calibration does not identify it.
 */
data class DockToneResponse(
    val brightWeight: Double,
    val darkChromaGain: Double,
    val brightIntercept: Double = .55,
    val brightGain: Double = .45,
    val brightChromaGain: Double = 1.0575,
    val darkIntercept: Double = 14.0392 / 255.0,
    val darkGain: Double = .821569,
    val adaptiveThresholds: DockToneThresholds? = null,
    /** Mix with the original material for continuous nullable style transitions. */
    val blend: Double = 1.0,
    /** Only the effective bright branch replaces its old screened-white rim. */
    val brightRim: DockBrightRimResponse? = null,
    /** Explicit signed response for the effective dark branch; null retains its old rim. */
    val darkRim: DockBrightRimResponse? = null,
    /** Null preserves the gamma affine dark body; no material factory enables this curve. */
    val darkLowTone: DockDarkLowToneResponse? = null,
) {
    init {
        require(blend.isFinite() && blend in 0.0..1.0)
        require(brightWeight.isFinite() && brightWeight in 0.0..1.0)
        require(brightIntercept.isFinite() && brightIntercept in 0.0..1.0)
        require(darkIntercept.isFinite() && darkIntercept in 0.0..1.0)
        require(listOf(brightGain, brightChromaGain, darkGain, darkChromaGain).all {
            it.isFinite() && it in 0.0..8.0
        }) { "Dock tone gain candidates must be finite and in 0..8" }
    }

    /** A response faded to zero is the identity color transform, not a white pane. */
    internal fun scale(amount: Double): DockToneResponse = copy(
        brightIntercept = brightIntercept * amount,
        brightGain = 1.0 + (brightGain - 1.0) * amount,
        brightChromaGain = 1.0 + (brightChromaGain - 1.0) * amount,
        darkIntercept = darkIntercept * amount,
        darkGain = 1.0 + (darkGain - 1.0) * amount,
        darkChromaGain = 1.0 + (darkChromaGain - 1.0) * amount,
        brightRim = brightRim?.copy(blend = brightRim.blend * amount),
        darkRim = darkRim?.copy(blend = darkRim.blend * amount),
        darkLowTone = darkLowTone?.copy(blend = darkLowTone.blend * amount),
    )
}

/** Optional edge-only channel separation. Blend controls continuous transitions from the inherited profile. */
data class LiquidGlassDispersionProfile(val widthDp: Double, val blend: Double = 1.0)

/** Finite quadratic inward sampling shoulder; null keeps the inherited circular section. */
data class LiquidGlassRefractionShoulder(val widthDp: Double, val blend: Double = 1.0)

/** A local replacement for the inherited frost, feathered at both ends of its inset interval. */
data class LiquidGlassFrostBand(
    val startDp: Double,
    val endDp: Double,
    val featherDp: Double,
    val blurDp: Double,
    val blend: Double = 1.0,
)

/**
 * 液态玻璃的外观参数, 逐字段对应 FLClash 的 `lib/ui/liquid_glass.dart` 中的
 * `LiquidGlassStyle`。长度单位是 dp —— 着色器会把 [bevel] 与 [refraction]
 * 收缩到放得下它们的面板尺寸, 使按钮随底栏等比弯曲。
 *
 * FLClash 的每个工厂都按 `colorScheme.brightness == Brightness.dark` 分支;
 * Compose 的 [ColorScheme] 没有亮度字段, 故此处显式传入 [dark]。
 */
data class LiquidGlassStyle(
    val tint: Color,
    /** tint 在比背景明显更暗 (或相反, 负值) 的内容之上加厚多少, 使压在玻璃上的内容仍可读。 */
    val contrast: Double = 0.0,
    val blur: Double = 2.5,
    /** 经 [hazeBlur] 而非 [blur] 看到背景的比例。 */
    val haze: Double = 0.0,
    val hazeBlur: Double = 0.0,
    /** 负值表示凸起的镜片, 其边缘向外折射。 */
    val refraction: Double = 60.0,
    val bevel: Double = 20.0,
    val saturation: Double = 1.5,
    val brightness: Double = 1.0,
    val rim: Double = 0.6,
    val rimWidth: Double = 1.3,
    val rimTail: Double = 0.0,
    /** 0 让 [rim] 在两端变暗 (如 iOS 的标签栏), 1 如其控件。 */
    val rimFocus: Double = 0.0,
    /** [rim] 中作为光而非向白色混合的比例。 */
    val rimAdded: Double = 0.0,
    val endShade: Double = 0.0,
    val dispersion: Double = 0.0,
    /** Null keeps the inherited dispersion; an explicit profile has quadratic edge-only support. */
    val dispersionProfile: LiquidGlassDispersionProfile? = null,
    val rimBlur: Double = 0.0,
    val hairline: Double = 0.0,
    val hairlineSide: Double? = null,
    /** 正折射位移相对面板短边一半的上限倍数；不影响负折射镜片。 */
    val refractionLimit: Double = 1.0,
    /**
     * 正折射截面的可校准形状指数；1 保留原圆弧截面，不改变深度上限与 bevel。
     * 这是尚未拟合、验收的图像响应自由度，不表示原生玻璃的物理厚度。
     */
    val refractionProfilePower: Double = 1.0,
    /** Local common-channel transport, independent of dispersion, frost and contour lighting. */
    val refractionShoulder: LiquidGlassRefractionShoulder? = null,
    /** Optional shoulder-local frost, preserving the clear face and contour response. */
    val frostBand: LiquidGlassFrostBand? = null,
    /** Engineering panel source-field gain, not identified physical thickness; zero keeps normal-only refraction. */
    val lateralRefractionGain: Double = 0.0,
    /** Optional narrow contour band, independent of the wider refraction bevel. */
    val edgeFrostWidth: Double = 0.0,
    /** Additional blur radius at the contour; zero keeps the inherited material. */
    val edgeFrostBlur: Double = 0.0,
    /** Null keeps the shared material path unchanged; only explicit Dock probes set this. */
    val dockToneResponse: DockToneResponse? = null,
    /** Dock-base white-rim profile only; zero retains the legacy rim without a tone response. */
    val dockBaseRimCubicShoulderBlend: Double = 0.0,
) {
    /** Dart 的 `_hairlineSide`: 未单独指定时退回 [hairline]。 */
    val hairlineSideOrHairline: Double get() = hairlineSide ?: hairline

    /** 从无到有地渐入, 如玻璃靠弯曲而非淡入显形。 */
    fun scale(t: Double): LiquidGlassStyle {
        val amount = t.coerceIn(0.0, 1.0)
        return copy(
            tint = tint.copy(alpha = (tint.alpha * amount).toFloat()),
            contrast = contrast * amount,
            blur = blur * amount,
            haze = haze * amount,
            hazeBlur = hazeBlur,
            refraction = refraction * amount,
            refractionLimit = refractionLimit,
            refractionProfilePower = refractionProfilePower,
            refractionShoulder = refractionShoulder,
            frostBand = frostBand?.copy(blurDp = frostBand.blurDp * amount),
            lateralRefractionGain = lateralRefractionGain,
            edgeFrostWidth = edgeFrostWidth,
            edgeFrostBlur = edgeFrostBlur * amount,
            dockToneResponse = dockToneResponse?.scale(amount),
            // The rim strength already fades below; keep its depth profile fixed.
            dockBaseRimCubicShoulderBlend = dockBaseRimCubicShoulderBlend,
            bevel = bevel,
            saturation = 1.0 + (saturation - 1.0) * amount,
            brightness = 1.0 + (brightness - 1.0) * amount,
            rim = rim * amount,
            rimWidth = rimWidth,
            rimTail = rimTail,
            rimFocus = rimFocus,
            rimAdded = rimAdded,
            endShade = endShade * amount,
            dispersion = dispersion * amount,
            dispersionProfile = dispersionProfile,
            rimBlur = rimBlur * amount,
            hairline = hairline * amount,
            hairlineSide = hairlineSide?.times(amount),
        )
    }

    companion object {
        /**
         * FLClash 的 `ui.lerpDouble`: 端点相等时直接返回端点, 否则 `a * (1 - t) + b * t`。
         * dart:ui 的 lerp.dart 文档写的是 `a + (b - a) * t`, 但那是过期注释,
         * 实际实现是 `a * (1.0 - t) + b * t`。
         */
        private fun lerpDouble(a: Double, b: Double, t: Double): Double =
            if (a == b) a else a * (1.0 - t) + b * t

        /**
         * Flutter 的 `Color.lerp`: 逐通道线性插值 sRGB 分量, 每个通道夹到 0..1, 不做色彩空间变换。
         * Compose 的 `Color.lerp` 走 Oklab, 与 Flutter 语义不同, 故此处自行实现。
         *
         * Flutter 用的是私有的 `_lerpDouble`(无端点相等的提前返回), 故此处也不提前返回。
         */
        private fun lerpColor(a: Color, b: Color, t: Double): Color {
            fun channel(x: Float, y: Float): Float =
                (x * (1.0 - t) + y * t).coerceIn(0.0, 1.0).toFloat()
            return Color(
                channel(a.red, b.red),
                channel(a.green, b.green),
                channel(a.blue, b.blue),
                channel(a.alpha, b.alpha),
            )
        }

        private fun lerpDockBrightRim(
            a: DockBrightRimResponse?, b: DockBrightRimResponse?, t: Double,
        ): DockBrightRimResponse? {
            if (t == 0.0) return a
            if (t == 1.0) return b
            if (a == null && b == null) return null
            val from = a ?: b!!.copy(blend = 0.0)
            val to = b ?: from.copy(blend = 0.0)
            return DockBrightRimResponse(
                widthDp = lerpDouble(from.widthDp, to.widthDp, t),
                intercept = lerpDouble(from.intercept, to.intercept, t),
                lumaGain = lerpDouble(from.lumaGain, to.lumaGain, t),
                chromaGain = lerpDouble(from.chromaGain, to.chromaGain, t),
                blend = lerpDouble(from.blend, to.blend, t),
                angularBlend = lerpDouble(from.angularBlend, to.angularBlend, t),
                normalCrossGain = lerpDouble(from.normalCrossGain, to.normalCrossGain, t),
                cosineBlend = lerpDouble(from.cosineBlend, to.cosineBlend, t),
                cubicShoulderBlend = lerpDouble(from.cubicShoulderBlend, to.cubicShoulderBlend, t),
                logitBlend = lerpDouble(from.logitBlend, to.logitBlend, t),
                headroomBlend = lerpDouble(from.headroomBlend, to.headroomBlend, t),
            )
        }

        private fun lerpDockDarkLowTone(
            a: DockDarkLowToneResponse?, b: DockDarkLowToneResponse?, t: Double,
        ): DockDarkLowToneResponse? {
            if (t == 0.0) return a
            if (t == 1.0) return b
            if (a == null && b == null) return null
            val from = a ?: b!!.copy(blend = 0.0)
            val to = b ?: from.copy(blend = 0.0)
            require(from.transition == to.transition) {
                "Dock low-tone interpolation requires the same explicit transition"
            }
            return DockDarkLowToneResponse(
                linearIntercept = lerpDouble(from.linearIntercept, to.linearIntercept, t),
                linearGain = lerpDouble(from.linearGain, to.linearGain, t),
                transition = from.transition,
                blend = lerpDouble(from.blend, to.blend, t),
            )
        }

        private fun lerpDockTone(a: DockToneResponse?, b: DockToneResponse?, t: Double): DockToneResponse? {
            if (t == 0.0) return a
            if (t == 1.0) return b
            if (a == null && b == null) return null
            // Candidate response interpolation is bounded; independently selected adaptive
            // protocols must not silently change their sampling gates during a style tween.
            require(t.isFinite() && t in 0.0..1.0)
            val from = a ?: b!!.copy(blend = 0.0)
            val to = b ?: from.copy(blend = 0.0)
            require(from.adaptiveThresholds == to.adaptiveThresholds) {
                "Dock tone interpolation requires the same explicit adaptive thresholds"
            }
            return DockToneResponse(
                brightWeight = lerpDouble(from.brightWeight, to.brightWeight, t),
                darkChromaGain = lerpDouble(from.darkChromaGain, to.darkChromaGain, t),
                brightIntercept = lerpDouble(from.brightIntercept, to.brightIntercept, t),
                brightGain = lerpDouble(from.brightGain, to.brightGain, t),
                brightChromaGain = lerpDouble(from.brightChromaGain, to.brightChromaGain, t),
                darkIntercept = lerpDouble(from.darkIntercept, to.darkIntercept, t),
                darkGain = lerpDouble(from.darkGain, to.darkGain, t),
                adaptiveThresholds = from.adaptiveThresholds,
                blend = lerpDouble(from.blend, to.blend, t),
                brightRim = lerpDockBrightRim(from.brightRim, to.brightRim, t),
                darkRim = lerpDockBrightRim(from.darkRim, to.darkRim, t),
                darkLowTone = lerpDockDarkLowTone(from.darkLowTone, to.darkLowTone, t),
            )
        }

        private fun lerpDispersionProfile(
            a: LiquidGlassDispersionProfile?, b: LiquidGlassDispersionProfile?, t: Double,
        ): LiquidGlassDispersionProfile? = when {
            a == b -> a
            a == null -> b?.copy(blend = b.blend * t)
            b == null -> a.copy(blend = a.blend * (1.0 - t))
            else -> LiquidGlassDispersionProfile(
                widthDp = lerpDouble(a.widthDp, b.widthDp, t),
                blend = lerpDouble(a.blend, b.blend, t),
            )
        }

        private fun lerpRefractionShoulder(
            a: LiquidGlassRefractionShoulder?, b: LiquidGlassRefractionShoulder?, t: Double,
        ): LiquidGlassRefractionShoulder? = when {
            a == b -> a
            a == null -> b?.copy(blend = b.blend * t)
            b == null -> a.copy(blend = a.blend * (1.0 - t))
            else -> LiquidGlassRefractionShoulder(
                widthDp = lerpDouble(a.widthDp, b.widthDp, t),
                blend = lerpDouble(a.blend, b.blend, t),
            )
        }

        private fun lerpFrostBand(
            a: LiquidGlassFrostBand?, b: LiquidGlassFrostBand?, t: Double,
        ): LiquidGlassFrostBand? = when {
            a == b -> a
            a == null -> b?.copy(blend = b.blend * t)
            b == null -> a.copy(blend = a.blend * (1.0 - t))
            else -> LiquidGlassFrostBand(
                startDp = lerpDouble(a.startDp, b.startDp, t),
                endDp = lerpDouble(a.endDp, b.endDp, t),
                featherDp = lerpDouble(a.featherDp, b.featherDp, t),
                blurDp = lerpDouble(a.blurDp, b.blurDp, t),
                blend = lerpDouble(a.blend, b.blend, t),
            )
        }

        fun lerp(a: LiquidGlassStyle, b: LiquidGlassStyle, t: Double): LiquidGlassStyle =
            LiquidGlassStyle(
                tint = lerpColor(a.tint, b.tint, t),
                contrast = lerpDouble(a.contrast, b.contrast, t),
                blur = lerpDouble(a.blur, b.blur, t),
                haze = lerpDouble(a.haze, b.haze, t),
                hazeBlur = lerpDouble(a.hazeBlur, b.hazeBlur, t),
                refraction = lerpDouble(a.refraction, b.refraction, t),
                refractionLimit = lerpDouble(a.refractionLimit, b.refractionLimit, t),
                refractionProfilePower = lerpDouble(a.refractionProfilePower, b.refractionProfilePower, t),
                refractionShoulder = lerpRefractionShoulder(a.refractionShoulder, b.refractionShoulder, t),
                frostBand = lerpFrostBand(a.frostBand, b.frostBand, t),
                lateralRefractionGain = lerpDouble(a.lateralRefractionGain, b.lateralRefractionGain, t),
                edgeFrostWidth = lerpDouble(a.edgeFrostWidth, b.edgeFrostWidth, t),
                edgeFrostBlur = lerpDouble(a.edgeFrostBlur, b.edgeFrostBlur, t),
                dockToneResponse = lerpDockTone(a.dockToneResponse, b.dockToneResponse, t),
                dockBaseRimCubicShoulderBlend = lerpDouble(a.dockBaseRimCubicShoulderBlend, b.dockBaseRimCubicShoulderBlend, t),
                bevel = lerpDouble(a.bevel, b.bevel, t),
                saturation = lerpDouble(a.saturation, b.saturation, t),
                brightness = lerpDouble(a.brightness, b.brightness, t),
                rim = lerpDouble(a.rim, b.rim, t),
                rimWidth = lerpDouble(a.rimWidth, b.rimWidth, t),
                rimTail = lerpDouble(a.rimTail, b.rimTail, t),
                rimFocus = lerpDouble(a.rimFocus, b.rimFocus, t),
                rimAdded = lerpDouble(a.rimAdded, b.rimAdded, t),
                endShade = lerpDouble(a.endShade, b.endShade, t),
                dispersion = lerpDouble(a.dispersion, b.dispersion, t),
                dispersionProfile = lerpDispersionProfile(a.dispersionProfile, b.dispersionProfile, t),
                rimBlur = lerpDouble(a.rimBlur, b.rimBlur, t),
                hairline = lerpDouble(a.hairline, b.hairline, t),
                hairlineSide = lerpDouble(a.hairlineSideOrHairline, b.hairlineSideOrHairline, t),
            )

        fun regular(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            if (dark) {
                LiquidGlassStyle(
                    tint = colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                    contrast = -0.4,
                    saturation = 2.84,
                    rim = 0.28,
                    rimWidth = 1.2,
                    rimTail = 0.17,
                    rimFocus = 1.0,
                    rimAdded = 0.38,
                    hairlineSide = 0.75,
                )
            } else {
                LiquidGlassStyle(
                    tint = Color(0x8AFDFDFD),
                    contrast = 0.4,
                    saturation = 2.08,
                    rim = 0.28,
                    rimWidth = 1.2,
                    rimTail = 0.17,
                    rimFocus = 1.0,
                    rimAdded = 0.38,
                    hairline = 0.25,
                    hairlineSide = 0.75,
                )
            }

        /**
         * Calibrated regular control material aligned with the newer sheet/alert optical pipeline:
         * 5 dp blur, moderated saturation, translucent neutral backing, lateral refraction, and
         * analytic rim stroke via [LiquidGlassRim.regular].
         */
        fun calibratedRegular(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            if (dark) {
                LiquidGlassStyle(
                    tint = Color(0x45242426),
                    contrast = -0.12,
                    blur = 5.0,
                    saturation = 1.35,
                    brightness = 0.92,
                    rim = 0.0,
                    lateralRefractionGain = 0.25,
                )
            } else {
                LiquidGlassStyle(
                    tint = Color(0x38FFFFFF),
                    contrast = 0.12,
                    blur = 5.0,
                    saturation = 1.25,
                    brightness = 1.0,
                    rim = 0.0,
                    lateralRefractionGain = 0.25,
                )
            }

        /**
         * A 1.5x cap is a provisional positive-refraction candidate. It still needs
         * same-world native/device capture validation; it is not a fitted native
         * material result. The other optical coefficients remain unchanged.
         */
        fun pill(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            if (dark) {
                LiquidGlassStyle(
                    tint = colorScheme.surfaceContainerHighest.copy(alpha = 0.48f),
                    contrast = -0.4,
                    blur = 0.0,
                    haze = 0.72,
                    hazeBlur = 15.6,
                    refractionLimit = 1.5,
                    saturation = 1.925,
                    rim = 0.35,
                )
            } else {
                LiquidGlassStyle(
                    tint = Color(0x93F4F4F4),
                    contrast = 0.4,
                    blur = 0.0,
                    haze = 0.72,
                    hazeBlur = 15.6,
                    refractionLimit = 1.5,
                    saturation = 2.1,
                    hairline = 0.35,
                )
            }

        /**
         * Neutral presentation materials fitted against iOS 26.5 background
         * captures. Keep their backing independent of the app's selected color;
         * tinted controls continue to use [tinted]. These are empirical shader
         * coefficients, not UIKit material constants. Rims remain separate.
         */
        fun menu(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            if (dark) {
                LiquidGlassStyle(
                    tint = Color(0xFF313131).copy(alpha = .747f),
                    blur = 12.0,
                    saturation = 2.16,
                    brightness = .82,
                    rim = 0.0,
                )
            } else {
                LiquidGlassStyle(
                    tint = Color(0xFFF2F2F2).copy(alpha = .743f),
                    blur = 12.0,
                    saturation = 1.67,
                    brightness = 1.07,
                    rim = 0.0,
                )
            }

        /** Alert retains much less background light than a context menu. */
        fun alert(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            if (dark) LiquidGlassStyle(
                tint = Color(0xFF313131).copy(alpha = .556f),
                blur = 16.0, brightness = .281, saturation = 1.67, rim = 0.0,
                lateralRefractionGain = .45,
            ) else LiquidGlassStyle(
                tint = Color(0xFFF2F2F2).copy(alpha = .743f),
                blur = 16.0, brightness = .915, saturation = 1.69, rim = 0.0,
                lateralRefractionGain = .45,
            )

        /**
         * Separate from context menus: measured iOS 26.5 system sheets have a
         * neutral backing and retain far less background light in dark mode.
         * These are empirical shader coefficients, not native material values.
         */
        fun sheet(dark: Boolean): LiquidGlassStyle =
            if (dark) LiquidGlassStyle(
                tint = Color(0xFF313131).copy(alpha = .59f),
                contrast = -.09, blur = 12.0, brightness = .315,
                saturation = 2.50, rim = 0.0,
                lateralRefractionGain = .45,
            ) else LiquidGlassStyle(
                tint = Color(0xFFF2F2F2).copy(alpha = .70f),
                contrast = .05, blur = 12.0, brightness = .88,
                saturation = 1.90, rim = 0.0,
                lateralRefractionGain = .45,
            )

        fun tinted(colorScheme: ColorScheme, color: Color, dark: Boolean): LiquidGlassStyle =
            LiquidGlassStyle(
                tint = color.copy(alpha = 0.82f),
                saturation = 1.2,
                rim = if (dark) 0.14 else 0.2,
                rimWidth = 1.2,
                rimTail = 0.17,
                rimFocus = 1.0,
                rimAdded = 0.38,
                hairline = if (dark) 0.0 else 0.34,
                hairlineSide = if (dark) 0.73 else 0.5,
            )

        fun lens(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            LiquidGlassStyle(
                tint = Color.Transparent,
                blur = 0.0,
                refraction = -4.3,
                bevel = 5.5,
                saturation = 1.0,
                brightness = if (dark) 1.33 else 1.0,
                rim = if (dark) 0.3 else 0.6,
                rimWidth = 1.1,
                endShade = 0.045,
                dispersion = 6.5,
                rimBlur = 1.5,
                hairline = 0.42,
            )

        /** Floating controls share the Dock's edge dispersion. */
        fun controlLens(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            lens(colorScheme, dark)

        /**
         * Single-Slider stable-state body, measured separately from the Dock.
         * The tint is the 8-bit representation of the native26.5 tonal-light fit;
         * its multi-background GPU comparison is recorded in alignment notes73.
         * The RGB-star/native26.5 calibration constrains a finite inward shoulder;
         * it changes common sampling rather than widening channel separation.
         * This is an engineering fit, not an identified physical thickness.
         */
        fun sliderLens(dark: Boolean): LiquidGlassStyle =
            sliderLensCheckpoint(dark).copy(
                refraction = 7.8,
                refractionShoulder = LiquidGlassRefractionShoulder(7.5),
            )

        private fun sliderLensCheckpoint(dark: Boolean): LiquidGlassStyle =
            LiquidGlassStyle(
                tint = Color(0x21C5C5C3),
                blur = 0.0,
                refraction = 2.15,
                frostBand = LiquidGlassFrostBand(1.5, 7.0, .5, 1.1),
                bevel = 5.5,
                saturation = 1.0,
                brightness = 1.0,
                rim = if (dark) 0.3 else 0.6,
                rimWidth = 1.1,
                endShade = 0.045,
                dispersion = 5.0,
                dispersionProfile = LiquidGlassDispersionProfile(widthDp = 6.5),
                rimBlur = 1.5,
                hairline = 0.42,
            )

        /**
         * Keep the range checkpoint until the smaller lenses have their own
         * source-transport verification. Single-slider calibration cannot identify it.
         */
        fun rangeSliderLens(dark: Boolean): LiquidGlassStyle = sliderLensCheckpoint(dark)

        /** Glyph refraction retains the Dock's independent content dispersion. */
        fun controlLensContent(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            lensContent(colorScheme, dark)

        /** FLClash navigation_dock.dart `_lensShadows`, shared by the floating controls. */
        fun controlLensShadow(dark: Boolean, lift: Float): Shadow =
            Shadow(radius = 5.dp, offset = DpOffset(0.dp, 8.dp),
                color = Color.Black.copy(alpha = .055f * (if (dark) 3f else 1f) * lift.coerceIn(0f, 1f)))

        fun lensContent(colorScheme: ColorScheme, dark: Boolean): LiquidGlassStyle =
            LiquidGlassStyle(
                tint = Color.Transparent,
                blur = 0.0,
                refraction = 14.0,
                bevel = 11.2,
                saturation = 1.0,
                brightness = if (dark) 1.33 else 1.0,
                rim = 0.0,
                dispersion = 3.6,
                rimBlur = 2.5,
            )

        /**
         * Dart 的 `_standard`: 标准档位不分色, 整片雾感用一层模糊。
         * 只在质量档位为 standard 时取代 [LiquidGlassStyle] 本身。
         */
        fun standard(style: LiquidGlassStyle): LiquidGlassStyle {
            if (style.haze == 0.0 && style.dispersion == 0.0) return style
            return style.copy(
                blur = if (style.haze > 0.0) style.hazeBlur else style.blur,
                haze = 0.0,
                hazeBlur = 0.0,
                dispersion = 0.0,
            )
        }
    }
}

/**
 * iOS 27 的菜单/警告玻璃外圈。
 * FLClash 的 `LiquidGlassRim` (`lib/ui/liquid_glass.dart`),
 * 说明见 FLClash 资产的 `.agents/architecture.md:769`。
 */
data class LiquidGlassRim(
    val side: Double,
    val corner: Double,
    val flat: Double,
    /** 增补的光而非盖上的白: iOS 深浅两种面板都被提亮。 */
    val shine: Double,
    /** Empirical floor on the existing directional shine table, not an Apple parameter. */
    val minimumShine: Double = 0.0,
    /** Reflect only the added angular floor toward white instead of adding unbounded light. */
    val screenMinimumShine: Boolean = false,
    /** Integrate the existing half-dp stroke in the optical pass instead of rasterizing it twice. */
    val analyticStroke: Boolean = false,
) {
    fun scale(t: Double): LiquidGlassRim {
        val amount = t.coerceIn(0.0, 1.0)
        return copy(
            side = side * amount,
            corner = corner * amount,
            flat = flat * amount,
            shine = shine * amount,
            minimumShine = minimumShine * amount,
        )
    }

    companion object {
        /** Empirical system-sheet edge fit through optical shine, without a painted hairline. */
        fun sheet(): LiquidGlassRim =
            LiquidGlassRim(side = 0.0, corner = 0.0, flat = 0.0, shine = 0.24, minimumShine = 0.10)

        /** Calibrated analytic edge stroke and directional shine for regular glass controls. */
        fun regular(dark: Boolean): LiquidGlassRim =
            if (dark) {
                LiquidGlassRim(
                    side = 0.0, corner = 0.0, flat = 0.0,
                    shine = 0.22, minimumShine = 0.08,
                    screenMinimumShine = true, analyticStroke = true,
                )
            } else {
                LiquidGlassRim(
                    side = 0.0, corner = 0.0, flat = 0.06,
                    shine = 0.18, minimumShine = 0.08,
                    screenMinimumShine = true, analyticStroke = true,
                )
            }

        fun alert(dark: Boolean): LiquidGlassRim =
            if (dark) {
                LiquidGlassRim(side = 0.75, corner = 0.1, flat = 0.03, shine = 0.22)
            } else {
                LiquidGlassRim(side = 0.35, corner = 0.22, flat = 0.12, shine = 0.16)
            }

        fun menu(dark: Boolean): LiquidGlassRim =
            if (dark) {
                LiquidGlassRim(side = 0.27, corner = 0.1, flat = 0.02, shine = 0.22)
            } else {
                LiquidGlassRim(side = 0.25, corner = 0.15, flat = 0.09, shine = 0.16)
            }
    }
}

/**
 * 一次按压打在面板上的光, 用面板自身坐标表示: [strength] 在 [center],
 * 在 [reach] 内衰减到铺满面板的 [wash]。
 * FLClash 的 `LiquidGlassGlow`。
 */
data class LiquidGlassGlow(
    val center: Offset,
    val reach: Double,
    val strength: Double,
    val wash: Double = 0.0,
) {
    companion object {
        val None = LiquidGlassGlow(center = Offset.Zero, reach = 1.0, strength = 0.0)
    }
}

/**
 * FLClash 的 `Color.shiftTone`: HCT 色调加 [delta], 色相与彩度不变。
 * `com.google.android.material:material-color-utilities` 不存在于任何 Maven 仓库,
 * 故用 API 等价的 `studio.lunabee.compose:material-color-utilities`。
 */
fun Color.shiftTone(delta: Double): Color {
    val hct = Hct.fromInt(toArgb())
    val shifted = Hct.from(hct.hue, hct.chroma, (hct.tone + delta).coerceIn(0.0, 100.0))
    return Color(shifted.toInt())
}
