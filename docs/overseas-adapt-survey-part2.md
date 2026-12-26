# 海外（美/加/英/欧）高校教务适配调研 — 第二阶段：Stud.IP 落地

> 续接 [docs/overseas-adapt-survey-part1.md](overseas-adapt-survey-part1.md)：第一
> 阶段落地了 Ellucian Banner（已知限制详见该文件第 3.3 节），并把 Stud.IP（德语区
> 高校，GPL-3.0 第三方实现 `RedstoneMedia/stud-ip-scraper` 已核实但未动手实现）列为
> 下一步候选。本轮按用户要求（「继续实现 Stud.IP，Banner 就声明未验证就行了」）
> 推进 Stud.IP，Banner 维持第一阶段状态不变，本轮未再碰 Banner 代码。

## 1. 比第一阶段多验证出来的关键事实

第一阶段只核实到「`RedstoneMedia/stud-ip-scraper`（GPL-3.0）是真实登录后抓取」，
但那份 Rust 库只覆盖了课程列表/公告/详情三个模块，**不含课表**（逐个 module 读过：
`course_modules/{overview,members,file,questionnaire}.rs` 没有一个是「我的课表」）。
本轮继续深挖，确认 Stud.IP **核心自带**（非第三方插件）一个 REST 接口能直接拿到
结构化课表 JSON，不需要再碰 HTML：

- 路由实现：`app/routes/Schedule.php`（`GET /user/:user_id/schedule[/:semester_id]`）。
- 鉴权实现：`lib/classes/restapi/consumer/Studip.php`——**走 Stud.IP 自己的登录会话**
  （`$GLOBALS['auth']->is_authenticated()`），类注释写明 `@since Stud.IP 3.0`。也就是说
  只要 WebView 完成一次真实登录（无论是本校 Shibboleth/SAML SSO 还是 Stud.IP 本地账号），
  拿到 `Seminar_Session` Cookie 就能直接调这个接口，**不需要** OAuth consumer key，也不需要
  HTTP Basic（多数联邦 SSO 学校本地密码登录是关闭的，Basic 会直接 401）。
- 以上两点都是从 Stud.IP 自家 trunk 镜像仓库 **`tleilax/studip-trunk`**（GPL-2.0-or-later，
  非 fork，作者本人是 Stud.IP 核心开发者/`studip-plugin-generator` 的作者）逐段读源码核实
  的，不是转述某个第三方客户端的猜测。
- 第一阶段提到的 `studip/studip-rest.ip`（当时判定 GPL-2.0、已归档、2017 年末次提交）
  经本轮核实：那份社区插件的 PHP 源码里**根本没有 schedule 路由**——本轮用到的 REST
  schedule 接口是 Stud.IP **核心** 自带的，和这份已废弃的社区插件是两套不同的实现，
  不要混为一谈。
- 官方社区翻译文档镜像 `nod3zer0/studip-docs-translated`（`restapi/index.md`，最后
  提交 2023-12-31，没有声明许可证，本轮只读取理解接口语义、未转抄原文/复制代码）
  印证了该接口「reads the user's weekly timetable」的定位，并提到响应是按
  attributes 1-7 分桶（但与当前 trunk 源码交叉比对后发现编号基准可能不一致，见
  下方「已知限制」第 4 条）。
- 三份第三方 Stud.IP 客户端进一步交叉印证这个核心 REST API 真实存在且被实际使用：
  - `tareksander/Stud.IP-App`（GPL-3.0，2022 年后仍有提交）：`api/routes/User.java`
    里的 `userSchedule()` 直接对应 `/api.php/user/{uid}/schedule[/{sem}]`，
    `api/rest/StudipScheduleEntry.java` 的字段（`start/end/content/title/color/type`）
    与 `Schedule.php::entryToJson()` 完全一致。
  - `elan-ev/StudIPAndroidApp`（GPL-3.0，已归档 2018）：有完整的 `planner`/
    `courses.presentation.*Schedule*` 模块包，印证了「课表」是 Stud.IP 生态里的
    标准官方功能，不是边缘特性。
  - `RedstoneMedia/stud-ip-scraper`（第一阶段已引用）：登录流程（
    `Shibboleth.sso/Login` → IdP 登录 → `Shibboleth.sso/SAML2/POST`）与本轮假设的
    WebView SSO 登录完全一致。

