package com.lingion.sleepy.console

import com.lingion.sleepy.console.ui.Bounds
import com.lingion.sleepy.console.ui.UiNode
import com.lingion.sleepy.console.ui.UiRuntime
import com.lingion.sleepy.console.ui.UiSelector
import com.lingion.sleepy.console.ui.diffFingerprints
import com.lingion.sleepy.console.ui.fingerprintOf
import com.lingion.sleepy.console.handlers.UiOpsHandlers
import com.lingion.sleepy.console.ui.parseSelector
import com.lingion.sleepy.console.ui.selectNodes
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 界面操作端点：选择器匹配、指纹差异、动作转发与拒绝，经假的 [UiRuntime] 运行。 */
class UiSelectorUnitTest {

    private fun node(
        tag: String? = null,
        text: String? = null,
        className: String? = null,
        role: String? = null,
        clickable: Boolean = false,
        reachable: Boolean = true,
        left: Int = 0,
        top: Int = 0,
    ) = UiNode(tag, text, className, role, clickable, reachable, Bounds(left, top, left + 100, top + 50))

    private val tree = listOf(
        node("settings_theme", "Theme", "SwitchRow", role = "switch", clickable = true),
        node("settings_theme", "Theme Mode", "SwitchRow", role = "switch", clickable = true, left = 0, top = 60),
        node("mine_about", "About", "com.example.ListRow", role = "button", clickable = true),
        node("course_cell_3_2", "高等数学", null, role = "text", clickable = true, left = 200, top = 100),
        node(tag = "plain_container", text = null, className = "Box", role = null, clickable = false),
    )

    // ---- fake runtime ------------------------------------------------------

    private class FakeRuntime : UiRuntime {
        var nodes: List<UiNode> = emptyList()
        var activity: String? = "MainActivity"
        var focus: String? = null
        var textHash: String = "h0"
        val calls = mutableListOf<String>()
        var screenshotBytes: ByteArray? = byteArrayOf(1, 2, 3)

        override fun snapshotNodes(): List<UiNode> = nodes
        override fun activityName(): String? = activity
        override fun focusTag(): String? = focus
        override fun visibleTextHash(): String = textHash
        override fun tap(node: UiNode?, x: Int, y: Int, longPressMs: Long?, doubleTap: Boolean): Boolean {
            calls += "tap:$x,$y,${node?.tag},${longPressMs ?: 0},$doubleTap"
            return true
        }

        override fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean {
            calls += "swipe:$x1,$y1,$x2,$y2,$durationMs"
            return true
        }

        override fun scroll(direction: String, amount: Int, node: UiNode?): Boolean {
            calls += "scroll:$direction,$amount,${node?.tag}"
            return true
        }

        override fun inputText(text: String, node: UiNode?): Boolean {
            calls += "input:$text,${node?.tag}"
            return true
        }

        override fun systemKey(key: String, keyCode: Int): Boolean {
            calls += "key:$key,$keyCode"
            return true
        }

        override fun screenshotPng(): ByteArray? = screenshotBytes
    }

    private fun req(body: String) = ConsoleRequest(body = body)

