package com.lingion.sleepy.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.lingion.sleepy.util.AppClock

/**
 * 节假日管理器 - 从网络获取法定节假日，App 内判断是否显示灰显。
 *
 * API: https://unpkg.com/holiday-calendar/data/CN/{year}.json
 * 格式: {"year":2025,"region":"CN","dates":[{"date":"2025-01-01","name":"元旦","type":"public_holiday"}]}
 *
 * 数据源为 cg-zhou/holiday-calendar 的 CN 数据集（https://github.com/cg-zhou/holiday-calendar，MIT）。
 */

/** 带名称的节假日/补班日条目 */
data class HolidayEntry(val date: LocalDate, val name: String, val type: String)

data class HolidayYearData(
    val entries: List<HolidayEntry>,
    val available: Boolean,
)

object HolidayManager {
    /** API 条目类型: 法定节假日 / 补班日(周末但要上课) */
    const val TYPE_PUBLIC_HOLIDAY = "public_holiday"
    const val TYPE_TRANSFER_WORKDAY = "transfer_workday"

    private const val BASE_URL = "https://unpkg.com/holiday-calendar/data/CN/"
    /** 与 AppPrefs 同一个 SharedPreferences 文件 */
    private const val PREFS_NAME = "sleepy_prefs"
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    private val entriesCache = java.util.concurrent.ConcurrentHashMap<Int, List<HolidayEntry>>()
    /** First-frame UI snapshot only: null means not cached; an empty list is a cached empty year.
     * Never reads preferences or parses JSON on the composition thread. */
    fun peekYearEntries(year: Int): List<HolidayEntry>? = entriesCache[year]

    /** 各年数据是否拉取成功过(空结果+成功=false => 网络失败) */
    private val yearFetchFailed = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()

    /** 拉取失败的单调时刻 (毫秒), 冷却期内不再发请求。 */
    private val yearFailedAt = java.util.concurrent.ConcurrentHashMap<Int, Long>()
    private const val FAILURE_COOLDOWN_MS = 5 * 60_000L

    internal fun inFailureCooldown(failedAtMs: Long?, nowMs: Long): Boolean =
        failedAtMs != null && nowMs - failedAtMs < FAILURE_COOLDOWN_MS

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000

    /**
     * 磁盘缓存 — 拉成功一次即落盘, 进程重启后仍有效。
     * 刷新走 [refreshYearEntries] 强制绕过内存+磁盘。
     */
    private const val CACHE_KEY_PREFIX = "holiday_entries_"
    private const val CACHE_LOADED_SUFFIX = "_loaded"
    private fun cacheKey(year: Int) = CACHE_KEY_PREFIX + year
    private fun loadedKey(year: Int) = cacheKey(year) + CACHE_LOADED_SUFFIX

    /** 本对象写进 sleepy_prefs 的缓存键类型; 其他键返回 null。 */
    internal fun cacheStorageType(key: String): AppPrefs.StorageType? = when {
        !key.startsWith(CACHE_KEY_PREFIX) -> null
        key.endsWith(CACHE_LOADED_SUFFIX) -> AppPrefs.StorageType.BOOLEAN
        else -> AppPrefs.StorageType.STRING
    }

