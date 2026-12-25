package com.lingion.sleepy.util

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.core.content.edit
import com.lingion.sleepy.data.undo.UndoManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * App 级别轻量设置 — 避免引入 DataStore 依赖。
 * 进程内 mutableStateOf 同步给 UI，磁盘做持久化。
 */
object AppPrefs {
    private const val FILE = "sleepy_prefs"

    // ===== 内存高速缓存（零反序列化与 SharedPreferences 穿透开销）=====
    @Volatile private var cachedVisibleDays: Set<Int>? = null
    @Volatile private var cachedHolidayRanges: List<com.lingion.sleepy.util.HolidayRange>? = null
    private val holidayTransfersCache = java.util.concurrent.ConcurrentHashMap<Long, List<com.lingion.sleepy.util.HolidayTransferEntry>>()
    @Volatile private var cachedRecentJwSchoolKeys: List<String>? = null
    @Volatile private var cachedGridSubInfo: String? = null
    @Volatile private var cachedHolidayStyle: String? = null

    @androidx.annotation.VisibleForTesting
    fun clearMemoryCachesForTesting() {
        cachedVisibleDays = null
        cachedHolidayRanges = null
        holidayTransfersCache.clear()
        cachedRecentJwSchoolKeys = null
        cachedGridSubInfo = null
        cachedHolidayStyle = null
    }

    /**
     * 全局 prefs key 变化广播 — UI 用它主动 recompose 而非依赖 SharedPreferences 监听器
     * (主视图在 Compose 里读 prefs, 没显式订阅者就感知不到 change)
     */
    private val _changeBus = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val changeBus: Flow<String> = _changeBus.asSharedFlow()

    /** sleepy_prefs 里各键的落盘类型。 */
    enum class StorageType { BOOLEAN, INT, LONG, FLOAT, STRING }

    /**
     * 键的类型声明 — 绕过 typed setter 的写入方(调试接口)靠它校验,
     * 写错类型会让后续 getString/getInt/getFloat/getBoolean 抛 ClassCastException。
     * 键尚无现值时只能靠这里判断, 所以新增任何键都要登记(AppPrefsStorageTypeTest 对照源码锁定)。
     * 返回 null 表示不是应用自己的键。
     */
    fun declaredStorageType(key: String): StorageType? = when (key) {
        in FLOAT_KEYS -> StorageType.FLOAT
        in INT_KEYS -> StorageType.INT
        in LONG_KEYS -> StorageType.LONG
        in BOOLEAN_KEYS -> StorageType.BOOLEAN
        in STRING_KEYS -> StorageType.STRING
        else -> if (key.startsWith(HOLIDAY_TRANSFER_PREFIX)) StorageType.STRING
        else HolidayManager.cacheStorageType(key)
    }

    const val KEY_DARK = "dark_mode"
    const val KEY_REMINDER = "reminder_master"      // master toggle (default false)
    const val KEY_DAILY_ENABLED = "daily_reminder"   // daily sub-toggle (default true)
    const val KEY_DAILY_TIME = "daily_reminder_time" // "HH:mm" default "07:00"
    const val KEY_TOMORROW_REMINDER_ENABLED = "tomorrow_reminder" // bool default false
    const val KEY_TOMORROW_REMINDER_TIME = "tomorrow_reminder_time" // "HH:mm" default "22:00"
    const val KEY_TODAY_REMINDER_ENABLED = "today_reminder" // bool default true
    const val DEFAULT_TODAY_REMINDER_ENABLED = true
    const val DEFAULT_TOMORROW_REMINDER_ENABLED = false
    const val DEFAULT_TOMORROW_REMINDER_TIME = "22:00"
    const val KEY_BEFORE_CLASS_ENABLED = "before_class_enabled"       // bool default false
    const val KEY_BEFORE_CLASS_MINUTES = "before_class_minutes"       // int default 10
    const val KEY_CLASS_DND_ENABLED = "class_dnd_enabled"             // bool default false — 上课自动勿扰
    const val KEY_CALENDAR_TARGET_ID = "calendar_import_target_id"
    const val KEY_CALENDAR_IMPORT_RANGE = "calendar_import_range"
    const val KEY_CALENDAR_APPLY_TRANSFERS = "calendar_import_apply_transfers"
    const val KEY_CALENDAR_REMINDER_MINUTES = "calendar_import_reminder_minutes"
    const val KEY_CALENDAR_FIRST_ALARM = "calendar_import_first_alarm"
    const val KEY_CALENDAR_FIRST_ALARM_MINUTES = "calendar_import_first_alarm_minutes"
    const val KEY_BEFORE_CLASS_BANNER = "before_class_banner"         // bool default true
    const val KEY_BEFORE_CLASS_FLUID = "before_class_fluid"            // bool default false
    const val KEY_BEFORE_CLASS_MODE = "before_class_mode"             // string: banner|fluid — 互斥形态 tab (取代双开关)
    const val BEFORE_CLASS_MODE_BANNER = "banner"
    const val BEFORE_CLASS_MODE_FLUID = "fluid"
    const val KEY_BEFORE_CLASS_FLUID_PRIMARY = "before_class_fluid_primary" // name/time/room
    const val KEY_THEME = "theme_key"
    const val KEY_LANG = "language"
    const val KEY_DISPLAY_MODE = "display_mode" // "node" or "time" — 出厂默认 "time" (用户 2026-09-14: 默认显示时间段)
    const val KEY_GRID_SUB_INFO = "grid_sub_info" // "room" / "teacher" / "none" — 网格卡片副信息（周视图网格卡课程名下方那行；左栏已有节次，故此处不再显示节次/时间）
    const val KEY_CONFLICT_STYLE = "conflict_style" // "stack" / "fold" / "rail" — 冲突课程显示样式（网格视图同格冲突时；stack=叠层偏移, fold=折角揭示, rail=侧边竖轨, 默认 "rail"）
    const val KEY_CONFLICT_TOP_INSET = "conflict_top_inset" // Float dp — [已拆分停写] 旧共用值: A=右/下偏移 d, C=右缘让宽; 读取仅作迁移源
    val CONFLICT_TOP_INSET_RANGE = 4f..20f        // 滑杆量程(dp) — 叠层/竖轨两滑杆共用同一量程
    const val CONFLICT_TOP_INSET_DEFAULT = 7f     // 默认(dp) — 用户实测定版
    const val KEY_CONFLICT_STACK_INSET = "conflict_stack_inset" // Float dp — 叠层偏移量(STACK 专有, 用户 2026-09-04 拆分: 两样式独立配置不共享)
    const val KEY_CONFLICT_RAIL_INSET = "conflict_rail_inset"   // Float dp — 右缘让宽(RAIL 专有, 同上)
    const val KEY_CONFLICT_FOLD_SIZE = "conflict_fold_size" // Float dp — 折角幅度(fold 样式): 折痕直角边长, 视觉符号与命中区共用; 默认 16dp = 旧硬编码值
    val CONFLICT_FOLD_SIZE_RANGE = 8f..28f        // 拖杆量程(dp)
    const val CONFLICT_FOLD_SIZE_DEFAULT = 16f    // 默认(dp) — 沿用旧 FOLD_SIZE_DP 硬编码值
    const val KEY_START_VIEW = "start_view" // "full" / "cards" / "today" — 启动默认页（仅课表设置里设置；手动切换课表顶部视图不写入；出厂默认 cards）
    const val KEY_SHOW_VIEW_SWITCHER = "show_view_switcher" // boolean — 首页是否显示周视图/网格视图切换栏（默认 true）
    const val KEY_SHOW_DATE = "show_date"       // boolean — 网格视图表头显示当前日期（出厂默认 true，用户反馈找不到开关）
    const val KEY_VISIBLE_DAYS = "visible_days" // "1,2,3,4,5,6,7"
    const val KEY_COMPACT_WINDOW_TODAY_FIRST = "compact_window_today_first" // boolean — 最小档三天窗口锚点(2026-09-15 用户令)
    const val KEY_VERT_PUNCT_REPLACE = "vert_punct_replace" // bool default false (方案B开关)
    const val KEY_WIDGET_COLORLESS = "widget_colorless" // bool default false
    const val KEY_COURSE_COLORLESS = "course_colorless" // bool default false (App 课程胶囊专用)
    const val KEY_UNDO_DEPTH = "undo_depth" // Int: -1 无限, 0 禁用撤回, N 保留 N 步; 默认 5(多步撤回 spec D2)

