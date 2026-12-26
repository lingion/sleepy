package com.lingion.sleepy.console.handlers

import com.lingion.sleepy.console.ConsoleBootstrap
import com.lingion.sleepy.console.Envelope
import com.lingion.sleepy.util.AppClock
import org.json.JSONArray
import org.json.JSONObject

/**
 * /v1/clock — 虚拟时钟端点（SPEC §虚拟时钟, Task 4）。
 *
 * 语义分层：[applyCommand] 纯函数（realNowMillis 注入, JVM 直测）;
 * [registerAll] 桥到 AppClock 真身。requiresToken = true（Task 1 鉴权闸）。
 *
 * POST body：
 *  - {"mode":"offset","deltaMs":N}      相对当前虚拟时间平移（可负）
 *  - {"mode":"offset","dayOffset":N}    按整天平移（N×86400000）
 *  - {"mode":"absolute","epochMs":E}    虚拟"现在"钉到 E
 *  - {"mode":"absolute","dayOffset":N}  钉到 realNow + N 天（跨周/学期验证最常用）
 *  - {"mode":"reset"}                   回真实时间
 * GET → {virtualNowEpochMs, offsetMs, realNowEpochMs}。
 *
 * 写入成功后触发提醒、上课勿扰、小组件和界面周次的重算, 响应的 resynced 字段列出这些项
 * (异步执行)。系统闹钟仍按真实时间触发: 重排出的闹钟时刻若已早于真实时间会立即触发,
 * 晚于真实时间则到真实时刻才触发; 需要立即验证时用 debug 构建的 /v1/trigger。
 */
object ClockHandler {

    /** 返回 data-json 或 null（null = 400, message 在 second）。pair 第二元素错误信息。 */
    fun applyCommand(body: String, realNowMillis: Long): Pair<String?, String?> {
        val o = try {
            JSONObject(body)
        } catch (_: Exception) {
            return null to "body must be a JSON object"
        }
        val mode = o.optString("mode")
        // 先校验数值字段: optLong 对非数字返回 0, 会把时钟静默钉到 1970 年
        listOf("deltaMs", "dayOffset", "epochMs").firstOrNull { key ->
            o.has(key) && o.opt(key) !is Number && o.optString(key).toLongOrNull() == null
        }?.let { return null to "$it must be a number" }
        return when (mode) {
            "offset" -> {
                when {
                    o.has("deltaMs") -> {
                        val d = o.optLong("deltaMs")
                        AppClock.offsetBy(d)
                        snapshotJson(realNowMillis) to null
                    }
                    o.has("dayOffset") -> {
                        AppClock.offsetBy(o.optLong("dayOffset") * DAY_MS)
                        snapshotJson(realNowMillis) to null
                    }
                    else -> null to "offset requires deltaMs or dayOffset"
                }
            }
            "absolute" -> {
                when {
                    o.has("epochMs") -> {
                        AppClock.setAbsolute(o.optLong("epochMs"), realNowMillis)
                        snapshotJson(realNowMillis) to null
                    }
                    o.has("dayOffset") -> {
                        AppClock.setAbsolute(realNowMillis + o.optLong("dayOffset") * DAY_MS, realNowMillis)
                        snapshotJson(realNowMillis) to null
                    }
                    else -> null to "absolute requires epochMs or dayOffset"
                }
            }
            "reset" -> {
                AppClock.reset()
                snapshotJson(realNowMillis) to null
            }
            else -> null to "mode must be offset|absolute|reset"
        }
    }

    /** 虚拟时间由同一次读到的真实时间加偏移得出: 分两次读系统时间, 两个值会对不上。 */
    private fun snapshotJson(realNowMillis: Long): String {
        val offsetMs = AppClock.offsetMs
        return JSONObject()
            .put("virtualNowEpochMs", realNowMillis + offsetMs)
            .put("offsetMs", offsetMs)
            .put("realNowEpochMs", realNowMillis)
            .toString()
    }

    private const val DAY_MS = 86_400_000L

    /** 时钟写入后异步重算的项目。 */
    private val RESYNCED = listOf("reminders", "classDnd", "widgets", "weekDisplay")

    fun registerAll(onClockChanged: () -> Unit = {}) {
        ConsoleBootstrap.addHandler("/v1/clock", "GET", requiresToken = true) {
            Envelope.ok(snapshotJson(System.currentTimeMillis()))
        }
        ConsoleBootstrap.addHandler("/v1/clock", "POST", requiresToken = true) { req ->
            val (data, error) = applyCommand(req.body, System.currentTimeMillis())
            if (data != null) {
                onClockChanged()
                Envelope.ok(JSONObject(data).put("resynced", JSONArray(RESYNCED)).toString())
            } else {
                Envelope.err(400, error ?: "bad clock command")
            }
        }
    }
}
