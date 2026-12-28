# Sleepy Agent Debug Console — 端点速查（AGENT-SKILL）

> 下表列出 21 组 HTTP 方法与路径。修改端点时，请对照 [ConsoleBootstrap](../../app/src/main/java/com/lingion/sleepy/console/ConsoleBootstrap.kt)、[通用处理器](../../app/src/main/java/com/lingion/sleepy/console/handlers/)和 [Debug 触发器](../../app/src/debug/java/com/lingion/sleepy/debug/console/TriggerHandler.kt)同步更新。`hello` 按路径去重，同一路径可能支持多种方法。

**传输**：`adb forward tcp:3737 tcp:3737` → `curl http://127.0.0.1:3737/...`
**来源校验**：`Host` 必须是 `127.0.0.1` 或 `localhost`；带 `Origin` 头一律拒绝（403）；带请求体时必须 `-H 'Content-Type: application/json'`（否则 415）
**鉴权**：除 `/v1/hello`、`/v1/enable` 外全端点必须带头 `X-Sleepy-Token: <token>`
**口令**：`sleepy.is-my.app`（release 解锁用；debug 包无需 enable）
**信封**：成功 `{"ok":true,"data":{...}}`；失败 `{"ok":false,"error":"...","code":N}`
**包名**：debug 变体一律 `com.lingion.sleepy.debug`（装机验证记忆教训）

## 解锁流程（仅 release 包）

1. 关于页顶部版本号或版本信息卡片连点 7 次（60s 窗口内）→ 弹出密钥框，设备绑端口（只开 hello/enable）。
2. 在弹窗输入密钥即可本地开启；HTTP 客户端仍使用 `POST /v1/enable` `{"passphrase":"sleepy.is-my.app"}` → `{"result":"OK","token":"...","expiresAt":...}`。两种入口共用密钥校验与退避；HTTP 成功后弹窗同步关闭。本地开启不展示 HTTP token，需要 HTTP 操作时请关闭后重新连点，并通过 HTTP 解锁获取 token。
3. 解锁态 = 进程存活期；红条常驻，可点按钮并确认后关闭；能力降级：catalog 写 403 / trigger 404（类物理不存在）/ jw-mock 403
4. debug 包：进程启动时自动开启；关于页可关闭，重新连点版本号可恢复全部 debug 路由，旧 token 失效。`/v1/enable` 短路 `ALREADY_ACTIVE`。

## 端点表

