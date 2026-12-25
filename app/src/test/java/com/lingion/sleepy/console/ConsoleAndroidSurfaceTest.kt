package com.lingion.sleepy.console

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.lingion.sleepy.console.ui.TagRegistry
import com.lingion.sleepy.console.ui.dbgTag
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 调试台碰到安卓类型的两处: 界面节点登记表, 教务网页的假响应。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsoleAndroidSurfaceTest {
    @get:Rule val compose = createComposeRule()

    @Before fun activate() {
        TagRegistry.clear()
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
    }

    @After fun reset() {
        MockRuleStore.clear()
        TagRegistry.clear()
        DebugGate.reset()
    }

    @Test fun taggedNodesReportBoundsAndAreToldApartByText() {
        compose.setContent {
            Column {
                listOf("system", "light").forEach { Text(it, Modifier.dbgTag("settings_theme", text = it, role = "button")) }
                Text("row", Modifier.dbgTag("slot_row", clickable = false))
            }
        }
        compose.runOnIdle {
            val nodes = TagRegistry.snapshot().associateBy { it.tag to it.text }
            assertEquals(setOf("settings_theme" to "system", "settings_theme" to "light", "slot_row" to null), nodes.keys)
            val system = nodes.getValue("settings_theme" to "system")
            val light = nodes.getValue("settings_theme" to "light")
            assertTrue(system.clickable && system.bounds.right > system.bounds.left && system.bounds.bottom > system.bounds.top)
            assertTrue("登记的是窗口内真实位置", light.bounds.top >= system.bounds.bottom)
            assertEquals("手势区不能被当成点击目标", false, nodes.getValue("slot_row" to null).clickable)
        }
    }

    @Test fun mockRuleReplaysItsBodyAndEverythingElseReachesTheRealSite() {
        MockRuleStore.init(RuntimeEnvironment.getApplication())
        MockRuleStore.clear()
        val url = "https://mock.jw.test/kbcx/xkbcx?fx=1"
        assertNull(MockRuleStore.intercept(url))
        com.lingion.sleepy.console.handlers.JwMockHandler.handlePut(RuntimeEnvironment.getApplication(),
            """{"url_pattern":"https://mock\\.jw\\.test/kbcx/.*","respond_with":"html","body":"<title>MOCKED</title>","status":200}""")
        val response = MockRuleStore.intercept(url)!!
        assertEquals("<title>MOCKED</title>", response.data.reader().readText())
        assertEquals(200, response.statusCode)
        assertTrue(response.responseHeaders.getValue("Content-Type").startsWith("text/html"))
        assertNull(MockRuleStore.intercept("https://jw.hrbeu.edu.cn/real/path"))
    }

    @Test fun oversizedMockBodyFileIsRefused() {
        val app = RuntimeEnvironment.getApplication()
        val file = java.io.File(app.filesDir, "huge.html")
        file.writeBytes(ByteArray(DebugConsoleServer.MAX_BODY_BYTES.toInt() + 1))
        val response = com.lingion.sleepy.console.handlers.JwMockHandler.handlePut(app,
            """{"url_pattern":"x","respond_with":"file","body":"huge.html"}""")
        assertEquals(413, org.json.JSONObject(response).getInt("code"))
        file.delete()
    }
}
