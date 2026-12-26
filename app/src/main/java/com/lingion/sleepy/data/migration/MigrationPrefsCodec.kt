package com.lingion.sleepy.data.migration

import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.json.Json

/**
 * SharedPreferences 全量快照 codec — preferences / widgets / persisted_state 三个模块共用。
 *
 * 值带类型信封 (bool/int/long/float/string/string_set): 导入端按信封还原,
 * 不依赖 Android 端 getString-then-parse 的猜测; 未知键原样保留。
 */
object MigrationPrefsCodec {

    @Serializable
    data class PrefValue(
        val type: PrefType,
        val bool: Boolean = false,
        /** int 与 long 统一走这里 (JS 端 number 精度内, iOS 端 Int64)。 */
        val number: Long = 0L,
        val float: Float = 0f,
        val string: String = "",
        val stringSet: List<String> = emptyList(),
    )

    @Serializable
    enum class PrefType { BOOL, INT, LONG, FLOAT, STRING, STRING_SET }

    @Serializable
    data class PrefsFileSnapshot(val entries: Map<String, PrefValue> = emptyMap())

    @Serializable
    data class PrefsSnapshot(val files: Map<String, PrefsFileSnapshot> = emptyMap())

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * 本机用 getInt / getLong 读取的键。iOS 端的旧备份把整型键标成 LONG,
     * 原样写回后 getInt 抛 ClassCastException, 所以恢复时按键名还原宽度;
     * 越界值与非整数信封一律跳过。新增此类偏好键时要同步本表。
     */
    private val INT_KEYS = setOf(
        "before_class_minutes",
        "undo_depth",
        "calendar_import_reminder_minutes",
        "calendar_import_first_alarm_minutes",
        "course_color_mode",
        "grid_name_max_lines",
        "grid_sub_max_lines",
    )
    private val LONG_KEYS = setOf("current_selected_table_id", "calendar_import_target_id")
    private val LONG_KEY_PREFIXES = listOf("app_widget_", "today_nav_sel_", "today_nav_anchor_")
    private val INT_RANGE = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()

    private fun PrefValue.isIntegral(): Boolean = type == PrefType.INT || type == PrefType.LONG

    fun encode(snapshot: PrefsSnapshot): String =
        json.encodeToString(PrefsSnapshot.serializer(), snapshot)

    fun decode(text: String): PrefsSnapshot =
        json.decodeFromString(PrefsSnapshot.serializer(), text)

    /** 从单个 SharedPreferences 收集全量键值 (类型按运行时实际值判别)。 */
    fun collect(prefs: SharedPreferences): PrefsFileSnapshot {
        val entries = LinkedHashMap<String, PrefValue>()
        for ((key, raw) in prefs.all) {
            val value = when (raw) {
                is Boolean -> PrefValue(PrefType.BOOL, bool = raw)
                is Int -> PrefValue(PrefType.INT, number = raw.toLong())
                is Long -> PrefValue(PrefType.LONG, number = raw)
                is Float -> PrefValue(PrefType.FLOAT, float = raw)
                is String -> PrefValue(PrefType.STRING, string = raw)
                is Set<*> -> @Suppress("UNCHECKED_CAST") PrefValue(
                    PrefType.STRING_SET,
                    stringSet = (raw as? Set<String>).orEmpty().sorted(),
                )
                else -> null // 未来新类型: 忽略并继续, 不阻断导出
            }
            if (value != null) entries[key] = value
        }
        return PrefsFileSnapshot(entries)
    }

    /**
     * 合并导入时处理引用课表 ID 的键: 课表在本机换了新 ID, 按 [tableIdMap] 改写,
     * 映射不到的丢弃; 当前课表与小组件绑定在本机已有值时保留本机。
     */
    fun remapTableIds(
        snapshot: PrefsFileSnapshot,
        local: SharedPreferences,
        tableIdMap: Map<Long, Long>,
    ): PrefsFileSnapshot {
        val entries = LinkedHashMap<String, PrefValue>()
        for ((key, value) in snapshot.entries) {
            when {
                key == "current_selected_table_id" || key.startsWith("app_widget_") -> {
                    val newId = tableIdMap[value.number]
                    if (newId != null && !local.contains(key)) entries[key] = value.copy(number = newId)
                }
                key.startsWith("holiday_transfer_") -> {
                    val newId = tableIdMap[key.removePrefix("holiday_transfer_").toLongOrNull()]
                    if (newId != null) entries["holiday_transfer_$newId"] = value
                }
                else -> entries[key] = value
            }
        }
        return PrefsFileSnapshot(entries)
    }

    /**
     * 写回单个 SharedPreferences。
     * @param merge true=仅覆盖同名键; false=先 clear 再写入 (模块级全量替换)。
     */
    fun apply(prefs: SharedPreferences, snapshot: PrefsFileSnapshot, merge: Boolean) {
        val editor = prefs.edit()
        if (!merge) editor.clear()
        for ((key, value) in snapshot.entries) {
            // 读取端按固定类型取值的数值键以本机声明类型为准, 不信任信封类型
            if (key in INT_KEYS) {
                if (value.isIntegral() && value.number in INT_RANGE) editor.putInt(key, value.number.toInt())
                continue
            }
            if (key in LONG_KEYS || LONG_KEY_PREFIXES.any { key.startsWith(it) }) {
                if (value.isIntegral()) editor.putLong(key, value.number)
                continue
            }
            when (value.type) {
                PrefType.BOOL -> editor.putBoolean(key, value.bool)
                PrefType.INT -> editor.putInt(key, value.number.toInt())
                PrefType.LONG -> editor.putLong(key, value.number)
                PrefType.FLOAT -> editor.putFloat(key, value.float)
                PrefType.STRING -> editor.putString(key, value.string)
                PrefType.STRING_SET -> editor.putStringSet(key, value.stringSet.toSet())
            }
        }
        editor.apply()
    }
}

/** 各模块覆盖的 SharedPreferences 文件清单 (debug_import 为调试通道, 永不迁移)。 */
object MigrationPrefsFileMap {
    val PREFERENCES: List<String> = listOf(
        "sleepy_prefs",     // AppPrefs 主文件 (212+ 键)
        "custom_themes",    // 自定义主题
    )
    val WIDGETS: List<String> = listOf(
        "widget_bindings",
        "widget_scroll_prefs",
        "widget_compact_window_prefs",
        "widget_today_nav",
        "widget_today_appearance",
        "widget_wide_grid",
    )
    val PERSISTED_STATE: List<String> = emptyList() // Android 端当前无独立持久态; 预留给两端未来扩展

    fun filesOf(module: MigrationModule): List<String> = when (module) {
        MigrationModule.PREFERENCES -> PREFERENCES
        MigrationModule.WIDGETS -> WIDGETS
        MigrationModule.PERSISTED_STATE -> PERSISTED_STATE
        else -> emptyList()
    }
}
