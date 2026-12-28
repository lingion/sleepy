# 学校目录来源与准入

学校目录收录了可尝试的教务入口。查看[学校目录](../schools-list.md)可按学校查询，查看[生成清单](manifest.json)可核对条目数、状态分布和各来源行数。公开页面证据只能支持待验证状态。基线以外的条目要升级为已支持，还需要登录导入的实测记录。

## 来源范围

- 教育部《全国高等学校名单》：2026-06-18 发布，截至 2026-06-17，大陆 3,196 所（普通 2,952、成人 244）。原名单不含港澳台；不据此宣称军事院校全量。
- 香港教育局：22 所本地学位颁授高等院校；澳门教育及青年发展局：10 所高等院校；台湾地区官方 114 学年度地址资料：149 所。港澳页面未标日期，因此 source_date/data_as_of 为 null。具体地域口径见 scripts/data/official_regions_metadata.json，不能将此集合描述为包含所有特殊院校的“中国所有高校”。
- WakeUp 6.1.06 原版 APK 内置资源：3,570 个原始记录，内部时间戳为 2025-11-13 07:13:06 UTC；不是 2026 最新在线库。22 个是通用协议/分享入口，不是高校。asset SHA-256：3b4441d4598ea2c07766a0cf5baf93786ba90a671afd20390d8adb984fb83349。
- WakeUp 52.36 历史差集附件含 2,253 条记录，其中 22 条通用入口单列排除。
- WakeUp 6.6.2 的官方资源快照含 3,570 条记录，其中 22 条通用入口单列排除。

[三份来源数据](../../scripts/data/wakeup_school_sources.json)共包含 9,327 条学校来源行（3,548 + 2,231 + 3,548），另有 66 条通用入口。多个版本可重复收录同一所学校，研究生和不同校区也可能各有入口。跨来源只做精确校名匹配，或按 [更名表](../../scripts/data/school_catalog_renames.json) 中的明确记录关联。原名称保留在 `sourceName`，原 URL 与协议只作来源证据。

## 可复现文件

- [school_catalog_baseline.json](../../scripts/data/school_catalog_baseline.json) 保留 353 条基线配置。
- scripts/data/official_schools.json：3,377 条官方事实名录，逐条带来源 URL、日期、行号或官方代码。
- scripts/data/wakeup_school_sources.json：学校名、原入口、协议标识、导入类型和来源行号；excludedTemplates 单列通用入口。
- scripts/data/school_catalog_renames.json：明确更名白名单及证据，不复用仅用于城市定位的研究生/校区映射。
- scripts/data/school_catalog_pinyin.json：固定检索排序拼音，不用于判断学校实体。
- scripts/data/school_import_admissions.json：经审核的公开页面证据和可尝试准入决策。
- manifest.json：计数、状态分布、固定输入 SHA-256、覆盖检查摘要。
- source-links.json：每个目录 ID 对应的全部官方/WakeUp 来源行，保留旧 sourceName。
- import-admissions.json：最终可尝试名单及 HTTP/页面证据。

从仓库根目录运行 `python3 scripts/generate_school_catalog.py`，生成应用的 [schools.json](../../app/src/main/assets/schools.json) 和本目录的 `manifest.json`、`import-admissions.json`、`source-links.json`。加 `--check` 可只检查输出。生成器使用 Python 标准库和仓库内的固定输入。

[Gradle 的 catalogTestResources 任务](../../app/build.gradle.kts)从应用资产生成单测资源 `jw/schools.json`。无需维护第二份测试目录。城市证据和学校列表的更新步骤见[新增学校与城市推荐数据规范](../adding-school-city.md)。

## 准入限制

公开页面探测日期为 2026-10-14，不采集凭据，不登录。HTTP 200 仅说明页面可读，不能说明导入成功。403、412、超时、私网/VPN等保持待适配，不据此声称学校关闭。

WakeUp importType=ziyan、非空专有 customConf、未知协议、空 URL 不直接启用。通用站点品牌、sudy/学校首页、官网应用列表中的教务超链接不算教务页面证据。zf 必须区分现代正方和旧版正方，不能只按同名映射。当前乘方品牌没有证明 cf 旧版解析器，故相关候选暂缓。金智认证外壳无 wdkb 证据暂缓。EAMS 的 Beangle 资源只能证明入口属于候选家族，仍未验证实际课表结构。所有新增可尝试项须用户确认，且 enableFetch=false，不把未核实抓取路径自动启用。

## 来源与许可

教育部入口：http://www.moe.gov.cn/jyb_xxgk/s5743/s5744/202606/t20260618_1441074.html。港澳台官方入口逐行保存在 official_schools.json；来源时间未知时保持 null。

WakeUp 数据来自本机原版 APK 和先前用户附件，未定位到该专有 APK/程序的再分发许可证。仓库仅记录学校名称、事实入口、协议标识和出处，不复制 APK、反编译程序、专有抓取脚本或配置代码，不把专有实现标为 Apache-2.0。公开可获取不等于专有程序已获再分发许可；项目许可证不覆盖第三方原始材料。


