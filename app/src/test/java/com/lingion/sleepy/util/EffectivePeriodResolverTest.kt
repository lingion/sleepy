package com.lingion.sleepy.util

import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** 冬夏令作息组合：按日期取第一条命中规则，差异覆盖基础表；任何不合规输入整体拒绝。 */
class EffectivePeriodResolverTest {
    private val base = slots("08:00-08:45 09:00-09:45 14:00-14:45").toString()

    private fun slots(spec: String, first: Int = 1) = JSONArray(spec.split(' ').mapIndexed { index, clock ->
        val (start, end) = clock.split('-')
        JSONObject().put("number", first + index).put("startTime", start).put("endTime", end)
    })

    private fun rule(start: String = "2026-01-01", end: String = "2026-12-31", slots: JSONArray = JSONArray()): JSONObject =
        JSONObject().put("name", "规则").put("startDate", start).put("endDate", end).put("timeSlots", slots)

    private fun combo(vararg rules: JSONObject) = JSONObject().put("publicSchedules", JSONArray(rules.toList())).toString()

    private fun starts(combo: String, date: String) =
        TimeTableUtils.parseTimeSlotRows(EffectivePeriodResolver.resolve(base, combo, date)).map { it.start }

    private fun invalid(name: String, base: String = this.base, combo: String = combo()) {
        assertThrows("$name base=$base combo=$combo", IllegalArgumentException::class.java) {
            EffectivePeriodResolver.validate(base, combo)
        }
    }

    private fun changed(array: String = base, edit: JSONObject.() -> Unit) =
        JSONArray(array).apply { getJSONObject(0).edit() }

    @Test fun datesSelectTheFirstInclusiveRuleAndGapsUseTheBase() {
        val winter = listOf("08:00", "09:00", "14:00")
        val summer = listOf("08:00", "09:00", "14:30")
        val seasons = combo(rule("2027-05-01", "2027-09-30", slots("14:30-15:15", 3)), rule("2026-10-01", "2027-04-30"))
        for ((date, expected) in mapOf("2027-04-30" to winter, "2027-05-01" to summer, "2027-09-30" to summer,
            "2027-10-01" to winter, "2028-05-01" to winter)) assertEquals(date, expected, starts(seasons, date))
        val leap = combo(rule("2028-02-29", "2028-02-29", slots("14:30-15:15", 3)))
        assertEquals("单日规则只在闰日生效", listOf(winter, summer, winter),
            listOf("2028-02-28", "2028-02-29", "2028-03-01").map { starts(leap, it) })
        val specific = rule("2026-05-20", "2026-06-05", slots("14:30-15:15", 3))
        assertEquals("重叠时先列出的优先", summer, starts(combo(specific, rule()), "2026-05-20"))
        assertEquals("先列出的空差异也优先", winter, starts(combo(rule(), specific), "2026-05-20"))
    }

    @Test fun differencesKeepBaseOrderAndProduceNativeRows() {
        val reversed = JSONArray().put(slots("14:30-15:15", 3)[0]).put(slots("08:10-08:55")[0]).put(slots("09:05-09:50", 2)[0])
        val expected = listOf(TimeSlotRow(1, "08:10", "08:55"), TimeSlotRow(2, "09:05", "09:50"), TimeSlotRow(3, "14:30", "15:15"))
        val nativeBase = """[{"node":1,"start":"08:00","end":"08:45","edge":"before"},{"node":2,"start":"09:00","end":"09:45"},{"node":3,"start":"14:00","end":"14:45","edge":"after"}]"""
        assertEquals(TimeTableUtils.buildTimeJsonFromRows(expected),
            EffectivePeriodResolver.resolve(base, combo(rule(slots = reversed)), LocalDate.of(2026, 6, 1)))
        assertEquals("本应用格式的基础表保留边缘标记",
            listOf(TimeTableUtils.EdgeClass.Before, null, TimeTableUtils.EdgeClass.After),
            TimeTableUtils.parseTimeSlotRows(EffectivePeriodResolver.resolve(nativeBase, combo(), "2026-06-01")).map { it.edgeClass })
    }

    @Test fun metadataIsKeptWithoutRebuildingClocks() {
        val explicit = rule().put("defaultClassDuration", 9_007_199_254_740_991L).put("defaultBreakDuration", 0)
        val plan = EffectivePeriodResolver.validate(base, JSONObject(combo(explicit, rule())).put("name", "").toString())
        assertEquals("", plan.name)
        assertEquals("规则", plan.publicSchedules[0].name)
        assertEquals(listOf(9_007_199_254_740_991L to 0L, 45L to 10L),
            plan.publicSchedules.map { it.defaultClassDuration to it.defaultBreakDuration })
        assertEquals(plan.baseTimeJson, plan.publicSchedules[0].timeJson)
        assertNull(EffectivePeriodResolver.validate(base, combo()).name)
        for (list in listOf(plan.publicSchedules, plan.publicSchedules[0].timeSlots))
            assertThrows(UnsupportedOperationException::class.java) { (list as MutableList<*>).clear() }
    }

