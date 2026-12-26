# 海外高校教务适配调研 — 接入登录流程（Stud.IP 部分）

> 续接 [part2](overseas-adapt-survey-part2.md)（Stud.IP 落地）。本文件只保留与
> Stud.IP 相关的内容；Ellucian Banner 的接线记录见另一个 PR
> （`adapt/ellucian-banner-us-ca` 分支）的 `docs/overseas-adapt-survey-part3-banner.md`。

## 1. Stud.IP 本轮的实际接线

Stud.IP 的课表只在核心 REST API 里，页面 HTML 不含数据，必须主动发请求：

- `JwWebViewLoginScreen.kt` 新增 `school.type == JwProtocol.TYPE_STUDIP`
  分支与 `STUDIP_FETCH_JS`：同源 `fetch('/api.php/user',{credentials:'include'})`
  取自己的 `user_id`/`id`，再 `fetch('/api.php/user/'+id+'/schedule',
  {credentials:'include'})` 取课表 JSON，按 `JwStudIpParser` 的
  `CAPTURE_SCRIPT_CONTRACT`（`sleepyStudIp.v1`）包装成
  `{sleepyStudIp:true, schedule:<接口原样返回>}`。
- 回调复用现有的 `window.__sleepyBridge.onWiseduResult({ok,data,err})` 通用桥
  （与 NUIT/KUST 等纯 JSON API 学校共用；命名是历史遗留，语义是通用的，不是
  wisedu 专属），不需要新增 Kotlin 端的桥接口或新的回调分发逻辑。
- 未接入：`semesterBegin`/`semesterEnd`（需要额外一次
  `/api.php/semester/:id` 往返），缺省时退回
  `JwStudIpParser.FALLBACK_TOTAL_WEEKS`（16 周）占位值，这是已知限制。

## 2. schools.json 新增候选学校（2 所，全部 `unverified`）

| 学校 | 协议 | 入口 URL | 证据 |
| --- | --- | --- | --- |
| Leibniz Universität Hannover | studip | https://studip.uni-hannover.de/ | Web 搜索确认该校 Stud.IP 官方登录页；`JwStudIpParser` 类注释已把该校列为建议验证对象 |
| University of Oldenburg | studip | https://elearning.uni-oldenburg.de/ | Web 搜索确认该校 Stud.IP 官方登录页（Shibboleth 联邦登录，与解析器假设的登录方式一致） |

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
  com.lingion.sleepy.data.jw.JwStudIpParserTest --tests
  com.lingion.sleepy.data.jw.SchoolsJsonConsistencyTest --tests
  com.lingion.sleepy.data.jw.JwSchoolCatalogContractTest`：通过。
- `python3 scripts/generate_school_catalog.py --check`：通过。
- `python3 scripts/enrich_school_cities.py && python3
  scripts/build_school_location_evidence.py && python3
  scripts/generate_schools_list.py`：全部跑通且幂等，对应生成产物与本
  PR 提交的版本一致。
- `python3 -m pytest scripts/test_catalog_ownership.py
  scripts/test_catalog_url_safety.py scripts/test_operational_url.py
  scripts/test_catalog_personal_data.py` 及 `python3 -m unittest discover
  -s scripts -p test_school_locations.py`：全过。

## 4. 已知限制 / 未验证项（诚实列出，不装作已完工）

1. **没有用任何真实账号登录过以上 2 所学校**，完整的「登录 → 点导入 → 落库」
   链路没有被真实验证过，只验证到「生成器/单测通过」这一层。
2. Stud.IP 的 `/api.php/user` 返回体里 id 字段到底叫 `user_id` 还是 `id`，
   `STUDIP_FETCH_JS` 两者都尝试，但没有用真实响应核对过。
3. 星期键编号基准（0~6 还是 1~7，哪个是周一）仍未定论，需要真实响应核对。
4. `semesterBegin`/`semesterEnd` 仍未实现，课表总周数仍退回 16 周占位值。
5. 这 2 条学校条目的域名归属证据状态是 `unknown`（走 baseline 直通豁免，
   不是「已证明域名归属」）。
6. 这 2 所学校均未进入 `school_cities.json`（城市推荐功能），因为没有
   核实过的校区地址证据；这是刻意的留白，不是遗漏。

## 5. 变更文件 / 回滚方式

- `app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewLoginScreen.kt`：
  新增 `STUDIP_FETCH_JS` 常量与 `TYPE_STUDIP` 分发分支。
- `app/src/main/java/com/lingion/sleepy/data/jw/JwStudIpParser.kt`（新增）/
  `JwStudIpParserTest.kt`（新增）。
- `app/src/main/java/com/lingion/sleepy/data/jw/JwProtocol.kt`：新增
  `TYPE_STUDIP` 常量及对应 `displayName()`/`category()` 分支。
- `app/src/main/java/com/lingion/sleepy/data/jw/JwParserRegistry.kt`：
  注册 `TYPE_STUDIP` 到 `FACTORIES`/`TYPE_PRIORITY`。
- `scripts/data/school_catalog_baseline.json` / `scripts/data/school_url_evidence.json`：
  新增 2 所学校的人工维护条目与占位归属证据。
- `scripts/data/school_location_research.json` / `scripts/data/school_location_evidence.json`
  / `docs/catalog/location-evidence.md` / `docs/schools-list.md`：学校目录
  生成管线的联动产物。
- `app/src/main/assets/schools.json` / `docs/catalog/manifest.json`：
  `python3 scripts/generate_school_catalog.py` 的生成产物，随数据文件变更。

以上均为新增代码路径/新增数据行，未修改任何既有学校的 `type`/`url`/`status`，
不影响大陆学校适配或 Banner 适配（后者在独立 PR 中）；如需回滚，`git revert`
对应提交即可，不涉及任何线上数据、已发布版本或用户凭据。
