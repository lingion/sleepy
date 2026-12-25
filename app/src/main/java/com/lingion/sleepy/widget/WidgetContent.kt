package com.lingion.sleepy.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.ui.theme.WakeUpColorScheme
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.WeekDisplayStatus
import java.time.LocalDate
import com.lingion.sleepy.util.AppClock

/**
 * 小组件数据模型 + 配色派生 — 生产 RemoteViews 渲染链路
 * (WidgetBitmapRenderers / WeekGridWidgetProvider / WidgetRenderActivity) 共用。
 *
 * Glance composable 层(WidgetContent/WeekListContent/TwoDayContent/WeekGridContent)
 * 已删除(决策 D5-11): 5 个生产入口全走 RemoteViews + Canvas bitmap,
 * Glance 层生产不可达, 其旧关键词配色路径(CourseColorRules)一并移除。
 * 文件名保留 WidgetContent.kt 以减小 diff; 如需可后续重命名为 WidgetModels.kt。
 */

/**
 * 小组件渲染数据 — 让渲染端单纯绘制，不读 DB。
 * Receiver.loadDataSync 在后台线程拉数据，组装成这个 model 喂给 renderer。
 */
data class WidgetData(
    /** 今日日期 */
    val date: LocalDate,
    /** 今日课程（已按当前周次过滤 + 排序） */
    val courses: List<CourseEntity>,
    /** timeJson（用于查开始/结束时间） */
    val timeJson: String,
    /** 是否有课表 */
    val hasTable: Boolean,
    /** 跟 app 主题保持一致：true=深色小组件 */
    val isDark: Boolean = false,
    /** 跟 app 主题色（ThemePresets key） */
    val themeKey: String = ThemePresets.KEY_DEFAULT,
    /** 学期状态（v1.0.37）: 学期外时 Today 渲染状态文案不渲染课程 */
    val semesterStatus: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE,
    /**
     * date 是否为真·今天 (issue #24 Feature2 日期导航)。
     * 今日态 → 标题「今天 · 周X」; 导航态 → 标题「M/D · 周X」+ 右侧「回到今天」。
     * 默认 true: 既有调用方 (WidgetRenderActivity 预览 / weekGridMinimumTodayData)
     * 构造的都是今日数据, 不加字段零改动。
     */
    val isToday: Boolean = true,
    /** 原始日期是否按节假日/周末规则置灰；调休取课仍使用映射后的 weekday。 */
    val isGrey: Boolean = false,
    /** 当前展示周状态：下一周/周末返回实际周/本周已结束。 */
    val weekDisplayStatus: WeekDisplayStatus = WeekDisplayStatus.NORMAL,
    val appearance: TodayWidgetAppearance? = null,
    /** A non-today busy date offered by the center navigation button. */
    val nearestBusyTargetDate: LocalDate? = null,
    /** 读库失败; 推送方据此保留上一帧, 不能当成没有课表。 */
    val loadFailed: Boolean = false
) {
    val dayName: String get() = DateUtils.localizedDay(date.dayOfWeek.value, com.lingion.sleepy.SleepyApp.get())
    val dateLabel: String get() = "${date.monthValue}/${date.dayOfMonth}"
}

/**
 * 4 元组：背景 / 主题强调色 / 正文色 / 次要色
 * 跟 app M3 scheme 派生方式相同：surface / primary / onSurface / onSurfaceVariant
 *
 * 死代码清理: 原 coursePrimary…coursePractice 9 个课程色字段赋值后从未被渲染使用
 * (课程底色实际走 CourseColorUtil 黄金角 HSL), 已随 CoursePalette 死属性一并删除。
 */
/**
 * [intentional custom] 小组件 RemoteViews 渲染层拿不到 Compose Color/Context 走不到
 * MaterialTheme.colorScheme, 故维护一份「与 app M3 scheme 同源派生」的扁平值类型。
 * 全部由 [resolveSchemePublic] 构造, 不允许默认值 — 历史默认值
 * (#FDFCFF/#FFFBFE/#6750A4 等) 已被 ThemePresets.LightScheme 取代
 * (#FEF7FF/同/#6750A4), 默认值即漂移源, 故全部删默认, 强制派生。
 */
