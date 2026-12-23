package com.lingion.sleepy.data.entity

import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 自动作息:由首节时间、课时与课间推导整天节次。 */
class SmartPeriodConfigTest {
    private fun SmartPeriodConfig.clocks() = derive().map { "${it.start}-${it.end}" }

    @Test
    fun assignedBreaksAndDurationsShapeTheDay() {
        // 哈工程真实作息:小课间 10 分钟,大课间 15 分钟。
        val heu = SmartPeriodConfig(
            startTime = "08:00", periodMinutes = 45, totalPeriods = 6,
            breaks = listOf(BreakOption(10), BreakOption(15, isLong = true), BreakOption(65, isLong = true)),
            transitionAssignments = listOf(0, 1, 0, 1, null),
        )
        val expected = listOf("08:00-08:45", "08:55-09:40", "09:55-10:40", "10:50-11:35", "11:50-12:35", "12:35-13:20")
        assertEquals(expected, heu.clocks())
        assertEquals("未分配的课间为零", listOf(10, 15, 10, 15, 0), heu.effectiveTransitionMinutes())
        val stored = TimeTableUtils.parseTimeSlotRows(TimeTableUtils.buildTimeJsonFromRows(heu.derive()))
        assertEquals("推导结果写库再读回不变", expected, stored.map { "${it.start}-${it.end}" })

        val mixed = SmartPeriodConfig(
            startTime = "08:00", periodMinutes = 45, totalPeriods = 3,
            durations = listOf(DurationOption(30)), periodAssignments = listOf(null, 0, null),
        )
        assertEquals(listOf("08:00-08:45", "08:45-09:15", "09:15-10:00"), mixed.clocks())
    }

    @Test
    fun olderOrInconsistentConfigsFallBackToDefaults() {
        val old = Json.decodeFromString<SmartPeriodConfig>(
            """{"startTime":"08:00","periodMinutes":45,"totalPeriods":2,"breaks":[],"transitionAssignments":[]}""",
        )
        assertEquals(listOf("08:00-08:45", "08:45-09:30"), old.clocks())
        // 编辑页的初始配置:八点开始,连续十二节,每节 45 分钟。
        val initial = SmartPeriodConfig().clocks()
        assertEquals(listOf(12, "08:00-08:45", "08:45-09:30", "16:15-17:00"), listOf(initial.size, initial[0], initial[1], initial.last()))
        assertEquals("小课间是默认类型", false, BreakOption(10).isLong)
        assertNull("一分钟课时与零课间合法",
            SmartPeriodConfig(periodMinutes = 1, breaks = listOf(BreakOption(0)), durations = listOf(DurationOption(1))).validationError())
        // 指向不存在分组的下标按主课时、零课间处理,不报错也不越界。
        val dangling = SmartPeriodConfig(
            startTime = "08:00", periodMinutes = 45, totalPeriods = 3,
            durations = listOf(DurationOption(30)), periodAssignments = listOf(5, -1, null, 0),
            breaks = listOf(BreakOption(10)), transitionAssignments = listOf(5, -1),
        )
        assertNull(dangling.validationError())
        assertEquals(listOf(null, null, null), dangling.effectivePeriodAssignments())
        assertEquals(listOf(null, null), dangling.effectiveAssignments())
        assertEquals(listOf("08:00-08:45", "08:45-09:30", "09:30-10:15"), dangling.clocks())
        assertEquals(
            "删掉第 1 组后,它的节次回到主课时,后面的组前移",
            listOf(0, 1, null, null), remapDurationAssignmentsAfterDeletion(listOf(0, 2, 1, null), deletedIndex = 1),
        )
    }

    @Test
    fun durationLabelsPreferTheUsersName() {
        assertEquals(
            listOf("午休", "短课时 30 分钟", "长课时 45 分钟"),
            listOf(DurationOption(60, isLong = true, label = "午休"), DurationOption(30), DurationOption(45, isLong = true))
                .mapIndexed { index, option -> option.displayLabel(index) },
        )
    }

    /** 23:59 是最后一个可表示的时刻;越界或损坏的配置给出原因且不产生节次,不能抛异常。 */
    @Test
    fun invalidDaysAreRejectedWithoutGeneratingRows() {
        val latest = SmartPeriodConfig(startTime = "23:00", periodMinutes = 59, totalPeriods = 1)
        assertNull(latest.validationError())
        assertEquals(listOf("23:00-23:59"), latest.clocks())
        val evening = SmartPeriodConfig(
            startTime = "22:00", periodMinutes = 30, totalPeriods = 2,
            durations = listOf(DurationOption(60)), periodAssignments = listOf(null, 0),
            breaks = listOf(BreakOption(29)), transitionAssignments = listOf(0),
        )
        assertEquals("22:59-23:59", evening.clocks().last())

        val invalid = listOf(
            latest.copy(periodMinutes = 60) to SmartPeriodValidationError.ExceedsDay,
            evening.copy(breaks = listOf(BreakOption(30))) to SmartPeriodValidationError.ExceedsDay,
            SmartPeriodConfig(startTime = "08:00", periodMinutes = 60, totalPeriods = 18) to SmartPeriodValidationError.ExceedsDay,
            SmartPeriodConfig(periodMinutes = Int.MAX_VALUE) to SmartPeriodValidationError.ExceedsDay,
            SmartPeriodConfig(periodMinutes = 0) to SmartPeriodValidationError.Duration,
            SmartPeriodConfig(breaks = listOf(BreakOption(-1))) to SmartPeriodValidationError.Duration,
        ) + listOf(0, -1, Int.MIN_VALUE, Int.MAX_VALUE).map { SmartPeriodConfig(totalPeriods = it) to SmartPeriodValidationError.PeriodCount } +
            listOf("bad", "24:00", "08:60", "8:00", "08:00:01").map { SmartPeriodConfig(startTime = it) to SmartPeriodValidationError.StartTime }
        invalid.forEach { (config, error) ->
            assertEquals("$config", error, config.validationError())
            assertEquals("$config", emptyList<String>(), config.clocks())
        }
        // 设置页会在配置无效时继续读取长度:巨大的节数不得分配巨大列表,零与负数不得崩溃。
        val huge = SmartPeriodConfig(totalPeriods = Int.MAX_VALUE)
        assertEquals(SmartPeriodConfig.MAX_PERIODS_PER_DAY, huge.effectivePeriodMinutes().size)
        assertEquals(SmartPeriodConfig.MAX_PERIODS_PER_DAY - 1, huge.effectiveTransitionMinutes().size)
        for (count in listOf(0, -1, Int.MIN_VALUE)) {
            val broken = SmartPeriodConfig(totalPeriods = count)
            assertEquals("节数 $count", 0, broken.effectivePeriodMinutes().size + broken.effectiveTransitionMinutes().size)
        }
    }
}
