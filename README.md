<p align="center">
  <img src="docs/logo.png" width="120">
</p>

<h1 align="center">Sleepy · 轻课表</h1>

<p align="center">
  Sleepy is a free, ad-free, open-source university timetable app with native Android and iOS versions.<br>
  Sleepy 轻课表是一款免费、无广告的开源大学生课程表，Android 与 iOS 均为原生实现。日常查看和编辑课表可离线使用；教务导入和可选备份按所选服务联网。本仓库提供 Kotlin + Jetpack Compose 实现的 Android 版。
</p>

<p align="center">
  <a href="https://github.com/lingion/sleepy/releases"><img src="https://img.shields.io/github/v/release/lingion/sleepy?style=flat-square&label=version" alt="Latest Release"></a>
  <img src="https://img.shields.io/github/stars/lingion/sleepy?style=flat-square&logo=github" alt="Stars">
  <img src="https://img.shields.io/github/downloads/lingion/sleepy/total?style=flat-square" alt="Downloads">
  <img src="https://img.shields.io/badge/platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android">
  <a href="https://apps.apple.com/cn/app/sleepy-%E8%AF%BE%E7%A8%8B%E8%A1%A8/id6827001840"><img src="https://img.shields.io/badge/platform-iOS-000000?style=flat-square&logo=apple&logoColor=white" alt="iOS"></a>
  <img src="https://img.shields.io/badge/lang-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square" alt="Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="License"></a>
  <img src="https://img.shields.io/badge/minSDK-26_(Android_8.0)-green?style=flat-square" alt="Min SDK">
  <img src="https://img.shields.io/badge/QQ群-1063407652-12B7F5?style=flat-square&logo=tencentqq&logoColor=white" alt="QQ 群">
</p>

<p align="center">
  <a href="README_EN.md">English</a> · <a href="https://sleepy.is-my.app">官网</a> · <a href="https://github.com/lingion/sleepy/wiki">Wiki 手册</a> · <a href="https://github.com/lingion/sleepy/releases/latest#assets">下载</a> · <a href="docs/adapt-kit/README.md">让你的学校支持教务直连</a> · <a href="https://sleepy.is-my.app/preview">在线体验</a> · <a href="sponsor.md">赞助</a>
</p>

---

## 截图一览

<p align="center">
  <img src="docs/screenshots/00-overview.png" alt="课表视图、桌面小组件与主要功能总览">
</p>

<p align="center">
  Android 8.0+ · 正式包 <code>com.lingion.sleepy</code> · 截图由调试包 <code>com.lingion.sleepy.debug</code> 在 Pixel 6 和 Pixel Tablet 模拟器上拍摄，课表为演示数据
</p>

---

## 核心功能

- **三种视图**：周视图、网格视图和今日页，左右滑动切换周次，平板横屏时双栏显示。
- **教务直连**：在应用内登录学校教务系统抓取课表。目录中已有 357 个条目配置了导入方式，也可以输入教务网址尝试导入。
- **多种格式导入**：WakeUp 口令和文件、ICS、CSV、HTML、纯文本都能识别，先预览再写入。
- **AI 转换课表**：复制提示词，把课表照片或文件交给你选的 AI，粘贴回复即可导入。
- **桌面小组件**：5 类 15 个变体，上下课时自动刷新，每个小组件可绑定不同课表。
- **课程提醒**：每日摘要、课前提醒、上课自动勿扰，支持 Android 16 实时更新通知。
- **冲突与撤回**：同一时间的课程都能看到，改错了可以逐步撤回。
- **外观**：深浅色、预设与自定义主题、Material Design 和液态玻璃两种界面风格。
- **数据在你手里**：课表存在本机，可整机备份，也可手动上传到自己的 WebDAV 服务器。