data class WidgetScheme(
    val bg: Color,
    val surface: Color,
    val primary: Color,
    val primaryContainer: Color,
    val secondaryContainer: Color,
    val onPrimaryContainer: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val surfaceContainer: Color,
    val surfaceContainerLow: Color,
    val surfaceContainerLowest: Color,
    val surfaceVariant: Color,
    val isDark: Boolean
)

/**
 * 按 themeKey + isDark 派生小组件配色。
 *
 * themeKey == "system" 时走 Material You 动态取色(dynamicLightColorScheme / dynamicDarkColorScheme),
 *   与 [com.lingion.sleepy.ui.theme.SleepyThemeProvider] 的处理对齐 — 之前 widget 把 "system"
 *   当未知 key → ThemePresets.byKey 返回 Default(紫色) → 小组件永远紫色, 不跟随系统壁纸取色。
 * themeKey 以 "custom:" 开头时走用户自定义主题:CustomThemeStore 读种子 →
 *   CustomSchemeDeriver 派生(与 App 同一派生函数, 禁复制算法); id 读不到(已删)
 *   → 回落 Default, 与 App 端 unknown-key 语义一致。
 */
internal fun resolveSchemePublic(context: Context, themeKey: String, isDark: Boolean): WidgetScheme {
    // "跟随系统" 主题 → Material You 动态取色 (API 31+), 低版本降级 Default
    val s = if (themeKey == ThemePresets.KEY_SYSTEM && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        val dyn = if (isDark) androidx.compose.material3.dynamicDarkColorScheme(context)
                  else androidx.compose.material3.dynamicLightColorScheme(context)
        WakeUpColorScheme(
            primary = dyn.primary, onPrimary = dyn.onPrimary,
            primaryContainer = dyn.primaryContainer, onPrimaryContainer = dyn.onPrimaryContainer,
            secondary = dyn.secondary, onSecondary = dyn.onSecondary,
            secondaryContainer = dyn.secondaryContainer, onSecondaryContainer = dyn.onSecondaryContainer,
            tertiary = dyn.tertiary, onTertiary = dyn.onTertiary,
            tertiaryContainer = dyn.tertiaryContainer, onTertiaryContainer = dyn.onTertiaryContainer,
            background = dyn.background, onBackground = dyn.onBackground,
            surface = dyn.surface, onSurface = dyn.onSurface,
            surfaceVariant = dyn.surfaceVariant, onSurfaceVariant = dyn.onSurfaceVariant,
            surfaceContainerLowest = dyn.surfaceContainerLowest, surfaceContainerLow = dyn.surfaceContainerLow,
            surfaceContainer = dyn.surfaceContainer, surfaceContainerHigh = dyn.surfaceContainerHigh,
            surfaceContainerHighest = dyn.surfaceContainerHighest,
            outline = dyn.outline, outlineVariant = dyn.outlineVariant, scrim = dyn.scrim,
            error = dyn.error, onError = dyn.onError, errorContainer = dyn.errorContainer, onErrorContainer = dyn.onErrorContainer
        )
    } else if (themeKey.startsWith(ThemePresets.CUSTOM_KEY_PREFIX)) {
        // 用户自定义主题 → 同源派生(App 端 SleepyThemeProvider 同一函数)
        val custom = com.lingion.sleepy.data.CustomThemeStore.getById(
            context, themeKey.removePrefix(ThemePresets.CUSTOM_KEY_PREFIX)
        )
        if (custom != null) {
            com.lingion.sleepy.ui.theme.CustomSchemeDeriver.derive(custom, isDark)
        } else {
            // 已删/损坏 → 回落默认淡紫,与 App 端 unknown-key 语义一致
            ThemePresets.byKey(ThemePresets.KEY_DEFAULT).let { if (isDark) it.dark else it.light }
        }
    } else {
        val preset = ThemePresets.byKey(themeKey)
        if (isDark) preset.dark else preset.light
    }
    return WidgetScheme(
        bg = s.surface,
        surface = s.surface,
        primary = s.primary,
        primaryContainer = s.primaryContainer,
        secondaryContainer = s.secondaryContainer,
        onPrimaryContainer = s.onPrimaryContainer,
        onSurface = s.onSurface,
        onSurfaceVariant = s.onSurfaceVariant,
        surfaceContainer = s.surfaceContainer,
        surfaceContainerLow = s.surfaceContainerLow,
        surfaceContainerLowest = s.surfaceContainerLowest,
        surfaceVariant = s.surfaceVariant,
        isDark = isDark
    )
}

