package com.lingion.sleepy.data.jw

/**
 * 教务系统协议类型枚举。
 *
 * 基于 dIT8Zv/WakeupSchedule_BUPT (Apache-2.0) 的 Common.kt 协议类型常量
 * 简化而来，保留 sleepy v1.0.8 实际用到的子集：
 *   - QZ 强智 5 变体（HEU 用 QZ_CRAZY）
 *   - ZF 正方 3 变体
 *   - URP 2 变体
 *   - PKU 北大 / CF 青果 / BNUZ 北师珠
 *   - HELP / LOGIN / MAINTAIN 标记
 *
 * 完整 17 类 + 强智变体的语义见 https://github.com/dIT8Zv/WakeupSchedule_BUPT
 * 中 `app/src/main/java/com/suda/yzune/wakeupschedule/schedule_import/Common.kt`。
 */
object JwProtocol {
    const val TYPE_SHUWEI_M = "shuwei_m"
    const val TYPE_XATU_SHUWEI = "xatu_shuwei"
    const val TYPE_SIAS_SHUWEI = "sias_shuwei"
    const val TYPE_SNUT_SHUWEI = "snut_shuwei"
    const val TYPE_UESTC_SHUWEI = "uestc_shuwei"
    const val TYPE_HUNNU_SHUWEI = "hunnu_shuwei"
    const val TYPE_XSYU_SHUWEI = "xsyu_shuwei"
    const val TYPE_NWPU = "nwpu"
    const val TYPE_JMU = "jmu"
    const val TYPE_SHUWEI_NEW = "shuwei_new"
    const val TYPE_AHNU = "ahnu"
    const val TYPE_HFU = "hfu"


    const val TYPE_HELP = "help"
    const val TYPE_ZF = "zf"
    const val TYPE_ZF_1 = "zf_1"
    const val TYPE_ZF_NEW = "zf_new"
    const val TYPE_URP = "urp"
    const val TYPE_URP_NEW = "urp_new"
    const val TYPE_URP_NEW_AJAX = "urp_new_ajax"
    const val TYPE_QZ = "qz"
    const val TYPE_QZ_OLD = "qz_old"
    const val TYPE_QZ_CRAZY = "qz_crazy"
    const val TYPE_QZ_BR = "qz_br"
    const val TYPE_QZ_WITH_NODE = "qz_with_node"
    const val TYPE_QZ_SINGLE_NODE = "qz_single_node"
    const val TYPE_QZ_NJUST = "qz_njust"
    const val TYPE_QZ_WIT = "qz_wit"
    const val TYPE_QZ_ECUST = "qz_ecust"
    const val TYPE_QZ_AHUT = "qz_ahut"
    const val TYPE_QZ_BJFU = "qz_bjfu"
    const val TYPE_SIMC = "simc"
    const val TYPE_SHTU_POST_2024 = "shtu_post_2024"
    const val TYPE_RUC = "ruc"
    const val TYPE_BFA = "bfa"
    const val TYPE_HUST = "hust"
    const val TYPE_AIC = "aic"
    const val TYPE_HBMZU = "hbmzu"
    const val TYPE_NUA = "nua"
    const val TYPE_STUM = "stum"
    const val TYPE_AHMU = "ahmu"
    const val TYPE_GDEI = "gdei"
    const val TYPE_JLU_POST = "jlu_post"
    const val TYPE_CCIBE = "ccibe"
    const val TYPE_CPPU = "cppu"
    const val TYPE_SHCC = "shcc"
    const val TYPE_FSTVC = "fstvc"
    const val TYPE_GDBH = "gdbh"
    const val TYPE_GLIET = "gliet"
    const val TYPE_CNU = "cnu"
    const val TYPE_XBELLSOFT = "login_xbellsoft"
    const val TYPE_CDUT = "cdut"
    const val TYPE_GZHUYJS = "gzhuyjs"
    const val TYPE_DHU = "dhu"
    const val TYPE_ECJTU = "ecjtu"
    const val TYPE_ZPTC = "zptc"
    const val TYPE_CTGU = "ctgu"
    const val TYPE_NYIST = "nyist"
    const val TYPE_JXAU = "jxau"
    const val TYPE_FDU = "fdu"
    const val TYPE_ZTVTIT = "ztvtit"
    const val TYPE_SDU = "sdu"
    const val TYPE_SEIG = "seig"
    const val TYPE_KINGOSOFT = "kingosoft"
    const val TYPE_JLICT_QZ_OLD = "jlict_qz_old"
    const val TYPE_CCUT_QZ_OLD = "ccut_qz_old"
    const val TYPE_CCSU_QZ_OLD = "ccsu_qz_old"
    const val TYPE_CHAOXING_SHARE = "chaoxing_share"
    const val TYPE_CF = "cf"

    /**
     * 新青果 NTSS (青果/乘方新版, FullCalendar 形态, /new/student/xsgrkb/week.page)。
     * 页面 DOM 无课表数据, 课程行由 POST /new/student/xsgrkb/getCalendarWeekDatas
     * 按周返回; 节次时间在页面 businessHours JSON; 开学日 /new/xlxx/getDatesOfWeek。
     * WebView 内逐周并行抓取 (CF_NEW_FETCH_JS) 合并, JwCfNewParser 解析。
     * 首校登记: 江西中医药大学 (jiaowu.jxutcm.edu.cn)；原采集包未归档，当前以合成回放验证。
     */
    const val TYPE_CF_NEW = "cf_new"
    const val TYPE_PKU = "pku"
    const val TYPE_BNUZ = "bnuz"
    const val TYPE_LOGIN = "login"
    const val TYPE_MAINTAIN = "maintain"

    /** 金智 Wisedu jwapp 微应用平台（JSON API 直连，非 HTML 解析）。如：哈尔滨工程大学 jwgl.hrbeu.edu.cn */
    const val TYPE_WISEDU = "wisedu"

    /** WakeUp Kingosoft 新协议，覆盖新青果/金智门户系列。 */
    const val TYPE_KINGO_NEW = "kingo_new"

