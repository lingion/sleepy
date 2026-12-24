package com.lingion.sleepy.console.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inspector.WindowInspector
import android.widget.EditText
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.annotation.WorkerThread
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.roundToInt

/**
 * 把文本送进目标视图(主线程调用)。EditText 直接追加; 其余视图优先走输入法连接
 * (Compose 文本框在这里接收任意字符); 没有输入法连接时退回按键事件,
 * 有任何一个字符映射不到就整体失败, 不丢字后报成功。
 */
internal fun typeInto(target: View, text: String): Boolean {
    if (target is EditText) {
        target.append(text)
        return true
    }
    target.onCreateInputConnection(EditorInfo())?.let { return it.commitText(text, 1) }
    val keys = text.map { keyStrokeFor(it) ?: return false }
    val now = SystemClock.uptimeMillis()
    for ((code, meta) in keys) {
        target.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        target.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    }
    return true
}

/** 字符到(按键码, 元状态); keyCodeFromChars 是 API 34, minSdk 26 不可用 → 本地常用字符表。 */
private fun keyStrokeFor(ch: Char): Pair<Int, Int>? {
    val code = when (ch) {
        in 'a'..'z' -> KeyEvent.KEYCODE_A + (ch - 'a')
        in 'A'..'Z' -> KeyEvent.KEYCODE_A + (ch - 'A')
        in '0'..'9' -> KeyEvent.KEYCODE_0 + (ch - '0')
        ' ' -> KeyEvent.KEYCODE_SPACE
        '.' -> KeyEvent.KEYCODE_PERIOD
        ',' -> KeyEvent.KEYCODE_COMMA
        '\n' -> KeyEvent.KEYCODE_ENTER
        '\t' -> KeyEvent.KEYCODE_TAB
        '-', '_' -> KeyEvent.KEYCODE_MINUS
        else -> return null
    }
    val shift = ch in 'A'..'Z' || ch == '_'
    return code to if (shift) KeyEvent.META_SHIFT_ON else 0
}

/**
 * 对目标窗口执行返回(主线程调用)。清单开了 enableOnBackInvokedCallback, Android 13 起合成的
 * BACK 键不再触发弹窗和页面的返回回调: Activity 与 ComponentDialog 直接调它们的返回分发器;
 * 没有分发器的弹出层与平台弹窗改发 ESCAPE。
 */
internal fun dispatchBack(activity: Activity, root: View) {
    val owner = root.findViewTreeOnBackPressedDispatcherOwner()
    when {
        owner != null -> owner.onBackPressedDispatcher.onBackPressed()
        root === activity.window.decorView -> @Suppress("DEPRECATION") activity.onBackPressed()
        else -> pressKey(
            root,
            if (Build.VERSION.SDK_INT >= 33) KeyEvent.KEYCODE_ESCAPE else KeyEvent.KEYCODE_BACK,
        )
    }
}

private fun pressKey(root: View, keyCode: Int) {
    val now = SystemClock.uptimeMillis()
    root.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
    root.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
}

/**
 * ui-ops 手势派发 — SPEC §4：语义操作优先（tag 命中注册 View 直接派发），坐标兜底；
 * back/home/recents 走按键事件语义。**不用 AccessibilityService**（SPEC §4 裁决：
 * 需用户态授权且无法全自动开启）。
 *
 * 线程模型：所有输入注入收敛到主线程（[runMain] + latch），HTTP worker 等结果；
 * 超时/异常 = false，调用方 handler 报 500，绝不无声吞掉。
 *
 * 坐标约定：请求与 [Bounds] 同为窗口坐标；派发前换算成目标 View 局部坐标。
 * MotionEvent 时间轴刻意合成（downTime + 递增 eventTime），让滚动具备真实
 * 速度语义（fling 依赖事件时间差）。
 */
class Gestures(private val activity: Activity) {

    private val main = Handler(Looper.getMainLooper())

    fun tap(node: UiNode?, x: Int, y: Int, longPressMs: Long?, doubleTap: Boolean): Boolean {
        // 语义优先：tag 命中且带回注册 View → 直接对该 View 派发；
        // 否则 hitTest 找最深可见视图，再退 decor。
        val root = inputRoot()
        val view = node?.let { TagRegistry.clickableOf(it) }
            ?: hitTest(root, x, y)
            ?: root
        val (px, py) = toLocal(view, x, y)
        val completionLatch = CountDownLatch(1)
        val waitBudget = when {
            doubleTap -> 600L
            longPressMs != null && longPressMs > 0 -> longPressMs + 600L
            else -> 400L
        }
        val scheduled = runMain(2500) {
            when {
                doubleTap -> {
                    downUp(view, px, py, 0L, 60L)
                    downUp(view, px, py, 120L, 180L) { completionLatch.countDown() }
                }
                longPressMs != null && longPressMs > 0 ->
                    downUp(view, px, py, 0L, longPressMs + 30L) { completionLatch.countDown() }
                else -> downUp(view, px, py, 0L, 40L) { completionLatch.countDown() }
            }
            true
        }
        if (!scheduled) return false
        return completionLatch.await(waitBudget, TimeUnit.MILLISECONDS)
    }

