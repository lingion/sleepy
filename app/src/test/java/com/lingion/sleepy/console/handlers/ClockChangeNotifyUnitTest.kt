package com.lingion.sleepy.console.handlers

import com.lingion.sleepy.console.CommandRouter
import com.lingion.sleepy.console.ConsoleRequest
import com.lingion.sleepy.util.AppClock
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 虚拟时钟写入后必须通知重算; 读取和非法命令不通知。 */
class ClockChangeNotifyUnitTest {

    @After fun tearDown() {
        AppClock.reset()
        CommandRouter.reset()
    }

    private fun call(method: String, body: String = "") =
        JSONObject(runBlocking { CommandRouter.dispatch("/v1/clock", method, ConsoleRequest(body)) })

    @Test fun writingTheClockTriggersResync() {
        var resyncs = 0
        ClockHandler.registerAll { resyncs++ }
        val before = AppClock.revision.value

        val response = call("POST", """{"mode":"offset","dayOffset":7}""")

        assertEquals(1, resyncs)
        assertNotEquals(before, AppClock.revision.value)
        assertEquals(4, response.getJSONObject("data").getJSONArray("resynced").length())
        call("GET")
        call("POST", """{"mode":"warp"}""")
        assertEquals(1, resyncs)
    }
}