    /**
     * 清华大学 zhjwxk.cic.tsinghua.edu.cn (THU 选课系统)。
     * 协议：setInitValue('strHTML'+...)、getElementById('a'+big+'_'+day).innerHTML += strHTML。
     * Starrah/THUCourseHelper 的固定源码提供 C1/C2 课程脚本直接证据；
     * 反编译 WakeUp APK 提供旧版节次映射，非独立原仓共识；见 docs/wakeup-parity-thu-2026-10-06。
     * wakeup-parity-thu-2026-10-06 SOP v1.11 §3。
     */
    const val TYPE_THU = "thu"
    /** WakeUp NewUrpSuperParser 的 flat-array/skzc 位图变体。 */
    const val TYPE_NEW_URP_SUPER = "new_urp_super"

    /** School-specific layouts require an explicit catalog protocol. */
    const val TYPE_JMUCY = "jmucy"
    const val TYPE_NUAAJC = "nuaajc"
    const val TYPE_QMU = "qmu"
    const val TYPE_JAVTC = "javtc"
    const val TYPE_XHTD = "xhtd"
    const val TYPE_XYTC = "xytc"
    const val TYPE_CIDP = "cidp"
    const val TYPE_SDPEI = "sdpei"
    const val TYPE_SHU = "shu"
    const val TYPE_JMPT = "jmpt"
    const val TYPE_LNGD = "lngd"
    const val TYPE_VATUU = "vatuu"
    const val TYPE_YZZY = "yzzy"

    const val TYPE_JZ_1 = "jz_1"
    const val TYPE_JZ_X = "jz_x"
    const val TYPE_WIST = "wist"
    const val TYPE_XMU = "xmu"
    const val TYPE_SWJTU_POST = "swjtu_post"
    const val TYPE_KG_ZX = "kg_zx"

    const val TYPE_HUAT = "huat"
    const val TYPE_SEU_2017 = "seu_2017"
    const val TYPE_SHU2024 = "shu2024"
    const val TYPE_TJU = "tju"
    const val TYPE_HQU = "hqu"
    const val TYPE_CHANGZHOU = "changzhou"
    const val TYPE_SICNU = "sicnu"
    const val TYPE_NUIST = "nuist"
    const val TYPE_SIT = "sit"
    const val TYPE_SYSU = "sysu"
    const val TYPE_SUES = "sues"

    const val TYPE_HBUT = "hbut"
    const val TYPE_HNJM = "hnjm"
    const val TYPE_LZ = "lz"
    const val TYPE_NAU = "nau"
    const val TYPE_NJU = "nju"
    const val TYPE_CQUPT = "cqupt"

    const val TYPE_HITSZ = "hitsz"

    const val TYPE_QZ_2017 = "qz_2017"
    const val TYPE_QZ_2024 = "qz_2024"
    const val TYPE_QZ_FSPT = "qz_fspt"
    const val TYPE_QZ_USTB = "qz_ustb"
    const val TYPE_ZF_CLS = "zf_cls"

    const val TYPE_JNU = "jnu"
    const val TYPE_SWUST = "swust"

    const val TYPE_XJTU_POST = "xjtu_post"
    const val TYPE_UESTC_POST = "uestc_post"
    const val TYPE_BFA_POST = "bfa_post"
    const val TYPE_GDBYXY = "gdbyxy"
    const val TYPE_CUPL_POST = "cupl_post"
    const val TYPE_YSU_POST = "ysu_post"
    const val TYPE_WHU_POST = "whu_post"
    const val TYPE_HRBEU_POST = "hrbeu_post"
    const val TYPE_SHTU_POST = "shtu_post"
    const val TYPE_USTC_POST = "ustc_post"
    const val TYPE_XAUAT_POST = "xauat_post"
    const val TYPE_ZJU_POST = "zju_post"
    const val TYPE_CSV = "csv"
    const val TYPE_SHUWEI_OLD = "shuwei_old"

    const val TYPE_HIT = "hit"
    const val TYPE_BUAA = "buaa"

    const val TYPE_GXIC = "gxic"
    const val TYPE_GXNU = "gxnu"
    const val TYPE_JXNU = "jxnu"
    const val TYPE_NNUTC = "nnutc"

    const val TYPE_SHSMU = "shsmu"
    const val TYPE_YGU = "ygu"

    const val TYPE_SUSTECH = "sustech"
    const val TYPE_UIC = "uic"
    const val TYPE_CITYU = "cityu"
    const val TYPE_STU = "stu"
    const val TYPE_NFU = "nfu"

    /** Kingosoft ZX: pageRpt reports and mytable grids. */
    const val TYPE_KINGO_ZX = "kingo_zx"

    /** WakeUp 金智课程表回退族。 */
    const val TYPE_JZ = "jz"

    /** WakeUp 南软/研究生课表 HTML 变体。 */
    const val TYPE_SOUTH_SOFT = "south_soft"

    /** WakeUp 超星旧 JSON/分享变体。 */
    const val TYPE_CHAOXING_LEGACY = "login_chaoxing"

    /** WakeUp 数维共享课表变体。 */
    const val TYPE_SHUWEI = "shuwei_json"

    /** UMOOC 教务系统（/academic/common/security/login.jsp）。 */
    const val TYPE_UMOOC = "umooc"

    /** 奕联教务系统（/lyuapServer/login）。 */
    const val TYPE_YL = "yl"

    /** WakeUp 苏大 POST/HTML 变体。 */
    const val TYPE_SUDA_POST = "suda_post"

    /** WakeUp EAMS5 中国矿业大学北京变体。 */
    const val TYPE_CUMTB = "cumtb"

    /** WakeUp 西交/新疆大学 POST 课表变体。 */
    const val TYPE_XJU_POST = "xju_post"

    /** 华南农业大学课表 HTML。 */
    const val TYPE_SCAU = "scau"

    /** WakeUp 西北工业大学研究生 POST/HTML 表格变体。 */
    const val TYPE_NWPU_POST = "nwpu_post"


