package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwChengFangParser
import com.lingion.sleepy.data.jw.JwNewUrpSuperParser
import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwParserRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * T7 — WebView 抓取结果的 frame 级分析与决策。纯 JVM, 不 import android.*。
 *
 * 分层: WebView 内 CAPTURE_FRAMES_JS 只负责"把每个可达 frame 的 outerHTML + 路径 + 跨域标记"
 * 按 JSON 回传(Kotlin 信任它的输出, 不在 JS 做决策); 本文件在 JVM 上重建 frame 树、
 * 扫锚点、做登录页指纹判定、ready-check 重试决策。全部逻辑可被 JUnit4 直接构造 JSON 驱动。
 */
enum class FrameCaptureStatus {
    /** 命中含锚点 frame 且(调用方喂 parser 后)课程数 > 0 */
    OK,
    /** 命中含锚点 frame 但 0 门课 — 容器在, 真无课/学期选错 */
    EMPTY_SEMESTER,
    /** 所有可达 frame 均无锚点且无登录指纹 — 页面不是课表页/协议不匹配 */
    WRONG_PAGE,
    /** 存在跨域 frame 且其余 frame 均无锚点 — 课表在内层但同源策略阻挡 */
    CROSS_DOMAIN_IFRAME_BLOCKED,
    /** 延迟渲染容器存在但内容未填充, 重试 3 次仍空 */
    CONTAINER_EMPTY_AFTER_DELAY,
    /** 任意可达 frame 命中登录页指纹 — 会话过期, 用户需重新登录 */
    SESSION_EXPIRED,
    /** iframe src 仍是 about:blank/空 且 body 空壳, 重试耗尽 — 课表框架还没开始导航 */
    IFRAME_NAV_PENDING,
    /** JS 回传解析失败等兜底 */
    UNKNOWN
}

data class FrameCaptureResult(
    /** 选中 frame 的路径, 如 ["(top)","main","content"]; 顶层时首元素即 "(top)"。null = 没有可达 frame */
    val selectedFramePath: List<String>?,
    /** 选中 frame 的 outerHTML(交 JwParser.generateCourseList 消费); 无选中时为 "" */
    val html: String,
    /** 该 frame 命中的锚点名, 与 ANCHORS 子集对应 */
    val matchedAnchors: List<String>,
    /** 真实解析得到的课程数；仅命中空容器时为 0。 */
    val courseCount: Int = 0,
    val status: FrameCaptureStatus,
    /** 跨域 frame 描述 "frameName@domain", 仅 CROSS_DOMAIN_IFRAME_BLOCKED / 诊断时非空 */
    val blockedFrames: List<String> = emptyList(),
    /** 重试次数(0=首次), 供 captureWithRetry 传递与日志 */
    val retryCount: Int = 0,
    /** DFS 实际到达的最大深度(诊断用) */
    val maxDepthReached: Int = 0,
    /** 被跳过的无锚点 frame 名列表(诊断用) */
    val skippedFrames: List<String> = emptyList(),
    /** 用户可读诊断片段(不含学号/Cookie/HTML 原文 — 隐私红线) */
    val diagnosticHint: String = "",
    /** 全部可达 frame 的 (路径名, outerHTML) — 2026-09-18 排查包对齐桌面 collector 1-dom/ 全帧落盘 */
    val allFrames: List<Pair<String, String>> = emptyList()
)

data class FrameSnapshot(
    val frameName: String?,      // 顶层固定 "(top)"
    val frameSrc: String?,
    val depth: Int,              // 顶层 0
    val parentPath: List<String>,// 顶层 emptyList
    val outerHTML: String?,      // null = 跨域或读取失败
    val blockedDomain: String?   // 非空 = 该 frame 被同源策略挡掉, 记域名
) {
    companion object {
        /** 测试便利入口: 整页 JSON → FrameSnapshotList(与 FrameSnapshotList.fromJson 同义) */
        fun fromJson(json: String): FrameSnapshotList = FrameSnapshotList.fromJson(json)
    }
}

