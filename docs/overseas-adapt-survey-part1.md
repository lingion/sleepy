# 海外（美/加/英/欧）高校教务适配调研 — 第一阶段

> 续接 [docs/twhkmo-adapt-survey-part6.md](twhkmo-adapt-survey-part6.md)：港澳台方向
> 四个候选（CUHK CUSIS / NCKU / NCHU / NCNU / HKUST）全部卡在「协议不兼容」或
> 「目标页是公开目录不是个人课表」，无一可移植。本轮按用户要求换方向，改查
> 美国、加拿大、英国、欧洲高校。**结论先说：这次不是全部卡死——找到了两条
> 真正可行、证据链扎实的路，已经落地了第一个可编译、测试通过的 adapter，
> 不是只给清单。**

## 1. 搜索方法与范围

用已登录的 `gh` CLI 做 `gh search repos` / `gh search code`（会触发 GitHub 搜索
API rate limit，分批 + `sleep` 退避），覆盖以下系统关键词：

- 美国/加拿大主流商用教务系统：Ellucian **Banner**（self-service schedule /
  `bwskfshd` / `twbkwbis`）、**PeopleSoft Campus Solutions**（非港校）、
  **Workday Student**（`registeredCourseSection` / `myworkday.com`）
- 具体学校非官方 API/爬虫：UCLA / Berkeley / UW / UToronto / Waterloo /
  Queen's SOLUS / McMaster Mosaic 等关键词组合
- 英国：SITS:Vision（Tribal）、Celcat、Cambridge Tabula、UCL Portico
- 欧洲：Stud.IP（德语区高校常用）、TUMonline、USOS（波兰）
- GitHub topic 搜索：`course-scraper` / `timetable` / `university-schedule` /
  `banner-api` / `workday`

## 2. 结论矩阵

| 系统 | 覆盖地区（量级） | 找到真实「登录后个人课表」实现？ | 协议 | 结论 |
|---|---|---|---|---|
| **Ellucian Banner**（Self-Service "Student Detail Schedule"） | 美/加为主，含部分其它国家（如土耳其 ITU 伊斯坦布尔理工也用 Banner），**量级是几百所院校**（Banner 是该细分市场最大的商用 SIS 之一） | ✅ 是，且被 **3 份互不相干的独立实现交叉印证**完全一致的字段布局与登录方式 | `minervaclient/minervaclient`（McGill，**BSD-2-Clause**）/ `Glavin001/Self-Service`（圣玛丽大学，**MIT**）/ `ralacher/banner-notifications`（**MIT**） | **可移植，已落地**（见第 3 节） |
| Workday Student | 美/加，近年增长最快的替代系统 | ❌ 本轮关键词组合（`registeredCourseSection` / `myworkday.com` 等）**零命中**，没找到任何开源的登录后课表抓取实现 | 不适用 | 本轮未找到线索，不是不存在，是没搜到；留作后续 |
| PeopleSoft Campus Solutions（非港校） | 零散 | ❌ 零命中 | 不适用 | 本轮未找到 |
| 英国 SITS:Vision / Celcat / UCL Portico | 英国高校常见 | ❌ 零命中 | 不适用 | 本轮未找到 |
| Cambridge Tabula | 剑桥大学自用 | 搜索中断于 GitHub 搜索 rate limit，未完整核实 | 待查 | 未完成，不是负结果，是未验证 |
| **Stud.IP** | 德国/奥地利语区高校（数十所，如汉诺威莱布尼茨大学） | ✅ 是，走真实 SAML/Shibboleth 单点登录（用户在本校 IdP 页输入账号密码），抓「我的课程」 | `RedstoneMedia/stud-ip-scraper`（**GPL-3.0**，与 Sleepy 本身协议相同） | **可移植，证据扎实，但本轮未动手实现**（留作下一步，见第 5 节） |

**关键背景事实**：Sleepy 本身是 **GPL-3.0** 协议（`LICENSE` 文件核实），这意味着
MIT / BSD-2-Clause（均可并入 GPL-3.0）与 GPL-3.0（同协议）来源的代码都可以合规
移植进来——这与港澳台那轮「全部因 `licenseInfo: null`（无协议默认版权保留）
卡死」是完全不同的局面。