    @Test fun baseHoldsOneTo366ConsecutivePeriods() {
        val periods = slots((0..366).joinToString(" ") { LocalTime.of(17, 52).plusMinutes(it.toLong()).toString() + "-" + LocalTime.of(17, 52).plusMinutes(it + 1L) })
        invalid("367 节", periods.toString())
        periods.remove(366)
        assertEquals(366, TimeTableUtils.parseTimeSlotRows(EffectivePeriodResolver.validate(periods.toString(), combo()).baseTimeJson).size)
        invalid("空表", "[]")
        for (number in listOf<Any>(0, 2, 3, 367, "1", true, 1.5, JSONObject.NULL)) invalid("首节编号 $number", changed { put("number", number) }.toString())
        for (literal in listOf("1e0", "1.0")) invalid("编号写法 $literal", base.replace("\"number\":1", "\"number\":$literal"))
    }

    @Test fun clocksMustBeStrictOrderedMinutes() {
        for (key in listOf("startTime", "endTime")) {
            for (bad in listOf<Any>("", "8:00", " 08:00", "24:00", "08:60", "08:00:00", 800, JSONObject.NULL))
                invalid("$key=$bad", changed { put(key, bad) }.toString())
            invalid("缺 $key", changed { remove(key) }.toString())
        }
        for (bad in listOf("08:00-08:00", "23:30-00:15", "08:00-09:01 09:00-09:45")) invalid(bad, slots(bad).toString())
        for (bad in listOf("08:30-09:15", "13:50-14:05")) invalid("差异与未改动的邻节重叠", combo = combo(rule(slots = slots(bad, 2))))
        invalid("差异的时间同样严格", combo = combo(rule(slots = slots("9:00-09:45", 2))))
    }

    @Test fun rulesAreValidatedEvenWhenTheyNeverApply() {
        invalid("远期规则重叠", combo = combo(rule(), rule("2030-01-01", "2030-12-31", slots("08:30-09:15", 2))))
        invalid("重复差异", combo = combo(rule(slots = JSONArray().put(slots("09:05-09:50", 2)[0]).put(slots("09:10-09:55", 2)[0]))))
        invalid("差异节次不在基础表", combo = combo(rule(slots = slots("15:00-15:45", 4))))
        invalid("差异多于基础表", combo = combo(rule(slots = slots("07:00-07:10 07:10-07:20 07:20-07:30 07:30-07:40"))))
        for (key in listOf("name", "startDate", "endDate", "timeSlots")) {
            invalid("缺 $key", combo = combo(rule().apply { remove(key) }))
            invalid("$key 为 null", combo = combo(rule().put(key, JSONObject.NULL)))
        }
        for (key in listOf("defaultClassDuration", "defaultBreakDuration"))
            for (bad in listOf<Any>("45", 1.5, -1, 9_007_199_254_740_992L)) invalid("$key=$bad", combo = combo(rule().put(key, bad)))
        invalid("课时为零", combo = combo(rule().put("defaultClassDuration", 0)))
        for (bad in listOf("2026-02-29", "2026-13-01", "2026-1-01", "2026-01-01T00:00:00", "0000-01-01")) {
            invalid("开始日期 $bad", combo = combo(rule(start = bad)))
            invalid("结束日期 $bad", combo = combo(rule(end = bad)))
            assertThrows(bad, IllegalArgumentException::class.java) { EffectivePeriodResolver.resolve(base, combo(), bad) }
        }
        invalid("日期倒置", combo = combo(rule("2026-10-08", "2026-10-07")))
    }

    @Test fun malformedLenientOrMixedJsonIsRejected() {
        for (bad in listOf("", "[", "null", "{}", "[null]", "[{}]", "[{number:1,startTime:\"08:00\",endTime:\"08:45\"}]", "$base trailing",
            """[{"number":1,"num\u0062er":1,"startTime":"08:00","endTime":"08:45"}]""",
            """[{"node":1,"number":1,"start":"08:00","end":"08:45"}]""",
            """[{"node":1,"start":"08:00","end":"08:45"},{"number":2,"startTime":"09:00","endTime":"09:45"}]""",
            """[{"node":1,"start":"08:00","end":"08:45","edge":"unknown"}]""")) invalid("基础表", bad)
        for (bad in listOf("", "{", "[]", "{}", "{publicSchedules:[]}", "{\"publicSchedules\":{}}", "{\"publicSchedules\":[null]}",
            "{\"publicSchedules\":[],\"name\":null}", "{\"publicSchedules\":[]} trailing",
            "{\"publicSchedules\":[],\"publicSchedules\" :[]}")) invalid("组合", combo = bad)
    }
}