data class FrameSnapshotList(
    val url: String,
    val declaredMaxDepth: Int,
    val frames: List<FrameSnapshot>
) {
    companion object {
        /**
         * 解析 CAPTURE_FRAMES_JS 回传 JSON。
         * 结构: {"ok":true,"url":"...","depth":N,"frames":[{name,src,depth,path:[],html,blocked},...]}
         * 容错: ok=false / frames 缺失 / 某 frame 的 html 为 null / blocked 非空 都不抛异常。
         * org.json 的 optString 对 JSON null 返回 "" — 因此 html:null 与 blocked:"" 天然落成 null/""。
         */
        fun fromJson(json: String): FrameSnapshotList {
            if (json.isBlank()) return FrameSnapshotList("", 0, emptyList())
            return try {
                val obj = JSONObject(json)
                val url = obj.optString("url", "")
                val depth = obj.optInt("depth", 0)
                val frames = mutableListOf<FrameSnapshot>()
                val arr = obj.optJSONArray("frames") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val htmlStr = f.optString("html", "")
                    val blockedStr = f.optString("blocked", "")
                    frames += FrameSnapshot(
                        frameName = f.optString("name", "").ifBlank { null },
                        frameSrc = f.optString("src", "").ifBlank { null },
                        depth = f.optInt("depth", 0),
                        parentPath = (0 until f.optJSONArray("path")?.length().let { len -> len ?: 0 })
                            .map { j -> f.optJSONArray("path")!!.getString(j) },
                        outerHTML = htmlStr.ifBlank { null },
                        blockedDomain = blockedStr.ifBlank { null }
                    )
                }
                FrameSnapshotList(url, depth, frames)
            } catch (e: Exception) {
                FrameSnapshotList("", 0, emptyList())
            }
        }
    }
}

object FrameTraversalTree {
    /**
     * 锚点集 — 与 parser 容器选择器对齐
     * (Table1→JwOldZfParser, blacktab→T1 兜底链, kbtable→JwQzParser,
     *  kbgrid_table_0/kblist_table→T4, kbList→JwNewZfParser JSON 路径,
     *  kbxx→CF/T8 之前 JwNewZfParser 会误命中, T7 仅收集不解析,
     *  _dgdata→xju_post/UPC/CUG 同族 dgData 表 — ASP.NET 命名容器把 id 渲染成
     *  ctl00_contentParent_dgData 等带前缀形态, 故锚点取尾部子串 _dgdata 做 id= 包含匹配)。
     * 匹配语义: 对 frame 的 outerHTML 小写化后做 id="/class=" 属性子串匹配; 不做裸子串匹配。
     */
    val ANCHORS: List<String> = listOf(
        "Table1", "blacktab", "kbtable", "kbgrid_table_0", "kblist_table", "kbList", "kbxx", "timetable", "_dgdata", "pageRpt", "mytable", "reportArea", "xkinfo", "kbDiv", "sample-table-1",
        // 经典 EAMS 课表网格容器 (南开 #236; JwClassicEamsParser 95 分锚, NBCC 同族互证)。
        // 用户手点进课表页时 generic DFS 通路也能兜住; 空壳表页由 parser 置信度分层处理。
        "manualArrangeCourseTable", "Table6", "table_tb", "kbgrid_table"
    )

    /** THU 网格课程由页面脚本填入 aN_M 单元；需要完整脚本指纹，不能仅凭泛用 id 命中。 */
    private const val THU_SCRIPT_ANCHOR = "thu-setInitValue-course-grid"

    private fun isThuCoursePage(html: String): Boolean =
        html.contains("function setInitValue()") &&
            html.contains("Event.observe") &&
            (html.contains("class='mainHref'") || html.contains("class='blue_red_none'")) &&
            Regex("""getElementById\('a[1-6]_[1-7]'\)\.innerHTML\s*\+=\s*strHTML""").containsMatchIn(html)

