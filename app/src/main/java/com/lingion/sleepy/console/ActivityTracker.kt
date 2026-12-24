package com.lingion.sleepy.console

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

/**
 * 前台 Activity 追踪 — ui-ops 手势派发与截图的"当前窗口"来源。
 *
 * 经 [Application.registerActivityLifecycleCallbacks] 维护 resumed Activity 弱引用
 * （SPEC 红线 3 精神：不钉死生命周期对象）。console handler 全部只读这里。
 *
 * 注册时机：进程启动时（ConsoleBootstrap.rememberApp）。只记 resume 回调, 解锁时才
 * 注册会错过早已 resume 的页面。仅维护一个弱引用, 不开端口也不暴露任何能力。
 */
object ActivityTracker : Application.ActivityLifecycleCallbacks {

    @Volatile
    private var current: WeakReference<Activity>? = null

    /** 仅测试注入（JVM 侧不需要真 Activity）。 */
    @Volatile
    var override: Activity? = null

    private var registeredApp: WeakReference<Application>? = null

    /** 同一 Application 重复调用只注册一次。 */
    @Synchronized
    fun register(app: Application) {
        if (registeredApp?.get() === app) return
        app.registerActivityLifecycleCallbacks(this)
        registeredApp = WeakReference(app)
    }

    fun currentActivity(): Activity? = override ?: current?.get()?.takeIf { !it.isFinishing }

    override fun onActivityResumed(activity: Activity) {
        current = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity) {
        if (current?.get() === activity) current = null
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (current?.get() === activity) current = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
