package com.lingion.sleepy.console

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.lingion.sleepy.BuildConfig
import com.lingion.sleepy.R
import com.lingion.sleepy.console.handlers.ClockHandler
import com.lingion.sleepy.console.handlers.EnableFlow
import com.lingion.sleepy.console.handlers.JwMockHandler
import com.lingion.sleepy.console.handlers.LogHandler
import com.lingion.sleepy.console.handlers.SessionHandler
import com.lingion.sleepy.console.handlers.UnlockTapCounter
import com.lingion.sleepy.console.handlers.DataOpsRuntime
import com.lingion.sleepy.console.ui.TagRegistry
import com.lingion.sleepy.console.ui.UiOpsRuntime
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.AppLog
import com.lingion.sleepy.widget.WidgetUpdater
import com.lingion.sleepy.widget.notification.ClassDndScheduler
import com.lingion.sleepy.widget.notification.CourseNotificationScheduler
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * console 装配入口 — 唯一知道“开关态 → 服务器生命周期”映射的地方。
 *
 * debug 包：由 debug 源集 DebugConsoleProvider 调 [onCreate]，无条件启动全能力。
 * release 包（Task 7 完整流程）：默认物理不监听端口（SPEC §5.1 红线 1）；
 * AboutScreen 连点版本号 7 次 → [armForUnlock] 只绑"等待 enable"服务
 * （仅 /v1/hello + /v1/enable 可达 — AuthGate 在 DebugGate.isActive=false 时
 * 拒一切其他路径）；口令对 → [finishReleaseUnlock] 补注册全部 handler 并把
 * 能力面按解锁态降级（catalog/trigger/jw-mock 各自 403 红线）。一键失活 =
 * [stop]（停服 + 清 token + DebugGate.invalidate，红线 3 全程零持久化）。
 *
 * 扩展点（控制器裁决）：[registerDefaultHandlers] 定义 main 侧默认端点，
 * [addHandler] 暴露注册通道给 debug 源集（DebugConsoleProvider 在 start 之前注册
 * debug-only 端点），main 编译期零引用 debug。
 */
object ConsoleBootstrap {

    private const val TAG = "SleepyConsole"

    private val started = AtomicBoolean(false)
    private var server: DebugConsoleServer? = null
    // 保留装配函数而非路由；关闭时仍清空能力，重开时由 debug 源集重新注册。
    private var debugCapabilities: ((Application) -> Unit)? = null

    @Volatile
    private var appRef: Application? = null

    /** debug 源集 StartupProvider 入口；release 连点 armed 后才经 [armForUnlock] 绑端口。 */
    @Synchronized
    fun onCreate(app: Application, registerDebugCapabilities: ((Application) -> Unit)? = null) {
        if (BuildConfig.DEBUG) {
            if (registerDebugCapabilities != null) debugCapabilities = registerDebugCapabilities
            start(app)
        } else rememberApp(app)
    }

    /** release: SleepyApp.onCreate 直调, 存 Application 引用并开始记录前台页面(不碰端口/不激活任何门位)。 */
    fun rememberApp(app: Application) {
        if (appRef == null) appRef = app
        ActivityTracker.register(app)
    }

    /** 幂等启动（debug 全能力路径）：注册全部端点 → 装配运行时 → 起服务器 → 激活。 */
    @Synchronized
    fun start(app: Application) {
        if (!started.compareAndSet(false, true)) return
        try {
            appRef = app
            if (BuildConfig.DEBUG) debugCapabilities?.invoke(app)
            bindAwaitingServer(app)
            registerAllCapabilities(app)
            DebugGate.onActivationChanged = { TagRegistry.requestRefresh() }
            DebugGate.activate(debugBuild = BuildConfig.DEBUG, releaseUnlocked = DebugGate.isReleaseUnlocked)
        } catch (t: Throwable) {
            // SPEC §9.4：绑定失败必须在启动日志显式报错，且不留下半活状态
            started.set(false)
            server = null
            Log.e(TAG, "debug console failed to bind :${DebugConsoleServer.PORT}", t)
        }
    }