    /**
     * 重庆大学自建统一门户 my.cqu.edu.cn（REST API + Bearer token，非 HTML 解析）。
     * WebView 登录统一身份认证（2026-06 起需动态验证码双因素，人工登录不受影响）后，
     * 从 localStorage 取 cqu_edu_ACCESS_TOKEN，fetch 四个接口：
     *   GET  /api/resourceapi/session/info-detail          当前学期
     *   GET  /api/resourceapi/session/info/{termId}        学期起始日
     *   GET  /api/workspace/time-pattern/session-time-pattern  节次时间
     *   POST /api/timetable/class/timetable/student/my-table-detail?sessionId=…  课表
     * 外部佐证：时光课程表 cqu.js 适配器（茵符草）、321CQU/pymycqu。
     */
    const val TYPE_CQU = "cqu"

    /**
     * 湖南科大教务（正方青春版/强智混合自建，kdjw.hnust.cn / xxjw.hnust.cn）。
     * schools.json 已有 3 所 type="hnust" 的学校；T3 移植 HNUSTParser，T6 先补常量
     * 使 displayName/category 不落入 else 分支。
     */
    const val TYPE_HNUST = "hnust"

    /** T8 新加：upstream Common.kt 历史常量，暂未启用；T13 启用 */
    const val TYPE_HNIU = "hniu"

    /**
     * 强智 iEAS 网络版 (`/ieas2.1/...`) — ASP.NET MVC 框架, 课表 endpoint = `/ieas2.1/kbcx/queryGrkb` 返回 HTML (非 JSON)。
     * 学校样本: 北京航空航天大学 jwxt.buaa.edu.cn:7001/ieas2.1。
     * 与 TYPE_QZ (`/jsxsd/` 强智 jxb) 同源, 但 URL 路径不同, 需独立锚点。
     */
    const val TYPE_QZ_IEAS = "qz_ieas"

    /**
     * 强智移动教务 SPA（qzdatasoft 移动端，`/dist/#/login` 单页应用 + `/njwhd` JSON API）。
     * 首校: 河北资源环境职业技术学院 (jwpt.hebzyhj.edu.cn:1233, schoolCode 50139,
     * 2026-09-09 学生回传采集包实锤)。登录态 = sessionStorage.Token (JWT)，请求头
     * `token: <JWT>`；课表 POST /njwhd/student/curriculum?week=&kbjcmsid= 一次性返回
     * 全学期 courses[]: classTime = 星期+起止节 (WDDSS EE, 如 "10304"=周一3-4节)、
     * classWeek "1-4,6-19" 区间串、classWeekDetails 逗号位图串、ktmc 班级名。
     * API 前缀 (/njwhd) 各校部署可不同 → fetch JS 先 GET /dist/serverconfig.json
     * (免鉴权) 发现 ApiUrl，禁止硬编码。同 host 常并存经典强智 /jsxsd/ (serverconfig
     * SelectUrl)，但移动端账号体系独立，不走经典 HTML 网格。
     * 上游协议形态: 时光课程表 qz 移动端适配器形态（仅字段形态参考，算法自写）。
     */
    const val TYPE_QZ_APP = "qz_app"

    /** 中国科学院大学选课系统：personSchedule 服务端 HTML 课表网格。 */
    const val TYPE_UCAS = "ucas"

    /**
     * 北京交通大学教学支撑平台 (AA, aa.bjtu.edu.cn) — 自研 Django 系, CAS(cas.bjtu.edu.cn
     * 算式验证码) + MIS 门户(mis.bjtu.edu.cn module 桥) 后的教务主数据源。
     * 课表 = HTML 表格 (table.table, 节次行 x 星期列, 行首格含 [HH:MM-HH:MM]),
     * 周次文法: 第A-B周 / 第2,4,6周 / 第X周 + (单/双) 奇偶后缀 (分隔符 -~—–－至到)。
     * WebView 会话内同源 fetch 双端点:
     *   GET /course_selection/courseselect/stuschedule/        本学期课表
     *   GET /course_selection/courseselecttask/schedule/       选课任务课表 (全学期)
     * 协议证据: docs/history/bjtu-cross-verify-2026-09-09/ (24 仓 POSITIVE 12, issue #19)。
     * 上游协议形态: HFDLYS/BJTUselfService (MIT) + wan300/bjtu_mis_Android (MIT) — 算法自写。
     */
    const val TYPE_BJTU = "bjtu"

    /**
     * 西南交通大学本部 yhxt.swjtu.edu.cn（YETHAN/以专 逐专平台，自建 JSON API，非 HTML 解析）。
     * WebView 登录后 JWT 只存在 **Cookie**（`document.cookie` 可读，localStorage 为空；
     * 2026-10-08 诊断包实锤：storage.json 全空但平台自身请求带有效 JWT）。
     * 取法 cookie → localStorage 兜底；取不到也不阻断，靠 credentials:'include'
     * 自动携带 Cookie。请求头 `ytoken: <JWT>`（有值才发），fetch 接口：
     *   GET /yethan/common/course-schedule/student-course-schedule（零参数，纯 JSON 无 SM2）
     *   GET /yethan/public/sys/config/web（TermStart + TermLessonStr 节次时间）
     * 包络 {"code":"00000","data":[…]};失效码 401/A0230/A0422（Arex 跨仓验证）。
     * classTime{N} "7、10-12、14-15周 星期三 5节"（顿号枚举只作用于周次列表，共享一个
     * 「星期X 节」后缀）；classTime{N}/classPlace{N} 成对槽位 1..40。
     * SM2 `_j` 加密只在 /register/…、/sport/…（选课），课表接口无 SM2，Sleepy 不需要。
     * 协议证据：docs/history/swjtu-cross-verify-2026-09-15/（11 仓，2026-09-15 采集包实锤）。
     * 外部佐证：AmaneSuzuha000/SWJTU_Login、1-nuo/swjtu-course-grabber、
     * Arex-lbb/auto-course-grabber（失效码）。
     */
    const val TYPE_YETHAN = "yethan"

    /**
     * 华东政法大学 (ECUPL) TaskActivity/index 时间表及 listTable 元数据。
     */
    const val TYPE_ECUPL = "ecupl"

    /** 华东政法大学 ECUPL Script：CourseTable 分钟矩阵与十进制周位图。 */
    const val TYPE_ECUPL_SCRIPT = "ecupl_script"

