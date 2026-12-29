# 调试控制台初版设计

本文保留 2026-10-29 的设计目标与约束。现行端点和测试范围见[控制台速查](AGENT-SKILL.md)。

## 1. Objective

给 Sleepy 建立一个**只在调试模式激活时存在**的本地 HTTP 控制面，让任何能执行 adb 的 agent 以 JSON 命令实现对应用的全量驱动：

- 手指能点的：点击、长按、滑动、拖动、滚动、文本输入、系统键，全部走语义定位（testTag / 文案 / 类名），不依赖屏幕分辨率。
- 手指点不到的：虚拟时钟（模拟任意日期时间/周次）、事件触发（通知、上课提醒、流体云、桌面实时卡）、教务协议 mock（WebView 回放任意 HTML/JSON 响应）、数据直读写（课表、课程、作息、提醒、导入草稿、目录 status）、状态快照（UI 树、当前 Activity、DB dump、偏好、日志尾部）。

成功形态：Claude / Codex 拿一份 skill 文档（端点速查表），一条 curl 注入一节课并让 5 分钟后的课真实响铃；一条 curl 把系统时间感知推到第 16 周让周次 UI 全跟随；一条 curl 回放某校教务 HTML 完成无凭据端到端导入验证。

## 2. 能力地图与构建顺序

| 模块 id | 职责 | 依赖 |
|---|---|---|
| bridge | 开关态、鉴权、HTTP 服务器、命令分发、审计日志 | — |
| data-ops | DB/偏好/目录 status 的读写导出 | bridge |
| ui-ops | 语义查找、点击/长按/滑动/拖动/滚动/输入、截图、UI 树 | bridge |
| virtual-clock | 应用级时钟收敛与偏移 | bridge |
| event-trig | 通知/alarm/流体云/实时卡/教务同步触发 | bridge, virtual-clock, data-ops |
| jw-mock | WebView 教务协议 mock 回放 | bridge, data-ops |

构建顺序: bridge → data-ops → ui-ops → virtual-clock → event-trig → jw-mock。后五个模块互不依赖，可并行派 agent。

## 3. 安全红线（三条，违反即回退）

1. debug 源集组件在 release APK 中物理不存在；release 路径只有隐藏开关解锁后才绑端口。
2. 服务器只绑 `127.0.0.1` / localabstract；token 校验在分发器统一入口，无 token = 401，无例外；`/v1/data/catalog` 写、`/v1/jw/mock` 在 release 隐藏模式自动降级为只读/禁用（防真实用户被外部 app 借道改教务 URL）。
3. release 解锁不可持久化：不写 SharedPreferences 标志、不通知 Service 重启保活，进程死即归零；用户随时可在解锁页一键立刻失活。
4. 口令 `sleepy.is-my.app` 只作为编译期常量参与 `/v1/enable` 校验，不落任何日志、不进响应体、不写文件；尝试解锁须先在"关于"页连点版本号 7 次，普通用户无入口。

## 4. 初版验收目标

1. `adb forward` + `curl /v1/hello` 在 debug 包返回能力清单。
2. 一条 curl 注入“现在+2分钟”的课，2 分钟后真实收到课前通知并截图证明。
3. 一条 curl 设虚拟时间到未来某周三，GET /v1/ui/tree 显示周次/今天课程全跟随，回退 reset 复原。
4. 一条 curl tap 到设置页主题切换项（语义 selector），UI 真实变化，无需任何坐标。
5. 一条 curl 注入 mock HTML 后走 jw 导入通路，无凭据完成解析入库。
6. release 包未解锁时端口不监听(nmap/nc 实测拒连)；解锁后 tap 可用；进程被杀重启后端口又拒连。
7. 全量测试套 0 失败；lint 0 警告。
