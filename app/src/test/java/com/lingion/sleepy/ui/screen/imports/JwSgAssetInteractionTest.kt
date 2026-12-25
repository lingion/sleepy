package com.lingion.sleepy.ui.screen.imports

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.webkit.ValueCallback
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** 适配脚本请求的弹窗状态:模拟用户操作,核对回传给网页的内容。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class JwSgAssetInteractionTest {
    class HostActivity : Activity()

    private class RecordingWebView(activity: Activity) : WebView(activity) {
        val scripts = mutableListOf<String>()
        override fun evaluateJavascript(script: String, callback: ValueCallback<String>?) {
            scripts += script
            callback?.onReceiveValue("null")
        }
    }

    private lateinit var activityController: org.robolectric.android.controller.ActivityController<HostActivity>
    private lateinit var webView: RecordingWebView
    private lateinit var host: JwSgAssetInteraction
    private val waiting = mutableListOf<Boolean>()
    private var userCancellations = 0

    @Before
    fun setUp() {
        activityController = Robolectric.buildActivity(HostActivity::class.java).setup()
        webView = RecordingWebView(activityController.get())
        activityController.get().setContentView(webView)
        host = JwSgAssetInteraction(webView, { waiting += it }, { userCancellations++ })
        host.beginSession("session")
    }

    @After
    fun tearDown() {
        host.cancelSession()
        idleMainLooper()
        webView.destroy()
        activityController.pause().stop().destroy()
        idleMainLooper()
    }

    @Test
    fun alertWaitsForUserAndMatchingAcknowledgement() {
        request(1, "alert", "content" to "导入所选学期？", "confirmText" to "开始")
        assertEquals("导入所选学期？", dialog().message)
        assertEquals("开始", dialog().confirmText)
        assertEquals(listOf(true), waiting)
        assertTrue(webView.scripts.isEmpty())
        host.confirm()
        assertEquals(true, response().getBoolean(3))
        assertTrue("提交后必须等 ack", host.dialog != null)
        assertEquals(listOf(true, false), waiting)
        acknowledge(1, 1, true, session = "old")
        assertTrue(host.dialog != null)
        acknowledge(1, 2, true)
        assertTrue(host.dialog != null)
        acknowledge(1, 1, true)
        assertNull(host.dialog)
    }

    @Test
    fun promptRejectsThenRetainsInputAndUsesANewAttempt() {
        request(1, "prompt", "tip" to "起始学年", "defaultText" to "bad",
            "validatorName" to "validateYearInput")
        assertEquals("起始学年", dialog().message)
        assertEquals("bad", dialog().input)
        host.confirm()
        assertEquals("bad", response().getString(3))
        assertFalse(dialog().confirmEnabled)
        acknowledge(1, 1, false, "请输入正确学年")
        assertEquals("bad", dialog().input)
        assertEquals("请输入正确学年", dialog().error)
        assertTrue(dialog().confirmEnabled)
        host.updateInput("2026")
        host.confirm()
        assertEquals(2L, response().getLong(2))
        assertEquals("2026", response().getString(3))
        acknowledge(1, 1, true)
        assertTrue("旧尝试的 ack 不能关闭新输入", host.dialog != null)
        acknowledge(1, 2, true)
        assertNull(host.dialog)
        assertEquals(listOf(true, false, true, false), waiting)
        assertTrue("host 不执行来源函数", webView.scripts.none { it.contains("validateYearInput") })
    }

    @Test
    fun selectionNeedsAnExplicitOrValidDefaultItem() {
        request(1, "singleSelection", "items" to JSONArray(listOf("甲", "乙")), "defaultSelectedIndex" to -1)
        assertNull(dialog().selectedIndex)
        assertFalse(dialog().confirmEnabled)
        host.select(1)
        assertTrue(dialog().confirmEnabled)
        host.confirm()
        assertEquals(1, response().getInt(3))
        acknowledge(1, 1, true)
        assertNull(host.dialog)

        // 有效的默认项会选中,但仍等用户确认;越界的默认项不能变成第一项。
        val answered = webView.scripts.size
        request(2, "singleSelection", "itemsJsonString" to "[\"甲\",\"乙\"]", "defaultSelectedIndex" to 1)
        assertEquals(1, dialog().selectedIndex)
        assertEquals(answered, webView.scripts.size)
        host.confirm()
        acknowledge(2, 1, true)
        request(3, "singleSelection", "items" to JSONArray(listOf("甲", "乙")), "defaultSelectedIndex" to 20)
        assertNull(dialog().selectedIndex)
        assertFalse(dialog().confirmEnabled)
    }

    @Test
    fun queuedDialogsKeepArrivalOrderAndDuplicateRequestDoesNotReopen() {
        request(1, "alert")
        val first = dialog().token
        request(2, "prompt")
        request(1, "alert")
        assertEquals(first, dialog().token)
        host.confirm()
        acknowledge(2, 1, true)
        assertEquals(first, dialog().token)
        acknowledge(1, 1, true)
        assertNotEquals(first, dialog().token)
        host.confirm()
        assertEquals(2L, response().getLong(1))
        acknowledge(2, 1, true)
        request(1, "alert")
        assertNull(host.dialog)
        assertEquals(2, webView.scripts.size)
    }

    @Test
    fun cancelButtonCancelsWholeQueueWithTypedResultsAndNotifiesOnce() {
        request(1, "alert")
        request(2, "prompt")
        request(3, "singleSelection", "items" to JSONArray(listOf("甲")))
        host.cancel()
        assertNull(host.dialog)
        assertEquals(3, webView.scripts.size)
        assertEquals(false, response(0).getBoolean(3))
        assertTrue(response(1).isNull(3))
        assertTrue(response(2).isNull(3))
        assertEquals(listOf(true, false), waiting)
        assertEquals(1, userCancellations)
        host.cancel()
        host.cancelSession()
        assertEquals(1, userCancellations)
        assertEquals(3, webView.scripts.size)
    }

    @Test
    fun backOrOutsideCancellationReturnsNullForPromptAndDropsOldAcknowledgement() {
        request(1, "prompt")
        host.cancel()
        assertTrue(response().isNull(3))
        assertNull(host.dialog)
        host.beginSession("new")
        request(1, "alert", session = "new")
        acknowledge(1, 1, true)
        assertTrue(host.dialog != null)
        request(2, "prompt")
        host.confirm()
        acknowledge(1, 1, true, session = "new")
        assertNull("旧会话请求不能加入新队列", host.dialog)

        // 页面自己收尾时不算用户取消。
        val cancellations = userCancellations
        request(3, "singleSelection", "items" to JSONArray(listOf("甲")), session = "new")
        host.cancelSession()
        assertNull(host.dialog)
        assertTrue(response().isNull(3))
        assertEquals(cancellations, userCancellations)
    }

    @Test
    fun resumingBudgetCanCancelSynchronouslyWithoutSendingAStaleConfirmation() {
        host = JwSgAssetInteraction(webView, { isWaiting ->
            waiting += isWaiting
            if (!isWaiting) host.cancelSession()
        })
        host.beginSession("session")
        request(1, "prompt", "defaultText" to "2026")
        host.confirm()
        assertNull(host.dialog)
        assertEquals(1, webView.scripts.size)
        assertTrue(response().isNull(3))
        assertEquals(2L, response().getLong(2))
        assertEquals(listOf(true, false), waiting)
    }

    @Test
    fun userTextAndSessionAreEncodedAsValuesInsteadOfProgram() {
        val session = "session\"\n);unexpected();//"
        val text = "\"\n</script>);unexpected();//\u2028"
        host.beginSession(session)
        request(1, "prompt", "defaultText" to text, session = session)
        host.confirm()
        val args = response()
        assertEquals(session, args.getString(0))
        assertEquals(text, args.getString(3))
        assertEquals(4, args.length())
    }

    @Test
    fun malformedAndOtherSessionRequestsDoNotOpenOrConsumeADialog() {
        host.handleRequest("not-json")
        request(1, "unsupported")
        request(2, "alert", session = "old")
        host.handleRequest("""{"sessionId":"session","requestId":1.5,"kind":"alert"}""")
        assertTrue(webView.scripts.isEmpty())
        assertTrue(waiting.isEmpty())
        request(3, "alert")
        assertTrue(host.dialog != null)
        assertEquals(listOf(true), waiting)
    }

    private fun request(id: Long, kind: String, vararg fields: Pair<String, Any>, session: String = "session") {
        val obj = JSONObject().put("sessionId", session).put("requestId", id).put("kind", kind).put("title", "请求$id")
        fields.forEach { (key, value) -> obj.put(key, value) }
        host.handleRequest(obj.toString())
        idleMainLooper()
    }

    private fun acknowledge(id: Long, attempt: Long, accepted: Boolean, error: String = "", session: String = "session") {
        host.handleAcknowledged(JSONObject().put("sessionId", session).put("requestId", id)
            .put("attemptId", attempt).put("accepted", accepted).put("error", error).toString())
        idleMainLooper()
    }

    private fun idleMainLooper() = shadowOf(Looper.getMainLooper()).idle()

    private fun dialog(): SgDialogState = requireNotNull(host.dialog)

    private fun response(index: Int = webView.scripts.lastIndex): JSONArray {
        val script = webView.scripts[index]
        assertTrue(script.startsWith("window.SleepySgShim.respond("))
        assertTrue(script.endsWith(");"))
        return JSONArray("[" + script.removePrefix("window.SleepySgShim.respond(").removeSuffix(");") + "]")
    }
}