GPL-3.0 与 GPL-2.0-or-later 均可并入 Sleepy 自身的 GPL-3.0；本轮新增的 Kotlin 代码
是独立实现，没有从以上任何被引用项目转抄源码。

## 2. 本轮代码改动

- 新增 [`app/src/main/java/com/lingion/sleepy/data/jw/JwStudIpParser.kt`](../app/src/main/java/com/lingion/sleepy/data/jw/JwStudIpParser.kt)：
  - 消费 `/api.php/user/:user_id/schedule` 返回的 JSON（按星期分桶、每个条目
    `start/end`（HHMM 整数）/`content`（"编号 课名 (教师, ...)"）/`title`
    （"课型(教室)"）/`type`（`sem`=已选课 / `virtual`=仅收藏，后者整条跳过）），
    字段语义逐条对照 `app/models/calendar/schedule.php` 的 `getSeminarEntry()` /
    `entryToJson()` 验证过，不是凭空猜测的格式。
  - 支持两种输入形态：带 `sleepyStudIp` 包装标记的 JSON（未来接入
    `JwWebViewLoginScreen` 后的产出格式，契约见类内 `CAPTURE_SCRIPT_CONTRACT`
    注释）、或裸的 schedule JSON（方便测试/未来其它调用路径）。
  - 星期键做了 0~6 / 1~7 两种编号的兼容（哪一种是真实值尚未验证，见下方已知
    限制第 4 条）。
  - 提供可选的 `semesterBegin`/`semesterEnd`（Unix 秒）字段来换算真实周数；
    不提供时回退到 `FALLBACK_TOTAL_WEEKS`（16 周）占位值。
- `JwProtocol.kt` 新增 `TYPE_STUDIP = "studip"`（含完整证据链 KDoc），并补充了
  `displayName`/`category` 两个 `when` 分支（Banner 当时没补，本轮一并给 studip
  补上，纯增量分支，不改变其它协议类型的既有行为）。
- `JwParserRegistry.kt` 的 `TYPE_PRIORITY`/`FACTORIES` 各加一行注册
  （优先级 230，紧跟 Banner 的 220 之后）；`confidence()` 只认结构化 JSON
  特征（`sleepyStudIp` 标记，或 0~7 数字键 + 每条目含 start/end/content/title），
  对非 Stud.IP 来源的 JSON/HTML 几乎零假阳性，纳入 run-all 候选是安全的。
- 新增单元测试 [`JwStudIpParserTest.kt`](../app/src/test/java/com/lingion/sleepy/data/jw/JwStudIpParserTest.kt)：
  覆盖 0 基/1 基两种星期键域、`virtual` 条目过滤、`content`/`title` 字符串拆分
  （含课程编号前缀缺失、教师括号缺失、教室多组括号拼接）、学期起止日期提供时的
  真实周数换算、未提供时的占位周数回退、非法时间/非法 JSON 的优雅跳过、
  `confidence()` 三档分界。**已在本机用
  `./gradlew :app:testDebugUnitTest --tests "com.lingion.sleepy.data.jw.JwStudIpParserTest"`
  实际跑过：`tests="7" failures="0" errors="0"`**；另外跑了
  `--tests "com.lingion.sleepy.data.jw.*"` 确认整个 jw 包（含所有既有学校适配器）
  全绿，本轮改动没有引入回归。

## 3. 已知限制（合并前必读，诚实对待，不装作已完工）