    /** 华东政法大学 ECUPL 双形态调度器，仅对完全相同的 JwCourse 去重。 */
    const val TYPE_ECUPL_SUPER = "ecupl_super"

    /**
     * 合肥工业大学教务 (金智 EAMS5, eams5-student 系列, jxglstu.hfut.edu.cn)。
     * WebView 内 fetch 三段 (CAS→course-table→lessons→POST schedule-table/datum) 拿课表 JSON。
     * 上游协议形态: Chiu-xaH/HFUT-Schedule (MIT) 全链路参考。
     */
    const val TYPE_EAMS5 = "eams5"

    /**
     * 东南大学教务 (金智 jwapp, ehall.seu.edu.cn/jwapp 网关)。
     * JSON 字段集 {KCM,SKJS,JASMC,SKXQ,KSJC,JSJC,ZCMC,KCH,JXBQH} — 与 WakeupSchedule_BUPT
     * 强智系字段形态高度同构, 但走 JSON 而非 HTML; v1 用户粘 JSON 数组, v2 WebView fetch 自动抓取。
     * v2 复用 WISEDU_FETCH_JS：GET wdkb 入口初始化会话 → POST dqxnxq.do →
     * 页面当前学期/服务端标记选择 → POST xskcb.do；SKZC 位图优先于 ZCMC。
     * 上游协议形态: sakimidare/SEUTimetable (Apache-2.0) TableParserUtils.kt parseWeekRange
     * 算法参考 (代码自写, 只复用逻辑)。
     */
    const val TYPE_SEU = "seu"

    /**
     * 浙江大学教务 (正方新版 zf_new, zdbk.zju.edu.cn, CAS = zjuam.zju.edu.cn RSA 加密登录)。
     * 字段集 {xkkh, xqj, dsz, djj, skcd, kcb, xxq} — kcb 字符串含 \\n 分隔的课名/周次串/老师/教室,
     * dsz="0"单/"1"双/"2"全周, djj=起始节, skcd=节次长度。
     * 上游协议形态: Xecades/zju-ical-py (LGPL-2.1) zjuam/ugrs.py + course/ugrs_course.py;
     * 字段映射参考, kcb 解析逻辑代码自写。
     */
    const val TYPE_ZJU = "zju"

    /**
     * 中国科学技术大学教务 (自研新版, jw.ustc.edu.cn, CAS = passport.ustc.edu.cn 图形验证码)。
     * JSON 路径: x.studentTableVm.activities[] — 字段 {courseName, room, teachers[], weeksStr,
     * weekday, startDate, endDate}。weeksStr "1-16"/"1-16单"/"1-16双" 一次性给完整范围 (EAMS5 优势项)。
     * 上游协议形态: 1970633640/USTC-timetable-to-ics (无 license) json_version.py — 算法参考。
     * CAS 验证码 → WebView session 必走。
     */
    const val TYPE_USTC = "ustc"

    /**
     * 四川大学教务 (scu.edu.cn 自建门户, 强智框架但走 mobile JSON 接口)。
     * JSON 路径: x.dateList[0].selectCourseList[].timeAndPlaceList[] — 字段 {courseName,
     * attendClassTeacher, weekDescription, classSessions, continuingSession, classDay,
     * teachingBuildingName, classroomName}。weekDescription 纯文本"周次段"; 单/双信息
     * upstream 协议丢失 (replaceAll 剥非数字/横/逗) → 本 parser 强制 type=0 (上游限制)。
     * classDay 0-6 → day 1-7; raw 7 → 1 (周日推回周一, 上游罕见边界, KDoc 留口)。
     * 上游协议形态: Z-P-J/ScuTimetable (无 license) TimetableHelper.java — 算法自写。
     */
    const val TYPE_SCU = "scu"

    /**
     * 东北大学教务 (jwxt.neu.edu.cn 强智新版 mobile JSON)。
     * JSON 路径: x.datas.arrangedList[] — 字段 {courseName, dayOfWeek, beginSection, endSection,
     * weeksAndTeachers, titleDetail[]}。titleDetail[0]=汇总; titleDetail[1..]= "周数串 教室"。
     * teacher 从 weeksAndTeachers "/"  段剥 [主讲] 标记。
     * 单/双周 upstream 协议层丢失 (replace /[()]/g), 本 parser 强制 type=0; 端点修正 (单/双) 无意义。
     * 上游协议形态: CreamPig233/neu_wisedu2wakeup (无 license) extract_schedule.js — 算法自写。
     */
    const val TYPE_NEU = "neu"

    /**
     * 超星学习通「综合教务管理系统」(Powered by ChaoXing)。
     * 自建 REST: GET /pkgl/xskb/queryKbGrdb (个人课表, 无参按会话) +
     * GET /admin/api/getZclistByXnxq (节次时间/学期)。
     * 字段: kcmc/xjc/xingqi/rqxl/zcstr/tmc/croommc, 单节粒度行。
     * 首校: 吉林工商学院 (jwxt.jlbtc.edu.cn, 2026-09-05 采集包实锤)。
     */
    const val TYPE_CHAOXING = "chaoxing"

    /**
     * 博雅研究生平台 (超星 chaoxingbook 旗下"博雅研究生", 前端挂 /pp/ 路径)。
     * 自建 REST: GET /api/microForm/term (学期含 termBeginTime/weekEnd) +
     * GET /api/schedule/class/setting/current (lessonConfig 节次时间) +
     * GET /api/schedule/table/byStudent?whichWeek=N&yearTerm=… (排课行, 每行自带
     * whichWeek/week/lessonNumber; 实测不带 whichWeek 返回不完整子集, 须逐周抓)。
     * 认证: cookie \`token\` / 同名请求头, 响应信封 {code:200,data}。
     * 多校 SaaS (代码内含 YANSHANDAXUE/DALIANJIAOTONG fid 常量)。
     * 首校: 燕山大学研究生 (yjsxt.ysu.edu.cn/pp, fid=41571,
     * 2026-09-06 采集包 + 接口实采 390 行实锤)。
     */
    const val TYPE_BOYA_PP = "boya_pp"