    // ===== 课程配色三档模式 (spec-course-color-harmony §2.1) =====
    // 默认 CLASSIC=0 — 升级用户不切档则渲染零变化（stableHue 老路径, 不读 course_colors 表）
    const val KEY_COURSE_COLOR_MODE = "course_color_mode"           // int: 0 classic / 1 follow theme / 2 custom seed
    const val KEY_COURSE_COLOR_SEED_HUE = "course_color_seed_hue"   // float 0..360; -1 = 未初始化(CUSTOM 回落主题色)
    const val COURSE_COLOR_MODE_CLASSIC = 0
    const val COURSE_COLOR_MODE_FOLLOW_THEME = 1
    const val COURSE_COLOR_MODE_CUSTOM = 2
    const val COURSE_COLOR_SEED_UNSET = -1f
    const val KEY_WIDGET_SEPARATOR = "widget_separator" // bool default true (WeekView 纯文字课程间分隔线)
    const val KEY_GRID_SCALE = "grid_scale" // float 0.7~1.3 default 1.0 — 网格视图整体缩放(字号/行高/间距/圆角联动, issue#8)
    const val KEY_GRID_AUTO_HIDE_EMPTY_EVENING = "grid_auto_hide_empty_evening" // bool default false — 实验室: 网格视图自动收起无课晚间节次
    const val KEY_GRID_ADAPTIVE_HEIGHT = "grid_adaptive_height" // bool default false — 实验室: 网格视图自适应行高(默认固定 52dp 基座)
    const val KEY_GRID_EVENING_START = "grid_evening_start" // string "HH:mm" default 18:00 — 实验室: 晚间起始时间(用户自定义)
    const val KEY_GRID_ROW_SCALE = "grid_row_scale" // float default 1.0 — 双指行高缩放确认值(相对基座; 顶栏 tick 落盘, 撤回回退)
    const val KEY_GRID_PINCH_ZOOM = "grid_pinch_zoom" // bool default false — 实验室: 网格视图双指捏放行高(v1.0.56 默认关, 关=手势不挂; 存量缩放值不清)
    const val DEFAULT_GRID_PINCH_ZOOM = false
    const val KEY_GRID_SHOW_SEPARATORS = "grid_show_separators" // bool default false — 实验室: 网格额外分隔线
    const val DEFAULT_GRID_SHOW_SEPARATORS = false
    const val KEY_GRID_LONG_BREAK_SPACING = "grid_long_break_spacing" // bool default false — 实验室: 长课间额外留白
    const val DEFAULT_GRID_LONG_BREAK_SPACING = false
    const val KEY_NEAREST_BUSY_DAY = "nearest_busy_day" // bool default false — 今天没课时自动显示最近一个有课的日子（总开关）
    const val DEFAULT_NEAREST_BUSY_DAY = false
    const val KEY_NEAREST_BUSY_DAY_TRIGGER = "nearest_busy_day_trigger" // "after_classes"=上完课后 / "empty_day"=仅全天无课
    const val NEAREST_BUSY_DAY_TRIGGER_AFTER_CLASSES = "after_classes"
    const val NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY = "empty_day"
    const val KEY_NEAREST_BUSY_DAY_SCHEDULE = "nearest_busy_day_schedule" // bool default true — 主课表页生效
    const val KEY_NEAREST_BUSY_DAY_TODAY = "nearest_busy_day_today" // bool default true — 今日页生效
    const val KEY_NEAREST_BUSY_DAY_WIDGET_TODAY = "nearest_busy_day_widget_today" // bool default true — 今日小组件生效
    const val KEY_NEAREST_BUSY_DAY_WIDGET_TWODAY = "nearest_busy_day_widget_twoday" // bool default true — 双日小组件生效
    const val KEY_NEAREST_BUSY_DAY_WIDGET_WEEKGRID = "nearest_busy_day_widget_weekgrid" // bool default true — 周网格（含4x2横竖）小组件生效
    const val KEY_NEAREST_BUSY_DAY_WIDGET_WEEKLIST = "nearest_busy_day_widget_weeklist" // bool default true — 周列表与周视图小组件生效
    const val KEY_WEEK_SCALE = "week_scale" // float 0.7~1.3 default 1.0 — 周视图整体缩放(与网格视图互相独立, issue#8)
    const val KEY_GRID_CORNER_RATIO = "grid_corner_ratio" // float 0.0~2.0 default 1.0 — 网格/周视图圆角比例系数(乘基准 12/16dp, issue#8)
    const val KEY_WEEK_TWO_COLUMN = "week_two_column" // bool default false — 周视图两栏开关, issue#8
    const val KEY_WEEK_TWO_COLUMN_MODE = "week_two_column_mode" // "days"=按天对半分 / "balance"=按课程数动态平衡, issue#8
    const val KEY_WEEK_HIDE_EMPTY_DAYS = "week_hide_empty_days" // bool default false — 周视图隐藏无课日(仅两栏下生效, issue#8)
    // issue#26 课程别名 — 三场景各自开关, 默认 false = 显示原名
    const val KEY_WEEK_USE_ALIAS = "week_use_alias"     // bool default false — 周视图显示别名
    const val KEY_GRID_USE_ALIAS = "grid_use_alias"     // bool default false — 网格视图显示别名
    const val KEY_WIDGET_USE_ALIAS = "widget_use_alias" // bool default false — 全部小组件显示别名
    const val KEY_WIDGET_SCROLL_ENABLED = "widget_scroll_enabled" // bool default false — 强制滚动(实验), 默认 FIXED 固定窗口
    const val KEY_UPDATE_CHECK_ENABLED = "update_check_enabled" // bool default true — 启动检查 GitHub releases latest
    const val KEY_UPDATE_NOTICE_DISMISSED_VERSION = "update_notice_dismissed_version" // string — 关闭该版本更新提醒
    const val KEY_HIGH_REFRESH = "high_refresh_rate" // bool default true — 窗口 preferredDisplayModeId 钉屏幕最高刷率(流畅优先); 关=跟随系统省电调度
    const val KEY_NAV_DOCK = "nav_dock" // bool default false — 底栏形态: false=贴底(通栏), true=悬浮药丸(Dock, 底边留距)
    const val KEY_UI_STYLE = "ui_style" // classic / liquid_glass — independent application material
    const val KEY_DOCK_THEME = "dock_theme" // Legacy read-only migration source
    const val DOCK_THEME_CLASSIC = "classic"
    const val DOCK_THEME_LIQUID_GLASS = "liquid_glass"
    const val KEY_PERIOD_HEADER_LAYOUT = "period_header_layout" // "legacy" / "three_line", default legacy
    const val KEY_PERIOD_HEADER_STYLE = "period_header_style" // arabic / chinese / financial / circled / roman, default arabic
    const val KEY_PERIOD_HEADER_HANGING = "period_header_hanging" // Float time-width units, -1..1, default 0
    const val KEY_PERIOD_HEADER_SHOW_X = "period_header_show_x" // boolean, default false
    const val KEY_PERIOD_HEADER_HIDE_TIME = "period_header_hide_time" // boolean, default false (legacy header only)
    const val KEY_PERIOD_HEADER_TIME_ALIGNMENT = "period_header_time_alignment" // "dash" / "center", default dash
    const val KEY_PERIOD_HEADER_FONT_SCALE = "period_header_font_scale" // Float 0.7..1.5, default 1 — 左侧节次栏字号系数
    const val KEY_PERIOD_HEADER_WIDTH_SCALE = "period_header_width_scale" // Float 0.7..1.5, default 1 — 左侧节次栏宽度系数
    // 网格卡片文字(课程名 / 教室或教师)。位置为 0..1 的比例: 0 = 靠上或靠左, 0.5 = 居中, 1 = 靠下或靠右。
    const val KEY_GRID_NAME_TEXT_SCALE = "grid_name_text_scale" // Float 0.7..1.6, default 1
    const val KEY_GRID_NAME_MAX_LINES = "grid_name_max_lines" // Int 1..10, default 6
    const val KEY_GRID_NAME_POS_X = "grid_name_pos_x" // Float 0..1, default 0.5
    const val KEY_GRID_NAME_POS_Y = "grid_name_pos_y" // Float 0..1, default 0.5
    const val KEY_GRID_SUB_TEXT_SCALE = "grid_sub_text_scale" // Float 0.7..1.6, default 1
    const val KEY_GRID_SUB_MAX_LINES = "grid_sub_max_lines" // Int 1..6, default 2
    const val KEY_GRID_SUB_POS_X = "grid_sub_pos_x" // Float 0..1, default 0.5
    const val KEY_GRID_SUB_POS_Y = "grid_sub_pos_y" // Float 0..1, default 1
    const val KEY_THEME_MODE = "theme_mode"  // light/dark/system
    const val THEME_MODE_LIGHT = "light"
    const val THEME_MODE_DARK = "dark"
    const val THEME_MODE_SYSTEM = "system"

    // ===== 当前选中课表 (首页呈现与流体云通知对齐) =====
    const val KEY_CURRENT_TABLE_ID = "current_selected_table_id" // long, default -1L (未指定)

    // ===== 节假日灰显开关 =====
    const val KEY_HOLIDAY_GREY_HOLIDAY = "holiday_grey_holiday"   // bool default true
    const val KEY_HOLIDAY_GREY_WEEKEND = "holiday_grey_weekend"   // bool default true
    const val KEY_HOLIDAY_STYLE = "holiday_style"                  // "grey" / "strikethrough" default "grey"
    const val KEY_HOLIDAY_IGNORE_WORKDAY = "holiday_ignore_workday" // bool default true (补班日忽略)
    const val KEY_HOLIDAY_OVERRIDES = "holiday_overrides"           // JSON — 用户范围化覆盖(编辑/新增/删除节日段)
    const val KEY_CONFLICT_DEFAULT_TOP = "conflict_default_top"      // JSON {"day:startNode:step": layerRepId} — 冲突簇默认置顶图层; 默认空 = 全由 primaryComparator 决

    // ===== 节假日提醒规则开关 =====
    const val KEY_HOLIDAY_REMINDER_RULES_ENABLED = "holiday_reminder_rules_enabled"
    const val KEY_HOLIDAY_REMINDER_PUBLIC_HOLIDAY = "holiday_reminder_public_holiday"
    const val KEY_HOLIDAY_REMINDER_TRANSFER_HOLIDAY = "holiday_reminder_transfer_holiday"
    const val KEY_HOLIDAY_REMINDER_MAKEUP_WORKDAY = "holiday_reminder_makeup_workday"
    const val KEY_HOLIDAY_REMINDER_ORDINARY_WEEKEND = "holiday_reminder_ordinary_weekend"
    /** JSON array of JwSchoolInfo.stableKey — 教务直连最近成功导入的学校, 最多 3 个。 */
    const val KEY_RECENT_JW_SCHOOLS = "recent_jw_schools"

