package com.lingion.sleepy.console.handlers

import com.lingion.sleepy.util.AppClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.json.JSONObject

/**
 * /v1/clock 命令面纯逻辑：offset/absolute/reset 三模式 × dayOffset 糖。
 * applyCommand 注入 now/realNow, 断言 AppClock 状态迁移与回包结构。
 */
class ClockHandlerTest {

    @After
    fun tearDown() = AppClock.reset()

    private val real = 1_765_000_000_000L // 任意固定"真实 now"

    @Test
    fun eachMode_movesTheVirtualClockAndReportsIt() {
        val day = 86_400_000L
        fun run(body: String): JSONObject {
            val (data, err) = ClockHandler.applyCommand(body, nowMillis = AppClock.millis(), realNowMillis = real)
            assertNull(body, err)
            return JSONObject(data!!).also {
                assertEquals(body, AppClock.offsetMs, it.getLong("offsetMs"))
                assertEquals("真实时间只读一次, 回包用的就是传入的那个值: $body", real, it.getLong("realNowEpochMs"))
                assertEquals(body, it.getLong("realNowEpochMs") + it.getLong("offsetMs"), it.getLong("virtualNowEpochMs"))
            }
        }
        listOf("\"deltaMs\":3600000" to 3_600_000L, "\"dayOffset\":-3" to -3 * day).forEach { (arg, want) ->
            AppClock.reset()
            assertEquals(arg, want, run("""{"mode":"offset",$arg}""").getLong("offsetMs"))
        }
        listOf("\"epochMs\":${real + 5 * day}" to real + 5 * day, "\"dayOffset\":14" to real + 14 * day).forEach { (arg, want) ->
            assertEquals(arg, want, run("""{"mode":"absolute",$arg}""").getLong("virtualNowEpochMs"))
        }
        assertEquals(0L, run("""{"mode":"reset"}""").getLong("offsetMs"))
    }

    @Test
    fun badInputs_400NotThrow() {
        listOf(
            "",
            "not json",
            """{"mode":"warp"}""",
            """{"mode":"offset"}""",
            """{"mode":"absolute"}""",
            """{"mode":"absolute","epochMs":"tomorrow"}""",
            """{"mode":"offset","deltaMs":null}""",
        ).forEach { body ->
            val (data, err) = ClockHandler.applyCommand(body, AppClock.millis(), real)
            assertNull("违例 body 必须 data=null: $body", data)
            assertNotNull("违例 body 必须带 400 说明: $body", err)
        }
    }
}
