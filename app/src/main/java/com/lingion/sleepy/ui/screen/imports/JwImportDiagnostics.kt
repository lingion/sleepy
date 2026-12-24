package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.R
import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwSchoolInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// 错误弹窗「导出排查全量包」— DOM 可点元素清单点按钮时现抓(页面还在,
// 弹窗不关页), zip 组装落 IO 线程, 成功即拉系统分享面板(2A 动线)。
// 每完成一个原子步骤推进一次 dumpProgress — UI 实时显示 步骤 x/n + 百分比。
internal fun JwImportSession.exportDiagnosticDump(school: JwSchoolInfo?) {
    if (dumpProgress != null) return
    val snapshot = lastDiagnosticSnapshot
    val result = snapshot?.result ?: lastCaptureResult ?: run {
        statusMsg = activity.getString(R.string.jw_diag_export_failed, activity.getString(R.string.jw_no_capture_record))
        return
    }
    var stepsDone = 0
    // 宣布-再执行: 卡片永远显示"正在跑"的段。2026-09-22 用户反馈:
    // 旧 advance-after 惯性下执行第 N 段时卡片仍标第 N-1 段名,
    // 用户盯着"网络快照"字样却是在跑 30s 重放, 误判死循环。
    fun entering(stage: DumpStage) {
        dumpProgress = DiagDumpProgress(stage, stepsDone)
    }
    fun leaveStage() { stepsDone++ }
    if (snapshot != null) {
        entering(DumpStage.ZipAssembly)
        val ctx = activity
        scope.launch {
            val dumpResult = withContext(Dispatchers.IO) {
                if (school == null) {
                    JwCaptureDump.DumpResult.Fail(activity.getString(R.string.jw_no_school_selected))
                } else {
                    JwCaptureDump.exportDump(
                        ctx = ctx,
                        school = school,
                        result = snapshot.result,
                        domInventoryJson = snapshot.domInventoryJson,
                        cookiesFull = snapshot.cookiesFull,
                        storageJson = snapshot.storageJson,
                        linksJson = snapshot.linksJson,
                        resourceReplayJson = snapshot.resourceReplayJson,
                        networkLiveJson = snapshot.networkLiveJson,
                    )
                }
            }
            leaveStage()
            when (dumpResult) {
                is JwCaptureDump.DumpResult.Ok -> {
                    entering(DumpStage.SaveShare)
                    dumpProgress = null
                    statusMsg = activity.getString(R.string.jw_diag_export_saved, dumpResult.zipName)
                    JwCaptureDump.share(ctx, dumpResult.zipName, dumpResult.uri)
                }
                is JwCaptureDump.DumpResult.Fail -> {
                    dumpProgress = null
                    statusMsg = activity.getString(R.string.jw_diag_export_failed, dumpResult.reason)
                }
            }
        }
        return
    }
    entering(DumpStage.DomInventory)
    val wv = webViewForDump
    val ctx = activity
    liveDumpJob = scope.launch {
        // 现场抓取辅助 — 页面还在, 弹窗不关页: DOM 清单 + Storage + Links
        // 三段 JS 顺序跑 (同 main thread 串行, evaluateJavascript 回调顺序有保)
        suspend fun evalJs(js: String): String? = wv?.let { webView ->
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    webView.evaluateJavascript(js) { raw ->
                        if (cont.isActive) cont.resumeWith(
                            Result.success(
                                if (raw.isNullOrEmpty() || raw == "null") null
                                else runCatching {
                                    org.json.JSONTokener(raw).nextValue().toString()
                                }.getOrNull()
                            )
                        )
                    }
                }
            }
        }
        val inventoryJson = evalJs(DOM_INVENTORY_JS)
        leaveStage()
        entering(DumpStage.Storage)
        val storageJson = evalJs(STORAGE_JS)
        leaveStage()
        entering(DumpStage.Links)
        val linksJson = evalJs(LINKS_JS)
        leaveStage()
        entering(DumpStage.NetworkSnapshot)
        // 页面运行时真实 fetch/XHR 记录，和资源重取分开保存。
        val networkLiveSnapshot = wv?.let { webView ->
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    webView.evaluateJavascript(DIAGNOSTIC_NETWORK_SNAPSHOT_JS) { raw ->
                        if (cont.isActive) cont.resumeWith(Result.success(raw))
                    }
                }
            }
        }
        leaveStage()
        entering(DumpStage.NetworkReplay)
        val networkReplayJson = wv?.let { webView ->
            withContext(Dispatchers.Main) {
                withTimeoutOrNull(30_000L) {
                    suspendCancellableCoroutine { cont ->
                        val bridge = DiagnosticReplayBridge { json ->
                            webView.removeJavascriptInterface("__sleepyDiagBridge")
                            if (cont.isActive) cont.resumeWith(Result.success(json))
                        }
                        webView.addJavascriptInterface(bridge, "__sleepyDiagBridge")
                        webView.evaluateJavascript(DIAGNOSTIC_NETWORK_EXPORT_JS, null)
                        // invokeOnCancellation 在任意线程触发 — WebView API 必须 main.post
                        cont.invokeOnCancellation {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                runCatching { webView.removeJavascriptInterface("__sleepyDiagBridge") }
                            }
                        }
                    }
                }.also { webView.removeJavascriptInterface("__sleepyDiagBridge") }
            }
        }
        leaveStage()
        entering(DumpStage.ResourceReplay)
        // evaluateJavascript 不等待 Promise; 资源重取通过一次性 JS bridge 回传。
        val resourceReplayJson = wv?.let { webView ->
            withContext(Dispatchers.Main) {
                withTimeoutOrNull(16_000L) {
                    suspendCancellableCoroutine { cont ->
                        val bridge = DiagnosticReplayBridge { json ->
                            webView.removeJavascriptInterface("__sleepyDiagBridge")
                            if (cont.isActive) cont.resumeWith(Result.success(json))
                        }
                        webView.addJavascriptInterface(bridge, "__sleepyDiagBridge")
                        webView.evaluateJavascript(RESOURCE_REPLAY_JS, null)
                        // invokeOnCancellation 在任意线程触发 — WebView API 必须 main.post
                        cont.invokeOnCancellation {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                runCatching { webView.removeJavascriptInterface("__sleepyDiagBridge") }
                            }
                        }
                    }
                }.also {
                    // JS has its own 15s deadline; this also covers pages where the
                    // injected interface is unavailable and no callback can arrive.
                    webView.removeJavascriptInterface("__sleepyDiagBridge")
                }
            }
        }
        leaveStage()
        entering(DumpStage.Cookies)
        // Cookie 全量值 — CookieManager 主线程约束(部分 ROM), 与 JS 段同在 Main 取
        val cookiesFull: String? = wv?.let { webView ->
            withContext(Dispatchers.Main) {
                runCatching {
                    android.webkit.CookieManager.getInstance()
                        .getCookie(webView.url)?.takeIf { it.isNotEmpty() }
                }.getOrNull()
            }
        }
        leaveStage()
        // 已经读完网页，离开登录页不应中断后续打包。
        liveDumpJob = null
        entering(DumpStage.ZipAssembly)
        val dumpResult = withContext(Dispatchers.IO) {
            if (school == null) {
                JwCaptureDump.DumpResult.Fail(activity.getString(R.string.jw_no_school_selected))
            } else {
                JwCaptureDump.exportDump(
                    ctx, school, result, inventoryJson,
                    cookiesFull, storageJson, linksJson, resourceReplayJson,
                    networkReplayJson ?: networkLiveSnapshot
                )
            }
        }
        leaveStage()
        when (dumpResult) {
            is JwCaptureDump.DumpResult.Ok -> {
                entering(DumpStage.SaveShare)
                dumpProgress = null
                statusMsg = activity.getString(R.string.jw_diag_export_saved, dumpResult.zipName)
                JwCaptureDump.share(ctx, dumpResult.zipName, dumpResult.uri)
            }
            is JwCaptureDump.DumpResult.Fail -> {
                dumpProgress = null
                statusMsg = activity.getString(R.string.jw_diag_export_failed, dumpResult.reason)
            }
        }
    }
}

