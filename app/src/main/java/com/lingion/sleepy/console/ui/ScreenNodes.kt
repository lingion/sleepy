package com.lingion.sleepy.console.ui

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * 手势、输入和界面树共同的目标窗口: 弹窗是独立窗口, 取持有焦点的最上层根视图;
 * API 29 以下拿不到窗口列表, 只能用 Activity 窗口。
 */
internal fun inputRootOf(activity: Activity): View {
    val focused = if (Build.VERSION.SDK_INT >= 29) {
        WindowInspector.getGlobalWindowViews().lastOrNull { it.hasWindowFocus() }
    } else null
    return focused ?: activity.window.decorView
}

/**
 * 读目标窗口里的全部节点(Compose 语义树加普通文本控件), 不依赖控件是否打过 dbgTag。
 * 语义树只能在主线程读; 超时或异常返回空表, 界面树退回只含打标节点。
 */
internal fun readScreenNodes(activity: Activity): List<UiNode> {
    if (Looper.myLooper() == Looper.getMainLooper()) return screenNodesUnder(inputRootOf(activity))
    val main = Handler(Looper.getMainLooper())
    val task = FutureTask { screenNodesUnder(inputRootOf(activity)) }
    if (!main.post(task)) return emptyList()
    return try {
        task.get(1500, TimeUnit.MILLISECONDS)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        emptyList()
    } catch (_: Exception) {
        emptyList()
    } finally {
        main.removeCallbacks(task)
    }
}

/** 主线程调用。坐标为窗口坐标, 与手势派发一致。 */
internal fun screenNodesUnder(root: View): List<UiNode> {
    val out = ArrayList<UiNode>()
    fun walk(view: View) {
        if (view.visibility != View.VISIBLE) return
        if (view is RootForTest) {
            view.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .forEach { node -> semanticsUiNode(node)?.let(out::add) }
        }
        if (view is TextView) textViewUiNode(view)?.let(out::add)
        if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
    }
    walk(root)
    return out
}

/** 没有标签、文字、角色和点击动作的节点只是布局容器, 不收。输入框只取标签文字, 不读已输入内容。 */
private fun semanticsUiNode(node: SemanticsNode): UiNode? {
    val config = node.config
    val tag = config.getOrNull(SemanticsProperties.TestTag)
    val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
        ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    val role = config.getOrNull(SemanticsProperties.Role)?.toString()
    val clickable = config.contains(SemanticsActions.OnClick)
    if (tag == null && text == null && role == null && !clickable) return null
    val b = node.boundsInWindow
    if (b.width <= 0f || b.height <= 0f) return null
    return UiNode(
        tag = tag,
        text = text,
        className = "SemanticsNode",
        role = role,
        clickable = clickable,
        reachable = true,
        bounds = Bounds(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()),
    )
}

private fun textViewUiNode(view: TextView): UiNode? {
    if (view.width <= 0 || view.height <= 0) return null
    val variation = view.inputType and InputType.TYPE_MASK_VARIATION
    val secret = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
        view.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER &&
        variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    val text = (if (secret) view.hint else view.text.ifEmpty { view.hint })?.toString()
    val at = IntArray(2).also { view.getLocationInWindow(it) }
    return UiNode(
        tag = null,
        text = text,
        className = view.javaClass.simpleName,
        role = null,
        clickable = view.isClickable,
        reachable = view.isShown,
        bounds = Bounds(at[0], at[1], at[0] + view.width, at[1] + view.height),
    )
}

/**
 * 打标节点优先: 同标签且位置重合的屏上节点只用来补打标节点缺的文字, 其余追加在后面。
 */
internal fun mergeScreenNodes(tagged: List<UiNode>, screen: List<UiNode>): List<UiNode> {
    val merged = tagged.toMutableList()
    for (node in screen) {
        val x = node.bounds.centerX
        val y = node.bounds.centerY
        val at = if (node.tag == null) -1 else merged.indexOfFirst {
            it.tag == node.tag && x in it.bounds.left..it.bounds.right && y in it.bounds.top..it.bounds.bottom
        }
        if (at < 0) merged += node
        else if (merged[at].text == null) merged[at] = merged[at].copy(text = node.text)
    }
    return merged.mapIndexed { i, n -> n.copy(order = i) }
}
