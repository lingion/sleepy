package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.AppClock
import java.time.LocalDate

/**
 * 导出与分享共用的课表口径: 绑定了独立作息表时, [table] 用当天生效的作息水合,
 * [periodTable] 带同一份作息, 使网页链接、原生文件、分享文本等内容一致。
 */
data class ExportSource(
    val table: TimeTableEntity,
    val periodTable: SleepyNativeExporter.PeriodTableExport?,
) {
    /** 网页分享链接; 课表压缩后超出链接容量时返回 null, 由界面提示改用文件分享。 */
    fun webLink(courses: List<CourseEntity>): String? = try {
        SleepyShareLinkCodec.encodeScheduleLink(
            tableName = table.name,
            startDate = table.startDate,
            maxWeek = table.maxWeek,
            nodesPerDay = table.nodesPerDay,
            timeJson = table.timeJson,
            courses = courses,
            periodTable = periodTable,
        )
    } catch (e: IllegalArgumentException) {
        null
    }

    companion object {
        fun of(
            table: TimeTableEntity,
            bound: PeriodTableEntity?,
            date: LocalDate = LocalDate.now(AppClock),
        ): ExportSource = ExportSource(
            table = table.hydratedWith(bound, date),
            periodTable = bound?.let {
                SleepyNativeExporter.PeriodTableExport(
                    id = it.id, name = it.name,
                    nodesPerDay = it.nodesPerDay, timeJson = it.effectiveTimeJson(date),
                )
            },
        )
    }
}
