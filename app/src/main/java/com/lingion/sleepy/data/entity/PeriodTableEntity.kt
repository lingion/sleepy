package com.lingion.sleepy.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.EffectivePeriodResolver
import com.lingion.sleepy.util.TimeTableUtils
import android.util.Log
import java.time.LocalDate

/**
 * 独立时间节次表 (issue#40) — "第 N 节是几点到几点"的真源, 与课程表(TimeTable)平行的层级。
 *
 * 一张时间节次表可被零张或多张课程表引用 (TimeTable.periodTableId 单向指向本表);
 * 修改本表 = 所有引用它的课程表立即按新作息解释节次。课程行按 startNode/step
 * 节次绑定, 不因本表修改而重算 (2026-09-15 用户拍板)。
 *
 * timeJson/smartConfigJson 沿用 TimeTableUtils 的 JSON 形状, 单一解析来源。
 */
@Entity(tableName = "period_tables", indices = [Index("createdAt")])
data class PeriodTableEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,

    /** 用户可见名称, 如"春季作息" */
    @ColumnInfo(name = "name") val name: String,

    /** 一天的节次数 */
    @ColumnInfo(name = "nodesPerDay") val nodesPerDay: Int = 12,

    /**
     * 第几节课的上课时间表 JSON。默认值委托给 [TimeTableUtils.DEFAULT_TIME_JSON]，
     * 与 UI 渲染 / 解析器保持**单一来源**。
     */
    @ColumnInfo(name = "timeJson") val timeJson: String = TimeTableUtils.DEFAULT_TIME_JSON,

    /** 智慧节次配置 JSON。空串表示手动模式（timeJson）。 */
    @ColumnInfo(name = "smartConfigJson") val smartConfigJson: String = "",

    /** Optional absolute-date schedule combination; empty means the base schedule applies. */
    @ColumnInfo(name = "comboScheduleJson", defaultValue = "") val comboScheduleJson: String = "",

    @ColumnInfo(name = "createdAt") val createdAt: Long = AppClock.millis(),

    @ColumnInfo(name = "updatedAt") val updatedAt: Long = AppClock.millis()
) {
    fun effectiveTimeJson(date: LocalDate = LocalDate.now(AppClock)): String =
        comboScheduleJson.takeIf { it.isNotBlank() }?.let {
            runCatching { resolveKeepingBeforeEdges(it, date) }.getOrElse { error ->
                // 导入时已校验, 这里只会遇到损坏的存量数据; 回退到单一作息, 但留下记录便于排查。
                Log.w("PeriodTable", "combo schedule ignored for period table $id", error)
                timeJson
            }
        } ?: timeJson

    /** 组合作息只描述第 1 节起的节次; 课前时段(节号 <=0)先摘出来, 解析后原样放回。 */
    private fun resolveKeepingBeforeEdges(combo: String, date: LocalDate): String {
        val rows = TimeTableUtils.parseTimeSlotRows(timeJson)
        val before = rows.filter { it.node < 1 }
        if (before.isEmpty()) return EffectivePeriodResolver.resolve(timeJson, combo, date)
        val standard = TimeTableUtils.buildTimeJsonFromRows(rows.filter { it.node >= 1 })
        val resolved = EffectivePeriodResolver.resolve(standard, combo, date)
        return TimeTableUtils.buildTimeJsonFromRows(before + TimeTableUtils.parseTimeSlotRows(resolved))
    }
}