    private fun anchorNeedle(anchor: String): List<String> =
        if (anchor.startsWith("_")) {
            // 尾部子串锚点 (ASP.NET 命名容器前缀): id="..._dgdata" — 引号内以锚点结尾即命中
            listOf("$anchor\"", "$anchor'")
        } else {
            listOf("id=\"$anchor\"", "id='$anchor'", "class=\"$anchor\"", "class='$anchor'")
        }

    /** 扫锚点: 返回 ANCHORS 的命中子集, 顺序保持 ANCHORS 原序(测试断言依赖稳定序) */
    fun findAnchors(html: String): List<String> {
        if (html.isEmpty()) return emptyList()
        val lower = html.lowercase()
        val anchors = ANCHORS.filter { anchor ->
            anchorNeedle(anchor).any { needle -> lower.contains(needle.lowercase()) }
        }
        val modernQzAnchors = if (lower.contains("qz-tooltipcontent") || lower.contains("el-table__body")) {
            anchors + com.lingion.sleepy.data.jw.JwQzModernHtml.features(org.jsoup.Jsoup.parse(html))
        } else anchors
        val oldQzAnchors = if ((lower.contains("id=\"kb\"") || lower.contains("id='kb'") ||
            Regex("""id=["'][1-5]-[1-7]-2["']""").containsMatchIn(lower)) &&
            com.lingion.sleepy.data.jw.JwOldQzSuperParser(html).generateCourseList().isNotEmpty()
        ) modernQzAnchors + "old-qz-structural" else modernQzAnchors
        val thuAnchors = if (isThuCoursePage(html)) oldQzAnchors + THU_SCRIPT_ANCHOR else oldQzAnchors
        // CF arrays may live in script-only frames. Validate the course schema
        // instead of accepting a variable name or a generic table.
        val cfAnchors = if (!looksLikeLoginPage(html) && JwChengFangParser(html).hasCourseData()) {
            thuAnchors + "cf-course-schema"
        } else thuAnchors
        // Some URP pages embed the timetable as a flat JSON array in a script,
        // without a table id/class. Validate its structure before selecting frame.
        return if (html.contains("\"skzc\"") && html.contains("\"kcm\"") &&
            JwNewUrpSuperParser(html).hasFlatArraySchema()
        ) cfAnchors + "new-urp-array" else cfAnchors
    }

    /** 跨域 frame 列表: 返回 "frameName@domain" 字符串(frameName 缺省用 src 尾段) */
    fun findBlockedFrames(snapshots: FrameSnapshotList): List<String> {
        return snapshots.frames.mapNotNull { f ->
            val domain = f.blockedDomain ?: return@mapNotNull null
            val name = f.frameName ?: f.frameSrc?.trim()?.takeLastWhile { it != '/' } ?: "unknown"
            "$name@${shortDomain(domain)}"
        }
    }

    private fun shortDomain(src: String): String = try {
        URI(src).host ?: src.take(80)
    } catch (e: Exception) {
        src.take(80)
    }

    /**
     * 登录页指纹表 — 关键词小写包含即命中, ≥2 条命中才判 SESSION_EXPIRED(单关键词误伤率高)。
     * 每条 = 关键词 ; 来源协议
     */
    val LOGIN_FINGERPRINTS: List<Pair<String, String>> = listOf(
        "__viewstate" to "zf/ASP.NET",          // 必与下一条(密码框)同时出现才计
        "type=\"password\"" to "zf/ASP.NET",
        "checkcode.aspx" to "zf",
        "logon.do" to "qz",
        "verifycode.servlet" to "qz",
        "logintoxk" to "qz",
        "login_slogin.html" to "zf_new",
        "/authserver/login" to "cf",
        "/iaaa/oauth.jsp" to "pku",
        "appid=syllabus" to "pku",
        "action=\"default.aspx\"" to "bnuz",
        "j_spring_security_check" to "urp_new",
        "cas/login" to "sso-cas",
        // 南开三代统一身份认证 = IAM 飞连登录页 (2026-10 #236 调研实锤: 输入框 id
        // password_account_input/password_password_input, host iam.nankai.edu.cn;
        // 二代 sso.nankai.edu.cn CAS 已由 cas/login 锚覆盖)。两指纹同页必齐 → score≥2。
        "password_account_input" to "nankai-iam",
        "iam.nankai.edu.cn" to "nankai-iam",
        "请输入密码" to "通用",
        "会话已超时" to "通用",
        "请重新登录" to "通用",
        "您的账号在其它地方登录" to "qz-顶号"
    )