    /**
     * release 连点 7 次后调用：只绑端口 + 注册免 token 的 hello/enable —
     * 其他路径此刻物理 401（AuthGate 真值表），"等待解锁"不扩大攻击面。
     * 幂等；重复 arm 不重绑。
     */
    @Synchronized
    fun armForUnlock(app: Application): Boolean {
        if (appRef == null) appRef = app
        if (started.get()) {
            if (!BuildConfig.DEBUG && !DebugGate.isReleaseUnlocked) scheduleUnlockExpiry()
            return server != null
        }
        if (BuildConfig.DEBUG) {
            start(app)
            return server != null
        }
        scheduleUnlockExpiry()
        if (!started.compareAndSet(false, true)) return server != null
        try {
            bindAwaitingServer(app)
            return true
        } catch (t: Throwable) {
            started.set(false)
            server = null
            Log.e(TAG, "release unlock-await bind failed :${DebugConsoleServer.PORT}", t)
            return false
        }
    }

    private val expiryHandler by lazy { Handler(Looper.getMainLooper()) }
    private val expireUnlock = Runnable { stopIfNotUnlocked() }

    private fun scheduleUnlockExpiry() {
        expiryHandler.removeCallbacks(expireUnlock)
        expiryHandler.postDelayed(expireUnlock, DebugGate.UNLOCK_ARM_WINDOW_MS)
    }

    /**
     * 解锁弹窗关闭或解锁窗口到期: release 未解锁时停止监听(SPEC: 未解锁不监听端口)。
     * debug 构建常开, 不受影响。
     */
    @Synchronized
    fun stopIfNotUnlocked(debugBuild: Boolean = BuildConfig.DEBUG) {
        if (!debugBuild && !DebugGate.isReleaseUnlocked) stop()
    }

    /** 解锁会话到期检查的间隔。postDelayed 不计深度休眠, 不能一次排到 24 小时后。 */
    private const val SESSION_CHECK_MS = 60_000L

    private val sessionWatch = object : Runnable {
        override fun run() {
            if (expireReleaseSession()) return
            if (DebugGate.isReleaseUnlocked) expiryHandler.postDelayed(this, SESSION_CHECK_MS)
        }
    }