    private fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** 实际是否深色：dark→true, light→false, system→isSystemDark。isSystemDark 由调用方传入。 */
    fun isDarkMode(ctx: Context, isSystemDark: Boolean = false): Boolean {
        // 向后兼容：旧 boolean KEY_DARK 在无新三态时生效
        if (!sp(ctx).contains(KEY_THEME_MODE)) {
            val legacy = sp(ctx).all[KEY_DARK] as? Boolean
            if (legacy != null) return legacy
        }
        return when (getThemeMode(ctx)) {
            THEME_MODE_DARK -> true
            THEME_MODE_LIGHT -> false
            else -> isSystemDark
        }
    }

    // isSystemDark 由 UI 层用 isSystemInDarkTheme() 传入，避免在 object 里取系统配置。


    /** 主题模式：light / dark / system。默认 system。 */
    fun getThemeMode(ctx: Context): String =
        sp(ctx).getString(KEY_THEME_MODE, THEME_MODE_SYSTEM) ?: THEME_MODE_SYSTEM

    fun setThemeMode(ctx: Context, mode: String) {
        require(mode == THEME_MODE_LIGHT || mode == THEME_MODE_DARK || mode == THEME_MODE_SYSTEM)
        sp(ctx).edit().putString(KEY_THEME_MODE, mode).apply()
    }


    // ===== 主题色 =====

    fun getThemeKey(ctx: Context): String =
        sp(ctx).getString(KEY_THEME, com.lingion.sleepy.ui.theme.ThemePresets.KEY_DEFAULT)
            ?: com.lingion.sleepy.ui.theme.ThemePresets.KEY_DEFAULT

    fun setThemeKey(ctx: Context, key: String) {
        sp(ctx).edit().putString(KEY_THEME, key).apply()
    }