    /**
     * 登录页判定: 对一份 frame HTML 独立打分。
     * 命中 1 条记 1 分; "__viewstate" 与 "type=\"password\"" 是同族对, 同时命中合并记 2 分。
     * 返回 true 当 score >= 2。在所有可达 frame 上分别调用, 任一 true 即整页 SESSION_EXPIRED。
     */
    fun looksLikeLoginPage(html: String): Boolean {
        if (html.isEmpty()) return false
        // 硬指纹 logout-redirect 单条即判 — 老正方 CAS 化部署惯用法,
        // 既有 LOGIN_FINGERPRINTS 关键词打分<2 永远漏报, 必须先于 score≥2。
        if (JwParseDiagnostics.LOGOUT_REDIRECT.containsMatchIn(html)) return true
        val lower = html.lowercase()
        val passwordControl = lower.contains("password") && org.jsoup.Jsoup.parse(html)
            .select("input").any { it.attr("type").equals("password", ignoreCase = true) }
        var score = 0
        for ((kw, _) in LOGIN_FINGERPRINTS) {
            if (lower.contains(kw) || kw == "type=\"password\"" && passwordControl) score++
        }
        return score >= 2
    }

    /**
     * 硬指纹 logout-redirect 帧搜索 — 单条即判, 不依赖 score≥2 门槛, 不依赖锚点。
     * 用于 selectBestFrame / rankAll 的最早分支: 检测到立即 SESSION_EXPIRED,
     * 越过 anchor-based OK 与 EMPTY_SEMESTER 分支 (老正方 CAS 化部署的"登录态失效"
     * 形态在跳转前的 HTML 仍含真实 id="Table1" 骨架, 锚点会先命中而误判 OK/EMPTY_SEMESTER)。
     *
     * 返回: 最深的可达 frame; null = 全部可达 frame 均无该指纹。
     */
    internal fun findLogoutRedirectFrame(snapshots: FrameSnapshotList, maxDepth: Int): FrameSnapshot? {
        return snapshots.frames
            .filter { it.outerHTML != null && it.depth <= maxDepth }
            .filter { JwParseDiagnostics.LOGOUT_REDIRECT.containsMatchIn(it.outerHTML!!) }
            .maxByOrNull { it.depth }
    }

    /** Login state belongs to the capture, not just the frame that still holds cached courses. */
    private fun sessionExpiredResult(snapshots: FrameSnapshotList, maxDepth: Int): FrameCaptureResult? {
        val reachable = snapshots.frames.filter { it.outerHTML != null && it.depth <= maxDepth }
        val login = reachable.filter { looksLikeLoginPage(it.outerHTML!!) }.maxByOrNull { it.depth }
            ?: return null
        return FrameCaptureResult(
            selectedFramePath = login.parentPath + (login.frameName ?: ""),
            html = login.outerHTML!!,
            matchedAnchors = emptyList(),
            status = FrameCaptureStatus.SESSION_EXPIRED,
            blockedFrames = findBlockedFrames(snapshots),
            maxDepthReached = snapshots.frames.maxOfOrNull { it.depth } ?: 0,
            diagnosticHint = "检测到登录页/会话过期特征(frame=${login.frameName ?: "(top)"})，请重新登录后再点「导入此页」",
            allFrames = reachable.map {
                (it.parentPath + (it.frameName ?: "(top)")).joinToString("_") to it.outerHTML!!
            }
        )
    }

    internal data class Candidate(
        val snapshot: FrameSnapshot,
        val anchors: List<String>,
        val order: Int
    )