    /**
     * release 解锁态的令牌到期后整体关闭: 此时接口已全部 401, 界面不能继续显示已开启。
     * 返回 true = 本次执行了关闭。
     */
    @Synchronized
    fun expireReleaseSession(debugBuild: Boolean = BuildConfig.DEBUG): Boolean {
        if (debugBuild || !DebugGate.isReleaseUnlocked || TokenStore.expiresAtMs() != null) return false
        stop()
        appRef?.let { app ->
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(app, R.string.debug_session_expired, Toast.LENGTH_LONG).show()
            }
        }
        return true
    }

    /** 本地弹窗与 HTTP 解锁共用同一校验和能力注册路径。 */
    @Synchronized
    fun unlock(passphrase: String): EnableFlow.Result {
        val result = EnableFlow.attempt(passphrase)
        if (result == EnableFlow.Result.OK) {
            try {
                finishReleaseUnlock()
                UnlockTapCounter.reset()
            } catch (e: Exception) {
                stop()
                throw e
            }
        }
        return result
    }

    /**
     * release 解锁成功后的能力面补注册（enable handler 内调）— 与 debug
     * [start] 同一集合，唯一差异 = DebugGate.debugBuild=false，红线 2/降级面
     * 由各自 handler 内部按 debugBuild 判定（catalog 写 403 / trigger 未注册
     * 物理 404 / jw-mock 403）。
     */
    fun finishReleaseUnlock() {
        DebugGate.onActivationChanged = { TagRegistry.requestRefresh() }
        appRef?.let { registerAllCapabilities(it) }
        TagRegistry.requestRefresh()
        expiryHandler.removeCallbacks(sessionWatch)
        expiryHandler.postDelayed(sessionWatch, SESSION_CHECK_MS)
    }

    private fun bindAwaitingServer(app: Application) {
        TokenStore.reset(passphrase = BuildConfig.CONSOLE_ENABLE_PASSPHRASE)
        // debug 包装配即签发(零口令路径): SPEC §3"debug 跳过此步"= 跳口令与连点
        // arm, 不跳 token 本身 — AuthGate 真值表对两种构建一视同仁(§5.2 无例外)。
        // release arm 路径物理不进入本分支, 口令解锁仍走 EnableFlow→finishReleaseUnlock。
        if (BuildConfig.DEBUG) TokenStore.grantNewToken()
        registerDefaultHandlers()
        // POST body 临时目录 = app 私有 cache/console-tmp(恒可写); 默认 tmpdir=/tmp
        // 在 Android 上 app 不可写 → 外部客户端 body 全丢(2026-10-31 M1 复盘)
        // 评审 F3: mkdirs() 返回值必须检查 — 建不成则 tmp-bucket 落盘分支恒炸、
        // 大体请求体静默读空。mkdirs 对"已存在"也回 false, 故判据 = 建不成且
        // 不是目录才报错(重启后缓存目录残留属正常态, 不误报)。路径无敏感内容。
        val tmpDir = java.io.File(app.cacheDir, "console-tmp")
        if (!tmpDir.mkdirs() && !tmpDir.isDirectory) {
            AppLog.e(TAG, "console-tmp dir not creatable: ${tmpDir.absolutePath} (temp-file body reads will fail)")
        }
        val s = DebugConsoleServer(tmpDir)
        s.start()
        server = s
        Log.i(TAG, "console listening on 127.0.0.1:${DebugConsoleServer.PORT} (debug=${BuildConfig.DEBUG})")
    }

    private fun registerAllCapabilities(app: Application) {
        ClockHandler.registerAll { resyncAfterClockChange(app) }
        SessionHandler.registerAll(app) { resyncAfterClockChange(app) }
        LogHandler.registerAll()
        JwMockHandler.registerAll(app)
        DataOpsRuntime.install(app)
        UiOpsRuntime.install(app)
        Log.i(TAG, "debug console listening on 127.0.0.1:${DebugConsoleServer.PORT}")
    }

    /**
     * 失活（红条一键 / 测试复位）：停服 + 清 token + 门位归零，红线 3。
     * 调试期间改过的虚拟时钟、回放规则和目录覆盖一并撤销, 关闭后应用回到真实状态。
     */
    @Synchronized
    fun stop() {
        if (!started.compareAndSet(true, false)) return
        expiryHandler.removeCallbacks(sessionWatch)
        runCatching { server?.stop() }
        server = null
        DebugGate.onActivationChanged = null
        DebugGate.invalidate()
        TokenStore.revoke()
        UnlockTapCounter.reset()
        CommandRouter.reset()
        TagRegistry.clear()
        val clockWasShifted = AppClock.offsetMs != 0L
        SessionHandler.resetVolatileState()
        CatalogOverrideStore.clearAll()
        if (clockWasShifted) appRef?.let { restoreRealTime(it) }
    }

    /** 时钟归零后按真实时间重算, 并告知使用者。 */
    private fun restoreRealTime(app: Application) {
        resyncAfterClockChange(app)
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(app, R.string.debug_unlock_time_restored, Toast.LENGTH_SHORT).show()
        }
    }

    /** 时钟变化后按当前 [AppClock] 重排提醒和上课勿扰、刷新小组件。界面周次由 AppClock.revision 驱动。 */
    private fun resyncAfterClockChange(app: Application) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { CourseNotificationScheduler(app).scheduleAll() }
                .onFailure { AppLog.e(TAG, "reschedule after clock change failed: ${it.message}") }
            runCatching { ClassDndScheduler(app).reconcileReminderRules() }
                .onFailure { AppLog.e(TAG, "class dnd resync after clock change failed: ${it.message}") }
            runCatching { WidgetUpdater.notifyDataChanged(app) }
                .onFailure { AppLog.e(TAG, "widget refresh after clock change failed: ${it.message}") }
        }
    }

    /**
     * debug 侧注册 debug-only 端点的通道（必须在 [start] 前由 provider 调用）。
     * 后注册者覆盖同 path+method 的既有实现——debug-only 增强有权替换默认端点。
     */
    fun addHandler(
        path: String,
        method: String,
        requiresToken: Boolean,
        handler: suspend (ConsoleRequest) -> String,
    ) {
        CommandRouter.remove(path, method)
        CommandRouter.register(path, method, requiresToken, handler)
    }

    /**
     * 注册 main 侧默认端点：/v1/hello、/v1/enable（均免 token，见 SPEC §3）。
     * 走覆盖式注册（[addHandler]），装配重启/重复调用不炸——默认端点是本对象
     * 自己的实现，不存在“静默吞掉别人端点”的风险。
     */
    fun registerDefaultHandlers() {
        addHandler("/v1/hello", "POST", requiresToken = false) {
            // debug 构建常开: 令牌过期后在探活时重新签发, 否则只能杀进程
            if (DebugGate.debugBuild && TokenStore.issue() == null) TokenStore.grantNewToken()
            val paths = CommandRouter.registeredPaths()
                .joinToString(",") { "\"$it\"" }
            Envelope.ok(
                "{\"paths\":[$paths]" +
                    ",\"debugBuild\":${DebugGate.debugBuild}" +
                    ",\"unlocked\":${DebugGate.isReleaseUnlocked}" +
                    ",\"active\":${DebugGate.isActive}" +
                    // token 红线（评审 F1）: hello 免 token, release 解锁态回显=任意三方
                    // app 本机 POST 即窃活 token → AuthGate 形同虚设。仅 debug 构建回显
                    // 内存现值(SPEC §3 探活可取); release 恒 null — agent 从 /v1/enable
                    // 成功响应拿 token, 零功能损失。
                    ",\"token\":${if (DebugGate.debugBuild) TokenStore.issue()?.let { "\"$it\"" } ?: "null" else "null"}}"
            )
        }
        addHandler("/v1/enable", "POST", requiresToken = false) { req ->
            // Task 7 完整流程：EnableFlow 五分支状态机（JVM 锁于 LocalConsoleUnlockTest）。
            // debug 构建短路 ALREADY_ACTIVE — 口令不参与任何 debug 侧分支(红线 4)。
            val passphrase = try {
                JSONObject(req.body).getString("passphrase")
            } catch (_: Exception) {
                return@addHandler Envelope.err(400, "body requires {\"passphrase\":...}")
            }
            when (unlock(passphrase)) {
                EnableFlow.Result.ALREADY_ACTIVE -> Envelope.ok("{\"result\":\"ALREADY_ACTIVE\"}")
                EnableFlow.Result.OK -> {
                    val token = TokenStore.issue()
                    val expires = TokenStore.expiresAtMs()
                    Envelope.ok(
                        "{\"result\":\"OK\"" +
                            (if (token != null) ",\"token\":\"$token\"" else "") +
                            (if (expires != null) ",\"expiresAt\":$expires" else "") + "}"
                    )
                }
                EnableFlow.Result.WRONG_PASSPHRASE -> Envelope.err(403, "WRONG_PASSPHRASE")
                EnableFlow.Result.BACKOFF -> Envelope.err(429, "BACKOFF", TokenStore.backoffRemainingMs())
                EnableFlow.Result.NOT_ARMED -> Envelope.err(409, "NOT_ARMED")
            }
        }
    }
}
