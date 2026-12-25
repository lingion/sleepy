package com.lingion.sleepy.console

import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** `/v1/enable` 解锁尝试的四种结果（SPEC §3）。 */
enum class UnlockResult {
    OK,
    WRONG_PASSPHRASE,
    BACKOFF,
    NOT_ARMED,
}

/**
 * 内存 token 仓 + 口令校验 + 防刷退避。
 *
 * 红线（SPEC §5.4）：token 与口令只存在于本 object 的进程内存里——
 * 不写 SharedPreferences、不写文件、不入任何日志。进程死即归零。
 *
 * 防刷：连续错满 3 次后进入指数退避（8s 起每多错一次翻倍，封顶 60s）；
 * 退避窗口内即使口令正确也返回 [UnlockResult.BACKOFF]。
 *
 * 时钟走可注入 [forTestNow]，单测用假时钟锁退避与 24h 过期。
 */
object TokenStore {

    /** token 有效期：24 小时（SPEC §3）。 */
    const val TOKEN_TTL_MS = 24L * 3_600_000L

    /** 错满该次数后开始退避。 */
    const val BACKOFF_AFTER_FAILS = 3

    /** 退避基数：第 3 次错后窗口 8s，之后每错一次翻倍，封顶 60s。 */
    const val BACKOFF_BASE_MS = 8_000L
    const val BACKOFF_MAX_MS = 60_000L

    @Volatile
    private var token: String? = null

    @Volatile
    private var issuedAt: Long = 0L

    @Volatile
    private var failCount: Int = 0

    @Volatile
    private var lastFailAt: Long = 0L

    /** 口令编译期注入（BuildConfig.CONSOLE_ENABLE_PASSPHRASE），单测用 reset 换假口令。 */
    @Volatile
    private var passphrase: String = ""

    private var now: () -> Long = System::currentTimeMillis

    private val random = SecureRandom()

    private val _revision = MutableStateFlow(0)

    /** 令牌每次签发、吊销或过期清除时递增, 供界面重新读取; 本身不携带令牌。 */
    val revision = _revision.asStateFlow()

    private fun publishChange() = _revision.update { it + 1 }

    /**
     * 尝试用口令解锁。只在 UI 侧已连点版本号进入“等待解锁”态（60s 窗口）时接受。
     * 成功：签发 24h token，清等待态，并把 DebugGate 置为 release 解锁激活。
     */
    @Synchronized
    fun attemptUnlock(passphrase: String): UnlockResult {
        if (!DebugGate.isUnlockArmed) return UnlockResult.NOT_ARMED
        if (inBackoff()) return UnlockResult.BACKOFF
        // fail-closed：口令未配置（如 release 构建误留空串）时任何提交都算错，绝不签发
        if (this.passphrase.isEmpty()) {
            lastFailAt = now()
            failCount++
            return UnlockResult.WRONG_PASSPHRASE
        }
        if (!constantTimeEquals(passphrase.toByteArray(Charsets.UTF_8),
                this.passphrase.toByteArray(Charsets.UTF_8))) {
            lastFailAt = now()
            failCount++
            return UnlockResult.WRONG_PASSPHRASE
        }
        failCount = 0
        token = generateRandomToken()
        issuedAt = now()
        publishChange()
        DebugGate.clearArm()
        DebugGate.activate(debugBuild = DebugGate.debugBuild, releaseUnlocked = true)
        return UnlockResult.OK
    }

    /**
     * debug 装配专用直接签发（SPEC §3 "debug 包跳过此步" = 跳口令与连点 arm,
     * 不跳 token 本身）：不经 attemptUnlock —— 零口令接触、不消费失败计数与
     * 退避窗口（红线 4 口令面零污染）。release 路径物理不调本函数。
     */
    @Synchronized
    fun grantNewToken() {
        token = generateRandomToken()
        issuedAt = now()
        publishChange()
    }

    /** 当前有效 token；无 token 或已过期返回 null（过期时顺手清掉）。 */
    @Synchronized
    fun issue(): String? {
        val t = token ?: return null
        if (now() - issuedAt >= TOKEN_TTL_MS) {
            token = null
            publishChange()
            return null
        }
        return t
    }

    /** token 校验：非空、与当前有效 token 恒时比较、且未过 24h。 */
    @Synchronized
    fun verify(token: String?): Boolean {
        val current = issue() ?: return false
        if (token == null) return false
        return constantTimeEquals(token.toByteArray(), current.toByteArray())
    }

    /** 当前 token 到期时刻（epoch ms）；无有效 token → null。响应体只回这个派生值, 不回口令。 */
    @Synchronized
    fun expiresAtMs(): Long? {
        val t = token ?: return null
        if (now() - issuedAt >= TOKEN_TTL_MS) return null
        return issuedAt + TOKEN_TTL_MS
    }

    /** 立即吊销 token（invalidate / session 复位用）。 */
    @Synchronized
    fun revoke() {
        token = null
        failCount = 0
        publishChange()
    }

    /** 当前退避窗口的剩余毫秒; 不在退避中为 0。 */
    @Synchronized
    fun backoffRemainingMs(): Long {
        if (failCount < BACKOFF_AFTER_FAILS) return 0L
        return (lastFailAt + backoffWindowMs() - now()).coerceAtLeast(0L)
    }

    private fun inBackoff(): Boolean = backoffRemainingMs() > 0L

    private fun backoffWindowMs(): Long {
        var window = BACKOFF_BASE_MS
        repeat(failCount - BACKOFF_AFTER_FAILS) {
            window = minOf(window * 2, BACKOFF_MAX_MS)
        }
        return window
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean =
        MessageDigest.isEqual(a, b)

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    private fun generateRandomToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val chars = CharArray(64)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    /** 仅测试/装配复位：注入口令与假时钟，清空 token 与退避计数。 */
    fun reset(passphrase: String = "", forTestNow: () -> Long = System::currentTimeMillis) {
        synchronized(this) {
            this.passphrase = passphrase
            this.now = forTestNow
            token = null
            issuedAt = 0L
            failCount = 0
            lastFailAt = 0L
            publishChange()
        }
    }
}
