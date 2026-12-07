package com.lingion.sleepy.widget

import android.content.Context
import kotlin.math.roundToInt

data class TodayWidgetAppearance(
    val opacity: Int = 100,
    val courseColorMarker: Boolean = false,
    val showRemainingCourseCapsule: Boolean = true,
    val backgroundColorHex: String? = null
) {
    internal val backgroundAlpha: Int get() = (255 * opacity.coerceIn(0, 100) + 50) / 100
}

/** Pure-Kotlin color normalization and custom swatch helpers (JVM-testable). */
internal object TodayWidgetAppearanceCore {
    const val MAX_CUSTOM_COLORS = 12

    val PRESET_BACKGROUND_HEXES = listOf(
        "#FFF6EC",
        "#E3EDF7",
        "#E4EFE4",
        "#262A30",
        "#141619"
    )

    /** Parse `#RRGGBB` or `#AARRGGBB` into an opaque ARGB int, or null if invalid. */
    fun parseHexRgb(hex: String?): Int? {
        val s = hex?.trim() ?: return null
        if (!s.startsWith("#") || (s.length != 7 && s.length != 9)) return null
        val body = s.substring(1)
        val parsed = body.toLongOrNull(16) ?: return null
        val rgb = (parsed and 0xFFFFFFL).toInt()
        return (0xFF shl 24) or rgb
    }

    /** Format any ARGB int as uppercase `#RRGGBB`. */
    fun formatRgbHex(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

    /** Normalize any valid hex input to `#RRGGBB`, or return null if invalid/blank. */
    fun normalizeHex(hex: String?): String? = parseHexRgb(hex)?.let(::formatRgbHex)

    /** Pure-Kotlin RGB linear interpolation (forces opaque alpha). */
    fun blendRgb(fromArgb: Int, toArgb: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val r = (((fromArgb shr 16 and 0xFF) * inv) + ((toArgb shr 16 and 0xFF) * t)).roundToInt().coerceIn(0, 255)
        val g = (((fromArgb shr 8 and 0xFF) * inv) + ((toArgb shr 8 and 0xFF) * t)).roundToInt().coerceIn(0, 255)
        val b = (((fromArgb and 0xFF) * inv) + ((toArgb and 0xFF) * t)).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun parseCustomColors(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',').mapNotNull(::normalizeHex).distinct().take(MAX_CUSTOM_COLORS)
    }

    fun serializeCustomColors(colors: List<String>): String =
        colors.mapNotNull(::normalizeHex).distinct().take(MAX_CUSTOM_COLORS).joinToString(",")

    fun addCustomColor(existing: List<String>, hex: String): List<String> {
        val normalized = normalizeHex(hex) ?: return existing
        if (normalized in existing || normalized in PRESET_BACKGROUND_HEXES) return existing
        return (existing + normalized).takeLast(MAX_CUSTOM_COLORS)
    }

    fun removeCustomColor(existing: List<String>, hex: String): List<String> {
        val normalized = normalizeHex(hex) ?: return existing
        return existing.filterNot { it.equals(normalized, ignoreCase = true) }
    }
}

internal object TodayWidgetAppearanceStore {
    private const val KEY_CUSTOM_COLORS = "custom_bg_colors"

    private fun preferences(context: Context) =
        context.getSharedPreferences("widget_today_appearance", Context.MODE_PRIVATE)

    fun read(context: Context, id: Int): TodayWidgetAppearance {
        val prefs = preferences(context)
        return TodayWidgetAppearance(
            opacity = prefs.getInt(id.toString(), 100).coerceIn(0, 100),
            courseColorMarker = prefs.getBoolean("course_marker_$id", false),
            showRemainingCourseCapsule = prefs.getBoolean("remaining_capsule_$id", true),
            backgroundColorHex = TodayWidgetAppearanceCore.normalizeHex(prefs.getString("bg_color_$id", null))
        )
    }

    fun write(context: Context, id: Int, appearance: TodayWidgetAppearance) {
        val editor = preferences(context).edit()
            .putInt(id.toString(), appearance.opacity.coerceIn(0, 100))
            .putBoolean("course_marker_$id", appearance.courseColorMarker)
            .putBoolean("remaining_capsule_$id", appearance.showRemainingCourseCapsule)
        val normalizedBg = TodayWidgetAppearanceCore.normalizeHex(appearance.backgroundColorHex)
        if (normalizedBg == null) editor.remove("bg_color_$id")
        else editor.putString("bg_color_$id", normalizedBg)
        editor.apply()
    }

    fun remove(context: Context, id: Int) {
        preferences(context).edit()
            .remove(id.toString())
            .remove("course_marker_$id")
            .remove("remaining_capsule_$id")
            .remove("bg_color_$id")
            .apply()
    }

    fun readCustomColors(context: Context): List<String> =
        TodayWidgetAppearanceCore.parseCustomColors(preferences(context).getString(KEY_CUSTOM_COLORS, null))

    fun addCustomColor(context: Context, hex: String): List<String> {
        val updated = TodayWidgetAppearanceCore.addCustomColor(readCustomColors(context), hex)
        preferences(context).edit()
            .putString(KEY_CUSTOM_COLORS, TodayWidgetAppearanceCore.serializeCustomColors(updated))
            .apply()
        return updated
    }

    fun removeCustomColor(context: Context, hex: String): List<String> {
        val updated = TodayWidgetAppearanceCore.removeCustomColor(readCustomColors(context), hex)
        preferences(context).edit()
            .putString(KEY_CUSTOM_COLORS, TodayWidgetAppearanceCore.serializeCustomColors(updated))
            .apply()
        return updated
    }
}