**目录**：[下载](#下载) · [概要](#概要) · [课表视图](#三视图) · [导入](#教务系统导入) · [课程编辑](#课程编辑) · [冲突与撤回](#冲突课程和撤回) · [小组件](#桌面-widget5-类-15-变体) · [提醒](#课程通知与提醒) · [节假日与调休](#节假日与调休) · [课表与作息表](#课表与作息表) · [外观](#主题与外观) · [导出](#导出与系统日历) · [备份](#备份与换机) · [开发者指南](#开发者指南)

## 下载

| 平台 | 渠道 |
|---|---|
| Android | [官网下载页](https://sleepy.is-my.app/download/)（可选项目镜像或 GitHub 原站）· [GitHub Releases](https://github.com/lingion/sleepy/releases/latest#assets)（含校验文件） |
| iOS | [中国大陆区 App Store](https://apps.apple.com/cn/app/sleepy-%E8%AF%BE%E7%A8%8B%E8%A1%A8/id6827001840) · [其他地区 App Store](https://apps.apple.com/app/id6827001840) |

iOS 版是[独立的原生项目](https://github.com/lingion/sleepy-ios)，功能可能与 Android 版有所不同。

## 概要

| 项 | 值 |
|---|---|
| 包名 | `com.lingion.sleepy` |
| 最低 SDK | `26`（Android 8.0） |
| 目标 SDK | `37` |
| 架构 | arm64-v8a / armeabi-v7a / x86_64 |
| 语言 | 简体中文 · 繁体中文 · English · 日本語 · Español |

**什么时候联网**：教务导入访问学校站点（清华大学还会从 `schedule-data.netlify.app` 读取校历），WakeUp 口令导入访问 WakeUp 服务，刷新节假日和检查更新时联网，WebDAV 备份只连接你填写的服务器。启动时默认检查更新，可在「我的」的「关于」里关闭，发现新版本后要你确认才下载。项目没有接入 Firebase、Crashlytics、Sentry、Bugsnag 等第三方分析 SDK。

**什么时候要权限**：查看和编辑课表不需要任何可选权限。点「定位」找同城学校时请求前台位置，坐标不保存也不发给第三方；添加到系统日历时请求日历读写；开启提醒时请求通知权限，提醒页会按需引导你允许精确闹钟和忽略电池优化；使用上课自动勿扰要授予勿扰权限；安装应用内下载的更新时需要允许安装未知来源应用。

---

## 三视图

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/01-schedule-week.png" width="250" alt="周视图"><br><sub>周视图：按天列出课程</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/02-schedule-grid.png" width="250" alt="网格视图"><br><sub>网格视图：按节次排开</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/03-today.png" width="250" alt="今日页"><br><sub>今日页：当天的课</sub></td>
  </tr>
</table>

- 课程按起止周、单双周和指定周次自动筛选，左右滑动即可切换周次。
- 点课程卡片查看详情，点网格空白处可以在对应的星期和节次加课。
- 今日页会区分无课、学期未开始和学期已结束。

平板等宽屏设备横屏时左侧固定显示课表，右侧切换今日、课表管理和我的；竖屏恢复单栏。

<p align="left">
  <img src="docs/screenshots/33-tablet.png" width="800" alt="平板横屏双栏布局">
</p>

## 教务系统导入

在底栏「课表管理」点「添加课表」。每种导入都要你确认后才写入，不会覆盖现有课表。

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/20-add-table.png" width="250" alt="添加课表的几种方式"><br><sub>选择导入方式</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/25-schools.png" width="250" alt="学校选择页"><br><sub>选择学校，或输入教务网址</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/26-import-preview.png" width="250" alt="导入预览"><br><sub>预览课程与冲突，再决定如何写入</sub></td>
  </tr>
</table>

| 入口 | 流程 |
|---|---|
| **教务直连** | 选择学校或输入教务网址，在应用内网页登录，自动抓取课表 |
| **粘贴课表文本** | 粘贴任意支持的文本，自动识别格式 |
| **AI 转换课表** | 复制提示词交给 AI，再粘贴它的回复 |
| **从文件导入** | 选择 `.json`、`.ics`、`.csv` 或 `.html` 文件 |

「添加课表」会新建课表。「添加课程」可以勾选课程追加到当前课表，默认备份原课表并跳过冲突。从文本、文件或另一张课表导入时，也可以选「覆盖当前课表」，确认前请核对名称、开学日期和作息。

教务导入抓到课程后，退出时选「保留草稿」。下次打开「添加课表」或「添加课程」，点右上角的「导入草稿」即可继续。课程写入成功后，这份草稿会自动清除。

### 学校支持情况

学校目录区分「已支持」和「待验证」，收录在目录里不等于能导入。各校状态和教务入口见[学校目录](docs/schools-list.md)，以应用内显示为准。

目录里没有你的学校时，在搜索框输入教务网址，Sleepy 会尝试识别系统类型。仍然不行，可以[提交适配申请](https://github.com/lingion/sleepy/issues/new?template=school_adaptation.yml)，按[适配采集教程](docs/adapt-kit/README.md)附上页面数据。请不要在 issue 里贴账号、密码或验证码。

<details>
<summary><b>支持的教务系统类型</b></summary>

仓库维护 180 余个协议标识和 100 余个解析器，下表只列主干。每个条目的归类依据见[协议映射](docs/catalog/PROTOCOL_MAPPING.md)，证据来源见[证据生成报告](docs/catalog/EVIDENCE_GENERATION_REPORT.md)。

| 协议族 | 说明 |
|---|---|
| 金智 | JSON 接口直连与经典 EAMS 页面解析 |
| 强智 | 5 个主要变体，另有单节点与院校定制变体 |
| 正方 | 含新正方 |
| URP | 含新版 URP |
| 青果、超星 | 含新青果与超星综合教务 |
| Banner、Stud.IP | Banner 从 Student Detail Schedule 页面导入，Stud.IP 读取所选学期的典型周课表。四所新增院校仍待验证，见 [FAQ](FAQ.md#banner-和-studip-支持哪些学校) |
| 单校自建 | 每校一个解析器，如浙江大学、中国科学技术大学、北京大学 |

</details>

### AI 转换课表

手里只有课表照片、PDF 或 Excel 时可以这样导入：

1. 在「添加课表」里点「AI 转换课表」，提示词会复制到剪贴板。
2. 把提示词和课表一起发给你选择的 AI，例如豆包、ChatGPT。发图片时要选能识图的 AI。
3. 把回复（第一行是 `#sleepy-v1`）粘贴到「粘贴课表文本」，核对预览后导入。

Sleepy 不会自动上传课表，也不调用任何 AI 服务。AI 可能认错，导入前请核对课程、周次和节次。

<details>
<summary><b>支持的文本格式</b></summary>

| 格式 | 识别特征 |
|---|---|
| **WakeUp 分享文本** | 以 `【来自WakeUp课程表】` 开头 |
| **WakeUp 分享口令** | 识别口令后从 WakeUp 服务获取课表 |
| **WakeUp JSON** | Sleepy 或 WakeUp 导出的 `.json` |
| **ICS 日历** | 标准 iCalendar |
| **CSV** | 带表头，逗号分隔 |
| **HTML 表格** | `<table>` 形式，识别表头后逐行解析 |
| **纯文本（sleepy-v1）** | 首行是 `#sleepy-v1`，一行一课，竖线分列，见[格式规范](docs/sleepy-v1.md)；旧的制表符格式仍可导入 |

</details>

## 课程编辑

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/08-course-detail.png" width="180" alt="课程详情"><br><sub>点课程看详情</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/39-edit-course.png" width="180" alt="同一课程的多个时段"><br><sub>一门课可以有多个上课时段</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/18-add-course.png" width="180" alt="手动添加课程"><br><sub>手动添加课程</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/24-course-list.png" width="180" alt="课程清单"><br><sub>课程清单</sub></td>
  </tr>
</table>

- **多个时段**：每个时段单独设置教师、教室、备注、星期、节次、周次和单双周，周次可以一键应用到所有时段。
- **别名**：课程名太长时可以起别名，周视图、网格和每个小组件分别决定用不用。
- **只改一次**：可以只调整或删除某一天的课，其他周不受影响。
- **直接拖动**：在网格里长按课程可以拖动换时间、拉伸节次，拖到屏幕边缘会切换周次，确认后才保存。

点「我的」顶部的课程数可以打开课程清单，同一门课的地点和时间归在一起显示。

## 冲突课程和撤回

同一时间有多门课时，网格视图不会静默丢掉任何一门。点被盖住的部分可以轮换显示。样式有三种，在「我的」的「课表设置」里切换：

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-rail.png" width="250" alt="侧边竖轨"><br><sub>侧边竖轨（默认）</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-stack.png" width="250" alt="叠层偏移"><br><sub>叠层偏移</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/31-conflict-fold.png" width="250" alt="折角揭示"><br><sub>折角揭示</sub></td>
  </tr>
</table>

添加或编辑课程遇到冲突时，会列出冲突的课程、星期、节次和实际重叠的周次，确认后才保存。

顶栏可以多步撤回和重做。默认保留 5 步，可在通用设置里调整或关闭；历史只存在内存里，应用退出后清空。

<a id="桌面-widget5-类-15-变体"></a>

## 桌面小组件（5 类 15 变体）

<table>
  <tr>
    <td align="center" valign="top" width="33%" rowspan="2"><img src="docs/screenshots/widget-weekgrid.png" alt="周网格小组件"><br><sub>本周网格：大、小、竖向七天、横向三天</sub></td>
    <td align="center" valign="top" width="33%"><img src="docs/screenshots/widget-weekview.png" alt="周视图小组件"><br><sub>本周周视图：大、小</sub></td>
    <td align="center" valign="top" width="33%"><img src="docs/screenshots/widget-weeklist.png" alt="周列表小组件"><br><sub>本周列表：大、中、小</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/widget-today.png" alt="今日小组件"><br><sub>今日课程：大、中、小</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/widget-twoday.png" alt="最近两天小组件"><br><sub>最近两天：大、中、小</sub></td>
  </tr>
</table>

图片由应用的小组件渲染器按手机上的常见尺寸直接输出。桌面上的实际尺寸由启动器和所选变体决定。

- 在「我的」的「小组件」里添加或管理。每个小组件可以固定显示某张课表或跟随当前课表，背景颜色和不透明度也能单独设置。原名或别名的显示设置由所有小组件共享。
- 上课、下课时自动刷新，颜色跟随应用主题和深浅色。
- 今天没课时，可以自动跳到最近有课的一天。
- 小号列表和周视图缩到最窄时自动只显示三天，今天排第一还是第二由你选。
- 部分变体支持实验性滚动，课程多时可以上下翻看。

<p align="left">
  <img src="docs/screenshots/32-widget-settings.png" width="250" alt="小组件设置">
</p>

## 课程通知与提醒

<p align="left">
  <img src="docs/screenshots/22-reminder.png" width="200" alt="提醒设置">
</p>

提醒默认关闭，在「我的」的「提醒」里开启。

| 功能 | 说明 |
|---|---|
| **今日摘要** | 每天在你设定的时间列出当天的课，没课也会告诉你 |
| **明日预告** | 单独设置时间，提前看第二天的安排 |
| **课前提醒** | 提前 1 到 999 分钟，自由输入 |
| **上课自动勿扰** | 上课时开启勿扰，下课恢复，需要授予勿扰权限 |

- 每张课表可以单独开关摘要和课前提醒，自动勿扰只按当前课表执行。法定节假日、调休日、补班日和普通周末的提醒行为也可以分别设置。
- 开机或应用更新后自动恢复提醒。提醒页会检查通知、精确闹钟和电池优化等影响送达的设置。

### 流体云

课前提醒可以选普通横幅或「流体云」。流体云模式通过 Android 16 的 Live Updates 展示实时进度，可以选课程名、时间、教室或倒计时作为胶囊内容，上课时结束。提醒页提供 2 分钟的测试投放。

这项能力仍是实验功能。能否显示成胶囊取决于机型、系统版本和授权，不满足条件时按普通进度通知展示。小米、vivo、三星和魅族的部分机型也会尝试显示实时课程卡片。OPPO 的 Pantanal / Seedling 专用通道还没有接入，边界和验证范围见[接入状态](docs/vendors/oppo-coloros-fluid-cloud.md)。

## 节假日与调休

<p align="left">
  <img src="docs/screenshots/28-holiday.png" width="200" alt="节假日与调休设置">
</p>

- 按年份刷新中国法定节假日，放假的日子在课表里灰显，也可以自己添加日期段。
- 可以为每张课表设置「某天上哪天的课」，支持跨周：指定的那天改上另一天的课，被调走课程的那天不再上课。
- 调休会同步影响今日页、小组件、提醒、自动勿扰和日历导出。

## 课表与作息表

可以同时管理多张课表，分别设置名称、开学日期、最大周数和作息表。作息表独立保存，几张课表可以共用一份。

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/09-manage.png" width="250" alt="课表管理"><br><sub>课表管理</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/05-all-tables.png" width="250" alt="全部课表"><br><sub>全部课表</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/23-period-tables.png" width="250" alt="作息表列表"><br><sub>作息表</sub></td>
  </tr>
</table>

作息表有两种填法：手动模式逐节设置起止时间；自动模式只填每节时长、总节数、首节时间和课间，全天时间自动排好，长短课时和大小课间都可以单独指定。

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/06-edit-table-manual.png" width="200" alt="手动模式"><br><sub>手动模式</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/07-edit-table-auto.png" width="200" alt="自动模式"><br><sub>自动模式</sub></td>
  </tr>
</table>

## 主题与外观

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/11-theme.png" width="200" alt="外观与主题"><br><sub>外观与主题</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/30-custom-theme.png" width="200" alt="新建主题"><br><sub>自定义主题</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/36-dark.png" width="200" alt="深色模式"><br><sub>深色模式</sub></td>
  </tr>
</table>

- **主题**：默认淡紫、春绿、海蓝、蜜桃粉、石板灰五套预设，Android 12 以上还能跟随系统取色。深浅色单独设置。
- **自定义主题**：随机生成、从一个主色派生，或逐个指定颜色，编辑时实时预览。
- **界面风格**：Material Design 或液态玻璃（实验）。液态玻璃的折射效果需要 Android 13 以上，旧系统使用兼容渲染。
- **课程配色**：每门课自动分色、统一底色、跟随主题，或自己指定主色。

在「我的 → 课表设置 → 视图专属设置」中，点「卡片文字」可分别调整课程名和副信息的字号、行数与位置。点「节次表头」可独立调整字号和栏宽。界面语言和底栏样式（贴底或悬浮）在通用设置里切换。

<table>
  <tr>
    <td align="center" valign="top"><img src="docs/screenshots/35-schedule-settings.png" width="200" alt="课表设置"><br><sub>课表设置</sub></td>
    <td align="center" valign="top"><img src="docs/screenshots/27-general.png" width="200" alt="通用设置"><br><sub>通用设置</sub></td>
  </tr>
</table>

## 导出与系统日历

<p align="left">
  <img src="docs/screenshots/19-export.png" width="250" alt="导出课表或作息表">
</p>

| 方式 | 用途 |
|---|---|
| **WakeUp 兼容 JSON** | 导入 WakeUp 课程表等应用 |
| **分享文本** | 粘贴到聊天工具，对方复制后可以导入 |
| **ICS 日历** | 导入 Apple、Google、Outlook 等日历 |
| **sleepy-v1** | 分享原生格式时生成 `.sleepy` 文件，可以再编辑或导入，见[格式规范](docs/sleepy-v1.md) |
| **网页预览链接** | 生成加密链接，对方打开即可在 [Sleepy Web](https://sleepy.is-my.app/preview) 查看课表 |
| **小爱课程表** | 交给小爱 App 预览，在小爱里确认导入 |
| **系统日历** | 直接写入手机日历，可选未来 7 天、1 个月或本学期剩余课程 |

作息表可以单独导出为 JSON 或 sleepy-v1。Android 10 以上导出的文件保存在 `Download/Sleepy/`。

<details>
<summary><b>小爱课程表和系统日历的限制</b></summary>

- 小爱课程表支持 1 到 30 周。作息节次要从 1 连续编号，按时间排列且不重叠；上午 1 到 10 节，下午和晚间各 0 到 10 节，所以只有下午或晚间的作息表暂不支持。自定义时间的课程会对齐到节次。
- 写入系统日历前会先生成预览，可以应用调课安排并设置提醒。设备上没有可写的日历账户时，会自动创建本机 Sleepy 日历。

</details>

## 备份与换机

<p align="left">
  <img src="docs/screenshots/29-backup.png" width="250" alt="备份与恢复">
</p>

「我的」里的「备份与恢复」把全部课表、作息表、偏好、自定义主题和小组件配置打包成一个 `.sleepybackup` 文件。恢复时可以合并到现有数据，也可以覆盖。

也可以填写自己的 WebDAV 服务器，手动上传备份或从服务器恢复。只接受 HTTPS 地址，每次上传生成新文件，不会在后台自动同步。

> 备份是没有加密的 ZIP 文件，能访问服务器目录的人可能读到内容，请只上传到可信的服务器。WebDAV 密码由 Android Keystore 加密后存在本机，不会进入备份文件。

---

## 开发者指南

### 构建 & 安装

需要 JDK 25 和 Android SDK Platform 37.2，Gradle 由仓库自带的 Wrapper 下载。Release 和 Benchmark 打包还需要 Python 3 裁剪图标资源，详见[构建环境](CONTRIBUTING.md#构建环境)。

```bash
git clone https://github.com/lingion/sleepy.git
cd sleepy
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

x86_64 模拟器换成 `app-x86_64-debug.apk`。调试包使用 `com.lingion.sleepy.debug`，与正式包分开保存数据。Windows 步骤、JDK 版本管理和 SDK 警告排查见[贡献指南](CONTRIBUTING.md#构建环境)，不想本地编译可以用[云端构建](docs/ci-automation.md)。

### 技术栈

| 类别 | 技术与版本 |
|---|---|
| 语言 | Kotlin 2.5.0；Java / Kotlin JVM 目标版本为 17 |
| 界面 | Jetpack Compose（BOM 2026.12.00）+ Material 3 1.5.0，使用 Expressive 组件与动效 |
| 液态玻璃与配色 | Glasmio 0.1.7（悬浮底栏与顶栏控件）、本地模块 `:kyant-backdrop` 和 `:liquid-glass-runtime`、Kyant Shapes 1.2.1、Material Color Utilities 1.10.0 |
| 导航 | Navigation 3 1.2.2；Lifecycle ViewModel Navigation 3 2.11.1 |
| 数据存储 | Room 2.8.5，通过 KSP 2.3.16 生成代码 |
| 偏好设置 | SharedPreferences（`AppPrefs`）；DataStore Preferences 1.3.0 已声明，尚未使用 |
| 协程 | kotlinx-coroutines 1.11.0 |
| 序列化 | kotlinx-serialization-json 1.13.0 |
| 网络传输 | OkHttp 5.5.1（WebDAV 备份与恢复） |
| HTML 解析 | jsoup 1.24.1 |
| 桌面小组件 | RemoteViews + Canvas，同步渲染 |
| 后台任务 | WorkManager 2.12.0 |
| 启动页 | Core Splash Screen 1.2.0 |
| 本地调试控制台 | NanoHTTPD 2.3.1，监听 `127.0.0.1:3737` |
| Android 基础库 | AndroidX Core 1.20.0、Activity Compose 1.13.1、Lifecycle 2.11.1 |
| 构建 | JDK 25 + AGP 9.5.3 + Gradle 9.8.2，使用 Kotlin DSL；应用使用 AGP 内置 Kotlin 支持 |
| Android SDK | `minSdk=26`；`compileSdk=37.2`；`targetSdk=37` |

版本以[依赖版本目录](gradle/libs.versions.toml)、[应用构建配置](app/build.gradle.kts)和 [Gradle Wrapper 配置](gradle/wrapper/gradle-wrapper.properties)为准。液态玻璃模块的源码基线见[模块说明](third-party/kyant-backdrop/README.md)。

### 项目结构

| 路径 | 内容 |
|---|---|
| `app/src/main/java/com/lingion/sleepy/data/` | Room 数据库、教务协议与解析器、导入导出、备份、撤回 |
| `app/src/main/java/com/lingion/sleepy/ui/` | Compose 界面、导航、主题与液态玻璃组件 |
| `app/src/main/java/com/lingion/sleepy/widget/` | 小组件渲染与刷新，`notification/` 是提醒、勿扰和流体云 |
| `app/src/main/java/com/lingion/sleepy/console/` | 本地调试控制台 |
| `app/src/main/assets/` | 学校目录、城市索引等内置数据 |
| `docs/` | 适配教程、协议映射、架构与格式文档 |
| `scripts/` | 学校目录生成与校验、截图和版本维护脚本 |
| `tools/sleepy-collector/` | Go 编写的教务适配采集器 |
| `libraries/liquid-glass/runtime/` | 液态玻璃渲染模块 |
| `third-party/kyant-backdrop/` | 液态玻璃背景模块的源码与本地修改 |

更完整的代码地图见 [Wiki](https://github.com/lingion/sleepy/wiki/Codebase-Map)。

## 社区

Bug 反馈和新学校适配请提交到 [Issues](https://github.com/lingion/sleepy/issues)；想聊天、提建议、第一时间了解新版本，可以加入 QQ 交流群：

**QQ 群：`1063407652`**（在 QQ 中搜索群号 → 申请加入）

不方便加群也没关系，[Discussions](https://github.com/lingion/sleepy/discussions) 里同样会认真回复。

## 文档

- **[常见问题](FAQ.md)**：联网与隐私、导入导出、备份恢复、提醒和小组件排查；AI 工具可读取 [`llms.txt`](llms.txt)
- **[官网](https://sleepy.is-my.app)** — 项目主页：功能介绍、学校名录、下载中心、常见问答
- **[官网使用指南](https://sleepy.is-my.app/guides/)** — WakeUp 课表迁移、备份恢复与手动 WebDAV；每篇注明适用版本、核验日期与发布源码依据
- **[在线体验](https://sleepy.is-my.app/preview)** — Web 版课表，浏览器打开即用，无需安装；支持多格式导入（WakeUp 分享文本 / ICS / CSV / Excel），数据仅存本地
- **[iOS 版仓库](https://github.com/lingion/sleepy-ios)** — Sleepy 的独立 iOS 原生实现，SwiftUI + WidgetKit；通过 App Store 安装，系统要求和功能以 App Store 页面为准
- **[Wiki](https://github.com/lingion/sleepy/wiki)** — 各页面说明、导入/导出格式、小组件类型、提醒实现、架构与代码地图，可通过侧栏导航
- **[使用指南](https://blog.qdp.qzz.io/docs/sleepy/overview)** — 涵盖安装、导入、小组件、主题和故障排查的分步说明
- **[技术解析](https://blog.qdp.qzz.io/sleepy-material-you-schedule)** — 课表解析引擎、黄金角 HSL 配色、金智教务协议分析与小组件渲染流程

---

## 许可证

[GPL-3.0](LICENSE)

Sleepy 自有代码使用 GPL-3.0 发布；第三方内容保留各自的许可与署名。完整的源码移植、依赖、数据、设计资料、参考仓库和贡献者见 [引用来源与致谢](ACKNOWLEDGEMENTS.md)，应用内「我的 → 关于 → 开源声明」通过链接打开[官网许可与致谢](https://sleepy.is-my.app/licenses/)，保留完整条目及许可原文。

本项目的液态玻璃有三个来源：

- 背景源码模块（`:kyant-backdrop`）基于 [SleepDown课程表](https://github.com/xiaomanjun233/SleepDown-Schedule) 修改，原作者为 **xiaomanjun233**。SleepDown 自有内容采用非商业、源码可见许可 1.1；Kyant 原始代码（2.0.0 基线 `bebb11a9`）保留 Apache-2.0。本地修改包括 Android 构建接线与 Compose 版本适配。
- 生产渲染 runtime（`:liquid-glass-runtime`）移植了 FLClash 的着色器、光学、几何与底栏交互。Kotlin 与 AGSL 移植保留 GPL-3.0，Flutter 超椭圆算法移植保留 BSD-3-Clause。
- 自 2026-12 起，悬浮底栏、顶栏与玻璃控件运行于 [NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio) 0.1.7（Apache-2.0），由 GlasmioChromeBridge 接入，并继续使用上述 backdrop 模块与 runtime。

[许可原文与来源范围](ACKNOWLEDGEMENTS.md#源码来源声明)随仓库和应用保留。

---

<p align="center">
  <sub>构建无壳，自由自在。</sub>
</p>