    private fun action(body: String, rt: UiRuntime) = JSONObject(UiOpsHandlers.handleAction(req(body), rt))
    private fun JSONObject.strings(key: String) = getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } }

    // ---- 选择器与指纹 ------------------------------------------------------

    @Test
    fun selector_axes_combine_with_and_then_index_picks_one() {
        mapOf(
            UiSelector(testTag = "settings_theme") to listOf(0, 1),
            UiSelector(text = "Theme") to listOf(0),
            UiSelector(textContains = "Theme") to listOf(0, 1),
            UiSelector(className = "listrow") to listOf(2), // 类名只比末段且不分大小写
            UiSelector(role = "button") to listOf(2),
            UiSelector(textContains = "Theme", role = "switch", clickable = true) to listOf(0, 1),
            UiSelector(clickable = false) to listOf(4),
            UiSelector(testTag = "settings_theme", role = "button") to emptyList(),
            UiSelector(className = "SwitchRow", index = 1) to listOf(1),
            UiSelector(role = "switch", index = 5) to emptyList(),
            UiSelector(role = "switch", index = -1) to emptyList(),
        ).forEach { (selector, want) ->
            assertEquals("$selector", want, selectNodes(tree, selector).map { tree.indexOf(it.copy(order = -1)) })
        }
        assertEquals("命中序号从 0 起", listOf(0, 1), selectNodes(tree, UiSelector(role = "switch")).map { it.order })
    }

    @Test
    fun selector_json_needs_at_least_one_axis_besides_index() {
        val all = """{"testTag":"a","text":"b","textContains":"c","className":"d","role":"e","clickable":true,"index":2}"""
        assertEquals(UiSelector("a", "b", "c", "d", "e", true, 2), parseSelector(JSONObject(all)))
        assertNull(parseSelector(JSONObject("{}")))
        assertNull(parseSelector(JSONObject("""{"index":3}""")))
    }

    @Test
    fun diff_reports_appeared_disappeared_focus_and_text() {
        val full = fingerprintOf("A", tree, null, "h0")
        assertEquals("标签去重排序", listOf("course_cell_3_2", "mine_about", "plain_container", "settings_theme"), full.tags)
        val reduced = fingerprintOf("A", listOf(tree[0], tree[3]), "course_cell_3_2", "h1")
        val gone = diffFingerprints(full, reduced)
        assertEquals(emptyList<String>(), gone.strings("appeared"))
        assertEquals(listOf("mine_about", "plain_container"), gone.strings("disappeared"))
        assertEquals("course_cell_3_2", gone.getJSONObject("focus").getString("after"))
        assertTrue(gone.getBoolean("textChanged"))
        assertEquals(listOf("mine_about", "plain_container"), diffFingerprints(reduced, full).strings("appeared"))
    }

    // ---- 端点 --------------------------------------------------------------

    @Test
    fun tree_returns_activity_nodes_fingerprint_and_dump() {
        val rt = FakeRuntime().apply { nodes = tree; textHash = "h9" }
        val data = JSONObject(UiOpsHandlers.handleTree(rt)).getJSONObject("data")
        assertEquals("MainActivity", data.getString("activity"))
        assertEquals(5, data.getJSONArray("nodes").length())
        val first = data.getJSONArray("nodes").getJSONObject(0)
        assertEquals("settings_theme", first.getString("tag"))
        assertEquals(listOf(0, 0, 100, 50), listOf("l", "t", "r", "b").map { first.getJSONObject("bounds").getInt(it) })
        assertEquals("h9", data.getJSONObject("fingerprint").getString("textHash"))
        assertTrue(data.strings("dump").first().contains("tag=settings_theme"))
    }

    @Test
    fun find_returns_hit_center_and_no_match_is_not_an_error() {
        val rt = FakeRuntime().apply { nodes = tree }
        fun hits(body: String) = JSONObject(UiOpsHandlers.handleFind(req(body), rt)).getJSONObject("data").getJSONArray("hits")
        val hit = hits("""{"textContains":"数学"}""").also { assertEquals(1, it.length()) }.getJSONObject(0)
        assertEquals("course_cell_3_2", hit.getString("tag"))
        assertEquals(250 to 125, hit.getJSONObject("center").let { it.getInt("x") to it.getInt("y") })
        assertTrue(hit.getBoolean("clickable") && hit.getBoolean("reachable"))
        assertEquals(0, hits("""{"testTag":"nope"}""").length())
    }

    @Test
    fun each_action_reaches_the_runtime_with_resolved_arguments() {
        listOf(
            """{"action":"tap","selector":{"testTag":"mine_about"}}""" to "tap:50,25,mine_about,0,false",
            """{"action":"tap","selector":{"className":"SwitchRow","index":1}}""" to "tap:50,85,settings_theme,0,false",
            """{"action":"tap","x":30,"y":40}""" to "tap:30,40,null,0,false",
            """{"action":"longTap","x":10,"y":10,"durationMs":800}""" to "tap:10,10,null,800,false",
            """{"action":"longTap","x":10,"y":10}""" to "tap:10,10,null,600,false",
            """{"action":"doubleTap","x":11,"y":11}""" to "tap:11,11,null,0,true",
            """{"action":"swipe","x":100,"y":200,"direction":"up","amount":300,"durationMs":150}""" to "swipe:100,200,100,-100,150",
            """{"action":"drag","x":0,"y":0,"toX":50,"toY":60}""" to "swipe:0,0,50,60,120",
            """{"action":"scroll","direction":"down","amount":400,"selector":{"testTag":"settings_theme"}}""" to "scroll:down,400,settings_theme",
            """{"action":"input","text":"hello","selector":{"testTag":"course_cell_3_2"}}""" to "input:hello,course_cell_3_2",
            """{"action":"input","text":"world"}""" to "input:world,null",
            """{"action":"back"}""" to "key:back,4",
            """{"action":"home"}""" to "key:home,3",
            """{"action":"key","keyCode":24}""" to "key:key,24",
        ).forEach { (body, want) ->
            val rt = FakeRuntime().apply { nodes = tree }
            assertTrue(body, action(body, rt).getBoolean("ok"))
            assertEquals(body, listOf(want), rt.calls)
        }
        val byPoint = action("""{"action":"tap","x":30,"y":40}""", FakeRuntime().apply { nodes = tree })
        assertEquals("坐标点按没有命中选择器", 0, byPoint.getJSONObject("data").getInt("matched"))
    }

    @Test
    fun recents_is_reported_as_unsupported() {
        val rt = FakeRuntime()
        assertEquals(400, action("""{"action":"recents"}""", rt).getInt("code"))
        assertTrue(rt.calls.isEmpty())
    }

    @Test
    fun action_response_carries_the_diff_it_caused() {
        val base = FakeRuntime().apply { nodes = tree; textHash = "before" }
        val mutating = object : UiRuntime by base {
            override fun tap(node: UiNode?, x: Int, y: Int, longPressMs: Long?, doubleTap: Boolean): Boolean {
                base.nodes = listOf(tree[0], tree[3])
                base.textHash = "after"
                return true
            }
        }
        val data = action("""{"action":"tap","selector":{"testTag":"mine_about"}}""", mutating).getJSONObject("data")
        assertEquals(1, data.getInt("matched"))
        assertEquals(listOf("mine_about", "plain_container"), data.getJSONObject("diff").strings("disappeared"))
        assertTrue(data.getJSONObject("diff").getBoolean("textChanged"))
    }

    @Test
    fun invalid_requests_are_rejected_without_touching_the_screen() {
        val rt = FakeRuntime().apply { nodes = tree }
        listOf("{}", "not json").forEach {
            assertEquals(it, 400, JSONObject(UiOpsHandlers.handleFind(req(it), rt)).getInt("code"))
        }
        mapOf(
            """{"action":"swipe","direction":"up"}""" to 400,
            """{"action":"swipe","x":1,"y":1,"direction":"diagonal"}""" to 400,
            """{"action":"scroll","direction":"sideways"}""" to 400,
            """{"action":"input"}""" to 400,
            """{"action":"fly"}""" to 400,
            """{"action":"tap"}""" to 400,
            """{"action":"tap","selector":{"testTag":"ghost"}}""" to 404,
        ).forEach { (body, code) -> assertEquals(body, code, action(body, rt).getInt("code")) }
        assertEquals(emptyList<String>(), rt.calls)
    }

    @Test
    fun screenshot_is_base64_png_or_a_500_when_capture_is_unavailable() {
        val rt = FakeRuntime()
        val data = JSONObject(UiOpsHandlers.handleScreenshot(rt)).getJSONObject("data")
        assertEquals("png" to 3, data.getString("format") to data.getInt("bytes"))
        assertEquals("AQID", data.getString("image"))
        rt.screenshotBytes = null
        assertEquals(500, JSONObject(UiOpsHandlers.handleScreenshot(rt)).getInt("code"))
    }
}