## URL 脱敏边界

来源 URL 递归检查百分号编码层及嵌套 service/redirect URL。账户、口令、token、ticket、认证 code、state 和会话字段（含 ASP.NET 路径会话及 jsessionid）只保留 REDACTED；每个受影响字段的 urlRedactions 记录原始 URL 的 SHA-256、参数名及 displayCopyOnly 标记。client_id、response_type、学校/应用代码等公开路由参数保留。脱敏来源仅为展示证据，禁止作为带会话的操作链接；可导入 URL 不携带 REDACTED 占位或旧会话。

原始来源保留在研究目录外部，不提交仓库。scripts/catalog_url_safety.py 在生成器读取固定输入时执行 fail-closed 检查；遇到未脱敏敏感 URL 会中止，错误仅列字段路径与参数名，不回显值。合成边界用例由 python3 scripts/test_catalog_url_safety.py 运行。

## 网页摘录中的个人信息

`observedText`、标题和搜索摘录只保留支撑结论所需的内容。摘录里的个人信息用固定占位文字代替：`[姓名]`、`[手机号]`、`[邮箱]@域名`、`[QQ号]`、`[微信号]`、`[证件号]`、`[账号]`、`[客户端地址]`。机构座机、公开群号和邮箱域名保留，邮箱的本地部分一律替换。微信 openid、unionid 与会话号按上一节处理。

`scripts/catalog_personal_data.py` 在采集和写入证据时自动处理联系方式、证件号以及带有明确身份提示的姓名。没有提示词的姓名无法可靠识别，新增证据时需要人工检查，并把摘录裁剪到包含校名、地址或入口的句子。`python3 scripts/test_catalog_personal_data.py` 会扫描已入库的证据，发现规则能识别的个人信息即失败。

带有 `excerptOfArchivedFullText: true` 的记录，其 `observedText` 是裁剪或替换后的摘录；`evidenceTextSha256` 仍指仓库外归档原文的校验值，不能用来核对摘录本身。

## 学校与入口归属校验

`school_url_evidence.json` 对扩展前的 519 个非空入口逐条记录独立的学校归属核验。生成器严格检查证据 ID、学校名和被审 URL 一致，防止修改 URL 后沿用旧证据；缺证据、重复记录、未知判定值均拒绝生成。HTTP 可达性、协议指纹、公开归属、登录后导入是独立结论。

新候选若归属未知，撤回到 pending，清空操作 URL/type；有确证错配时旧配置同样停用。替换入口需学校官方发布地址和对应页面身份、相同协议候选共同支持，替换后仍为 unverified。潍坊护理职业学院的错校入口已替换为经官方公告、HTML刷新及连续HTTP跳转证明的实名入口；替换后仍为unverified且enableFetch=false。保存快照已去除Cookie、脚本和输入值，保留原始及脱敏快照哈希；错误来源 URL 留在审计证据中以便追溯。原有实测配置不会仅因本轮无法公开访问而自动失效；未解决的公开归属证据缺口在 manifest 的 ownershipAudit 中明确列出，不声称全部已验证。

运行 `python3 scripts/test_catalog_ownership.py` 检查未知/错配入口阻断、证据时效绑定和研究生状态保留。位置证据详见 `location-evidence.md`，城市匹配精度不等于校区坐标精度。

入口等价仅接受相同 scheme、host、port、path、query、fragment（默认端口与根斜杠规范化），或归档的连续定向跳转。不凭同一主机、父路径、通用 SSO 页面推断租户归属。

## 用户体验：学校选择只展示可尝试条目

生成 `schools.json` 时会剔除缺少教务入口的待适配条目。学校选择页只展示有入口的学校，待验证项需确认后尝试导入。当前条目数和状态见[学校目录](../schools-list.md)。

## 如何反馈待验证学校的导入结果

待验证学校导入成功后，用户可选择「复制报告」并手动发到 QQ 群。复制只写入剪贴板，「加入 QQ 群」只打开群入口。已支持学校完成导入后不会显示该反馈提示。

[报告生成器](../../app/src/main/java/com/lingion/sleepy/data/jw/JwImportReport.kt)使用公开目录字段、课程数、版本和日期，不接收登录凭据或会话信息。[JwImportReportTest](../../app/src/test/java/com/lingion/sleepy/data/jw/JwImportReportTest.kt)核对报告格式及缺失、未知协议的显示。

维护者可用 `catalogId` 定位条目，核对入口归属和实测证据，再更新准入记录。生成器检查 `authenticatedImportTested`、`status` 和 `verification` 后才提升基线以外条目的状态。若该条目还列在 `scripts/data/school_recovery_accepts.json` 中，转入正常准入时须同时移除对应的恢复记录，否则生成器会断言失败。