    /**
     * skippedFrames = 可达但无锚点、且不是任一候选 frame 的祖先(或本身)的 frame 名。
     * 祖先链 frame 是通往锚点容器的路径, 不算"被跳过"。
     */
    internal fun computeSkipped(
        snapshots: FrameSnapshotList,
        maxDepth: Int,
        candidates: List<Candidate>
    ): List<String> {
        val candidateFrames = candidates.map { it.snapshot }.toSet()
        val ancestorSet = HashSet<FrameSnapshot>()
        for (c in candidates) {
            // parentPath 是祖先 frame 名链(如 ["(top)","main"]), 名字对应即视为祖先
            val names = c.snapshot.parentPath.toSet()
            snapshots.frames.filterTo(ancestorSet) { it.frameName != null && it.frameName in names }
            ancestorSet.add(c.snapshot)
        }
        return snapshots.frames
            .filter { it.outerHTML != null && it.depth <= maxDepth }
            .filter { findAnchors(it.outerHTML!!).isEmpty() }
            .filter { it !in ancestorSet }
            .mapNotNull { it.frameName }
    }

    /** ③ 候选排序: 锚点数降序 → 深度降序 → DOM 顺序升序 */
    internal fun rankedCandidates(snapshots: FrameSnapshotList, maxDepth: Int = 8): List<Candidate> {
        return snapshots.frames
            .withIndex()
            .filter { (_, f) -> f.outerHTML != null && f.depth <= maxDepth }
            .map { (i, f) -> Candidate(f, findAnchors(f.outerHTML!!), i) }
            .filter { it.anchors.isNotEmpty() }
            .sortedWith(
                compareByDescending<Candidate> { it.anchors.size }
                    .thenByDescending { it.snapshot.depth }
                    .thenBy { it.order }
            )
    }

    /**
     * 选择规则(优先级自上而下, 来自 11 份 case.json 的 frameStrategy 字段):
     *  ① 可达 = outerHTML != null 且 depth <= maxDepth(默认 8)。
     *  ② 任一可达 frame 命中登录指纹则拒绝缓存数据；已声明协议先由注册的解析器检查。
     *  ③ 其余候选按锚点数降序 → 深度降序 → DOM 顺序升序，排序第一名为初选。
     *  ④ 全部可达 frame 均无锚点: 跨域 > WRONG_PAGE。
     *  ⑤ 全部 frame 不可达(顶层都跨域): blocked 非空 → CROSS_DOMAIN_IFRAME_BLOCKED, 否则 WRONG_PAGE。
     */
    fun selectBestFrame(snapshots: FrameSnapshotList, maxDepth: Int = 8, declaredType: String? = null): FrameCaptureResult =
        selectFrame(snapshots, maxDepth, declaredType, probeSchemas = true)

