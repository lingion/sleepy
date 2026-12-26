# 海外高校教务适配调研 — 接入登录流程（Banner 部分）

> 续接 [part1](overseas-adapt-survey-part1.md)（Banner 落地）。本文件只保留
> 与 Ellucian Banner 相关的内容；Stud.IP 的接线记录见另一份 PR
> （`adapt/studip-de` 分支）的 `docs/overseas-adapt-survey-part3-studip.md`。

## 1. 复核：Banner 其实已经「接上」了，缺的只是学校条目

Banner 的课表数据在登录后的普通 HTML 页面里（不是 JSON API），走的是
`JwWebViewLoginScreen.kt` 既有的通用 DFS frame 抓取路径
（`FrameTraversalTree.selectBestFrame`）。该路径在 `declaredType`
（即 `school.type`）命中 `JwParserRegistry.supports(declaredType)` 时，
会直接在每个可达 frame 上跑对应 parser、课程数 > 0 即判定命中——`banner`
已注册在 `JwParserRegistry.FACTORIES` 里，所以这条路径对 Banner
**本来就是通的**，不需要再改 `JwWebViewLoginScreen.kt`。

真正让 Banner「没人能用上」的原因只有一个：`schools.json` 里没有任何
`type: "banner"` 的学校条目，用户在学校选择页根本点不到它。本 PR 补上
McGill University / Saint Mary's University (Halifax, Canada) 两所候选
（见下表）。

## 2. schools.json 新增候选学校（2 所，全部 `unverified`）

| 学校 | 协议 | 入口 URL | 证据 |
| --- | --- | --- | --- |
| McGill University | banner | https://horizon.mcgill.ca/pban1/twbkwbis.P_WWWLogin | Web 搜索确认该 URL 为 McGill Minerva 官方登录页（标题 "User Login - Minerva"）；注意 McGill 官方说明学号+PIN 登录已停用、现在走 SSO，不影响 Banner 后端课表页结构假设，但登录前端比 `JwBannerParser` 类注释原先假设的更复杂一层，增加了一层未验证的不确定性 |
| Saint Mary's University (Halifax, Canada) | banner | https://www.smu.ca/selfservice/ | Web 搜索确认该校 Self-Service Banner 官方入口页（`smu.ca/selfservice/`），与 `JwBannerParser` 类注释引用的 `Glavin001/Self-Service`（MIT）同校 |

这 2 所都不在中国教育部官方名单（`official_schools.json`）也不在
WakeupSchedule_BUPT 上游数据（`wakeup_school_sources.json`）里，走不通
`scripts/generate_school_catalog.py` 的 official/wakeup 自动归属证据链——
编造一个 `wakeup:*`/`wakeup-*` 来源 ID 等于捏造证据来源，本 PR 没有这么做。
改用仓库里本来就存在的另一条路径：直接加进人工维护的
`scripts/data/school_catalog_baseline.json`（baseline 内的名称天然豁免
`catalog_ownership.py` 的域名归属证明要求），并在
`scripts/data/school_url_evidence.json` 里补上对应的 `status: "unknown"`
占位证据条目（`source: "baseline"`, `sources: []`，诚实注明本轮没有做独立的
域名归属 HTML 哈希探测，也没有用真实账号验证过完整抓取链路）。

同时在 `scripts/data/school_location_research.json` 为这 2 所学校各补了一条
空白的未核实研究记录（`reviewStatus: "not_researched"`，`searches`/`probes`
均为空数组），再跑通 `enrich_school_cities.py` / `build_school_location_evidence.py`
/ `generate_schools_list.py` 管线——两所都没有可用的城市证据，`school_cities.json`
本 PR 未新增任何条目（脚本按设计不会从校名/国家猜测城市）。

跑过 `python3 scripts/generate_school_catalog.py` 重新生成
`app/src/main/assets/schools.json`（2890 → 2892 条）与
`docs/catalog/manifest.json`，再跑 `python3
scripts/generate_school_catalog.py --check` 确认生成结果可复现、与 CI 的
校验口径一致。

## 3. 测试结果

- `./gradlew :app:testDebugUnitTest --tests
  com.lingion.sleepy.data.jw.JwBannerParserTest --tests
  com.lingion.sleepy.data.jw.SchoolsJsonConsistencyTest --tests
  com.lingion.sleepy.data.jw.JwSchoolCatalogContractTest`：通过。
- `python3 scripts/generate_school_catalog.py --check`：通过。
- `python3 scripts/enrich_school_cities.py && python3
  scripts/build_school_location_evidence.py && python3
  scripts/generate_schools_list.py`：全部跑通，`git status` 下这几个生成
  产物与本 PR 提交的版本一致（可复现）。
- `python3 -m pytest scripts/test_catalog_ownership.py
  scripts/test_catalog_url_safety.py scripts/test_operational_url.py
  scripts/test_catalog_personal_data.py` 及 `python3 -m unittest discover
  -s scripts -p test_school_locations.py`：全过。

## 4. 已知限制 / 未验证项（诚实列出，不装作已完工）

1. **没有用任何真实账号登录过以上 2 所学校**，完整的「登录 → 点导入 → 落库」
   链路没有被真实验证过，只验证到「生成器/单测通过」这一层。
2. McGill 的真实登录前端现在是 SSO（见上表），比 `JwBannerParser`
   类注释原先引用的三份开源实现（基于学号+PIN 表单登录）更复杂一层；
   后端课表页结构是否仍与那三份实现一致，没有真实验证。
3. 这 2 条学校条目的域名归属证据状态是 `unknown`（走 baseline 直通豁免，
   不是「已证明域名归属」）。
4. `termStartDate` 未对接自动识别（中国学期日历推算对北美学期不适用），
   `JwBannerParser` 当前依赖 Banner 页面自带的学期文字解析，未做跨学期
   边界的真实数据验证。
5. 这 2 所学校均未进入 `school_cities.json`（城市推荐功能），因为没有
   核实过的校区地址证据；这是刻意的留白，不是遗漏。

## 5. 变更文件 / 回滚方式

- `app/src/main/java/com/lingion/sleepy/data/jw/JwBannerParser.kt`（新增）/
  `JwBannerParserTest.kt`（新增）。
- `app/src/main/java/com/lingion/sleepy/data/jw/JwProtocol.kt`：新增
  `TYPE_BANNER` 常量及对应 `displayName()`/`category()` 分支。
- `app/src/main/java/com/lingion/sleepy/data/jw/JwParserRegistry.kt`：
  注册 `TYPE_BANNER` 到 `FACTORIES`/`TYPE_PRIORITY`。
- `scripts/data/school_catalog_baseline.json` / `scripts/data/school_url_evidence.json`：
  新增 2 所学校的人工维护条目与占位归属证据。
- `scripts/data/school_location_research.json` / `scripts/data/school_location_evidence.json`
  / `docs/catalog/location-evidence.md` / `docs/schools-list.md`：学校目录
  生成管线的联动产物。
- `app/src/main/assets/schools.json` / `docs/catalog/manifest.json`：
  `python3 scripts/generate_school_catalog.py` 的生成产物，随数据文件变更。

以上均为新增代码路径/新增数据行，未修改任何既有学校的 `type`/`url`/`status`，
不影响大陆学校适配或 Stud.IP 适配（后者在独立 PR 中）；如需回滚，`git revert`
对应提交即可，不涉及任何线上数据、已发布版本或用户凭据。
