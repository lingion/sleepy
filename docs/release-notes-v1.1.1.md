# Sleepy v1.1.1

> Timetable import reads more file formats and more week/period notations, two schools' academic-office logins were fixed, and navigation got a refreshed press animation.

## What's New

### Broader timetable import formats and a rewritten AI prompt

The AI-based recognition entry now accepts PDF, HTML, Excel, CSV, and ICS files in addition to screenshots. The rewritten prompt flags a course row that's missing a weekday or period, ignores Markdown code-fence lines the model sometimes echoes back, accepts traditional-Chinese 單/雙 week suffixes and an en dash (–, U+2013) in period ranges, and reports the specific row when a single-occurrence date can't be parsed. The accepted format is documented in the new `docs/sleepy-v1.md` (PR #562).

### Hohai University timetable support

Added a parser for Hohai University's (河海大学) undergraduate theory timetable, including detection of the WebVPN portal's hidden-login placeholder page so it isn't mistaken for a genuine expired-session page (PR #542, contributor @Passtar44).

### Week widgets show a sample schedule while editing an empty week

The WeekGrid, WeekList, WeekView, and wide WeekGridWide widgets now fall back to a bilingual sample timetable in the edit preview when the real week has no classes, matching how the Today and Two-Day widgets already behave; a week with at least one real class is still shown as-is (PR #560).

### Refreshed navigation press animation

Holding down any of the four bottom navigation icons now animates — previously only the schedule-management gear did. The schedule icon's six cells scale up and down in reading order, the Today tile moves along an arc, and the Mine avatar rocks side to side; the glass dock's press highlight now follows the finger instead of a fixed lens position (PR #544, contributor @jim139129). The floating dock was also thickened from 64dp to 70dp for both the classic and Liquid Glass styles (PR #536, contributor @Cold577).

## Improvements and Fixes

- **Jinzhi (Kingosoft) period times are read per period.** Instead of a static lookup table, each period's time now comes from the live timetable interface; a week where the teacher changes is split into its own segment, and import falls back to the original teacher if the lookup fails. A debug-only entry fetches the timetable for troubleshooting without saving it (PR #552).
- **Nanning Normal University's academic-office login migrated to CAS single sign-on** after its previous portal address stopped responding (PR #553).
- **A glass toggle switch no longer traps vertical scrolling.** Before touch-slop is crossed nothing is consumed; a vertical drag now hands the gesture to the scrolling parent, and only a drag that goes horizontal first keeps the toggle's own gesture for the rest of the touch (PR #535, contributor @YYiChen).
- **Schedule page header spacing is now consistent between the classic and Liquid Glass styles**, removing an asymmetric 14dp/8dp gap above and below the week/grid view switcher (PR #557).
- **Academic-office diagnostic text follows the app's language** instead of always showing Chinese for campus-network and 强智 hints; the Traditional Chinese locale also gained 9 diagnostic strings it was missing (PR #550).
- **Fixed a crash in the "no data" diagnostic message** (`UNKNOWN_EMPTY`) caused by a wrong argument order, which the app had been silently catching and misreporting as "parse failed" (PR #548).
- School-catalog evidence files and academic-office test fixtures had incidentally collected personal information (names, phone numbers, QQ/WeChat IDs, student IDs) removed; the collection script now redacts these fields going forward (PR #551, #549).
- About page license and acknowledgements text revised to reflect the current Liquid Glass source chain (SleepDown, FLClash, Glasmio) and to add missing dependency and contributor credits (PR #537, #538, #539).

## Known Limitations

- The Nanning Normal University, Jinzhi, and Hohai University changes (PR #553, #552, #542) are verified against each school's protocol and the evidence already recorded in their PRs; none of the three had a fresh live account login re-verified against the school's system for this release.
- The new navigation press animation and dock thickness have not been checked across different screen densities, device sizes, or multi-touch.

## Verification

- Mainline baseline for this release covers v1.1.0 (`6bdd981b1`) through PR #535, #536, #537, #538, #539, #540, #541, #542, #543, #544, #545, #547, #548, #549, #550, #551, #552, #553, #554, #555, #556, #557, #560, #561, #562, and #563.
- CI on the merge candidate (commit-lint, android-lint, android-unit-test, android-assemble, collector-test, jw-fetch-js-test, school-catalog-check, release-notes-consumers) passed in full.
- The tag-triggered Release workflow reruns unit tests, builds production-signed APKs, verifies their signing certificates against the release keystore, and attaches `sha256sums.txt`.
- Release version: `versionName 1.1.1`, `versionCode 10101`, derived from tag `v1.1.1`.
- APK SHA-256 values are listed in `sha256sums.txt` attached to this release.
- Contributors this release: @jim139129 (nightly full build/test workflow PR #561, import-activity refactor PR #555, navigation press animation PR #544, Robolectric/JDK 25 test fix PR #545), @YYiChen (glass-switch vertical-scroll fix PR #535), @Cold577 (thicker floating dock and settings detail pass PR #536), and @Passtar44 (first-time contributor; Hohai University timetable parser PR #542).

# Sleepy v1.1.1

> 教务导入现在能读取更多文件格式和更多周次/节次写法，两所学校的教务登录问题已修复，导航栏也换上了新的按压动效。

## 新增功能

### 教务导入支持更多文件格式，AI 识别提示词重写

AI 识别入口现在除截图外，还支持 PDF、HTML、Excel、CSV 和 ICS 文件。重写后的提示词会在课程行缺少星期或节次时给出提醒，忽略模型回复中偶尔带出的 Markdown 代码围栏行，支持繁体「單/雙」周次写法和节次区间中的短横线（–，U+2013），并在单次日期无法解析时上报具体是哪一行。接受的格式写进了新增的 `docs/sleepy-v1.md`（PR #562）。

### 新增河海大学课表支持

新增河海大学本科理论课表解析器，并能识别 WebVPN 门户内嵌的隐藏登录表单占位页，不会把它误判为真实的登录过期页（PR #542，贡献者 @Passtar44）。

### 周系小组件在空白周的编辑预览里显示示例课表

WeekGrid、WeekList、WeekView 以及宽幅 WeekGridWide 小组件现在和今日、双日小组件一样：真实数据所在周只要有课就照常显示，整周无课时编辑预览会改为显示双语示例课表（PR #560）。

### 导航栏按压动效焕新

长按底部导航栏任意一个图标现在都有动画——此前只有课表管理齿轮会在按住时持续转动。课表图标的六个格子按阅读顺序逐格放大再缩小，今日方块沿弧线往返移动，我的头像会左右轻晃；玻璃底栏的按压高亮现在跟随手指位置，不再固定在某个透镜点（PR #544，贡献者 @jim139129）。悬浮底栏本身也从 64dp 加厚到 70dp，经典与液态玻璃两种风格都生效（PR #536，贡献者 @Cold577）。

## 改进与修复

- **金智（Kingosoft）节次时间改为按节提取。** 不再使用静态对照表，每节课的时间现在来自实时课表接口；换教师的周次会单独成段，接口获取失败时沿用原教师。另有一个仅调试用的入口，可以单独抓取课表做排错而不保存（PR #552）。
- **南宁师范大学教务入口迁移至统一身份认证（CAS）单点登录**，此前的旧地址已停止响应（PR #553）。
- **玻璃开关不再卡住页面纵向滚动。** 手指越过触发阈值前不消费手势；一旦先纵向滑动，手势会让给祖先滚动容器，只有先横向滑动才会在整次触摸期间保持开关自己的手势（PR #535，贡献者 @YYiChen）。
- **课表页头部间距在经典与液态玻璃两种风格下保持一致**，消除了周视图/网格切换栏上下 14dp 与 8dp 不对称的留白（PR #557）。
- **教务诊断文案改为跟随应用界面语言**，不再固定显示中文的校园网和强智提示；繁体中文此前缺失的 9 条诊断文案也已补齐（PR #550）。
- **修复「无数据」诊断文案（`UNKNOWN_EMPTY`）的崩溃**，原因是特征参数顺序错误，此前被应用悄悄捕获并误报为「解析失败」（PR #548）。
- 学校目录证据文件和教务测试样本中意外采集到的个人信息（姓名、手机号、QQ/微信号、学籍号）已清理，采集脚本此后也会对这些字段做脱敏（PR #551、#549）。
- 关于页的引用来源与致谢文案已更新，反映当前液态玻璃三链来源（SleepDown、FLClash、Glasmio）的现状，并补齐缺失的依赖与贡献者致谢（PR #537、#538、#539）。

## 已知限制

- 南宁师范大学、金智、河海大学这三项改动（PR #553、#552、#542）均已对照各校协议和 PR 中已有的证据核实，本版本未对其中任何一所重新做真实账号登录的线上验证。
- 新的导航按压动效和底栏厚度尚未在不同屏幕密度、设备尺寸和多指触控场景下验收。

## 验证

- 本次主线基线范围为 v1.1.0（`6bdd981b1`）至 PR #535、#536、#537、#538、#539、#540、#541、#542、#543、#544、#545、#547、#548、#549、#550、#551、#552、#553、#554、#555、#556、#557、#560、#561、#562 以及 #563。
- 本次合入候选的 CI（commit-lint、android-lint、android-unit-test、android-assemble、collector-test、jw-fetch-js-test、school-catalog-check、release-notes-consumers）全部通过。
- 标签触发的 Release 工作流会重新运行单元测试、构建正式签名 APK、核对 APK 签名证书与发布密钥，并附带 `sha256sums.txt`。
- 版本号：`versionName 1.1.1`，`versionCode 10101`，由标签 `v1.1.1` 派生。
- 各 APK 的 SHA-256 写在随本版本附带的 `sha256sums.txt` 中。
- 本版贡献者：@jim139129（夜间全量构建测试工作流 PR #561、教务导入界面重构 PR #555、导航按压动效 PR #544、Robolectric/JDK 25 测试修复 PR #545）、@YYiChen（玻璃开关纵向滚动修复 PR #535）、@Cold577（悬浮底栏加厚与设置页细节 PR #536），以及 @Passtar44（初次贡献；河海大学课表解析器 PR #542）。