    private fun selectFrame(snapshots: FrameSnapshotList, maxDepth: Int, declaredType: String?, probeSchemas: Boolean): FrameCaptureResult {
        val blocked = findBlockedFrames(snapshots)
        val reachable = snapshots.frames.filter { it.outerHTML != null && it.depth <= maxDepth }
        val maxDepthReached = snapshots.frames.maxOfOrNull { it.depth } ?: 0
        // 全帧 outerHTML — 排查包 1-dom/ 对齐桌面 collector (每个可达 frame 一个 html 文件)
        val allFrames = reachable.map { f ->
            (f.parentPath + (f.frameName ?: "(top)")).joinToString("_") to (f.outerHTML ?: "")
        }
        // 硬指纹 logout-redirect 先于锚点 + 先于 looksLikeLoginPage 评分 (见 helper doc)
        val logoutFrame = findLogoutRedirectFrame(snapshots, maxDepth)
        if (logoutFrame != null) {
            return FrameCaptureResult(
                selectedFramePath = logoutFrame.parentPath + (logoutFrame.frameName ?: ""),
                html = logoutFrame.outerHTML ?: "",
                matchedAnchors = emptyList(),
                status = FrameCaptureStatus.SESSION_EXPIRED,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = emptyList(),
                diagnosticHint = "检测到登录页/会话过期特征(${logoutFrame.frameName ?: "(top)"} 含 logout.aspx 跳转脚本)，请重新登录后再点「导入此页」",
                allFrames = allFrames
            )
        }
        sessionExpiredResult(snapshots, maxDepth)?.let { return it }
        // The registry already knows supported protocols. A second type/id whitelist
        // must not discard readable data before its parser gets to inspect it.
        if (JwParserRegistry.supports(declaredType)) {
            for (frame in reachable.sortedByDescending { it.depth }) {
                val count = runCatching {
                    JwParserRegistry.parserFor(declaredType!!, frame.outerHTML!!).generateCourseList().size
                }.getOrDefault(0)
                if (count > 0) return FrameCaptureResult(
                    selectedFramePath = frame.parentPath + (frame.frameName ?: ""),
                    html = frame.outerHTML!!,
                    matchedAnchors = listOf("declared-$declaredType") + findAnchors(frame.outerHTML!!),
                    courseCount = count,
                    status = FrameCaptureStatus.OK,
                    blockedFrames = blocked,
                    maxDepthReached = maxDepthReached,
                    allFrames = allFrames,
                )
            }
        } else if (probeSchemas && declaredType.isNullOrBlank()) {
            val candidates = rankedCandidates(snapshots, maxDepth)
            val parsed = probeCourseFrames(snapshots, maxDepth, candidates) {
                JwParserRegistry.selectBest(it).first
            }
            if (parsed != null) {
                val (candidate, count) = parsed
                return FrameCaptureResult(
                    selectedFramePath = candidate.snapshot.parentPath + (candidate.snapshot.frameName ?: ""),
                    html = candidate.snapshot.outerHTML!!,
                    matchedAnchors = candidate.anchors,
                    courseCount = count,
                    status = FrameCaptureStatus.OK,
                    blockedFrames = blocked,
                    maxDepthReached = maxDepthReached,
                    skippedFrames = computeSkipped(snapshots, maxDepth, candidates + candidate),
                    allFrames = allFrames,
                )
            }
        }
        // ②③ 候选
        val candidates = rankedCandidates(snapshots, maxDepth)
        val best = candidates.firstOrNull()
        val skipped = computeSkipped(snapshots, maxDepth, candidates)
        if (best != null) {
            return FrameCaptureResult(
                selectedFramePath = best.snapshot.parentPath + (best.snapshot.frameName ?: ""),
                html = best.snapshot.outerHTML ?: "",
                matchedAnchors = best.anchors,
                status = FrameCaptureStatus.OK,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = skipped,
                allFrames = allFrames
            )
        }

        // ②b UCAS personSchedule 网格页: 容器是通用 bootstrap class (table-striped…),
        //    无任何 id=/class= 锚点命中 ANCHORS 集 (case #18)。以页面双指纹识别:
        //    <title>个人课表 + 课程格详情链接 /course/coursetime/ — 与 JwUcasParser
        //    HTML 路径 confidence 锚一致。SEP 门户页无这两特征, 不误吸。
        val ucasFrame = reachable
            .filter { f ->
                val html = f.outerHTML ?: return@filter false
                val lower = html.lowercase()
                lower.contains("<title>个人课表</title>") &&
                    lower.contains("/course/coursetime/")
            }
            .maxByOrNull { it.depth }
        if (ucasFrame != null) {
            return FrameCaptureResult(
                selectedFramePath = ucasFrame.parentPath + (ucasFrame.frameName ?: ""),
                html = ucasFrame.outerHTML ?: "",
                matchedAnchors = listOf("ucas-personSchedule"),
                status = FrameCaptureStatus.OK,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = skipped,
                allFrames = allFrames
            )
        }

        // ④ 全部可达 frame 均无锚点
        //  - 存在 blocked frame → CROSS_DOMAIN_IFRAME_BLOCKED
        if (blocked.isNotEmpty()) {
            return FrameCaptureResult(
                selectedFramePath = null,
                html = "",
                matchedAnchors = emptyList(),
                status = FrameCaptureStatus.CROSS_DOMAIN_IFRAME_BLOCKED,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = skipped,
                diagnosticHint = blocked.joinToString("、"),
                allFrames = allFrames
            )
        }
        //  - 否则 WRONG_PAGE (空壳 iframe 由调用方 captureWithRetry 按重试情况升格 IFRAME_NAV_PENDING)
        return FrameCaptureResult(
            selectedFramePath = reachable.firstOrNull()?.let { it.parentPath + (it.frameName ?: "") },
            html = reachable.firstOrNull()?.outerHTML ?: "",
            matchedAnchors = emptyList(),
            status = FrameCaptureStatus.WRONG_PAGE,
            blockedFrames = blocked,
            maxDepthReached = maxDepthReached,
            skippedFrames = skipped,
            diagnosticHint = if (reachable.isEmpty()) "页面无可读 frame" else "当前页面未检测到课表容器",
            allFrames = allFrames
        )
    }