    /**
     * 武汉理工大学教务 (jwxt.whut.edu.cn, 金智 jwapp 变体)。
     * 课表走 kcbcxby 微应用 cxxskcb.do (响应 datas.cxxskcb.rows[], 字段与 HEU
     * xskcb 同名同义); 解析内核复用 JwWiseduParser。WHUT 特有: 节次 DM ≠
     * 物理节次 (6/7/13 缺位), JwWhutParser.SECTION_DM_TO_NODE 映射兜底。
     * 上游协议形态: shiguang_warehouse (MIT) whut_01.js + iwut (AGPL, 仅引形态)。
     */
    const val TYPE_WHUT = "whut"

    /**
     * 拾光适配脚本通用通路 (sg_asset) — 上游协议形态: shiguang_warehouse (MIT, 星河欲转)。
     * 不逐协议重写 parser, 而是原样 vendor 拾光 287 个适配 JS 进 assets/third_party/shiguang/,
     * WebView 内按校 manifest (third_party/shiguang/manifest.json) 选脚本执行;
     * 前置 shim 把 window.shiguangBridgePromise / AndroidBridge 桥合同
     * (vendor 仓 scripts/types/shiguang-bridge.d.ts) 映射到 __sleepyBridge.onWiseduResult。
     * 解码唯一落点 = JwSgAssetParser (消费 saveImportedCourses 课程 JSON)。
     * 该类型校一律 unverified: 脚本级移植, 无本校实测登录导入。
     */
    const val TYPE_SG_ASSET = "sg_asset"

    /**
     * Ellucian Banner「Self-Service」学生课表 (banner) — 2026-12-26 海外适配调研新增。
     *
     * 语义: 美/加/部分其它国家高校广泛使用的商用教务系统 (Ellucian Banner)。登录后
     * 「Student Detail Schedule」页 (`bwskfshd.P_CrseSchdDetl` 等) 的 HTML 结构由厂商
     * 代码统一生成, 跨校一致——证据链见 [JwBannerParser] 类注释 (三份 MIT/BSD-2-Clause
     * 开源实现交叉印证, 详情见 docs/overseas-adapt-survey-part1.md)。
     * 登录方式是标准学号(SID)+PIN 表单登录, 与其它学校一样走 WebView 用户本人登录。
     *
     * 该类型一律 unverified: 字段布局移植自被引用开源项目的代码, 未经 Sleepy 自己
     * 实测任何真实 Banner 账号/页面验证。合并前建议至少用一所真实学校验证一次。
     */
    const val TYPE_BANNER = "banner"

    /**
     * 教务主页登记型 (jw_home) — 2026-10-28 WakeUP 6.6.2 目录全量吸收战役新增。
     *
     * 语义: 该 URL 是校方生产教务入口 (官方目录/学生仓库交叉验证背书), 但我方没有
     * 可直接声明的服务端协议指纹 (典型: 超星 ziyan 逐校服务端鉴权脚本通路、登录后
     * 才知道真实引擎的学校主页)。行以 unverified 入目录, canImport 门经
     * JwParserRegistry.supports("jw_home")=true 放行 → 用户点进去正常走 WebView 登录;
     * parseHtml 对该型按空白协议处理, 登录后按实际页面自动检测已收录协议解析。
     * JwHomeParser 本身恒空 (confidence=0), 被直接构造也不产课、不崩; 它不进
     * TYPE_PRIORITY, 因此永远不进 run-all 候选, 零假阳性。
     */
    const val TYPE_JW_HOME = "jw_home"

    /**
     * 经典金智/树维 EAMS (courseTableForStd!courseTable.action 系列, HTML+内嵌 JS)。
     * 课表数据在页面内嵌脚本块: new TaskActivity(教师,课名,...,周次位图) + index=D*unitCount+P;
     * HTML 表格 #manualArrangeCourseTable 是空壳 (JS 端 fillTable 渲染), 禁走 DOM。
     * 周次位图下标 0 占位, 下标 i=1 即第 i 周; unitCount 每校不一 (12/13/11), 禁写死。
     * 适配 (2026-09 211 批量收录): 电子科大 / 上财 / 湖南师大 / 南航 (南航入口是
     * courseTableStudent!* 但脚本块同构)。
     * 上游协议形态: shiguang_warehouse (MIT) hunnu/uestc/hpu.js + WakeupSchedule_Kotlin
     * (Apache-2.0); 代码自写。
     */
    const val TYPE_CLASSIC_EAMS = "classic_eams"
    const val TYPE_KUST = "kust"
    const val TYPE_NUIT = "nuit"

    /**
     * T8 新增：所有协议族常量的有序列表（用于 Registry 兜底遍历顺序）。
     * 顺序按 TYPE_PRIORITY 优先级：wisedu > pku > bnuz > cf > hnust > hniu >
     *                            zf > zf_1 > urp > urp_new > zf_new >
     *                            qz > qz_crazy > qz_br > qz_with_node > qz_old
     */
    val ALL_TYPES: List<String> = listOf(
        TYPE_WISEDU, TYPE_CQU, TYPE_CHAOXING, TYPE_BOYA_PP, TYPE_EAMS5, TYPE_CLASSIC_EAMS, TYPE_KUST, TYPE_NUIT, TYPE_PKU, TYPE_BNUZ,
        TYPE_CF, TYPE_CF_NEW, TYPE_HNUST, TYPE_HNIU,
        TYPE_SEU, TYPE_ZJU, TYPE_USTC, TYPE_SCU, TYPE_NEU, TYPE_WHUT,
        TYPE_BJTU, TYPE_YETHAN,
        TYPE_ZF, TYPE_ZF_1, TYPE_URP, TYPE_URP_NEW, TYPE_ZF_NEW,
        TYPE_QZ, TYPE_QZ_CRAZY, TYPE_QZ_BR, TYPE_QZ_WITH_NODE, TYPE_QZ_IEAS, TYPE_QZ_APP, TYPE_UCAS, TYPE_QZ_OLD,
        TYPE_SG_ASSET,
    )