    /** 一次按下-抬起；holdMs 用事件时间轴表达（长按不阻塞主线程）。 */
    private fun downUp(
        view: View,
        lx: Float,
        ly: Float,
        startDelayMs: Long,
        holdMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        val baseUptime = SystemClock.uptimeMillis()
        val down = baseUptime + startDelayMs
        fun post(at: Long, action: Int, callback: (() -> Unit)? = null) {
            val delay = (at - SystemClock.uptimeMillis()).coerceAtLeast(0L)
            view.postDelayed({
                val e = MotionEvent.obtain(down, at, action, lx, ly, 0)
                try {
                    view.dispatchTouchEvent(e)
                } finally {
                    e.recycle()
                    callback?.invoke()
                }
            }, delay)
        }
        post(down, MotionEvent.ACTION_DOWN)
        post(down + holdMs, MotionEvent.ACTION_UP, onComplete)
    }

    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean =
        runMain(durationMs + 3000) {
            val decor = inputRoot()
            val dur = durationMs.coerceIn(50L, 1500L)
            val steps = (dur / 16L).coerceAtLeast(4L).toInt()
            val down = SystemClock.uptimeMillis()
            val send: (Long, Int, Float, Float) -> Unit = { t, action, mx, my ->
                val e = MotionEvent.obtain(down, t, action, mx, my, 0)
                decor.dispatchTouchEvent(e)
                e.recycle()
            }
            send(down, MotionEvent.ACTION_DOWN, x1.toFloat(), y1.toFloat())
            for (i in 1..steps) {
                val f = i.toFloat() / steps
                send(down + (dur * f).toLong(), MotionEvent.ACTION_MOVE,
                    x1 + (x2 - x1) * f, y1 + (y2 - y1) * f)
            }
            send(down + dur + 10, MotionEvent.ACTION_UP, x2.toFloat(), y2.toFloat())
            true
        }

    /**
     * 滚动 = 目标区域中心的方向性 swipe。
     * 手指方向与内容方向相反：内容向下滚 = 手指向上划。
     */
    fun scroll(direction: String, amount: Int, node: UiNode?): Boolean {
        val decor = inputRoot()
        val b = node?.bounds ?: Bounds(0, 0, decor.width, decor.height)
        val cx = b.centerX
        val cy = b.centerY
        val dist = amount.coerceIn(50, 2000)
        return when (direction) {
            "down" -> swipe(cx, cy + dist / 2, cx, cy - dist / 2, 220L)
            "up" -> swipe(cx, cy - dist / 2, cx, cy + dist / 2, 220L)
            "left" -> swipe(cx + dist / 2, cy, cx - dist / 2, cy, 220L)
            else -> swipe(cx - dist / 2, cy, cx + dist / 2, cy, 220L) // right
        }
    }

    /** 文本输入：节点处的视图或焦点视图交给 [typeInto]。 */
    fun inputText(text: String, node: UiNode?): Boolean {
        if (text.isEmpty()) return false
        val root = inputRoot()
        val target: View = node?.let {
            hitTest(root, it.bounds.centerX, it.bounds.centerY)
        } ?: root.findFocus() ?: return false
        return runMain(3000) { typeInto(target, text) }
    }

    /**
     * 手势与输入的目标窗口: 弹窗是独立窗口, 取持有焦点的最上层根视图;
     * API 29 以下拿不到窗口列表, 只能用 Activity 窗口。
     */
    private fun inputRoot(): View {
        val focused = if (Build.VERSION.SDK_INT >= 29) {
            WindowInspector.getGlobalWindowViews().lastOrNull { it.hasWindowFocus() }
        } else null
        return focused ?: activity.window.decorView
    }

    /**
     * 系统键：back 走目标窗口的返回分发器(见 [dispatchBack])；
     * home 把任务退到后台；recents 应用内无法触发。其余 key 用显式 keyCode。
     */
    fun systemKey(key: String, keyCode: Int): Boolean = when (key) {
        "back" -> runMain(1500) {
            dispatchBack(activity, inputRoot())
            true
        }
        // 应用窗口派发 HOME 键不起作用, 退到后台用任务接口
        "home" -> runMain(1500) { activity.moveTaskToBack(true) }
        "recents" -> false
        else -> runMain(1500) {
            pressKey(inputRoot(), keyCode)
            true
        }
    }

    // ---- 内部 ---------------------------------------------------------------

    private fun toLocal(view: View, wx: Int, wy: Int): Pair<Float, Float> {
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        return Pair((wx - loc[0]).toFloat(), (wy - loc[1]).toFloat())
    }