    private fun probeCourseFrames(
        snapshots: FrameSnapshotList,
        maxDepth: Int,
        candidates: List<Candidate>,
        parse: (String) -> List<*>,
    ): Pair<Candidate, Int>? {
        val probes = candidates + snapshots.frames.withIndex()
            .filter { (_, f) -> f.outerHTML != null && f.depth <= maxDepth && candidates.none { it.snapshot == f } }
            .sortedByDescending { it.value.depth }
            .map { (index, frame) -> Candidate(frame, listOf("parsed-course-data"), index) }

        var bestCount = 0
        var bestCandidate: Candidate? = null
        for (c in probes) {
            val count = try {
                parse(c.snapshot.outerHTML!!).size
            } catch (t: Throwable) {
                0
            }
            if (count > bestCount) {
                bestCount = count
                bestCandidate = c
            }
        }
        return bestCandidate?.let { it to bestCount }
    }

    /**
     * 解析驱动的候选回退: 把"锚点命中"升级为"锚点命中 且 parser 产出 > 0 课"。
     *
     * @param parse 单个 frame HTML 的解析函数 — 抓取层不依赖解析层, 通过高阶函数注入。
     * @return 课程数最大的候选(并列取排序靠前者); 全部 0 课 → status=EMPTY_SEMESTER(锚点命中过)。
     */
    fun rankAll(
        snapshots: FrameSnapshotList,
        maxDepth: Int = 8,
        parse: (String) -> List<*>
    ): FrameCaptureResult {
        val blocked = findBlockedFrames(snapshots)
        val maxDepthReached = snapshots.frames.maxOfOrNull { it.depth } ?: 0
        // 硬指纹 logout-redirect 先于锚点 + 先于 parser 解析 (见 helper doc)
        val logoutFrame = findLogoutRedirectFrame(snapshots, maxDepth)
        if (logoutFrame != null) {
            return FrameCaptureResult(
                selectedFramePath = logoutFrame.parentPath + (logoutFrame.frameName ?: ""),
                html = logoutFrame.outerHTML ?: "",
                matchedAnchors = emptyList(),
                status = FrameCaptureStatus.SESSION_EXPIRED,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = emptyList(),
                diagnosticHint = "检测到登录页/会话过期特征(${logoutFrame.frameName ?: "(top)"} 含 logout.aspx 跳转脚本)，请重新登录后再点「导入此页」"
            )
        }
        sessionExpiredResult(snapshots, maxDepth)?.let { return it }
        val candidates = rankedCandidates(snapshots, maxDepth)
        val parsed = probeCourseFrames(snapshots, maxDepth, candidates, parse)
        val bestCandidate = parsed?.first
        val bestCount = parsed?.second ?: 0
        val skipped = computeSkipped(snapshots, maxDepth, candidates + listOfNotNull(bestCandidate))

        val first = candidates.firstOrNull()
        if (bestCandidate != null && bestCount > 0) {
            return FrameCaptureResult(
                selectedFramePath = bestCandidate.snapshot.parentPath + (bestCandidate.snapshot.frameName ?: ""),
                html = bestCandidate.snapshot.outerHTML ?: "",
                matchedAnchors = bestCandidate.anchors,
                courseCount = bestCount,
                status = FrameCaptureStatus.OK,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = skipped
            )
        }

        if (first != null) {
            // 有锚点候选但全部 0 课 → EMPTY_SEMESTER
            return FrameCaptureResult(
                selectedFramePath = first.snapshot.parentPath + (first.snapshot.frameName ?: ""),
                html = first.snapshot.outerHTML ?: "",
                matchedAnchors = first.anchors,
                courseCount = 0,
                status = FrameCaptureStatus.EMPTY_SEMESTER,
                blockedFrames = blocked,
                maxDepthReached = maxDepthReached,
                skippedFrames = skipped,
                diagnosticHint = "已尝试 ${candidates.size} 个含课表容器的 frame, 均未解析出课程"
            )
        }

        // 候选为空 → 与 selectBestFrame 一致(登录指纹 > 跨域 > WRONG_PAGE)
        return selectFrame(snapshots, maxDepth, declaredType = null, probeSchemas = false)
    }
}