| 方法 | 路径 | 用途 | 请求体（JSON）| 关键响应字段 |
|---|---|---|---|---|
| POST | /v1/hello | 探活+能力清单（免 token）| 空 | `paths[], debugBuild, unlocked, active, token`（仅 debug 构建回显活 token; release 恒 null——解锁态 token 只从 /v1/enable 成功响应获取）|
| POST | /v1/enable | release 口令解锁（免 token）| `{passphrase}` | `result, token, expiresAt`；失败为 `ok:false`：403 `WRONG_PASSPHRASE`、429 `BACKOFF`、409 `NOT_ARMED` |
| GET | /v1/clock | 读虚拟时钟 | — | `virtualNowEpochMs, offsetMs, realNowEpochMs` |
| POST | /v1/clock | 设虚拟时钟 | `{mode:"offset"\|"absolute"\|"reset", deltaMs?\|dayOffset?\|epochMs?}` | 同上 |
| GET | /v1/data/tables | 全课表+课程读出 | — | `tables[], periodTables[], defaultTableId` |
| POST | /v1/data/table | 表操作（无 rename, 改名走 update）| `{op:"create"\|"update"\|"delete"\|"setDefault", ...}`：create 必 `name,startDate`（可 `maxWeek?,nodesPerDay?,timeJson?,color?,isDefault?,reminderEnabled?`）；update 必 `id`+改动字段；delete/setDefault 必 `id`。`startDate` 须为合法 yyyy-MM-dd, `maxWeek` 1..60, `nodesPerDay` 1..30, `name` 不得与现有课表或作息表重名, 违者 400 | create→`id`；update→表 JSON；delete→`deleted`；setDefault→`defaultTableId` |
| POST | /v1/data/course | 课程注入（结构化或文本通路）| 直插 `{tableId, courses:[CourseEntity 字段…]}` 或文本 `{text}`/`{b64}`/`{path}`（path 支持 "clipboard"；文件路径仅限应用 `filesDir/console-import/` 或外部私有目录 `files/console-import/`, 可用相对名或目录内绝对路径；文本通路事务化新建表, 可带 `name`, 缺省名以 `console: ` 开头, 节次与周数按课程推导）| `tableId, inserted`（直插加 `courseIds[]`；文本加 `name`、`droppedLines[]`、`warnings?`）|
| POST | /v1/data/timesetting | 作息节次表增改删（按 op 形参, 非 tableId+timeJson 二元组）| `{op:"create"\|"update"\|"delete", ...}`：create 必 `name`（可 `nodesPerDay?,timeJson?,smartConfigJson?`）；update 必 `id`+改动字段；delete 必 `id` | create→`id`；update→`id,boundCount`；delete→`deleted` |
| GET | /v1/data/prefs | 读 prefs（console_ 前缀键导出排除）| — | `values{}`（扁平 map）|
| POST | /v1/data/prefs | 写 prefs（部分更新, 任意键均可写 = 非白名单制；唯一限制 console_ 前缀键整批拒写 400 零写入）| 扁平 map `{key: value, ...}`（JSON null=删该键；值必须与键的存储类型一致, 否则整批拒写 400；Float 键收数字或数字字符串（GET 按字符串导出）；字符串集合键不可写；全新未声明键按 JSON 类型存, 小数存 Float）| `applied` |
| POST | /v1/data/catalog | 教务目录覆盖层（set 限 debug 构建, release 解锁态 403；get 只读可用）| `{op:"get"\|"set", name, status?, type?, url?}`（set 至少一项；无 clear 键, 清除走 session/reset）| 目录行 `name,sortKey,url,type,status,enableFetch,overridden`（set 加 `persisted`）|
| GET | /v1/ui/tree | 语义树+View 树 dump。打标节点来自所有窗口; 未打标的控件只读手势所在的目标窗口（坐标与手势一致）, 不含输入框已输入内容 | — | `activity, nodes[], dump[], fingerprint{activity,tags,focus,textHash}` |
| POST | /v1/ui/find | selector 定位（无命中回空集, 不 404）| `{testTag?\|text?\|textContains?\|className?\|role?\|clickable?[, index]}` | `hits[]`（节点含 bounds/center）, `total` |
| POST | /v1/ui/action | 语义手势 | `{action:"tap"\|"longTap"\|"doubleTap"\|"swipe"\|"drag"\|"scroll"\|"input"\|"back"\|"home"\|"recents"\|"key", selector?{...}\|{x,y}[, toX,toY\|direction,amount][, durationMs][, text][, keyCode]}` | `matched, diff{appeared,disappeared,focus,textChanged,activityChanged}`。`longTap` 默认按住 600ms；`input` 经输入法连接提交, 无法完整送达时 500；`home` 把应用退到后台, `recents` 返回 400。Android 10 起手势与输入发往持焦点的弹窗窗口（坐标相对该窗口） |
| GET | /v1/ui/screenshot | 截屏 | — | `format, bytes, image` = base64 PNG（长边≤1568）。Android 10 起含弹窗与弹出层窗口 |
| POST | /v1/trigger | 事件触发（debug 专属, release 404）| `{type:"before_class_alarm"\|"fluid_cloud"\|"live_card"\|"notification"\|"sync"\|"import_helper"\|"restore_and_cleanup"\|"delete_non_default_tables"\|"clear_fluid_notification"\|"test_before_class"\|"schedule_before_class_now"\|"add_soonest_course", ...}` | `type, result`。`sync` 只刷新小组件与提醒; `restore_and_cleanup` 只删 `console:` 前缀的表; `delete_non_default_tables` 会删用户课表, 须带 `confirm:true` |
| POST | /v1/jw/mock | 注入回放规则（release 403）| `{url_pattern, respond_with:"file"\|"b64"\|"html", body, content_type?, status?, headers?}`（`status` 限 200..299 或 400..599） | `url_pattern, bytes, rules_total` |
| GET | /v1/jw/mock | 规则列表 | — | `rules[]` |
| DELETE | /v1/jw/mock | 删规则/清全部 | `{url_pattern}` 或 `{all:true}` | `removed`/`cleared` |
| POST | /v1/session/reset | 会话归零 | 空, 或 `{includeDrafts:true}` | `tables_deleted[], tables_kept, clock_reset, mock_rules_cleared, catalog_overrides_cleared, drafts_cleared, token_ttl_ms` |
| GET | /v1/log | 日志双环 | query `?limit=N` | `app[], audit[]` |