1. **本轮没有把抓取流程接入 `JwWebViewLoginScreen.kt`。** 该文件是影响面很大的
   共享文件（已有几十所学校各自的 `fetch(...).then(...)` 注入脚本共存），本轮
   刻意只把 [source] 的 JSON 契约定死（见 `JwStudIpParser.CAPTURE_SCRIPT_CONTRACT`
   的 KDoc），没有往这个共享文件里加新的探测分支/注入脚本——这是本轮的范围
   边界，不是遗漏。换句话说：**`JwStudIpParser` 本身可以编译、可以单测、可以
   正确解析数据，但目前还没有任何真实路径能把数据喂给它**，这是本轮最大的
   一块未完成工作，和 Banner 当时"代码写完但没有真实页面验证"是不同性质的
   缺口（Banner 的缺口是"验证"，这里的缺口是"没接线"）。接入时的实现思路：
   探测到 Stud.IP 页面特征后，注入 `fetch('/api.php/user',{credentials:'include'})`
   拿自己的 `id`，再 `fetch('/api.php/user/'+id+'/schedule',{credentials:'include'})`
   拿课表，按契约包装回传。
2. **REST 接口本身没有单双周信息。** `entryToJson()` 只保留 6 个字段，服务端
   区分单双周用的 `cycle`/`week_offset` 字段完全不在响应里；本轮核实过的另一个
   路由 `/course/:id`（`courseToJSON()`）同样不暴露。目前没有已知的 Stud.IP
   REST 端点能拿到单双周信息。本解析器因此把所有课节一律当「每周」导入——
   如果用户课表里有隔周课，导入后会被错误地显示成每周都有课。这是数据源
   本身的限制。
3. **没有单条课节自己的起止日期**（不同于 Banner 还有「实际起止日期」可读），
   本解析器只能退到学期整体起止日期（需要额外一次 `/api.php/semester/:id`，
   本轮的抓取契约里是可选字段，还没有在任何真实抓取路径里被真正提供过），
   没提供时回退到 16 周占位值，需要用户导入后自己核对/修正。
4. **星期键编号基准（0~6 还是 1~7，哪个是周一）本轮没有用真实响应验证过。**
   官方翻译文档说"attributes 1-7"，但读到的当前 trunk 源码
   （`CalendarScheduleModel::getDisplayedDays()` 的回退域是 0~6，0=周一）暗示
   另一种可能。本解析器对两种键域都做了兼容，但没有定论——合并前强烈建议
   找一所真实用 Stud.IP 的学校（如汉诺威莱布尼茨大学）登录后直接用浏览器访问
   `/api.php/user/<自己的id>/schedule`，把真实响应回传核对。
5. 没有新增任何 `schools.json` 学校条目——原因与 Banner 一致：没有逐一实测
   连通性/现仍在用 Stud.IP 的具体学校域名之前，写成 `enableFetch: true` 等于
   对用户做了没有依据的承诺。
6. 没有用任何真实 Stud.IP 账号/页面验证过——以上证据来自 Stud.IP 自家源码与
   三份第三方客户端的交叉印证，不是 Sleepy 自己截取的真实响应。

## 4. 下一步（需要你定）

1. **把抓取流程接入 `JwWebViewLoginScreen.kt`**（本轮最大的缺口），需要先读懂
   该文件现有的分发逻辑（按 URL/页面特征选择注入脚本），再按 Stud.IP 特征
   （`Shibboleth.sso` 回跳落地页里的 `STUDIP.` 全局对象或
   `<meta name="generator" content="Stud.IP"...>`）加一个新分支。
2. **真实验证**：找一所真实用 Stud.IP 的学校登录一次，把浏览器直接访问
   `/api.php/user/<自己的id>/schedule` 的真实响应（脱敏后）发回来，核对星期键
   编号基准（已知限制第 4 条）与 `content`/`title` 格式是否与本轮核实的一致。
3. 继续换关键词搜 Workday Student / 英国 SITS·Celcat / 法语区欧洲
   （第一阶段标记为"没搜到"不是"搜过确认没有"）。
4. 到此为止，先把 Stud.IP 这一个做完整（接线 + 真实验证 + 补学校条目 + 发 PR），
   还是继续铺更多系统，由你定。