    /** WakeUp-derived types routed by the compatibility layer; kept separate from legacy UI ordering. */
    val WAKEUP_COMPAT_TYPES: List<String> = listOf(
        TYPE_SHUWEI_M, TYPE_XATU_SHUWEI, TYPE_SIAS_SHUWEI, TYPE_SNUT_SHUWEI, TYPE_UESTC_SHUWEI, TYPE_HUNNU_SHUWEI, TYPE_XSYU_SHUWEI, TYPE_NWPU, TYPE_JMU, TYPE_SHUWEI_NEW, TYPE_AHNU, TYPE_HFU,
        TYPE_HUAT, TYPE_SEU_2017, TYPE_SHU2024, TYPE_TJU, TYPE_HQU, TYPE_CHANGZHOU, TYPE_SICNU, TYPE_NUIST, TYPE_SIT, TYPE_SYSU, TYPE_SUES,
        TYPE_JZ_1, TYPE_JZ_X, TYPE_WIST, TYPE_XMU, TYPE_SWJTU_POST, TYPE_KG_ZX,
        TYPE_HBUT, TYPE_HNJM, TYPE_LZ, TYPE_NAU, TYPE_NJU, TYPE_CQUPT,
        TYPE_XHTD, TYPE_XYTC, TYPE_CIDP, TYPE_SDPEI, TYPE_SHU, TYPE_JMPT, TYPE_LNGD, TYPE_VATUU, TYPE_YZZY,
        TYPE_HIT, TYPE_BUAA,
        TYPE_GXIC, TYPE_GXNU, TYPE_JXNU, TYPE_NNUTC,
        TYPE_SHSMU, TYPE_YGU,
        TYPE_XJTU_POST, TYPE_UESTC_POST, TYPE_BFA_POST, TYPE_GDBYXY, TYPE_CUPL_POST, TYPE_YSU_POST, TYPE_WHU_POST, TYPE_HRBEU_POST, TYPE_SHTU_POST, TYPE_USTC_POST, TYPE_XAUAT_POST, TYPE_ZJU_POST, TYPE_CSV, TYPE_SHUWEI_OLD,
        TYPE_JNU, TYPE_SWUST,
        TYPE_QZ_2017, TYPE_QZ_2024, TYPE_QZ_FSPT, TYPE_QZ_USTB, TYPE_ZF_CLS,
        TYPE_JMUCY, TYPE_NUAAJC, TYPE_QMU, TYPE_JAVTC, TYPE_HITSZ,
        TYPE_SUSTECH, TYPE_UIC, TYPE_CITYU, TYPE_STU, TYPE_NFU,
        TYPE_FSTVC, TYPE_GDBH, TYPE_GLIET, TYPE_CNU, TYPE_XBELLSOFT,
        TYPE_CDUT, TYPE_GZHUYJS, TYPE_DHU, TYPE_ECJTU, TYPE_ZPTC, TYPE_CTGU, TYPE_NYIST, TYPE_JXAU,
        TYPE_CCIBE, TYPE_CPPU, TYPE_SHCC,
        TYPE_AHMU, TYPE_GDEI, TYPE_JLU_POST,
        TYPE_HBMZU, TYPE_NUA, TYPE_STUM,
        TYPE_HUST, TYPE_AIC,
        TYPE_BFA, TYPE_FDU, TYPE_ZTVTIT,
        TYPE_RUC, TYPE_SDU, TYPE_SEIG,
        TYPE_SIMC, TYPE_CHAOXING_SHARE, TYPE_SHTU_POST_2024, TYPE_KINGOSOFT,
        TYPE_JLICT_QZ_OLD, TYPE_CCUT_QZ_OLD, TYPE_CCSU_QZ_OLD, TYPE_URP_NEW_AJAX,
        TYPE_QZ_SINGLE_NODE, TYPE_QZ_NJUST, TYPE_QZ_WIT, TYPE_QZ_ECUST, TYPE_QZ_AHUT, TYPE_QZ_BJFU,
        TYPE_KINGO_NEW, TYPE_KINGO_ZX, TYPE_JZ, TYPE_SOUTH_SOFT, TYPE_CHAOXING_LEGACY,
        TYPE_SHUWEI, TYPE_UMOOC, TYPE_YL, TYPE_SUDA_POST, TYPE_CUMTB, TYPE_XJU_POST, TYPE_THU, TYPE_NWPU_POST, TYPE_NEW_URP_SUPER,
        TYPE_ECUPL, TYPE_ECUPL_SCRIPT, TYPE_ECUPL_SUPER, TYPE_SCAU,
    )