object RenderReadinessChecker {
    /** 延迟渲染容器 — 新正方 grid/list 视图 + 老正方 Table1Wrap */
    val DELAYED_CONTAINER_ANCHORS: List<String> =
        listOf("Table1Wrap", "kbgrid_table_0", "kblist_table", "kbcontent", "timetable_con",
            "el-table__body", "kbDataTd")

    enum class Readiness { READY, DELAY, GIVE_UP }

    fun check(result: FrameCaptureResult, retryCount: Int): Readiness {
        if (result.status == FrameCaptureStatus.SESSION_EXPIRED ||
            result.status == FrameCaptureStatus.OK && result.courseCount > 0) return Readiness.READY
        if (retryCount >= 3) return Readiness.GIVE_UP
        if (checkBlankShell(result.html)) return Readiness.DELAY
        return check(result.html, retryCount)
    }

    /**
     * @param html 本次抓取选中的 frame HTML(不是整页拼接)
     * @param retryCount 已完成的重试次数(0=首次)
     */
    fun check(html: String, retryCount: Int): Readiness {
        if (retryCount >= 3) return Readiness.GIVE_UP
        if (html.isBlank()) return Readiness.DELAY
        val lower = html.lowercase()
        val hasDelayed = DELAYED_CONTAINER_ANCHORS.any { lower.contains(it.lowercase()) }
        if (hasDelayed) {
            val loadingText = lower.contains("加载中") || lower.contains("loading")
                || lower.contains("数据加载") || lower.contains("暂无数据")
            val gridEmpty = lower.contains("kbgrid_table_0") && !lower.contains("kbcontent")
            val listEmpty = lower.contains("kblist_table") && !lower.contains(".title ")
            if (loadingText || gridEmpty || listEmpty) return Readiness.DELAY
        }
        return Readiness.READY
    }

    /**
     * case.json #7 专款: 空 iframe 壳判定 — html 非空但结构上只有空 head/body。
     * 判定 true: 去空白后长度 < 60 且 (含 "<html" 或含 "<body") 且不含 "<table" 不含 "<div" 不含 "<form"。
     */
    fun checkBlankShell(html: String): Boolean {
        val stripped = html.replace(Regex("""\s"""), "")
        if (stripped.length >= 60) return false
        val lower = html.lowercase()
        if (!(lower.contains("<html") || lower.contains("<body"))) return false
        if (lower.contains("<table") || lower.contains("<div") || lower.contains("<form")) return false
        return true
    }

    fun delayedStatus(retryCount: Int): FrameCaptureStatus =
        if (retryCount >= 3) FrameCaptureStatus.CONTAINER_EMPTY_AFTER_DELAY else FrameCaptureStatus.OK
}