// ═══════════════════════════════════════════════════════
// Multi-day widget data
// ═══════════════════════════════════════════════════════

/** 单天数据 */
data class DayData(
    val date: LocalDate,
    val dayOfWeek: Int,
    val courses: List<CourseEntity>,
    val timeJson: String,
    /** 原始日期是否按节假日/周末规则置灰；调休取课仍使用映射后的 weekday。 */
    val isGrey: Boolean = false
) {
    val dayLabel: String get() = DateUtils.shortDate(date)
    val dayName: String get() = DateUtils.localizedDay(dayOfWeek, com.lingion.sleepy.SleepyApp.get())
    val isToday: Boolean get() = date == LocalDate.now(AppClock)
    val isTomorrow: Boolean get() = date == LocalDate.now(AppClock).plusDays(1)
}

/** 周视图数据 */
data class WeekData(
    val days: List<DayData>,
    val hasTable: Boolean,
    val isDark: Boolean = false,
    val themeKey: String = ThemePresets.KEY_DEFAULT,
    // displayMode 死字段已删（renderer 各自直读 AppPrefs.getDisplayMode, 传入字段从未被消费）
    val showDate: Boolean = false,
    val visibleDays: Set<Int> = (1..7).toSet(),
    /** 学期状态（v1.0.37）: 学期外时列头加状态行 */
    val semesterStatus: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE,
    /**
     * 最小档三天窗口 (2026-09-15 用户令): 真实日期日列, 可跨上下周
     * (周一「今日居第二位」= 上周日/周一/周二, 各按所在周周次过滤课程)。
     * 空 = 数据源未提供, compact 渲染回退旧 weekViewCompactColumns 口径。
     */
    val compactWindow: List<DayData> = emptyList(),
    /** 当前展示周状态。 */
    val weekDisplayStatus: WeekDisplayStatus = WeekDisplayStatus.NORMAL,
    /**
     * NEAREST_BUSY_DAY 档时被自动跳到的那一天（周网格 SMALL 最小档
     * weekGridMinimumTodayData 用它定位单日; 其他档位/来源为 null 时回退旧口径）。
     */
    val nearestBusyTargetDate: LocalDate? = null,
    val appearance: TodayWidgetAppearance? = null,
    /** 读库失败; 推送方据此保留上一帧, 不能当成没有课表。 */
    val loadFailed: Boolean = false
)

/** 两天视图数据 */
data class TwoDayData(
    val days: List<DayData>,
    val hasTable: Boolean,
    val isDark: Boolean = false,
    val themeKey: String = ThemePresets.KEY_DEFAULT,
    /** 学期状态（v1.0.37）: 学期外时渲染状态文案不渲染课程 */
    val semesterStatus: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE,
    /** 当前展示周状态。 */
    val weekDisplayStatus: WeekDisplayStatus = WeekDisplayStatus.NORMAL,
    val appearance: TodayWidgetAppearance? = null,
    /** 读库失败; 推送方据此保留上一帧, 不能当成没有课表。 */
    val loadFailed: Boolean = false
)