    fun displayName(type: String?): String = when (type) {
        TYPE_SHUWEI_M -> "树维教务（shuwei_m）"
        TYPE_XATU_SHUWEI -> "树维教务（xatu_shuwei）"
        TYPE_SIAS_SHUWEI -> "树维教务（sias_shuwei）"
        TYPE_SNUT_SHUWEI -> "树维教务（snut_shuwei）"
        TYPE_UESTC_SHUWEI -> "树维教务（uestc_shuwei）"
        TYPE_HUNNU_SHUWEI -> "树维教务（hunnu_shuwei）"
        TYPE_XSYU_SHUWEI -> "树维教务（xsyu_shuwei）"
        TYPE_NWPU -> "西北工业大学教务"
        TYPE_JMU -> "集美大学教务"
        TYPE_SHUWEI_NEW -> "树维新版教务"
        TYPE_AHNU -> "安徽师范大学教务"
        TYPE_HFU -> "HFU教务"

        TYPE_HUAT -> "湖北汽车工业学院教务"
        TYPE_SEU_2017 -> "东南大学2017教务"
        TYPE_SHU2024 -> "上海大学2024教务"
        TYPE_TJU -> "同济大学教务"
        TYPE_HQU -> "华侨大学教务"
        TYPE_CHANGZHOU -> "常州模板教务"
        TYPE_SICNU -> "四川师范大学教务"
        TYPE_NUIST -> "NUIST模板教务"
        TYPE_SIT -> "上海应用技术大学教务"
        TYPE_SYSU -> "中山大学教务"
        TYPE_SUES -> "上海工程技术大学教务"
        TYPE_JZ_1 -> "金智课程表"
        TYPE_JZ_X -> "金智扩展课程表"
        TYPE_WIST -> "武汉船舶课程表"
        TYPE_XMU -> "厦门大学教务"
        TYPE_SWJTU_POST -> "西南交通大学研究生教务"
        TYPE_KG_ZX -> "青果正选课程表"
        TYPE_HBUT -> "湖北工业大学教务"
        TYPE_HNJM -> "河南经贸职业学院教务"
        TYPE_LZ -> "LZ模板教务"
        TYPE_NAU -> "南京审计大学教务"
        TYPE_NJU -> "南京大学教务"
        TYPE_CQUPT -> "重庆邮电大学教务"
        TYPE_XHTD -> "西华通达教务"
        TYPE_XYTC -> "襄阳模板教务"
        TYPE_CIDP -> "防灾科技学院教务"
        TYPE_SDPEI -> "山东体育学院教务"
        TYPE_SHU -> "上海大学旧版教务"
        TYPE_JMPT -> "江门职业技术学院教务"
        TYPE_LNGD -> "轨道装备教务"
        TYPE_VATUU -> "Vatuu教务"
        TYPE_YZZY -> "永州职业技术学院教务"

        TYPE_HIT -> "哈尔滨工业大学教务"
        TYPE_BUAA -> "北京航空航天大学教务"
        TYPE_GXIC -> "广西工业职业技术学院教务"
        TYPE_GXNU -> "广西师范大学教务"
        TYPE_JXNU -> "江西师范大学教务"
        TYPE_NNUTC -> "南京师范大学泰州学院教务"

        TYPE_SHSMU -> "上海交通大学医学院教务"
        TYPE_YGU -> "阳光学院教务"
        TYPE_XJTU_POST -> "西安交通大学研究生教务"
        TYPE_UESTC_POST -> "电子科技大学研究生教务"
        TYPE_BFA_POST -> "北京电影学院研究生教务"
        TYPE_GDBYXY -> "广东白云学院教务"
        TYPE_CUPL_POST -> "中国政法大学研究生教务"
        TYPE_YSU_POST -> "燕山大学研究生教务"
        TYPE_WHU_POST -> "武汉大学研究生教务"
        TYPE_HRBEU_POST -> "哈尔滨工程大学研究生教务"
        TYPE_SHTU_POST -> "上海科技大学旧版研究生教务"
        TYPE_USTC_POST -> "中国科学技术大学研究生教务"
        TYPE_XAUAT_POST -> "西安建筑科技大学研究生教务"
        TYPE_ZJU_POST -> "浙江大学研究生教务"
        TYPE_CSV -> "CSV 课程表"
        TYPE_SHUWEI_OLD -> "树维旧版教务"
        TYPE_JNU -> "JNU 旧版教务"
        TYPE_SWUST -> "西南科技大学教务"
        TYPE_QZ_2017 -> "强智 2017 课表"
        TYPE_QZ_2024 -> "强智 2024 课表"
        TYPE_QZ_FSPT -> "佛山职业技术学院强智教务"
        TYPE_QZ_USTB -> "北京科技大学强智教务"
        TYPE_ZF_CLS -> "正方班级课表"
        TYPE_JMUCY -> "集美大学诚毅学院教务"
        TYPE_NUAAJC -> "南航金城学院教务"
        TYPE_QMU -> "齐齐哈尔医学院教务"
        TYPE_JAVTC -> "江西航空职业技术学院教务"
        TYPE_HITSZ -> "哈工大深圳教务"
        TYPE_SUSTECH -> "南方科技大学教务"
        TYPE_UIC -> "UIC 旧版教务"
        TYPE_CITYU -> "CityU 课表"
        TYPE_STU -> "汕头大学旧版教务"
        TYPE_NFU -> "南方学院教务"
        TYPE_BFA -> "北京电影学院教务"
        TYPE_HUST -> "华中科技大学教务"
        TYPE_AIC -> "AIC 智能校园教务"
        TYPE_HBMZU -> "湖北民族大学教务"
        TYPE_NUA -> "南京艺术学院教务"
        TYPE_STUM -> "STUM 移动教务"
        TYPE_AHMU -> "AHMU 教务"
        TYPE_GDEI -> "广东第二师范学院教务"
        TYPE_JLU_POST -> "吉林大学研究生教务"
        TYPE_CCIBE -> "CCIBE 教务"
        TYPE_CPPU -> "CPPU 教务"
        TYPE_SHCC -> "SHCC 教务"
        TYPE_FSTVC -> "FSTVC 教务"
        TYPE_GDBH -> "桂电北海教务"
        TYPE_GLIET -> "桂电教务"
        TYPE_CNU -> "CNU 教务"
        TYPE_XBELLSOFT -> "Xbellsoft 教务"
        TYPE_CDUT -> "成都理工旧版教务"
        TYPE_GZHUYJS -> "广州大学研究生教务"
        TYPE_DHU -> "东华大学旧版教务"
        TYPE_ECJTU -> "华东交通旧版教务"
        TYPE_ZPTC -> "浙江邮电教务"
        TYPE_CTGU -> "CTGU 旧版教务"
        TYPE_NYIST -> "南阳理工学院旧版教务"
        TYPE_JXAU -> "江西农业大学旧版教务"
        TYPE_FDU -> "复旦大学教务"
        TYPE_ZTVTIT -> "浙江交通职业技术学院教务"
        TYPE_RUC -> "中国人民大学教务"
        TYPE_SDU -> "山东大学教务"
        TYPE_SEIG -> "广州软件学院教务"
        TYPE_SHTU_POST_2024 -> "上海科技大学研究生教务"
        TYPE_KINGOSOFT -> "Kingosoft 周课表"
        TYPE_JLICT_QZ_OLD, TYPE_CCUT_QZ_OLD, TYPE_CCSU_QZ_OLD -> "旧版强智教务"
        TYPE_URP_NEW_AJAX -> "新版 URP 教务"
        TYPE_SIMC -> "上海工程技术大学高职教务"
        TYPE_CHAOXING_SHARE -> "超星分享课表"
        TYPE_QZ_SINGLE_NODE, TYPE_QZ_NJUST, TYPE_QZ_WIT, TYPE_QZ_ECUST, TYPE_QZ_AHUT, TYPE_QZ_BJFU -> "强智教务"
        TYPE_QZ, TYPE_QZ_OLD, TYPE_QZ_CRAZY, TYPE_QZ_BR, TYPE_QZ_WITH_NODE -> "强智教务"
        TYPE_QZ_APP -> "强智移动教务"
        TYPE_QZ_IEAS -> "强智教务（iEAS 网络版）"
        TYPE_UCAS -> "国科大选课系统"
        TYPE_BJTU -> "北京交通大学"
        TYPE_YETHAN -> "西南交通大学 (逐专平台)"
        TYPE_ZF, TYPE_ZF_1, TYPE_ZF_NEW -> "正方教务"
        TYPE_URP, TYPE_URP_NEW -> "URP 教务"
        TYPE_CF -> "青果教务"
        TYPE_CF_NEW -> "青果教务（新版）"
        TYPE_PKU -> "北京大学"
        TYPE_BNUZ -> "北师珠"
        TYPE_KINGO_NEW -> "新青果/金智教务"
        TYPE_KINGO_ZX -> "青果教务 (ZX 子变体)"
        TYPE_JZ -> "金智教务（WakeUp 兼容）"
        TYPE_SOUTH_SOFT -> "南软研究生教务"
        TYPE_CHAOXING_LEGACY -> "超星教务（旧版）"
        TYPE_SHUWEI -> "数维教务"
        TYPE_UMOOC -> "UMOOC 教务"
        TYPE_YL -> "奕联教务"
        TYPE_SUDA_POST -> "苏大教务"
        TYPE_CUMTB -> "矿大 EAMS5"
        TYPE_XJU_POST -> "西交/新疆大学教务"
        TYPE_ECUPL -> "华东政法大学 (ECUPL)"
        TYPE_ECUPL_SCRIPT -> "华东政法大学 (ECUPL Script)"
        TYPE_ECUPL_SUPER -> "华东政法大学 (ECUPL 调度器)"
        TYPE_THU -> "清华大学 (THU 教务)"
        TYPE_NWPU_POST -> "西北工业大学研究生教务"
        TYPE_SCAU -> "华南农业大学 (SCAU)"
        TYPE_NEW_URP_SUPER -> "新 URP 教务 (数组变体)"
        TYPE_WISEDU -> "金智教务（直连）"
        TYPE_CQU -> "重庆大学门户"
        TYPE_CHAOXING -> "超星综合教务"
        TYPE_BOYA_PP -> "博雅研究生平台"
        TYPE_HNUST -> "湖南科大教务"
        TYPE_HNIU -> "湖南信息职业技术学院"
        TYPE_EAMS5 -> "合工大教务 (EAMS5)"
        TYPE_CLASSIC_EAMS -> "金智教务（经典 EAMS）"
        TYPE_KUST -> "昆明理工大学门户"
        TYPE_NUIT -> "广东东软学院教务"
        TYPE_SEU -> "东南大学"
        TYPE_ZJU -> "浙江大学"
        TYPE_USTC -> "中国科学技术大学"
        TYPE_SCU -> "四川大学"
        TYPE_NEU -> "东北大学"
        TYPE_WHUT -> "武汉理工大学"
        TYPE_BANNER -> "Ellucian Banner 自助服务（美/加高校）"
        TYPE_SG_ASSET -> "拾光适配脚本"
        TYPE_JW_HOME -> "教务主页"
        TYPE_LOGIN -> "特殊登录（v1 暂不支持）"
        TYPE_HELP -> "如何选择教务类型"
        TYPE_MAINTAIN -> "维护中"
        else -> type ?: ""
    }