## 3. 已落地：`JwBannerParser`（Ellucian Banner）

### 3.1 为什么 Banner 可信度比港澳台任何一个候选都高

Banner 是单一厂商（Ellucian）统一代码生产的商用系统：不同学校只是域名和
视觉皮肤不同，登录后「Student Detail Schedule」页面的 HTML 结构——包括两个
表格的 `summary` 无障碍属性文案（`"This layout table is used to present the
schedule course detail"` / `"This table lists the scheduled meeting times and
assigned instructors for this class.."`，连第二句里的双句号笔误都是厂商代码
原样——不是某个开发者自己写的）、单元格顺序、登录接口路径
（`twbkwbis.P_ValLogin` 学号+PIN 表单登录）——在麦吉尔大学（Minerva）与
圣玛丽大学两所完全独立开发、互不知晓对方存在的开源客户端中逐字一致。
这不是「一个人的实现我们信了」，是三份独立实现互相印证。

### 3.2 代码改动

- 新增 [`app/src/main/java/com/lingion/sleepy/data/jw/JwBannerParser.kt`](../app/src/main/java/com/lingion/sleepy/data/jw/JwBannerParser.kt)：
  - 按 `table[summary*="schedule course detail"]` / `table[summary*="scheduled
    meeting times"]` 两个锚点定位课程详情表与上课时间表（子串匹配而非精确
    匹配，容忍不同 Banner 版本的文案细微出入）；
  - 8/10 列两种课程详情表格式都支持（10 列版多出候补相关两列）；
  - 只导入 `Registered` 状态，跳过 `Waitlisted` / `Withdrawn` / `Dropped` /
    `Cancelled`；
  - Banner 用星期字母码 `M/T/W/R/F/S/U` 一行表示多天（如 "MWF"），逐字母
    拆成 Sleepy 要求的单日 `JwCourse` 记录；
  - Banner 没有「节次」概念，只有 12 小时制时钟时间（`10:00 am - 10:50
    am`）和「实际起止日期」（`Sep 04, 2023 - Dec 08, 2023`），按
    `JwUndergradClockParser`（shsmu 的既有模式）同样的思路换算：
    `startNode`/`endNode` 固定占位 1/2，真实上课时间全部交给
    `startTime`/`endTime`；周次用本页出现的最早上课日期向前取整到周一
    作为内部「第 1 周」参照换算。
- 在 `JwProtocol.kt` 新增 `TYPE_BANNER = "banner"`（含完整证据链与限制说明
  的 KDoc），在 `JwParserRegistry.kt` 的 `FACTORIES`/`TYPE_PRIORITY` 两张表
  各加一行注册。`confidence()` 只认上述厂商写死的锚点文案，对非 Banner 页面
  几乎零假阳性，纳入自动探测的 run-all 候选是安全的。
- 新增单元测试 [`JwBannerParserTest.kt`](../app/src/test/java/com/lingion/sleepy/data/jw/JwBannerParserTest.kt)：
  夹具 HTML 的表格结构、字段顺序逐字抄自上述三份许可证兼容的开源实现所记录
  的真实页面结构；覆盖多天拆分（MWF/TR）、8 格与 10 格两种课程表格式、
  候补状态整条跳过、`TBA` 时间课节降级为「无时钟时间但保留排期」、周次
  换算（三门课起止日期不同，验证 1-14 / 1-7 / 2-13 三种周次区间都算对）。
  **已在本机用 `./gradlew :app:testDebugUnitTest --tests
  "com.lingion.sleepy.data.jw.JwBannerParserTest"` 实际跑过：
  `tests="2" failures="0" errors="0"`，真实编译+真实断言通过，不是只写了
  没跑。**

### 3.3 已知限制（合并前必读，诚实对待，不装作已完工）