    /** 命中测试：最深可见视图（坐标兜底与 input 目标定位共用）。 */
    private fun hitTest(root: View, wx: Int, wy: Int): View? {
        val rect = Rect()
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE || v.alpha < 0.1f) return null
            v.getGlobalVisibleRect(rect)
            if (!rect.contains(wx, wy)) return null
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) {
                    val hit = walk(v.getChildAt(i))
                    if (hit != null) return hit
                }
            }
            if (v.isClickable || v is EditText) return v
            return null
        }
        return walk(root)
    }

    private fun runMain(timeoutMs: Long, block: () -> Boolean): Boolean {
        val latch = CountDownLatch(1)
        var ok = false
        main.post {
            try {
                ok = block()
            } catch (_: Throwable) {
                ok = false
            } finally {
                latch.countDown()
            }
        }
        return latch.await(timeoutMs, TimeUnit.MILLISECONDS) && ok
    }
}

/**
 * 截图：PixelCopy（minSdk 26 = 全设备主路，含系统层合成）→ 失败回退
 * View#draw（应用内容完整，丢系统覆盖层）。Android 10 起再把弹窗和弹出层窗口按屏幕位置叠画上去。
 * 输出降采样长边 ≤1568（SPEC §3）。
 */
object ScreenCapture {

    private const val MAX_SIDE = 1568

    private data class CaptureTarget(val window: Window, val decor: View, val width: Int, val height: Int)

    @WorkerThread
    fun capture(activity: Activity): ByteArray? {
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val target = captureTarget(activity) ?: return null
        if (target.width <= 0 || target.height <= 0) return null
        val bitmap = runCatching {
            Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return null
        val copied = (pixelCopy(target, bitmap) || drawFallback(target.decor, bitmap)) &&
            drawOverlays(target.decor, bitmap)
        if (!copied) {
            bitmap.recycle()
            return null
        }
        val scaled = downscale(bitmap)
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        val out = ByteArrayOutputStream()
        return try {
            if (scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                out.toByteArray()
            } else {
                null
            }
        } finally {
            scaled.recycle()
        }
    }

    private fun captureTarget(activity: Activity): CaptureTarget? {
        val main = Handler(Looper.getMainLooper())
        val task = FutureTask {
            val window = activity.window
            val decor = window.decorView
            CaptureTarget(window, decor, decor.width, decor.height)
        }
        if (!main.post(task)) return null
        return try {
            task.get(1500, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } catch (_: ExecutionException) {
            null
        } catch (_: TimeoutException) {
            null
        } finally {
            main.removeCallbacks(task)
            task.cancel(false)
        }
    }

    private fun pixelCopy(target: CaptureTarget, bitmap: Bitmap): Boolean {
        val latch = CountDownLatch(1)
        var success = false
        val main = Handler(Looper.getMainLooper())
        val rect = Rect(0, 0, target.width, target.height)
        main.post {
            try {
                PixelCopy.request(target.window, rect, bitmap, { result ->
                    success = result == PixelCopy.SUCCESS
                    latch.countDown()
                }, main)
            } catch (_: Throwable) {
                latch.countDown()
            }
        }
        return latch.await(2500, TimeUnit.MILLISECONDS) && success
    }

    private fun drawFallback(decor: View, bitmap: Bitmap): Boolean {
        val latch = CountDownLatch(1)
        var drew = false
        Handler(Looper.getMainLooper()).post {
            try {
                decor.draw(Canvas(bitmap))
                drew = true
            } catch (_: Throwable) {
                drew = false
            } finally {
                latch.countDown()
            }
        }
        return latch.await(1500, TimeUnit.MILLISECONDS) && drew
    }

    /** 弹窗是独立窗口, 不在 Activity 窗口的像素里; 画失败按截图失败处理, 不交出缺了弹窗的图。 */
    private fun drawOverlays(decor: View, bitmap: Bitmap): Boolean {
        if (Build.VERSION.SDK_INT < 29) return true
        val latch = CountDownLatch(1)
        var drew = false
        Handler(Looper.getMainLooper()).post {
            try {
                val canvas = Canvas(bitmap)
                val base = IntArray(2).also { decor.getLocationOnScreen(it) }
                val windows = WindowInspector.getGlobalWindowViews()
                // 排在当前页面之前的根视图属于下层页面
                windows.drop(windows.indexOf(decor) + 1).forEach { root ->
                    val params = root.layoutParams as? WindowManager.LayoutParams ?: return@forEach
                    if (!root.isShown || params.type == WindowManager.LayoutParams.TYPE_BASE_APPLICATION) {
                        return@forEach
                    }
                    if (params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                        canvas.drawColor(Color.argb((params.dimAmount * 255).roundToInt(), 0, 0, 0))
                    }
                    val at = IntArray(2).also { root.getLocationOnScreen(it) }
                    val saved = canvas.save()
                    canvas.translate((at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat())
                    root.draw(canvas)
                    canvas.restoreToCount(saved)
                }
                drew = true
            } catch (_: Throwable) {
                drew = false
            } finally {
                latch.countDown()
            }
        }
        return latch.await(1500, TimeUnit.MILLISECONDS) && drew
    }

    private fun downscale(src: Bitmap): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= MAX_SIDE) return src
        val ratio = MAX_SIDE.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).roundToInt().coerceAtLeast(1),
            (src.height * ratio).roundToInt().coerceAtLeast(1),
            true,
        )
    }
}