    /**
     * 协议大类，用于 WebViewLogin UI 上的提示文案分类
     */
    fun category(type: String?): String = when (type) {
        TYPE_QZ_2017, TYPE_QZ_2024, TYPE_QZ_FSPT, TYPE_QZ_USTB -> "qz"
        TYPE_ZF_CLS -> "zf"
        TYPE_SIMC -> "other"
        TYPE_QZ_SINGLE_NODE, TYPE_QZ_NJUST, TYPE_QZ_WIT, TYPE_QZ_ECUST, TYPE_QZ_AHUT, TYPE_QZ_BJFU -> "qz"
        TYPE_QZ, TYPE_QZ_OLD, TYPE_QZ_CRAZY, TYPE_QZ_BR, TYPE_QZ_WITH_NODE, TYPE_QZ_APP -> "qz"
        TYPE_QZ_IEAS -> "qz"
        TYPE_UCAS -> "other"
        TYPE_ZF, TYPE_ZF_1, TYPE_ZF_NEW -> "zf"
        TYPE_URP, TYPE_URP_NEW -> "urp"
        TYPE_KINGO_NEW, TYPE_KINGO_ZX, TYPE_JZ, TYPE_SOUTH_SOFT, TYPE_CHAOXING_LEGACY,
        TYPE_SHUWEI, TYPE_UMOOC, TYPE_YL, TYPE_SUDA_POST, TYPE_CUMTB, TYPE_XJU_POST, TYPE_THU, TYPE_NWPU_POST, TYPE_NEW_URP_SUPER,
        TYPE_ECUPL, TYPE_ECUPL_SCRIPT, TYPE_ECUPL_SUPER, TYPE_SCAU -> "other"
        TYPE_WISEDU -> "wisedu"
        TYPE_CQU -> "cqu"
        TYPE_CHAOXING -> "chaoxing"
        TYPE_BOYA_PP -> "other"
        TYPE_EAMS5 -> "eams5"
        TYPE_CLASSIC_EAMS, TYPE_KUST, TYPE_NUIT -> "other"
        TYPE_SEU, TYPE_ZJU, TYPE_USTC, TYPE_SCU, TYPE_NEU, TYPE_WHUT -> "other"
        TYPE_BANNER -> "other"
        TYPE_SG_ASSET -> "other"
        TYPE_BJTU -> "other"
        TYPE_YETHAN -> "other"
        TYPE_HNUST, TYPE_HNIU -> "hnust"
        TYPE_CF, TYPE_CF_NEW -> "cf"
        TYPE_PKU, TYPE_BNUZ -> "other"
        else -> "other"
    }
}