1. **没有用任何真实 Banner 账号/页面验证过。** 以上证据来自被引用项目的
   代码与三校交叉印证，不是 Sleepy 自己截取的真实 HTML。字段顺序、
   `summary` 文案在不同 Banner 版本/学校间理论上可能有细微出入。**强烈建议
   合并前至少找一所真实用 Banner 的学校（如 McGill、圣玛丽大学，或任何
   用户自己学校）登录一次，把 WebView 捕获到的真实 HTML 回传核对**——这是
   本轮唯一缺失的一环，其余（协议授权、字段布局、License）都已经核实清楚。
2. **学期起始日定位未接入现有自动识别机制。** `JwImportLoginStage` 现有的
   `termStartDate` 自动识别只认页面自带的 JSON `startDate` 字段（为中国
   高校的某些系统设计），Banner 页面是纯 HTML，不会命中，会退回
   `computeCurrentSemesterStart()`（按中国学期日历推算），这对北美学期
   是错的。当前 `JwBannerParser` 内部自己用「页面最早上课日期向前取整到
   周一」算出一个内部参照周，这个参照不会自动同步成整张课表的
   `startDate`——如果两者不一致，渲染出的星期会整体偏移。这是一个
   需要再动一次 `JwWebViewLoginScreen.kt`（影响面较大的共享文件）才能
   完整打通的后续工作，本轮刻意没有在没有真实页面验证的情况下动这个
   共享文件，避免对现有几百所学校的既有适配引入未经测试的回归风险。
3. **没有新增任何 `schools.json` 学校条目。** 本轮查到的具体 Banner 学校
   （McGill、圣玛丽大学、Brown、Purdue、Harding、Kettering、Binghamton、
   NEU、ITU 伊斯坦布尔理工等）全部来自 2010～2024 年间的第三方代码/文档，
   域名是否仍然有效、是否仍在用 Banner，本轮没有逐一实测连通性。在没有
   实测可达性之前把它们写成 `enableFetch: true` 的学校条目，等于对用户
   做了没有依据的承诺，所以本轮没有加——加协议类型本身（零风险、对其它
   学校零影响）与加具体学校条目（需要可达性背书）是两件风险完全不同的
   事，特意分开处理。

## 4. 本轮诚实的搜索边界（不装作「全部」）

- Workday Student、英国 SITS/Celcat/UCL Portico、波兰 USOS、慕尼黑
  TUMonline：本轮关键词搜索零命中，不代表不存在开源实现，只代表这轮
  用的关键词组合没搜到——下一轮应该换关键词（比如直接搜学校官方域名
  特征路径，而不是系统商用名 + "scraper"/"api" 这种组合词，参考本轮
  Banner 真正命中靠的是搜 `bwskfshd` 这种具体路径片段，而不是
  "banner schedule scraper" 这种描述性短语）。
- Cambridge Tabula：GitHub 搜索命中 rate limit 中断，没有查完，是「未完成」
  不是「负结果」。
- 欧洲覆盖目前只有德语区的 Stud.IP 一条线索，法国/西班牙/意大利/北欧
  完全没搜，不是搜了没有，是还没搜。

## 5. 下一步（需要你定）

1. **给 Banner 一次真实验证**：找一所真实用 Banner 的学校（McGill / 圣玛丽
   大学 / 或你自己学校如果恰好是 Banner）登录一次，把 WebView 捕获到的
   真实课表页 HTML（脱敏后，不含真实账号信息即可）发给我核对，核对通过
   后再打通 `termStartDate` 那部分并加具体学校的 `schools.json` 条目。
2. **继续实现 Stud.IP**（德语区高校，GPL-3.0 与 Sleepy 同协议，证据同样
   扎实但本轮还没动手写代码）。
3. **换关键词继续搜 Workday / 英国 / 法语区欧洲**，这几块本轮是「没搜到」
   不是「搜过确认没有」。
4. 到此为止，先把 Banner 这一个做完整（真实验证 + 补学校条目 + 发 PR）。

我没有擅自选 1/2/3 哪一个继续——这次手上已经有真实可跑的代码了，往下走
该先验证还是先铺更多系统，由你定。