## 语义寻址约定（dbgTag）

- 命名 = `屏前缀_控件语义`；多实例后缀 `#<index>` / `#<稳定id>` / `#<枚举名>`。
- 共享组件前缀派生：`<prefix>_confirm` / `_dismiss` / `_third`（DialogActionButtons）、
  `_pick` / `_pick_confirm` / `_pick_dismiss`（日期/时间字段弹窗）、
  `_mode#i`（SegmentedSwitcher 段）、`_row#i` / `_add` / `_bind_none` / `_bind#<表id>`（TimeSlotEditor）、
  `_auto_*`（SmartPeriodEditor 经 `_mode#1` 后的 Auto Tab）。
- 全库锚点速查（选择器首选）：`about_version`（连点解锁）、`settings_theme`（主题段）、
  `import_existing/import_jw/import_paste/import_manual/import_file`、`import_format#WAKEUP_SHARE|WAKEUP_JSON|ICS|CSV|HTML|PLAIN`、
  `import_parse`、`import_preview_backup/_append/_dismiss/_apply`、`import_confirm_dialog_confirm`、
  `exit_draft_confirm/_dismiss/_third`、`select_course#<i>`、`import_select_all/_confirm`、
  `jw_date_field/jw_name_field/jw_config_confirm/jw_preview_*`、`edit_table_slot_*`、`period_table_edit_slot_*`、
  `debug_banner/debug_banner_deactivate/debug_banner_deactivate_confirm`。
- 手势区（拖拽行）注册为 `clickable=false`：find 可见, tap 不命中 = 设计语义。

## reset 判据（用户数据守恒）

只删 `console:` 前缀表（agent 经 data-ops 建表按此约定命名）+ 时钟归零 +
mock 清空 + catalog 覆盖层清空；其余课表（含触发器产物"流体云触发测试"）一律保留；
prefs 不动。导入草稿默认保留, 请求体带 `includeDrafts:true` 才全清。
撤回栈: 只动 `console:` 表的 data-ops 写入与复位删表不拍撤回快照; 改动其他课表照常可在应用内撤回。

## 验收清单（SPEC §8, 装 debug 包 `com.lingion.sleepy.debug`）

[ConsoleAcceptanceAndroidTest](../../app/src/androidTest/java/com/lingion/sleepy/console/ConsoleAcceptanceAndroidTest.kt) 包含四项设备测试。

1. 将虚拟时钟调到未来的周三，验证日期和星期，确认 `GET /v1/ui/tree` 能成功响应，再重置会话并检查时钟恢复。
2. 确认会话重置只删除带 `console:` 前缀的课表。
3. 确认注入和触发的课程写入实际数据库。
4. 核对 HTTP 状态、响应头和 `hello` 返回的代表性端点。

选择器与教务模拟另有 [JVM 测试](../../app/src/test/java/com/lingion/sleepy/console/)。设备测试没有逐行比对本文的端点表。

人工（需真机与截图, 存 `docs/agent-debug-console/evidence/`）：
- M1 = SPEC#2：注入课 2 分钟后真实收到课前通知并截图。
- M2 = SPEC#6：release 包未解锁 `nc -z` 拒连 → 连点+enable 解锁 → tap 可用 → 杀进程重启又拒连。