    private fun diskCache(ctx: Context, year: Int): List<HolidayEntry>? {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // loaded 标记与数据同写: 空年份(该年确实无数据)也视为已缓存, 否则每次启动都会重复请求
        if (!prefs.getBoolean(loadedKey(year), false)) return null
        val json = prefs.getString(cacheKey(year), null) ?: return null
        return try {
            val dates = org.json.JSONArray(json)
            val wrapped = org.json.JSONObject().put("dates", dates)
            parseEntries(wrapped.toString())
        } catch (_: Exception) {
            null
        }
    }
    private fun writeDiskCache(ctx: Context, year: Int, entries: List<HolidayEntry>) {
        val arr = org.json.JSONArray()
        entries.forEach { e ->
            arr.put(org.json.JSONObject().put("date", e.date.toString()).put("name", e.name).put("type", e.type))
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(cacheKey(year), arr.toString())
            .putBoolean(loadedKey(year), true)
            .apply()
    }

    /** 判断某日期是否为周末 */
    fun isWeekend(date: LocalDate): Boolean {
        return date.dayOfWeek.value == 6 || date.dayOfWeek.value == 7
    }

    /** 纯决策核: 日期在法定节假日集合内且该日未被调休映射 → 应跳过课程类提醒。 */
    internal fun decideSkipPublicHoliday(
        date: LocalDate,
        holidays: Set<LocalDate>,
        dateHasTransfer: Boolean,
    ): Boolean = date in holidays && !dateHasTransfer

    /** Cache-only year entries: memory cache → disk cache → emptyList; never performs network I/O. */
    fun getCachedYearEntries(ctx: Context, year: Int): List<HolidayEntry> {
        entriesCache[year]?.let { return it }
        diskCache(ctx, year)?.let {
            entriesCache[year] = it
            return it
        }
        return emptyList()
    }

    /** Cache-only holiday decision for scheduler/recovery paths; never performs network I/O. */
    fun isPublicHolidayCached(ctx: Context, date: LocalDate, tableId: Long? = null): Boolean {
        if (!AppPrefs.isHolidayGreyHoliday(ctx)) return false
        val networkEntries = getCachedYearEntries(ctx, date.year)
        val ranges = AppPrefs.getHolidayRanges(ctx)
        val merged = HolidayRangeOps.mergeSegments(networkEntries, ranges)
        val (holidays, _) = HolidayRangeOps.toSets(merged.active)
        val hasTransfer = tableId != null &&
            HolidayRangeOps.HolidayTransferOps.transferFor(date, AppPrefs.getHolidayTransfers(ctx, tableId)) != null
        return decideSkipPublicHoliday(date, holidays, hasTransfer)
    }

    /**
     * 批量纯缓存快速计算整周各星期几（1..7）是否灰显。
     * 避免逐日重复读取 SharedPreferences 及重复解析 JSON，纯内存运算无 IO 挂起。
     */
    fun fastComputeGreyDays(
        ctx: Context,
        datesByDay: Map<Int, LocalDate>,
        tableId: Long? = null,
        transfers: List<HolidayTransferEntry> = emptyList(),
    ): Set<Int> {
        val greyHoliday = AppPrefs.isHolidayGreyHoliday(ctx)
        val greyWeekend = AppPrefs.isHolidayGreyWeekend(ctx)
        if (!greyHoliday && !greyWeekend) return emptySet()

        val ignoreWorkday = AppPrefs.isHolidayIgnoreWorkday(ctx)
        val ranges = AppPrefs.getHolidayRanges(ctx)
        val years = datesByDay.values.map { it.year }.distinct()
        val customWorkdays = if (tableId != null) {
            transfers.map { it.targetDate }.toSet()
        } else emptySet()

        val yearData = years.associateWith { year ->
            val entries = getCachedYearEntries(ctx, year)
            val merged = HolidayRangeOps.mergeSegments(entries, ranges)
            HolidayRangeOps.toSets(merged.active)
        }

        val result = mutableSetOf<Int>()
        for ((day, date) in datesByDay) {
            val (holidays, networkWorkdays) = yearData[date.year] ?: (emptySet<LocalDate>() to emptySet<LocalDate>())
            val workdays = if (greyWeekend && ignoreWorkday) networkWorkdays + customWorkdays else emptySet()
            val hasTransfer = tableId != null && HolidayRangeOps.HolidayTransferOps.transferFor(date, transfers) != null
            if (decideGrey(
                date = date,
                holidays = holidays,
                workdays = workdays,
                greyHoliday = greyHoliday,
                greyWeekend = greyWeekend,
                ignoreWorkday = ignoreWorkday,
                dateHasTransfer = hasTransfer
            )) {
                result.add(day)
            }
        }
        return result
    }


    /** 判断某日期是否应该灰显（根据用户设置，含用户范围化覆盖）。
     *  [tableId] 给定时同时查该表调休映射: 命中映射的放假日那天要上课, 永不灰 (issue#44)。 */
    suspend fun shouldGrey(ctx: Context, date: LocalDate, tableId: Long? = null): Boolean {
        val ranges = AppPrefs.getHolidayRanges(ctx)
        val networkEntries = getYearEntries(ctx, date.year)
        val merged = HolidayRangeOps.mergeSegments(networkEntries, ranges)
        val (holidays, networkWorkdays) = HolidayRangeOps.toSets(merged.active)
        // 补班日集合 = 网络法定补班日 + 用户自定义补班日(映射的 targetDate)
        val customWorkdays = if (tableId != null) {
            AppPrefs.getHolidayTransfers(ctx, tableId).map { it.targetDate }.toSet()
        } else emptySet()
        val workdays = networkWorkdays + customWorkdays
        val workdaysForWeekend = if (AppPrefs.isHolidayGreyWeekend(ctx) && AppPrefs.isHolidayIgnoreWorkday(ctx)) {
            workdays
        } else emptySet()
        val hasTransfer = tableId != null &&
            HolidayRangeOps.HolidayTransferOps.transferFor(date, AppPrefs.getHolidayTransfers(ctx, tableId)) != null
        return decideGrey(
            date = date,
            holidays = holidays,
            workdays = workdaysForWeekend,
            greyHoliday = AppPrefs.isHolidayGreyHoliday(ctx),
            greyWeekend = AppPrefs.isHolidayGreyWeekend(ctx),
            ignoreWorkday = AppPrefs.isHolidayIgnoreWorkday(ctx),
            dateHasTransfer = hasTransfer
        )
    }

    /**
     * 获取某年全部原始网络条目(节假日+补班日, 带名称, 不含用户覆盖)。
     * 取数顺序: 内存缓存 → 磁盘缓存(拉成功一次即永久) → 网络。
     * 空列表 + [yearFetchFailed] 为 true 表示网络失败而非"该年无数据"。
     * 灰显判定与设置页共用的唯一取数路径; 覆盖合并由调用方用 [HolidayRangeOps.mergeSegments] 完成。
     */
    suspend fun getYearEntries(ctx: Context, year: Int): List<HolidayEntry> {
        entriesCache[year]?.let { return it }
        diskCache(ctx, year)?.let {
            entriesCache[year] = it
            return it
        }
        // 离线时提醒与勿扰重排会逐日逐表调用, 刚失败过就直接按不可用返回
        if (inFailureCooldown(yearFailedAt[year], monotonicMs())) return emptyList()
        val entries = fetchEntries(year)
        if (entries.isEmpty() && isYearFetchFailed(year)) {
            yearFailedAt[year] = monotonicMs()
        } else {
            yearFailedAt.remove(year)
        }
        if (entries.isNotEmpty() || !isYearFetchFailed(year)) {
            // 成功(含空年份, loaded 标记保证空数据也算已缓存)才落盘; 网络失败不缓存失败态
            entriesCache[year] = entries
            writeDiskCache(ctx, year, entries)
        }
        return entries
    }

    suspend fun getYearData(ctx: Context, year: Int): HolidayYearData {
        val cacheEntries = entriesCache[year] ?: diskCache(ctx, year)
        val entries = cacheEntries ?: getYearEntries(ctx, year)
        if (cacheEntries != null) entriesCache[year] = cacheEntries
        val effective = HolidayRangeOps.mergeSegments(entries, AppPrefs.getHolidayRanges(ctx)).active
        val effectiveEntries = effective.flatMap { segment ->
            generateSequence(segment.startDate) { previous ->
                previous.plusDays(1).takeUnless { it.isAfter(segment.endDate) }
            }.map { date -> HolidayEntry(date, segment.name, segment.type) }.toList()
        }
        return yearData(effectiveEntries, isYearFetchFailed(year), hasCachedData = cacheEntries != null)
    }

    internal fun yearData(
        entries: List<HolidayEntry>,
        fetchFailed: Boolean,
        hasCachedData: Boolean,
    ): HolidayYearData = HolidayYearData(
        entries = entries,
        // User overrides can classify specific dates, but cannot make an unavailable
        // network year authoritative for every other date.
        available = hasCachedData || !fetchFailed,
    )

    internal fun refreshedEntries(
        cached: List<HolidayEntry>?,
        fetched: List<HolidayEntry>,
        fetchFailed: Boolean,
    ): List<HolidayEntry> = if (fetchFailed) cached ?: fetched else fetched

    /** 某年数据是否因网络原因拉取失败 */
    fun isYearFetchFailed(year: Int): Boolean = yearFetchFailed[year] == true

    /** 强制重新拉取某年条目(设置页"刷新"按钮用): 绕过内存+磁盘缓存。 */
    suspend fun refreshYearEntries(ctx: Context, year: Int): List<HolidayEntry> {
        val cached = entriesCache[year] ?: diskCache(ctx, year)
        if (cached != null) entriesCache[year] = cached
        yearFetchFailed.remove(year)

        val fetched = fetchEntries(year)
        val fetchFailed = isYearFetchFailed(year)
        val result = refreshedEntries(cached, fetched, fetchFailed)
        if (!fetchFailed) {
            entriesCache[year] = fetched
            writeDiskCache(ctx, year, fetched)
        }
        return result
    }

    /** 拉取并解析某年全部条目(带名称), 供二级页展示 */
    private suspend fun fetchEntries(year: Int): List<HolidayEntry> = withContext(Dispatchers.IO) {
        val url = "$BASE_URL$year.json"
        val conn = try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = CONNECT_TIMEOUT_MS
            c.readTimeout = READ_TIMEOUT_MS
            c.setRequestProperty("User-Agent", "Sleepy/holiday")
            c
        } catch (_: Exception) {
            yearFetchFailed[year] = true
            return@withContext emptyList()
        }
        try {
            if (conn.responseCode !in 200..299) {
                yearFetchFailed[year] = true
                return@withContext emptyList()
            }
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            val entries = parseEntries(json)
            if (entries.isEmpty() && !json.contains("\"dates\"")) {
                // 返回体异常(非预期结构)视为失败
                yearFetchFailed[year] = true
            } else {
                yearFetchFailed.remove(year)
            }
            entries
        } catch (_: Exception) {
            yearFetchFailed[year] = true
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    /** 解析 API JSON 为条目列表(纯函数, 单测覆盖) */
    fun parseEntries(json: String): List<HolidayEntry> {
        return try {
            val root = JSONObject(json)
            val dates = root.optJSONArray("dates") ?: return emptyList()
            val entries = mutableListOf<HolidayEntry>()
            for (i in 0 until dates.length()) {
                val entry = dates.getJSONObject(i)
                val date = parseDate(entry.optString("date", "")) ?: continue
                entries.add(
                    HolidayEntry(
                        date = date,
                        name = entry.optString("name", ""),
                        type = entry.optString("type", "")
                    )
                )
            }
            entries.sortedBy { it.date }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseDate(dateStr: String): LocalDate? = try {
        LocalDate.parse(dateStr, dateFormat)
    } catch (_: Exception) {
        null
    }

    /** 预加载当前年和明年的节假日数据 */
    suspend fun preload(ctx: Context) {
        val year = LocalDate.now(AppClock).year
        getYearEntries(ctx, year); getYearEntries(ctx, year + 1)
    }

    /**
     * 灰显判定纯函数(无 Context/网络, 单测覆盖)。
     * [greyHoliday]/[greyWeekend]/[ignoreWorkday] 对应用户三个开关,
     * [workdays] 为该年补班日集合(仅周末判定分支用到)。
     */
    fun decideGrey(
        date: LocalDate,
        holidays: Set<LocalDate>,
        workdays: Set<LocalDate>,
        greyHoliday: Boolean,
        greyWeekend: Boolean,
        ignoreWorkday: Boolean,
        dateHasTransfer: Boolean = false
    ): Boolean {
        // issue#44: 命中调休映射的放假日 = 那天要上课(上目标日的课), 永不灰
        if (dateHasTransfer) return false

        // 法定节假日（独立开关）
        if (greyHoliday && date in holidays) return true

        // 周末; 补班日(transfer_workday)是"周末但要上课"的日子, 开关开时豁免
        if (greyWeekend && isWeekend(date)) {
            if (ignoreWorkday && date in workdays) return false
            return true
        }
        return false
    }
}