    fun themeKeyFlow(ctx: Context): Flow<String> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, k ->
            if (k == KEY_THEME) {
                val v = sp.getString(KEY_THEME, com.lingion.sleepy.ui.theme.ThemePresets.KEY_DEFAULT)
                    ?: com.lingion.sleepy.ui.theme.ThemePresets.KEY_DEFAULT
                trySend(v)
            }
        }
        val sp = sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(listener)
        trySend(getThemeKey(ctx))
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    // ===== 提醒 =====

    /** Master toggle — default false */
    fun isReminderEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_REMINDER, false)

    fun setReminderEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_REMINDER, v).apply()
    }

    /** Daily reminder sub-toggle — default true (only active when master on) */
    fun isDailyReminderEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_DAILY_ENABLED, true)

    fun setDailyReminderEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_DAILY_ENABLED, v).apply()
    }

    /** Daily reminder time "HH:mm" — default "07:00" */
    fun getDailyReminderTime(ctx: Context): String =
        sp(ctx).getString(KEY_DAILY_TIME, "07:00") ?: "07:00"

    fun setDailyReminderTime(ctx: Context, time: String) {
        sp(ctx).edit().putString(KEY_DAILY_TIME, time).apply()
    }

    /** Same-day reminder sub-toggle — default on preserves existing daily reminder behavior. */
    fun isTodayReminderEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_TODAY_REMINDER_ENABLED, DEFAULT_TODAY_REMINDER_ENABLED)

    fun setTodayReminderEnabled(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean(KEY_TODAY_REMINDER_ENABLED, enabled).apply()
    }

    /** Previous-evening reminder — default off so existing users do not receive a new notification. */
    fun isTomorrowReminderEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_TOMORROW_REMINDER_ENABLED, DEFAULT_TOMORROW_REMINDER_ENABLED)

    fun setTomorrowReminderEnabled(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean(KEY_TOMORROW_REMINDER_ENABLED, enabled).apply()
    }

    /** Previous-evening reminder time "HH:mm" — default "22:00". */
    fun getTomorrowReminderTime(ctx: Context): String =
        sp(ctx).getString(KEY_TOMORROW_REMINDER_TIME, DEFAULT_TOMORROW_REMINDER_TIME)
            ?: DEFAULT_TOMORROW_REMINDER_TIME

    fun setTomorrowReminderTime(ctx: Context, time: String) {
        sp(ctx).edit().putString(KEY_TOMORROW_REMINDER_TIME, time).apply()
    }

    /** Before-class reminder sub-toggle — default false */
    fun isBeforeClassEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_BEFORE_CLASS_ENABLED, false)

    fun setBeforeClassEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_BEFORE_CLASS_ENABLED, v).apply()
    }

    /** 上课自动勿扰开关 — default false; 生效需系统"通知策略访问"权限 */
    fun isClassDndEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_CLASS_DND_ENABLED, false)

    fun setClassDndEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_CLASS_DND_ENABLED, v).apply()
    }

    /** Minutes before class to notify — default 10 */
    fun getBeforeClassMinutes(ctx: Context): Int =
        sp(ctx).getInt(KEY_BEFORE_CLASS_MINUTES, 10)

    fun setBeforeClassMinutes(ctx: Context, minutes: Int) {
        sp(ctx).edit().putInt(KEY_BEFORE_CLASS_MINUTES, minutes).apply()
    }

    /** 撤回深度 — default 5; 不设 coerce: 合法域由输入控件挡, 存储层原样存 */
    fun getUndoDepth(ctx: Context): Int = sp(ctx).getInt(KEY_UNDO_DEPTH, UndoManager.DEFAULT_MAX_DEPTH)
    fun setUndoDepth(ctx: Context, v: Int) { sp(ctx).edit().putInt(KEY_UNDO_DEPTH, v).apply() }

    fun getCalendarTargetId(ctx: Context): Long = sp(ctx).getLong(KEY_CALENDAR_TARGET_ID, -1L)
    fun setCalendarTargetId(ctx: Context, id: Long) { sp(ctx).edit().putLong(KEY_CALENDAR_TARGET_ID, id).apply() }
    fun getCalendarImportRange(ctx: Context): String = sp(ctx).getString(KEY_CALENDAR_IMPORT_RANGE, "NEXT_WEEK") ?: "NEXT_WEEK"
    fun setCalendarImportRange(ctx: Context, range: String) {
        require(range in setOf("NEXT_WEEK", "NEXT_MONTH", "SEMESTER"))
        sp(ctx).edit().putString(KEY_CALENDAR_IMPORT_RANGE, range).apply()
    }
    fun isCalendarApplyTransfers(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_CALENDAR_APPLY_TRANSFERS, true)
    fun setCalendarApplyTransfers(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean(KEY_CALENDAR_APPLY_TRANSFERS, enabled).apply()
    }
    /** null means calendar events receive no ordinary reminder. */
    fun getCalendarReminderMinutes(ctx: Context): Int? = sp(ctx).getInt(KEY_CALENDAR_REMINDER_MINUTES, 15).takeIf { it >= 0 }
    fun setCalendarReminderMinutes(ctx: Context, minutes: Int?) {
        sp(ctx).edit().putInt(KEY_CALENDAR_REMINDER_MINUTES, minutes?.coerceIn(0, 999) ?: -1).apply()
    }
    fun isCalendarFirstAlarmEnabled(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_CALENDAR_FIRST_ALARM, false)
    fun setCalendarFirstAlarmEnabled(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean(KEY_CALENDAR_FIRST_ALARM, enabled).apply()
    }
    fun getCalendarFirstAlarmMinutes(ctx: Context): Int = sp(ctx).getInt(KEY_CALENDAR_FIRST_ALARM_MINUTES, 60).coerceIn(0, 999)
    fun setCalendarFirstAlarmMinutes(ctx: Context, minutes: Int) {
        sp(ctx).edit().putInt(KEY_CALENDAR_FIRST_ALARM_MINUTES, minutes.coerceIn(0, 999)).apply()
    }

    /**
     * 课前提醒形态 (互斥): "banner" 普通可划横幅 (手环/手表友好) | "fluid" 实况卡片。
     * 旧版双开关无损迁移: 未写过 mode 时, 由 KEY_BEFORE_CLASS_FLUID 推导。
     */
    fun getBeforeClassMode(ctx: Context): String {
        sp(ctx).getString(KEY_BEFORE_CLASS_MODE, null)?.let { return it }
        val legacyFluid = sp(ctx).getBoolean(KEY_BEFORE_CLASS_FLUID, false)
        return if (legacyFluid) BEFORE_CLASS_MODE_FLUID else BEFORE_CLASS_MODE_BANNER
    }

    fun setBeforeClassMode(ctx: Context, mode: String) {
        sp(ctx).edit().putString(KEY_BEFORE_CLASS_MODE, mode).apply()
    }

    fun isBeforeClassFluidEnabled(ctx: Context): Boolean =
        getBeforeClassMode(ctx) == BEFORE_CLASS_MODE_FLUID

    fun getBeforeClassFluidPrimary(ctx: Context): String =
        sp(ctx).getString(KEY_BEFORE_CLASS_FLUID_PRIMARY, "room") ?: "room"

    fun setBeforeClassFluidPrimary(ctx: Context, value: String) {
        require(value == "name" || value == "time" || value == "room" || value == "countdown")
        // 只写 PRIMARY；不再覆盖 FIELDS（多选字段集），否则用户配置的多字段组合被冲掉。
        sp(ctx).edit().putString(KEY_BEFORE_CLASS_FLUID_PRIMARY, value).apply()
    }


    fun getLanguage(ctx: Context): String =
        sp(ctx).getString(KEY_LANG, "zh-CN") ?: "zh-CN"

    fun setLanguage(ctx: Context, lang: String) {
        sp(ctx).edit().putString(KEY_LANG, lang).apply()
    }

    // ===== 显示模式：节次 / 时间 =====

    // 出厂默认 "time"（时间段）— 用户 2026-09-14 指令: 默认显示时间而非节次;
    // 设置页节次/时间二选一仍可改; 已手动设置过的老用户不受影响 (已存值优先)
    fun getDisplayMode(ctx: Context): String =
        sp(ctx).getString(KEY_DISPLAY_MODE, "time") ?: "time"

    fun setDisplayMode(ctx: Context, mode: String) {
        sp(ctx).edit().putString(KEY_DISPLAY_MODE, mode).apply()
    }

    // ===== 高刷新率(流畅优先) =====

    fun isHighRefresh(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HIGH_REFRESH, true)

    fun setHighRefresh(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HIGH_REFRESH, value).apply()
    }

    /** 底栏形态: false=贴底(默认), true=悬浮药丸 Dock */
    fun isNavDock(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NAV_DOCK, false)

    fun setNavDock(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NAV_DOCK, value).apply()
        _changeBus.tryEmit(KEY_NAV_DOCK)
    }

    fun navDockFlow(ctx: Context): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, k ->
            if (k == KEY_NAV_DOCK) {
                trySend(sp.getBoolean(KEY_NAV_DOCK, false))
            }
        }
        val sp = sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(listener)
        trySend(isNavDock(ctx))
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getUiStyle(ctx: Context): com.lingion.sleepy.ui.theme.UiStyle {
        val prefs = sp(ctx)
        val key = if (prefs.contains(KEY_UI_STYLE)) KEY_UI_STYLE else KEY_DOCK_THEME
        return com.lingion.sleepy.ui.theme.UiStyle.fromKey(prefs.getString(key, null))
    }

    fun setUiStyle(ctx: Context, style: com.lingion.sleepy.ui.theme.UiStyle) {
        sp(ctx).edit().putString(KEY_UI_STYLE, style.key).apply()
        _changeBus.tryEmit(KEY_UI_STYLE)
    }

    fun uiStyleFlow(ctx: Context): Flow<com.lingion.sleepy.ui.theme.UiStyle> = callbackFlow {
        val prefs = sp(ctx)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_UI_STYLE || key == KEY_DOCK_THEME) trySend(getUiStyle(ctx))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(getUiStyle(ctx))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    /** Compatibility API: old callers read and write the same application material choice. */
    fun getDockTheme(ctx: Context): String = getUiStyle(ctx).key

    fun setDockTheme(ctx: Context, theme: String) {
        require(theme == DOCK_THEME_CLASSIC || theme == DOCK_THEME_LIQUID_GLASS)
        setUiStyle(ctx, com.lingion.sleepy.ui.theme.UiStyle.fromKey(theme))
    }

    fun dockThemeFlow(ctx: Context): Flow<String> =
        uiStyleFlow(ctx).map { it.key }

    fun getUpdateNoticeDismissedVersion(ctx: Context): String =
        sp(ctx).getString(KEY_UPDATE_NOTICE_DISMISSED_VERSION, "").orEmpty()

    fun setUpdateNoticeDismissedVersion(ctx: Context, version: String) {
        sp(ctx).edit().putString(KEY_UPDATE_NOTICE_DISMISSED_VERSION, version).apply()
    }

    // ===== 网格卡片副信息：教室 / 教师 / 无 =====

    fun getGridSubInfo(ctx: Context): String {
        cachedGridSubInfo?.let { return it }
        val value = sp(ctx).getString(KEY_GRID_SUB_INFO, "room") ?: "room"
        cachedGridSubInfo = value
        return value
    }

    fun setGridSubInfo(ctx: Context, value: String) {
        require(value == "room" || value == "teacher" || value == "none")
        cachedGridSubInfo = value
        sp(ctx).edit().putString(KEY_GRID_SUB_INFO, value).apply()
    }

    // ===== 冲突课程显示样式：叠层 / 折角 / 竖轨 =====

    fun getConflictStyle(ctx: Context): String =
        sp(ctx).getString(KEY_CONFLICT_STYLE, "rail") ?: "rail"

    fun setConflictStyle(ctx: Context, value: String) {
        require(value == "stack" || value == "fold" || value == "rail")
        sp(ctx).edit().putString(KEY_CONFLICT_STYLE, value).apply()
    }

    // ===== 冲突顶卡收窄量(用户 2026-09-04 拆分: 叠层/竖轨独立配置不共享) =====
    // 首次读取时从旧共用 key 迁移一次(旧值复制到两新 key), 旧 key 停写保留仅作迁移源。

    fun getConflictStackInset(ctx: Context): Float {
        val sp = sp(ctx)
        if (!sp.contains(KEY_CONFLICT_STACK_INSET)) {
            sp.edit()
                .putFloat(KEY_CONFLICT_STACK_INSET, sp.getFloat(KEY_CONFLICT_TOP_INSET, CONFLICT_TOP_INSET_DEFAULT))
                .apply()
        }
        return sp.getFloat(KEY_CONFLICT_STACK_INSET, CONFLICT_TOP_INSET_DEFAULT)
    }

    fun setConflictStackInset(ctx: Context, value: Float) {
        require(value in CONFLICT_TOP_INSET_RANGE)
        sp(ctx).edit().putFloat(KEY_CONFLICT_STACK_INSET, value).apply()
    }

    fun getConflictRailInset(ctx: Context): Float {
        val sp = sp(ctx)
        if (!sp.contains(KEY_CONFLICT_RAIL_INSET)) {
            sp.edit()
                .putFloat(KEY_CONFLICT_RAIL_INSET, sp.getFloat(KEY_CONFLICT_TOP_INSET, CONFLICT_TOP_INSET_DEFAULT))
                .apply()
        }
        return sp.getFloat(KEY_CONFLICT_RAIL_INSET, CONFLICT_TOP_INSET_DEFAULT)
    }

    fun setConflictRailInset(ctx: Context, value: Float) {
        require(value in CONFLICT_TOP_INSET_RANGE)
        sp(ctx).edit().putFloat(KEY_CONFLICT_RAIL_INSET, value).apply()
    }

    // ===== 冲突折角幅度(fold 样式专有,用户 2026-09-03 拖杆) =====
    // 折痕直角边长 f(dp): 驱动 FoldCutShape 剪裁/flap 视觉/foldSwitchHitArea 命中区同一真值。

    fun getConflictFoldSize(ctx: Context): Float =
        sp(ctx).getFloat(KEY_CONFLICT_FOLD_SIZE, CONFLICT_FOLD_SIZE_DEFAULT)

    fun setConflictFoldSize(ctx: Context, value: Float) {
        require(value in CONFLICT_FOLD_SIZE_RANGE)
        sp(ctx).edit().putFloat(KEY_CONFLICT_FOLD_SIZE, value).apply()
    }

    // ===== 冲突簇默认置顶图层 =====
    // JSON Map<clusterKey, layerRepId>: clusterKey = "${day}:${startNode}:${step}",
    // layerRepId = 该簇某图层的 representative course id(选 layer = 整图层置顶,保持图层原子性)。
    // 写入空串视为清空(unset 单值);整个 map 用 JSON 编码,简易 org.json 实现,避免引第三方。

    fun getConflictDefaultTop(ctx: Context): Map<String, Long> {
        // 内存真相源优先:点击 → putConflictDefaultTop 同步更新 StateFlow → 订阅方
        // 同帧 recompose(用户 2026-09-02:「勾选的那一瞬间课表就应该完成置顶更新」)。
        // SharedPreferences 监听器回调不保证同帧(apply 异步落盘后才触发)。
        _conflictDefaultTopState.value.let { return it }
    }

    fun setConflictDefaultTop(ctx: Context, map: Map<String, Long>) {
        _conflictDefaultTopState.value = map.toMap()   // 同步内存 → 瞬时驱动 UI
        sp(ctx).edit().putString(KEY_CONFLICT_DEFAULT_TOP, encodeDefaultTopMap(map)).apply()
        _changeBus.tryEmit(KEY_CONFLICT_DEFAULT_TOP)
    }

    /** 修改单个 clusterKey;传 null = 删除该键(回退系统默认)。 */
    fun putConflictDefaultTop(ctx: Context, clusterKey: String, layerRepId: Long?) {
        val current = getConflictDefaultTop(ctx).toMutableMap()
        if (layerRepId == null) current.remove(clusterKey) else current[clusterKey] = layerRepId
        setConflictDefaultTop(ctx, current)
    }

    /**
     * 冷启动加载磁盘值进内存真相源 — 在 App 首个 Composable 订阅前调用一次即可,
     * 幂等(磁盘值与内存一致时 StateFlow 不发射)。
     */
    fun primeConflictDefaultTop(ctx: Context) {
        val disk = decodeDefaultTopMap(sp(ctx).getString(KEY_CONFLICT_DEFAULT_TOP, "{}") ?: "{}")
        if (_conflictDefaultTopState.value != disk) _conflictDefaultTopState.value = disk
    }

    /**
     * v7.10.2 瞬时更新通道 — StateFlow 调用 setValue 即同步换值,
     * collectAsState 订阅方同一帧 recompose;替代原 callbackFlow+SharedPreferences
     * 监听器路径(apply 异步 → 监听回调晚于点击帧,网格刷新滞后)。
     */
    private val _conflictDefaultTopState = MutableStateFlow<Map<String, Long>>(emptyMap())
    val conflictDefaultTopState: StateFlow<Map<String, Long>> = _conflictDefaultTopState.asStateFlow()

    fun conflictDefaultTopFlow(ctx: Context): Flow<Map<String, Long>> {
        primeConflictDefaultTop(ctx)
        return conflictDefaultTopState
    }

    private fun encodeDefaultTopMap(map: Map<String, Long>): String {
        val obj = org.json.JSONObject()
        for ((k, v) in map) obj.put(k, v)
        return obj.toString()
    }

    private fun decodeDefaultTopMap(json: String): Map<String, Long> {
        if (json.isBlank()) return emptyMap()
        return try {
            val obj = org.json.JSONObject(json)
            val out = mutableMapOf<String, Long>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = obj.optLong(k, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE } ?: continue
            }
            out
        } catch (_: Exception) { emptyMap() }
    }

    // ===== 启动默认页：周视图 / 网格 / 今日 =====

    // 出厂默认 "cards"（网格视图）— 用户反馈网格更好用，新装直接进网格
    fun getStartView(ctx: Context): String =
        sp(ctx).getString(KEY_START_VIEW, "cards") ?: "cards"

    fun setStartView(ctx: Context, value: String) {
        require(value == "full" || value == "cards" || value == "today")
        sp(ctx).edit().putString(KEY_START_VIEW, value).apply()
        _changeBus.tryEmit(KEY_START_VIEW)
    }

    fun startViewFlow(ctx: Context): Flow<String> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
            if (k == KEY_START_VIEW) {
                trySend(getStartView(ctx))
            }
        }
        val sp = sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(listener)
        trySend(getStartView(ctx))
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isShowViewSwitcher(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_SHOW_VIEW_SWITCHER, true)

    fun setShowViewSwitcher(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_SHOW_VIEW_SWITCHER, value).apply()
        _changeBus.tryEmit(KEY_SHOW_VIEW_SWITCHER)
    }

    // ===== 网格显示日期 =====

    // 出厂默认显示日期 — 用户反馈不知道开关在哪，直接默认开；设置页仍可关
    fun isShowDate(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_SHOW_DATE, true)

    fun setShowDate(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_SHOW_DATE, v).apply()
    }

    // ===== 可见天 =====

    fun getVisibleDays(ctx: Context): Set<Int> {
        cachedVisibleDays?.let { return it }
        val raw = sp(ctx).getString(KEY_VISIBLE_DAYS, "1,2,3,4,5,6,7") ?: "1,2,3,4,5,6,7"
        val parsed = raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        cachedVisibleDays = parsed
        return parsed
    }

    fun setVisibleDays(ctx: Context, days: Set<Int>) {
        val sorted = days.sorted().toSet()
        cachedVisibleDays = sorted
        sp(ctx).edit().putString(KEY_VISIBLE_DAYS, days.sorted().joinToString(",")).apply()
    }

    // ===== 最小档三天窗口 (「· 小」变体 compact 脸) =====

    /** true=今日居于第一位(今天/明天/后天); false=今日居于第二位(昨天/今天/明天)。默认 true */
    fun isCompactWindowTodayFirst(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_COMPACT_WINDOW_TODAY_FIRST, true)

    // ===== 竖排标点优化(方案B: 标点替换为 Unicode Vertical Forms) — 默认 false =====

    fun isVertPunctReplace(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_VERT_PUNCT_REPLACE, false)

    fun setVertPunctReplace(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_VERT_PUNCT_REPLACE, v).apply()
    }

    // ===== 小组件无色模式 — 默认 false =====

    fun isWidgetColorless(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WIDGET_COLORLESS, false)

    fun setWidgetColorless(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_WIDGET_COLORLESS, v).apply()
    }

    // ===== App 课程胶囊无色模式 — 默认 false =====

    fun isCourseColorless(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_COURSE_COLORLESS, false)

    fun setCourseColorless(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_COURSE_COLORLESS, v).apply()
    }

    // ===== 课程配色三档模式 + 种子色 — 默认 CLASSIC (spec-course-color-harmony) =====

    fun getCourseColorMode(ctx: Context): Int =
        sp(ctx).getInt(KEY_COURSE_COLOR_MODE, COURSE_COLOR_MODE_CLASSIC)

    fun setCourseColorMode(ctx: Context, v: Int) {
        require(v in COURSE_COLOR_MODE_CLASSIC..COURSE_COLOR_MODE_CUSTOM)
        sp(ctx).edit().putInt(KEY_COURSE_COLOR_MODE, v).apply()
        _changeBus.tryEmit(KEY_COURSE_COLOR_MODE)
    }

    /** mode 订阅通道 — 仿 themeKeyFlow(SP 监听 + distinctUntilChanged), 外观页三档单选用。 */
    fun courseColorModeFlow(ctx: Context): Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, k ->
            if (k == KEY_COURSE_COLOR_MODE) trySend(sp.getInt(KEY_COURSE_COLOR_MODE, COURSE_COLOR_MODE_CLASSIC))
        }
        val sp = sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(listener)
        trySend(getCourseColorMode(ctx))
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getCourseColorSeedHue(ctx: Context): Float =
        sp(ctx).getFloat(KEY_COURSE_COLOR_SEED_HUE, COURSE_COLOR_SEED_UNSET)

    fun setCourseColorSeedHue(ctx: Context, hue: Float) {
        require(hue in 0f..360f || hue == COURSE_COLOR_SEED_UNSET)
        sp(ctx).edit().putFloat(KEY_COURSE_COLOR_SEED_HUE, hue).apply()
        _changeBus.tryEmit(KEY_COURSE_COLOR_SEED_HUE)
    }

    /** seed 订阅通道 — 同 courseColorModeFlow; 外观页色相滑条 + 预览试算用。 */
    fun courseColorSeedHueFlow(ctx: Context): Flow<Float> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, k ->
            if (k == KEY_COURSE_COLOR_SEED_HUE) trySend(sp.getFloat(KEY_COURSE_COLOR_SEED_HUE, COURSE_COLOR_SEED_UNSET))
        }
        val sp = sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(listener)
        trySend(getCourseColorSeedHue(ctx))
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    // ===== WeekView 纯文字组件：课程间分隔线 — 默认 true =====

    fun isWidgetSeparator(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WIDGET_SEPARATOR, true)

    fun setWidgetSeparator(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_WIDGET_SEPARATOR, v).apply()
    }

    // ===== 视图整体缩放(issue#8) — 0.7~1.3, 默认 1.0 =====
    // 网格视图与周视图各一个系数, 互相独立(用户: 两边最优缩放不一样)
    // 联动项: 字号/行高/间距/圆角/内边距; 不影响小组件与列表视图

    fun getGridScale(ctx: Context): Float =
        sp(ctx).getFloat(KEY_GRID_SCALE, 1.0f).coerceIn(0.7f, 1.3f)

    fun setGridScale(ctx: Context, v: Float) {
        sp(ctx).edit().putFloat(KEY_GRID_SCALE, v.coerceIn(0.7f, 1.3f)).apply()
        _changeBus.tryEmit(KEY_GRID_SCALE)
    }

    fun isGridAutoHideEmptyEvening(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_AUTO_HIDE_EMPTY_EVENING, false)

    fun setGridAutoHideEmptyEvening(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_GRID_AUTO_HIDE_EMPTY_EVENING, v).apply()
        _changeBus.tryEmit(KEY_GRID_AUTO_HIDE_EMPTY_EVENING)
    }

    fun isGridAdaptiveHeight(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_ADAPTIVE_HEIGHT, false)

    fun setGridAdaptiveHeight(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_GRID_ADAPTIVE_HEIGHT, v).apply()
        _changeBus.tryEmit(KEY_GRID_ADAPTIVE_HEIGHT)
    }

    // v1.0.56 T3: 网格双指捏放行高开关(实验室, 默认关)
    fun isGridPinchZoom(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_PINCH_ZOOM, DEFAULT_GRID_PINCH_ZOOM)

    fun setGridPinchZoom(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_GRID_PINCH_ZOOM, v).apply()
        _changeBus.tryEmit(KEY_GRID_PINCH_ZOOM)
    }

    fun isGridShowSeparators(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_SHOW_SEPARATORS, DEFAULT_GRID_SHOW_SEPARATORS)

    fun setGridShowSeparators(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_GRID_SHOW_SEPARATORS, v).apply()
        _changeBus.tryEmit(KEY_GRID_SHOW_SEPARATORS)
    }

    fun isGridLongBreakSpacing(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_LONG_BREAK_SPACING, DEFAULT_GRID_LONG_BREAK_SPACING)

    fun setGridLongBreakSpacing(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_GRID_LONG_BREAK_SPACING, v).apply()
        _changeBus.tryEmit(KEY_GRID_LONG_BREAK_SPACING)
    }

    fun isNearestBusyDay(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY, DEFAULT_NEAREST_BUSY_DAY)

    fun setNearestBusyDay(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun getNearestBusyDayTriggerRaw(ctx: Context): String =
        sp(ctx).getString(KEY_NEAREST_BUSY_DAY_TRIGGER, NEAREST_BUSY_DAY_TRIGGER_AFTER_CLASSES)
            ?: NEAREST_BUSY_DAY_TRIGGER_AFTER_CLASSES

    fun getNearestBusyDayTrigger(ctx: Context): NearestBusyDayTrigger =
        if (getNearestBusyDayTriggerRaw(ctx) == NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY) {
            NearestBusyDayTrigger.EMPTY_DAY
        } else {
            NearestBusyDayTrigger.AFTER_CLASSES
        }

    fun setNearestBusyDayTrigger(ctx: Context, mode: String) {
        val normalized = if (mode == NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY) {
            NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY
        } else {
            NEAREST_BUSY_DAY_TRIGGER_AFTER_CLASSES
        }
        sp(ctx).edit().putString(KEY_NEAREST_BUSY_DAY_TRIGGER, normalized).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_TRIGGER)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDaySchedule(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_SCHEDULE, true)

    fun setNearestBusyDaySchedule(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_SCHEDULE, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_SCHEDULE)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayToday(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_TODAY, true)

    fun setNearestBusyDayToday(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_TODAY, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_TODAY)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayWidgetToday(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_TODAY, true)

    fun setNearestBusyDayWidgetToday(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_TODAY, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_WIDGET_TODAY)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayWidgetTwoDay(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_TWODAY, true)

    fun setNearestBusyDayWidgetTwoDay(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_TWODAY, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_WIDGET_TWODAY)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayWidgetWeekGrid(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKGRID, true)

    fun setNearestBusyDayWidgetWeekGrid(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKGRID, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKGRID)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayWidgetWeekList(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKLIST, true)

    fun setNearestBusyDayWidgetWeekList(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKLIST, v).apply()
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY_WIDGET_WEEKLIST)
        _changeBus.tryEmit(KEY_NEAREST_BUSY_DAY)
    }

    fun isNearestBusyDayEnabledForSchedule(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDaySchedule(ctx)

    fun isNearestBusyDayEnabledForToday(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDayToday(ctx)

    fun isNearestBusyDayEnabledForWidgetToday(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDayWidgetToday(ctx)

    fun isNearestBusyDayEnabledForWidgetTwoDay(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDayWidgetTwoDay(ctx)

    fun isNearestBusyDayEnabledForWidgetWeekGrid(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDayWidgetWeekGrid(ctx)

    fun isNearestBusyDayEnabledForWidgetWeekList(ctx: Context): Boolean =
        isNearestBusyDay(ctx) && isNearestBusyDayWidgetWeekList(ctx)

    fun getGridEveningStart(ctx: Context): String =
        sp(ctx).getString(KEY_GRID_EVENING_START, "18:00") ?: "18:00"

    fun setGridEveningStart(ctx: Context, v: String) {
        sp(ctx).edit().putString(KEY_GRID_EVENING_START, v).apply()
        _changeBus.tryEmit(KEY_GRID_EVENING_START)
    }

    fun getGridRowScale(ctx: Context): Float =
        sp(ctx).getFloat(KEY_GRID_ROW_SCALE, 1.0f)

    fun setGridRowScale(ctx: Context, v: Float) {
        sp(ctx).edit().putFloat(KEY_GRID_ROW_SCALE, v).apply()
        _changeBus.tryEmit(KEY_GRID_ROW_SCALE)
    }

    fun getWeekScale(ctx: Context): Float =
        sp(ctx).getFloat(KEY_WEEK_SCALE, 1.0f).coerceIn(0.7f, 1.3f)

    fun setWeekScale(ctx: Context, v: Float) {
        sp(ctx).edit().putFloat(KEY_WEEK_SCALE, v.coerceIn(0.7f, 1.3f)).apply()
        _changeBus.tryEmit(KEY_WEEK_SCALE)
    }

    // ===== 网格/周视图圆角比例(issue#8) — 0.0~2.0, 默认 1.0 =====
    // 系数乘基准圆角(网格卡 12dp/列表外框 16dp): 0=直角, 1=默认, 2=超圆。两视图共用一个值。

    fun getGridCornerRatio(ctx: Context): Float =
        sp(ctx).getFloat(KEY_GRID_CORNER_RATIO, 1.0f).coerceIn(0f, 2f)

    fun setGridCornerRatio(ctx: Context, v: Float) {
        sp(ctx).edit().putFloat(KEY_GRID_CORNER_RATIO, v.coerceIn(0f, 2f)).apply()
        _changeBus.tryEmit(KEY_GRID_CORNER_RATIO)
    }

    /**
     * Header layout has two durable states. Older builds stored horizontal/vertical;
     * map those values on read so an upgrade never leaves the UI without a selection.
     */
    fun getPeriodHeaderLayout(ctx: Context): String {
        return when (sp(ctx).getString(KEY_PERIOD_HEADER_LAYOUT, "legacy")) {
            "three_line", "vertical" -> "three_line"
            else -> "legacy"
        }
    }

    fun setPeriodHeaderLayout(ctx: Context, value: String) {
        require(value == "legacy" || value == "three_line")
        sp(ctx).edit().putString(KEY_PERIOD_HEADER_LAYOUT, value).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_LAYOUT)
    }

    fun getPeriodHeaderStyle(ctx: Context): String =
        sp(ctx).getString(KEY_PERIOD_HEADER_STYLE, "arabic") ?: "arabic"

    fun setPeriodHeaderStyle(ctx: Context, value: String) {
        require(value in setOf("arabic", "chinese", "financial", "circled", "roman"))
        sp(ctx).edit().putString(KEY_PERIOD_HEADER_STYLE, value).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_STYLE)
    }

    fun getPeriodHeaderHanging(ctx: Context): Float =
        sp(ctx).getFloat(KEY_PERIOD_HEADER_HANGING, 0f).coerceIn(-1f, 1f)

    fun setPeriodHeaderHanging(ctx: Context, value: Float) {
        sp(ctx).edit().putFloat(KEY_PERIOD_HEADER_HANGING, value.coerceIn(-1f, 1f)).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_HANGING)
    }

    fun isPeriodHeaderShowX(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_PERIOD_HEADER_SHOW_X, false)

    fun setPeriodHeaderShowX(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_PERIOD_HEADER_SHOW_X, value).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_SHOW_X)
    }

    fun isPeriodHeaderHideTime(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_PERIOD_HEADER_HIDE_TIME, false)

    fun setPeriodHeaderHideTime(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_PERIOD_HEADER_HIDE_TIME, value).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_HIDE_TIME)
    }

    fun getPeriodHeaderTimeAlignment(ctx: Context): String =
        when (sp(ctx).getString(KEY_PERIOD_HEADER_TIME_ALIGNMENT, "dash")) {
            "center" -> "center"
            else -> "dash"
        }

    fun setPeriodHeaderTimeAlignment(ctx: Context, value: String) {
        require(value == "dash" || value == "center")
        sp(ctx).edit().putString(KEY_PERIOD_HEADER_TIME_ALIGNMENT, value).apply()
        _changeBus.tryEmit(KEY_PERIOD_HEADER_TIME_ALIGNMENT)
    }

    fun getPeriodHeaderFontScale(ctx: Context): Float =
        sp(ctx).getFloat(KEY_PERIOD_HEADER_FONT_SCALE, 1f).coerceIn(PERIOD_HEADER_SIZE_RANGE)

    fun setPeriodHeaderFontScale(ctx: Context, value: Float) =
        putFloatAndNotify(ctx, KEY_PERIOD_HEADER_FONT_SCALE, value.coerceIn(PERIOD_HEADER_SIZE_RANGE))

    fun getPeriodHeaderWidthScale(ctx: Context): Float =
        sp(ctx).getFloat(KEY_PERIOD_HEADER_WIDTH_SCALE, 1f).coerceIn(PERIOD_HEADER_SIZE_RANGE)

    fun setPeriodHeaderWidthScale(ctx: Context, value: Float) =
        putFloatAndNotify(ctx, KEY_PERIOD_HEADER_WIDTH_SCALE, value.coerceIn(PERIOD_HEADER_SIZE_RANGE))

    // ===== 网格卡片文字 — 字号、行数、位置 =====

    val PERIOD_HEADER_SIZE_RANGE = 0.7f..1.5f
    val GRID_CARD_TEXT_SCALE_RANGE = 0.7f..1.6f
    val GRID_NAME_LINES_RANGE = 1..10
    val GRID_SUB_LINES_RANGE = 1..6

    /** 课程名与副信息的全部文字设置; 未设置的项取默认值, 与引入该设置前的外观一致。 */
    fun getGridCardText(ctx: Context): GridCardTextSpec {
        val prefs = sp(ctx)
        val d = GridCardTextSpec()
        return GridCardTextSpec(
            name = GridTextSpec(
                scale = prefs.getFloat(KEY_GRID_NAME_TEXT_SCALE, d.name.scale),
                maxLines = prefs.getInt(KEY_GRID_NAME_MAX_LINES, d.name.maxLines),
                x = prefs.getFloat(KEY_GRID_NAME_POS_X, d.name.x),
                y = prefs.getFloat(KEY_GRID_NAME_POS_Y, d.name.y),
            ).coerced(GRID_NAME_LINES_RANGE),
            sub = GridTextSpec(
                scale = prefs.getFloat(KEY_GRID_SUB_TEXT_SCALE, d.sub.scale),
                maxLines = prefs.getInt(KEY_GRID_SUB_MAX_LINES, d.sub.maxLines),
                x = prefs.getFloat(KEY_GRID_SUB_POS_X, d.sub.x),
                y = prefs.getFloat(KEY_GRID_SUB_POS_Y, d.sub.y),
            ).coerced(GRID_SUB_LINES_RANGE),
        )
    }

    fun setGridCardText(ctx: Context, value: GridCardTextSpec) {
        val name = value.name.coerced(GRID_NAME_LINES_RANGE)
        val sub = value.sub.coerced(GRID_SUB_LINES_RANGE)
        sp(ctx).edit()
            .putFloat(KEY_GRID_NAME_TEXT_SCALE, name.scale)
            .putInt(KEY_GRID_NAME_MAX_LINES, name.maxLines)
            .putFloat(KEY_GRID_NAME_POS_X, name.x)
            .putFloat(KEY_GRID_NAME_POS_Y, name.y)
            .putFloat(KEY_GRID_SUB_TEXT_SCALE, sub.scale)
            .putInt(KEY_GRID_SUB_MAX_LINES, sub.maxLines)
            .putFloat(KEY_GRID_SUB_POS_X, sub.x)
            .putFloat(KEY_GRID_SUB_POS_Y, sub.y)
            .apply()
        // 八个键一次写入, 只通知一次
        _changeBus.tryEmit(KEY_GRID_NAME_TEXT_SCALE)
    }

    private fun GridTextSpec.coerced(lines: IntRange) = GridTextSpec(
        scale = scale.coerceIn(GRID_CARD_TEXT_SCALE_RANGE),
        maxLines = maxLines.coerceIn(lines),
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f),
    )

    private fun putFloatAndNotify(ctx: Context, key: String, value: Float) {
        sp(ctx).edit().putFloat(key, value).apply()
        _changeBus.tryEmit(key)
    }

    // ===== 周视图两栏(issue#8) — 默认关 =====
    // 开启后周视图课程列表拆左右两栏, 省纵向滚动; 分栏标准二选一:
    //   days    = 按天对半分(前半周左/后半周右, 天数固定)
    //   balance = 按当天课程数动态平衡(逐天放进课少的栏, 两栏高度接近; 天位置不固定)

    fun isWeekTwoColumn(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WEEK_TWO_COLUMN, false)

    fun setWeekTwoColumn(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_WEEK_TWO_COLUMN, v).apply()
        _changeBus.tryEmit(KEY_WEEK_TWO_COLUMN)
    }

    fun getWeekTwoColumnMode(ctx: Context): String =
        sp(ctx).getString(KEY_WEEK_TWO_COLUMN_MODE, "days") ?: "days"

    fun setWeekTwoColumnMode(ctx: Context, v: String) {
        sp(ctx).edit().putString(KEY_WEEK_TWO_COLUMN_MODE, if (v == "balance") "balance" else "days").apply()
        _changeBus.tryEmit(KEY_WEEK_TWO_COLUMN_MODE)
    }

    fun isWeekHideEmptyDays(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WEEK_HIDE_EMPTY_DAYS, false)

    fun setWeekHideEmptyDays(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_WEEK_HIDE_EMPTY_DAYS, v).apply()
        _changeBus.tryEmit(KEY_WEEK_HIDE_EMPTY_DAYS)
    }

    // ===== issue#26 课程别名 — 三场景各自开关, 默认关(显示原名) =====
    // alias 只改"展示名"; 详情/预览/通知/导出等身份场景永远原名。
    // widget 是全局一档(渲染器无 widgetId, 与 colorless/separator/vertPunct 同先例)。

    fun isWeekUseAlias(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WEEK_USE_ALIAS, false)

    fun setWeekUseAlias(ctx: Context, v: Boolean) {
        sp(ctx).edit { putBoolean(KEY_WEEK_USE_ALIAS, v) }
        _changeBus.tryEmit(KEY_WEEK_USE_ALIAS)
    }

    fun isGridUseAlias(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_GRID_USE_ALIAS, false)

    fun setGridUseAlias(ctx: Context, v: Boolean) {
        sp(ctx).edit { putBoolean(KEY_GRID_USE_ALIAS, v) }
        _changeBus.tryEmit(KEY_GRID_USE_ALIAS)
    }

    fun isWidgetUseAlias(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WIDGET_USE_ALIAS, false)

    fun setWidgetUseAlias(ctx: Context, v: Boolean) {
        sp(ctx).edit { putBoolean(KEY_WIDGET_USE_ALIAS, v) }
        _changeBus.tryEmit(KEY_WIDGET_USE_ALIAS)
    }

    // 强制滚动(实验) — 旧全局一档 (设计 §6)。2026-09-14 起滚动改为 per-widget
    // (WidgetScrollStore), 本 key 只作「从未显式设置过的实例」的迁移默认, 不再写入。
    fun isWidgetScrollEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_WIDGET_SCROLL_ENABLED, false)

    // ===== 节假日灰显 =====

    /** 法定节假日灰显开关 — 默认 true */
    fun isHolidayGreyHoliday(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_GREY_HOLIDAY, true)

    fun setHolidayGreyHoliday(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_GREY_HOLIDAY, v).apply()
    }

    /** 周末灰显开关 — 默认 true */
    fun isHolidayGreyWeekend(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_GREY_WEEKEND, true)

    fun setHolidayGreyWeekend(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_GREY_WEEKEND, v).apply()
    }

    /** 灰显样式 — 默认 "grey" */
    fun getHolidayStyle(ctx: Context): String {
        cachedHolidayStyle?.let { return it }
        val style = sp(ctx).getString(KEY_HOLIDAY_STYLE, "grey") ?: "grey"
        cachedHolidayStyle = style
        return style
    }

    fun setHolidayStyle(ctx: Context, style: String) {
        require(style == "grey" || style == "strikethrough")
        cachedHolidayStyle = style
        sp(ctx).edit().putString(KEY_HOLIDAY_STYLE, style).apply()
    }

    /** 忽略补班日 — 默认 true */
    fun isHolidayIgnoreWorkday(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_IGNORE_WORKDAY, true)

    fun setHolidayIgnoreWorkday(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_IGNORE_WORKDAY, v).apply()
    }

    // ===== 节假日提醒规则开关 =====

    /** 节假日提醒规则总开关 — 默认 false */
    fun isHolidayReminderRulesEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_REMINDER_RULES_ENABLED, false)

    fun setHolidayReminderRulesEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_REMINDER_RULES_ENABLED, v).apply()
    }

    /** 法定节假日提醒 — 默认 true */
    fun isHolidayReminderPublicHolidayEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_REMINDER_PUBLIC_HOLIDAY, true)

    fun setHolidayReminderPublicHolidayEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_REMINDER_PUBLIC_HOLIDAY, v).apply()
    }

    /** 调休放假日提醒 — 默认 true */
    fun isHolidayReminderTransferHolidayEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_REMINDER_TRANSFER_HOLIDAY, true)

    fun setHolidayReminderTransferHolidayEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_REMINDER_TRANSFER_HOLIDAY, v).apply()
    }

    /** 补班工作日提醒 — 默认 true */
    fun isHolidayReminderMakeupWorkdayEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_REMINDER_MAKEUP_WORKDAY, true)

    fun setHolidayReminderMakeupWorkdayEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_REMINDER_MAKEUP_WORKDAY, v).apply()
    }

    /** 普通周末提醒 — 默认 true */
    fun isHolidayReminderOrdinaryWeekendEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_HOLIDAY_REMINDER_ORDINARY_WEEKEND, true)

    fun setHolidayReminderOrdinaryWeekendEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_HOLIDAY_REMINDER_ORDINARY_WEEKEND, v).apply()
    }

    // ===== 节假日用户覆盖（范围化段）=====

    /** 用户范围化覆盖段: 编辑/新增/删除节日段。JSON 由 HolidayRangeOps 编解码。 */
    fun getHolidayRanges(ctx: Context): List<com.lingion.sleepy.util.HolidayRange> {
        cachedHolidayRanges?.let { return it }
        val parsed = com.lingion.sleepy.util.HolidayRangeOps.decodeOverrides(sp(ctx).getString(KEY_HOLIDAY_OVERRIDES, "[]") ?: "[]")
        cachedHolidayRanges = parsed
        return parsed
    }

    fun setHolidayRanges(ctx: Context, ranges: List<com.lingion.sleepy.util.HolidayRange>) {
        cachedHolidayRanges = ranges
        sp(ctx).edit().putString(KEY_HOLIDAY_OVERRIDES, com.lingion.sleepy.util.HolidayRangeOps.encodeOverrides(ranges)).apply()
    }

    // ===== issue#44 调休映射(按课表隔离, 放假日→补班日) =====

    /**
     * 调休映射按课表 ID 单独存 key — 各校补法不同(同一天 A 校补周四、B 校补周一),
     * 全局一份会跨表套错。删表时可整键删除。
     */
    private fun transferKey(tableId: Long) = "$HOLIDAY_TRANSFER_PREFIX$tableId"

    /** 某课表的调休映射; 无表/未设置 = 空(全部按自然星期取课) */
    fun getHolidayTransfers(ctx: Context, tableId: Long): List<com.lingion.sleepy.util.HolidayTransferEntry> {
        holidayTransfersCache[tableId]?.let { return it }
        val parsed = com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.decodeTransfers(
            sp(ctx).getString(transferKey(tableId), "[]") ?: "[]"
        )
        holidayTransfersCache[tableId] = parsed
        return parsed
    }

    fun setHolidayTransfers(ctx: Context, tableId: Long, transfers: List<com.lingion.sleepy.util.HolidayTransferEntry>) {
        holidayTransfersCache[tableId] = transfers
        sp(ctx).edit().putString(
            transferKey(tableId),
            com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps.encodeTransfers(transfers)
        ).apply()
    }

    /**
     * 设/改某放假日的映射; [targetDate] = null → 清除该放假日(回到自然星期)。
     * 互斥(后选覆盖前选): 写入前移除同 targetDate 的既有条目 — 一天只能上一次课。
     */
    fun updateHolidayTransfer(
        ctx: Context,
        tableId: Long,
        sourceDate: java.time.LocalDate,
        targetDate: java.time.LocalDate?,
        segmentId: String
    ) {
        val ops = com.lingion.sleepy.util.HolidayRangeOps.HolidayTransferOps
        val existing = getHolidayTransfers(ctx, tableId)
        val next = if (targetDate == null) {
            existing.filterNot { it.sourceDate == sourceDate }
        } else {
            ops.withTargetExclusivity(existing, com.lingion.sleepy.util.HolidayTransferEntry(sourceDate, targetDate, segmentId))
        }
        setHolidayTransfers(ctx, tableId, next)
    }

    /** 删表时清掉该表映射 */
    fun clearHolidayTransfers(ctx: Context, tableId: Long) {
        holidayTransfersCache.remove(tableId)
        sp(ctx).edit().remove(transferKey(tableId)).apply()
    }

    // ===== 启动检查更新开关 =====

    fun isUpdateCheckEnabled(ctx: Context): Boolean =
        sp(ctx).getBoolean(KEY_UPDATE_CHECK_ENABLED, true)

    fun setUpdateCheckEnabled(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(KEY_UPDATE_CHECK_ENABLED, v).apply()
    }

    // ===== 当前选中课表 (首页呈现与通知对齐) =====

    fun getCurrentTableId(ctx: Context): Long? {
        val id = sp(ctx).getLong(KEY_CURRENT_TABLE_ID, -1L)
        return if (id > 0L) id else null
    }

    fun setCurrentTableId(ctx: Context, tableId: Long) {
        sp(ctx).edit().putLong(KEY_CURRENT_TABLE_ID, tableId).apply()
    }

    fun clearCurrentTableId(ctx: Context) {
        sp(ctx).edit().remove(KEY_CURRENT_TABLE_ID).apply()
    }

    // ===== 教务直连：最近导入的学校 =====

    fun getRecentJwSchoolKeys(ctx: Context): List<String> {
        cachedRecentJwSchoolKeys?.let { return it }
        val parsed = com.lingion.sleepy.data.jw.RecentJwSchools.sanitize(
            decodeRecentJwSchoolKeys(sp(ctx).getString(KEY_RECENT_JW_SCHOOLS, "[]") ?: "[]")
        )
        cachedRecentJwSchoolKeys = parsed
        return parsed
    }

    /** 仅在一次教务直连导入真正成功后调用；点选学校但未导入不写盘。 */
    fun recordRecentJwSchool(ctx: Context, stableKey: String) {
        if (stableKey.isBlank()) return
        val next = com.lingion.sleepy.data.jw.RecentJwSchools.merge(getRecentJwSchoolKeys(ctx), stableKey)
        cachedRecentJwSchoolKeys = next
        sp(ctx).edit().putString(KEY_RECENT_JW_SCHOOLS, encodeRecentJwSchoolKeys(next)).apply()
    }

    /** 同一 Activity 内导入成功后退回选校页也能立刻看到新条目。 */
    fun recentJwSchoolKeysFlow(ctx: Context): Flow<List<String>> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_RECENT_JW_SCHOOLS) trySend(getRecentJwSchoolKeys(ctx))
        }
        val preferences = sp(ctx)
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(getRecentJwSchoolKeys(ctx))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private fun encodeRecentJwSchoolKeys(keys: List<String>): String {
        val array = org.json.JSONArray()
        keys.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeRecentJwSchoolKeys(json: String): List<String> = try {
        val array = org.json.JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            array.optString(index, "").takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) { emptyList() }

    private const val HOLIDAY_TRANSFER_PREFIX = "holiday_transfer_"
    private val STRING_KEYS: Set<String> by lazy {
        setOf(
            KEY_DAILY_TIME,
            KEY_TOMORROW_REMINDER_TIME,
            KEY_CALENDAR_IMPORT_RANGE,
            KEY_BEFORE_CLASS_MODE,
            KEY_BEFORE_CLASS_FLUID_PRIMARY,
            KEY_THEME,
            KEY_LANG,
            KEY_DISPLAY_MODE,
            KEY_GRID_SUB_INFO,
            KEY_CONFLICT_STYLE,
            KEY_START_VIEW,
            KEY_VISIBLE_DAYS,
            KEY_GRID_EVENING_START,
            KEY_NEAREST_BUSY_DAY_TRIGGER,
            KEY_WEEK_TWO_COLUMN_MODE,
            KEY_UPDATE_NOTICE_DISMISSED_VERSION,
            KEY_UI_STYLE,
            KEY_DOCK_THEME,
            KEY_PERIOD_HEADER_LAYOUT,
            KEY_PERIOD_HEADER_STYLE,
            KEY_PERIOD_HEADER_TIME_ALIGNMENT,
            KEY_THEME_MODE,
            KEY_HOLIDAY_STYLE,
            KEY_HOLIDAY_OVERRIDES,
            KEY_CONFLICT_DEFAULT_TOP,
            KEY_RECENT_JW_SCHOOLS,
        )
    }
    private val FLOAT_KEYS: Set<String> by lazy {
        setOf(
            KEY_CONFLICT_STACK_INSET,
            KEY_CONFLICT_TOP_INSET,
            KEY_CONFLICT_RAIL_INSET,
            KEY_CONFLICT_FOLD_SIZE,
            KEY_COURSE_COLOR_SEED_HUE,
            KEY_GRID_SCALE,
            KEY_GRID_ROW_SCALE,
            KEY_WEEK_SCALE,
            KEY_GRID_CORNER_RATIO,
            KEY_PERIOD_HEADER_HANGING,
            KEY_PERIOD_HEADER_FONT_SCALE,
            KEY_PERIOD_HEADER_WIDTH_SCALE,
            KEY_GRID_NAME_TEXT_SCALE,
            KEY_GRID_NAME_POS_X,
            KEY_GRID_NAME_POS_Y,
            KEY_GRID_SUB_TEXT_SCALE,
            KEY_GRID_SUB_POS_X,
            KEY_GRID_SUB_POS_Y,
        )
    }
    private val INT_KEYS: Set<String> by lazy {
        setOf(
            KEY_BEFORE_CLASS_MINUTES,
            KEY_UNDO_DEPTH,
            KEY_CALENDAR_REMINDER_MINUTES,
            KEY_CALENDAR_FIRST_ALARM_MINUTES,
            KEY_COURSE_COLOR_MODE,
            KEY_GRID_NAME_MAX_LINES,
            KEY_GRID_SUB_MAX_LINES,
        )
    }
    private val LONG_KEYS: Set<String> by lazy {
        setOf(
            KEY_CALENDAR_TARGET_ID,
            KEY_CURRENT_TABLE_ID,
        )
    }
    private val BOOLEAN_KEYS: Set<String> by lazy {
        setOf(
            KEY_DARK,
            KEY_REMINDER,
            KEY_DAILY_ENABLED,
            KEY_TODAY_REMINDER_ENABLED,
            KEY_TOMORROW_REMINDER_ENABLED,
            KEY_BEFORE_CLASS_ENABLED,
            KEY_CLASS_DND_ENABLED,
            KEY_CALENDAR_APPLY_TRANSFERS,
            KEY_CALENDAR_FIRST_ALARM,
            KEY_BEFORE_CLASS_BANNER,
            KEY_BEFORE_CLASS_FLUID,
            KEY_HIGH_REFRESH,
            KEY_NAV_DOCK,
            KEY_SHOW_VIEW_SWITCHER,
            KEY_SHOW_DATE,
            KEY_COMPACT_WINDOW_TODAY_FIRST,
            KEY_VERT_PUNCT_REPLACE,
            KEY_WIDGET_COLORLESS,
            KEY_COURSE_COLORLESS,
            KEY_WIDGET_SEPARATOR,
            KEY_GRID_AUTO_HIDE_EMPTY_EVENING,
            KEY_GRID_ADAPTIVE_HEIGHT,
            KEY_GRID_PINCH_ZOOM,
            KEY_GRID_SHOW_SEPARATORS,
            KEY_GRID_LONG_BREAK_SPACING,
            KEY_NEAREST_BUSY_DAY,
            KEY_NEAREST_BUSY_DAY_SCHEDULE,
            KEY_NEAREST_BUSY_DAY_TODAY,
            KEY_NEAREST_BUSY_DAY_WIDGET_TODAY,
            KEY_NEAREST_BUSY_DAY_WIDGET_TWODAY,
            KEY_NEAREST_BUSY_DAY_WIDGET_WEEKGRID,
            KEY_NEAREST_BUSY_DAY_WIDGET_WEEKLIST,
            KEY_PERIOD_HEADER_SHOW_X,
            KEY_PERIOD_HEADER_HIDE_TIME,
            KEY_WEEK_TWO_COLUMN,
            KEY_WEEK_HIDE_EMPTY_DAYS,
            KEY_WEEK_USE_ALIAS,
            KEY_GRID_USE_ALIAS,
            KEY_WIDGET_USE_ALIAS,
            KEY_WIDGET_SCROLL_ENABLED,
            KEY_HOLIDAY_GREY_HOLIDAY,
            KEY_HOLIDAY_GREY_WEEKEND,
            KEY_HOLIDAY_IGNORE_WORKDAY,
            KEY_HOLIDAY_REMINDER_RULES_ENABLED,
            KEY_HOLIDAY_REMINDER_PUBLIC_HOLIDAY,
            KEY_HOLIDAY_REMINDER_TRANSFER_HOLIDAY,
            KEY_HOLIDAY_REMINDER_MAKEUP_WORKDAY,
            KEY_HOLIDAY_REMINDER_ORDINARY_WEEKEND,
            KEY_UPDATE_CHECK_ENABLED,
        )
    }
}
