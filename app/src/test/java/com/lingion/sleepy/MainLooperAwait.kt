package com.lingion.sleepy

import android.os.Looper
import org.robolectric.Shadows.shadowOf

/**
 * 推进主线程消息队列直到 [condition] 成立, 用于等 Room 和 viewModelScope 的异步结果。
 *
 * 还没有 setContent 时不要用 compose.runOnIdle / waitForIdle: 框架会先等界面根节点出现, 每次空等约两秒。
 * Robolectric 用例本身就跑在主线程上, 这时直接调用被测代码即可。
 */
internal fun awaitOnMainLooper(timeoutMillis: Long = 10_000, condition: () -> Boolean) {
    val deadline = System.nanoTime() + timeoutMillis * 1_000_000
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (condition()) return
        if (System.nanoTime() > deadline) throw AssertionError("Condition not met within $timeoutMillis ms")
        Thread.sleep(5)
    }
}