internal suspend fun JwImportSession.captureSuccessfulDiagnosticSnapshot(
    result: FrameCaptureResult,
): JwDiagnosticSnapshot {
    val wv = webViewForDump ?: return JwDiagnosticSnapshot(result)
    suspend fun evalJs(js: String): String? {
        if (webViewForDump !== wv) return null
        return try {
            withContext(Dispatchers.Main) {
                if (webViewForDump !== wv) return@withContext null
                suspendCancellableCoroutine { cont ->
                    wv.evaluateJavascript(js) { raw ->
                        if (cont.isActive) {
                            cont.resumeWith(
                                Result.success(
                                    if (raw.isNullOrEmpty() || raw == "null") null
                                    else runCatching {
                                        org.json.JSONTokener(raw).nextValue().toString()
                                    }.getOrNull()
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }
    val inventoryJson = evalJs(DOM_INVENTORY_JS)
    val storageJson = evalJs(STORAGE_JS)
    val linksJson = evalJs(LINKS_JS)
    val networkLiveJson = evalJs(DIAGNOSTIC_NETWORK_SNAPSHOT_JS)
    val cookiesFull = if (webViewForDump === wv) {
        try {
            withContext(Dispatchers.Main) {
                if (webViewForDump !== wv) {
                    null
                } else {
                    android.webkit.CookieManager.getInstance()
                        .getCookie(wv.url)?.takeIf { it.isNotEmpty() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    } else {
        null
    }
    return JwDiagnosticSnapshot(
        result = result,
        domInventoryJson = inventoryJson,
        cookiesFull = cookiesFull,
        storageJson = storageJson,
        linksJson = linksJson,
        networkLiveJson = networkLiveJson,
    )
}

/**
 * T9: 诊断结果 → 用户文案映射。
 * Activity 实例走 [mapImpl] 带 Context 拉 strings.xml；
 * 纯 JVM 单测走 [mapForTest]，context=null 时用静态拼接（VPN/hint 类提示不依赖资源）。
 */
internal object DiagMapper {

    @androidx.annotation.VisibleForTesting
    @JvmStatic
    fun mapForTest(diag: JwParseDiagnostics.Result, school: com.lingion.sleepy.data.jw.JwSchoolInfo): String =
        mapImpl(diag, school, context = null)

    /** 内部实现 — context 非空时用 strings 资源, 为 null 时用内置兜底文案 */
    fun mapImpl(
        diag: JwParseDiagnostics.Result,
        school: com.lingion.sleepy.data.jw.JwSchoolInfo,
        context: android.content.Context?
    ): String {
        val features = diag.matchedFeatures.take(5).joinToString("/")
        fun str(resId: Int, vararg args: Any): String =
            context?.getString(resId, *args)
                ?: when (resId) {
                    R.string.jw_diag_session_expired ->
                        "${school.name} 的会话已过期或未登录。请重新登录后停留到「个人课表」页再点抓取"
                    R.string.jw_diag_no_container ->
                        "${school.name} 的页面未找到课表容器。可能原因：①抓取时机过早课表未加载；②页面为图片课表或跨域 iframe；③教务系统已升级"
                    R.string.jw_diag_header_no_node ->
                        "${school.name} 的课表缺少逐节行头。可能为图片课表或组头合并"
                    R.string.jw_diag_image_cells ->
                        "${school.name} 的课表单元格为图片，无法识别。请改用文件导入或手动添加课程"
                    R.string.jw_diag_empty_semester ->
                        "${school.name} 的页面声明本学期暂无课程。请确认已选对学期"
                    R.string.jw_diag_wrong_protocol ->
                        "${school.name} 的学校标注协议与实际页面不一致。请反馈开发者"
                    R.string.jw_diag_campus_vpn_hint ->
                        "该校教务系统仅校内可访问。若在校外，请先连接校园网或 VPN 后再试"
                    R.string.jw_diag_qz_vpn_hint ->
                        "若强智教务长时间无法加载，多为会话被踢或校外网络限制，请重新登录或换网络"
                    else ->
                        "${school.name} 解析结果为空。诊断特征：$features"
                }
        val catResId = when (diag.category) {
            JwParseDiagnostics.Category.SESSION_EXPIRED -> R.string.jw_diag_session_expired
            JwParseDiagnostics.Category.NO_TABLE_CONTAINER -> R.string.jw_diag_no_container
            JwParseDiagnostics.Category.HEADER_NO_NODE -> R.string.jw_diag_header_no_node
            JwParseDiagnostics.Category.IMAGE_OR_EMPTY_CELLS -> R.string.jw_diag_image_cells
            JwParseDiagnostics.Category.EMPTY_SEMESTER -> R.string.jw_diag_empty_semester
            JwParseDiagnostics.Category.WRONG_PROTOCOL -> R.string.jw_diag_wrong_protocol
            JwParseDiagnostics.Category.UNKNOWN_EMPTY -> R.string.jw_diag_unknown_empty
        }
        // jw_diag_unknown_empty 的 %2$s 回显诊断特征；其余类别只有 %1$s，多余参数会被忽略
        val base = str(catResId, school.name, features)
        // 特殊学校 hint: 临沂大学(校园网限制) / 强智系(会话踢下线) / B 档 985 校(校外多须 VPN/WebVPN)
        val schoolHint = when {
            school.url.contains("jwgl.lyu.edu.cn") ||
            school.url.contains("jwxt.lyu.edu.cn") ||
            // v1.0.46 B 档新 985 校: 教务域名普遍校外受限, 0 课兜底文案易被误读为学期选错
            school.url.contains("jwxt.neu.edu.cn") ||        // 东北大学
            school.url.contains("newxk.urp.seu.edu.cn") ||   // 东南大学
            school.url.contains("xsjw2018.jw.scut.edu.cn") ||// 华南理工大学
            school.url.contains("jxglstu.hfut.edu.cn") ||    // 合肥工业大学
            school.url.contains("zdbk.zju.edu.cn") ||        // 浙江大学
            school.url.contains("jw.ustc.edu.cn") ||         // 中国科学技术大学
            school.url == "https://scu.edu.cn/" ||           // 四川大学 (条目 URL 即门户域)
            school.url.contains("jwms.bit.edu.cn") ||        // 北京理工大学 (legacy URL 兼容)
            school.url.contains("jxzxehallapp.bit.edu.cn") || // 北京理工大学 (现行 URL)
            school.url.contains("csujwc.its.csu.edu.cn") ||  // 中南大学
            school.url.contains("jwxt.whut.edu.cn") ||       // 武汉理工大学 (登录后偶发限流, 提示换网络)
            // 2026-09 211 批量收录: 海外探测超时率高/域名校内受限的新校, 0 课兜底文案易误读为学期选错
            school.url.contains("jwxt.scnu.edu.cn") ||       // 华南师范大学
            school.url.contains("hdjw.hnu.edu.cn") ||        // 湖南大学 (Njw2017)
            school.url.contains("jw.ruc.edu.cn") ||          // 中国人民大学 (Njw2017)
            school.url.contains("jw.dhu.edu.cn") ||          // 东华大学
            school.url.contains("jw.ahu.edu.cn") ||          // 安徽大学 (supwisdom 新版)
            school.url.contains("jwxt.cumtb.edu.cn") ||      // 矿大北京 (supwisdom 新版)
            school.url.contains("jwxt.ybu.edu.cn") ||        // 延边大学
            school.url.contains("jwgl.shzu.edu.cn") ||       // 石河子大学
            school.url.contains("eams.uestc.edu.cn") ||      // 电子科技大学 (经典 EAMS, 202 鉴权)
            school.url.contains("eams.sufe.edu.cn") ||       // 上海财经大学 (经典 EAMS)
            school.url.contains("jwglnew.hunnu.edu.cn") ||   // 湖南师范大学 (经典 EAMS, iframe)
            school.url.contains("aao-eas.nuaa.edu.cn") ||    // 南京航空航天大学 (经典 EAMS)
            school.url.contains("jwgl.gzhmu.edu.cn") ->      // 广州医科大学 (强智, 教务域公网不解析, 校外须 VPN/WebVPN)
                str(R.string.jw_diag_campus_vpn_hint)
            school.type in setOf(
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_CRAZY,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_BR,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_WITH_NODE,
                com.lingion.sleepy.data.jw.JwProtocol.TYPE_QZ_OLD
            ) -> str(R.string.jw_diag_qz_vpn_hint)
            else -> ""
        }
        val hintPart = if (schoolHint.isNotBlank()) "\n\n$schoolHint" else ""
        return base + hintPart
    }
}
