package com.lingion.sleepy.ui.screen.imports

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lingion.sleepy.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

internal enum class SgDialogKind { ALERT, PROMPT, SELECTION }

/** 当前展示中的脚本交互弹窗内容，由 [JwSgInteractionDialog] 渲染。 */
internal data class SgDialogState(
    val token: String,
    val kind: SgDialogKind,
    val title: String,
    val message: String,
    val confirmText: String,
    val items: List<String>,
    val input: String,
    val selectedIndex: Int?,
    val error: String? = null,
    val submitting: Boolean = false,
) {
    val confirmEnabled: Boolean
        get() = !submitting && (kind != SgDialogKind.SELECTION || selectedIndex != null)
}

/**
 * 拾光异步交互的弹窗状态。所有入口由现有 JS bridge 切到主线程后调用。
 *
 * 本类只传输用户答案。来源 validator 由 SleepySgShim.respond 在原 WebView 执行；
 * accepted ack 才消费当前请求，点击确认不代表课程已经保存。
 * 宿主在导航、刷新、完成和释放 WebView 时必须调用 [cancelSession]。
 */
internal class JwSgAssetInteraction(
    private val webView: WebView,
    private val onWaitingChanged: (Boolean) -> Unit,
    private val onSessionCancelled: () -> Unit = {},
) {
    private var sessionId: String? = null
    private val queue = ArrayDeque<Request>()
    private val seenRequests = mutableSetOf<Long>()
    private var active: Active? = null
    var dialog by mutableStateOf<SgDialogState?>(null)
        private set
    private var waiting = false

    fun beginSession(sessionId: String) {
        requireMainThread()
        require(sessionId.isNotBlank()) { "A session ID is required" }
        cancelSession()
        this.sessionId = sessionId
    }

    fun handleRequest(json: String) {
        requireMainThread()
        val request = Request.parse(json) ?: return
        if (request.sessionId != sessionId || !seenRequests.add(request.id)) return
        queue.addLast(request)
        showNext()
    }

    fun handleAcknowledged(json: String) {
        requireMainThread()
        val current = active ?: return
        val ack = runCatching { JSONObject(json) }.getOrNull() ?: return
        if (ack.opt("sessionId") != sessionId ||
            positiveId(ack.opt("requestId")) != current.request.id ||
            positiveId(ack.opt("attemptId")) != current.attemptId ||
            dialog?.submitting != true
        ) return
        when (ack.opt("accepted")) {
            true -> {
                releaseDialog()
                showNext()
            }
            false -> {
                val message = (ack.opt("error") as? String)?.takeIf { it.isNotBlank() }
                    ?: webView.context.getString(R.string.jw_fetch_format_error)
                dialog = dialog?.copy(submitting = false, error = message)
                updateWaiting()
            }
        }
    }

    fun updateInput(text: String) {
        requireMainThread()
        val shown = dialog ?: return
        if (!shown.submitting) dialog = shown.copy(input = text)
    }

    fun select(index: Int) {
        requireMainThread()
        val shown = dialog ?: return
        if (shown.submitting || index !in shown.items.indices) return
        dialog = shown.copy(selectedIndex = index, error = null)
    }

    fun confirm() {
        requireMainThread()
        val current = active ?: return
        val shown = dialog ?: return
        if (shown.submitting || sessionId != current.request.sessionId) return
        val answer: Any = when (current.request.kind) {
            SgDialogKind.ALERT -> true
            SgDialogKind.PROMPT -> shown.input
            SgDialogKind.SELECTION -> shown.selectedIndex ?: return
        }
        current.attemptId++
        dialog = shown.copy(submitting = true, error = null)
        // 等待 JS 校验时继续计时，不能让丢失 ack 无限暂停执行预算。
        updateWaiting()
        // 宿主恢复预算时可能同步结束已超时的会话，不能再发送刚才的确认值。
        if (active !== current || sessionId != current.request.sessionId) return
        try {
            reply(current.request, current.attemptId, answer)
        } catch (_: RuntimeException) {
            cancel()
        }
    }

    /** 用户点取消、返回键或弹窗外部: 结束整个会话。 */
    fun cancel() {
        requireMainThread()
        if (sessionId == null) return
        cancelSession()
        onSessionCancelled()
    }

    /** 外部清理不会回调 onSessionCancelled，避免宿主结束会话时递归。 */
    fun cancelSession() {
        requireMainThread()
        val oldSession = sessionId
        sessionId = null
        val pending = buildList {
            active?.let { add(it.request to (it.attemptId + 1)) }
            queue.forEach { add(it to 1L) }
        }
        queue.clear()
        seenRequests.clear()
        releaseDialog()
        updateWaiting()
        if (oldSession != null) pending.forEach { (request, attempt) ->
            // 页面可能已销毁，取消只是尽力回传，不能阻止 native 引用被清理。
            runCatching { reply(request, attempt, if (request.kind == SgDialogKind.ALERT) false else null) }
        }
    }

    private fun showNext() {
        if (active != null) return
        val request = queue.pollFirst()
        if (sessionId == null || request == null) {
            updateWaiting()
            return
        }
        val activity = webView.context.findActivity()
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
            queue.addFirst(request)
            cancel()
            return
        }
        val selected = request.defaultSelectedIndex?.takeIf { it in request.items.indices }
        active = Active(request)
        dialog = SgDialogState(
            token = "${request.sessionId}:${request.id}",
            kind = request.kind,
            title = request.title,
            message = if (request.kind == SgDialogKind.PROMPT) request.tip else request.content,
            confirmText = request.confirmText,
            items = request.items,
            input = request.defaultText,
            selectedIndex = selected,
        )
        updateWaiting()
    }

    private fun reply(request: Request, attemptId: Long, value: Any?) {
        val encoded = when (value) {
            null -> "null"
            is String -> JSONObject.quote(value)
            is Boolean, is Int -> value.toString()
            else -> error("Unsupported interaction answer")
        }
        webView.evaluateJavascript(
            "window.SleepySgShim.respond(${JSONObject.quote(request.sessionId)},${request.id},$attemptId,$encoded);",
            null,
        )
    }

    private fun updateWaiting() {
        val next = dialog?.submitting == false
        if (next != waiting) {
            waiting = next
            onWaitingChanged(next)
        }
    }

    private fun releaseDialog() {
        active = null
        dialog = null
    }

    private class Active(
        val request: Request,
        var attemptId: Long = 0,
    )

    private data class Request(
        val sessionId: String,
        val id: Long,
        val kind: SgDialogKind,
        val title: String,
        val content: String = "",
        val confirmText: String = "",
        val tip: String = "",
        val defaultText: String = "",
        val items: List<String> = emptyList(),
        val defaultSelectedIndex: Int? = null,
    ) {
        companion object {
            fun parse(json: String): Request? = runCatching {
                val obj = JSONObject(json)
                val session = (obj.opt("sessionId") as? String)?.takeIf { it.isNotBlank() } ?: return null
                val id = positiveId(obj.opt("requestId")) ?: return null
                val rawKind = obj.opt("kind") as? String ?: return null
                val kind = when (rawKind) {
                    "alert" -> SgDialogKind.ALERT
                    "prompt" -> SgDialogKind.PROMPT
                    "singleSelection", "selection" -> SgDialogKind.SELECTION
                    else -> return null
                }
                val items = if (kind == SgDialogKind.SELECTION) {
                    val array = obj.optJSONArray("items") ?: (obj.opt("itemsJsonString") as? String)?.let(::JSONArray)
                        ?: return null
                    if (array.length() == 0) return null
                    List(array.length()) { array.opt(it) as? String ?: return null }
                } else emptyList()
                val selected = (obj.opt("defaultSelectedIndex") as? Number)?.toDouble()?.let {
                    if (it.isFinite() && it == it.toInt().toDouble()) it.toInt() else null
                }
                Request(session, id, kind, obj.opt("title") as? String ?: "",
                    obj.opt("content") as? String ?: "", obj.opt("confirmText") as? String ?: "",
                    obj.opt("tip") as? String ?: "", obj.opt("defaultText") as? String ?: "", items, selected)
            }.getOrNull()
        }
    }

    private companion object {
        fun positiveId(value: Any?): Long? = (value as? Number)?.toDouble()?.takeIf {
            it.isFinite() && it >= 1 && it <= 9_007_199_254_740_991.0 && it == it.toLong().toDouble()
        }?.toLong()

        fun requireMainThread() = check(Looper.myLooper() == Looper.getMainLooper()) {
            "Sg interaction must run on the main thread"
        }

        fun Context.findActivity(): Activity? {
            var current = this
            while (current is ContextWrapper) {
                if (current is Activity) return current
                val base = current.baseContext
                if (base === current) return null
                current = base
            }
            return current as? Activity
        }
    }
}
