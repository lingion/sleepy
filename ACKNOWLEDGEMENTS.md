# 引用来源与致谢

感谢为 Sleepy 提供源码、数据、协议资料、设计参考和反馈的作者、维护者与使用者。

按 2026-12-29 的仓库基线 [`f0c0a615`](https://github.com/lingion/sleepy/commit/f0c0a615) 核对了 217 项来源。表格区分源码移植、构建与运行依赖、工具、数据和调研资料。调研记录包括未采用的方案。上游核验日期及方法见清单中各项的 `verification` 字段。

[源码与素材](#源码移植与素材来源) · [依赖与工具](#运行构建与测试依赖) · [运行时依赖](#运行时依赖) · [数据](#日历与地理数据) · [教务调研](#教务协议调研补充) · [随包声明](#随包保留的许可与声明)

## 源码来源声明

液态玻璃的背景模块（:kyant-backdrop）基于 SleepDown课程表 修改；原作者：xiaomanjun233；原项目：https://github.com/xiaomanjun233/SleepDown-Schedule 。SleepDown 自有内容采用非商业、源码可见许可 1.1，Kyant 原始代码（2.0.0 基线 bebb11a9）保留 Apache-2.0，本地修改包括 Android 构建配置与 Compose 版本适配。渲染模块（:liquid-glass-runtime）移植 FLClash 的着色器、光学、几何与底栏交互，Kotlin 与 AGSL 移植保留 GPL-3.0。Flutter 超椭圆算法移植保留 BSD-3-Clause。悬浮底栏、顶栏与玻璃控件自 2026-12 起运行于 NEORUAA/Glasmio（Apache-2.0，io.github.neoruaa.glasmio:glasmio-ui），通过 GlasmioChromeBridge 与背景、渲染模块配合。许可与第三方声明原文随应用分发。

SleepDown 的历史获取修订未记录。2026-11-14 比对的 42 个运行时文件与 README 均与修订 `d02898140327796946f2b140cb3ca87390595810` 一致，详见 [UPSTREAM.json](third-party/kyant-backdrop/UPSTREAM.json)。定制部分的分发许可兼容性仍未确认。ChinaGeoJson 的 MIT 许可适用于仓库代码，DataV 数据的再分发授权仍待确认。

## 贡献者与既有教务致谢

感谢 lingion、jim139129、YYiChen、LzBsA、冷冷冷 Cold577、X-art-hash、echo0731、Kerry1020、Sunrongguo2008、PE884818、z2bguoguo、Passtar44、xiao-chenghui，以及提供学校样本、真机测试、问题反馈、翻译和使用建议的同学。

[完整贡献历史](https://github.com/lingion/sleepy/graphs/contributors)与[问题及反馈](https://github.com/lingion/sleepy/issues)保留持续更新的记录。dependabot 依赖维护记录见仓库提交历史。

感谢 WakeUp、WakeupSchedule_BUPT、拾光、[LumaSchedule](https://github.com/Junyxor/LumaSchedule) 和各校维护者。另有 17 组跨校参考、52 组逐校致谢和 6 套语言声明。部分上游也在下文按实际用途列出。

- [官网开源许可与致谢](https://sleepy.is-my.app/licenses/)
- [历史学校、协议与六语言声明](docs/attribution-audit/legacy-credits.json)
- [解析器来源说明](app/src/main/assets/PARSERS_NOTICE.json)
- [拾光脚本许可](app/src/main/assets/third_party/shiguang/LICENSE-MIT.txt)
- [学校及协议研究归档](docs/history/)
- [WakeUp 目录引用记录](docs/wakeup-catalog-absorb-2026-10-28/attribution-candidates.json)

## 清单维护

来源表与随包文件清单来自 [ATTRIBUTIONS.json](app/src/main/assets/ATTRIBUTIONS.json)，贡献者与历史教务记录来自 [legacy-credits.json](docs/attribution-audit/legacy-credits.json)。修改后运行 `python scripts/generate_attributions.py` 生成本文，再运行 `python scripts/test_attributions.py` 检查链接、许可文件和官网导出。详见[核对与维护说明](docs/attribution-audit/verification.md)。

许可证栏沿用上游声明或历史核验记录，未确认的条目不推定为可复用。项目名保留引用时的署名，链接指向已核实的迁移地址。

## 源码移植与素材来源

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair)，LawnchairLauncher / Android Open Source Project | Apache-2.0（所核对的两个 Launcher3 文件，原移植修订未记录） | 课表拖拽移植了落点吸附与跳格动画时长，翻页边界参考 Launcher3。另曾调研启动器的通知生命周期。 | [FloatOccurrence.kt](app/src/main/java/com/lingion/sleepy/ui/component/FloatOccurrence.kt)、[EdgePeek.kt](app/src/main/java/com/lingion/sleepy/ui/component/EdgePeek.kt)、[CourseTableView.kt](app/src/main/java/com/lingion/sleepy/ui/component/CourseTableView.kt)、[FloatDragGeometry.kt](app/src/main/java/com/lingion/sleepy/ui/component/FloatDragGeometry.kt)、[migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md)、[verification.md](docs/attribution-audit/verification.md) |
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)，Kyant0 | Apache-2.0 | 背景采样模块的上游，基线为 2.0.0（bebb11a9），含本地修改。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md)、[UPSTREAM.json](third-party/kyant-backdrop/UPSTREAM.json) |
| [chen08209/FlClash](https://github.com/concord-net/FlClash)，chen08209 | GPL-3.0 | 将液态玻璃着色器、光学计算、几何、样式和底栏交互移植到 Kotlin 与 AGSL。 | [liquid_glass.agsl](libraries/liquid-glass/runtime/src/androidMain/assets/shaders/liquid_glass.agsl) |
| [flutter/flutter](https://github.com/flutter/flutter)，flutter | BSD-3-Clause | 移植圆角超椭圆几何与 Dart 插值逻辑，引擎修订为 adc901062556672b4138e18a4dc62a4be8f4b3c2。 | [LiquidGlassSuperellipse.kt](libraries/liquid-glass/runtime/src/androidMain/kotlin/com/lingion/sleepy/ui/component/liquidglass/LiquidGlassSuperellipse.kt) |
| [xiaomanjun233/SleepDown-Schedule](https://github.com/xiaomanjun233/SleepDown-Schedule)，xiaomanjun233 | SleepDown source-available non-commercial 1.1 | 定制 Kyant 背景模块的来源。上游原始代码保留 Apache-2.0，定制部分单独署名。等价修订与分发许可限制见上方源码声明。 | [kyant-backdrop/README.md](third-party/kyant-backdrop/README.md)、[UPSTREAM.json](third-party/kyant-backdrop/UPSTREAM.json) |
| [HaoZai000/NexioSchedule](https://github.com/HaoZai000/NexioSchedule)，HaoZai000 | AGPL-3.0 | 背景模块引用的行为参考，修订为 99f14cbcadd6d2e6cbfba4e73c2d001f83673264。未认定引入该项目的定制源码。 | [kyant-backdrop/README.md](third-party/kyant-backdrop/README.md) |
| [dIT8Zv/WakeupSchedule_BUPT](https://github.com/dIT8Zv/WakeupSchedule_BUPT)，dIT8Zv / YZune | Apache-2.0 | 教务课表解析算法、课程中间结构和学校入口表的上游。改动范围见解析器声明。 | [PARSERS_NOTICE.json](app/src/main/assets/PARSERS_NOTICE.json)、[JwParser.kt](app/src/main/java/com/lingion/sleepy/data/jw/JwParser.kt)、[JwQzBrParser.kt](app/src/main/java/com/lingion/sleepy/data/jw/JwQzBrParser.kt) |
| [ShiGuangSchedule/shiguang_warehouse](https://github.com/ShiGuangSchedule/shiguang_warehouse)，星河欲转及各校脚本维护者 | MIT | 随包分发教务适配脚本。清单按学校记录脚本路径和维护者，固定上游修订 7c9e1907。另参考了 WakeUp 分享导入实现。 | [manifest.json](app/src/main/assets/third_party/shiguang/manifest.json)、[LICENSE-MIT.txt](app/src/main/assets/third_party/shiguang/LICENSE-MIT.txt)、[WakeUpShareProtocol.kt](app/src/main/java/com/lingion/sleepy/data/jw/WakeUpShareProtocol.kt) |

## 运行、构建与测试依赖

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [XiaoTong6666/uihelper](https://github.com/XiaoTong6666/uihelper)，XiaoTong6666 | Apache-2.0 | 构建时使用修订 74d039b 的 SFCompose 图标裁剪脚本、测试及保留清单。 | [uihelper-sfcompose/README.md](third-party/uihelper-sfcompose/README.md)、[shrink.py](third-party/uihelper-sfcompose/shrink.py)、[app/build.gradle.kts](app/build.gradle.kts) |
| [Kyant0/Shapes](https://github.com/Kyant0/Shapes)，Kyant0 | Apache-2.0 | 应用和两个本地渲染模块使用 io.github.kyant0:shapes:1.2.1 绘制形状。 | [app/build.gradle.kts](app/build.gradle.kts)、[kyant-backdrop/build.gradle.kts](third-party/kyant-backdrop/build.gradle.kts)、[runtime/build.gradle.kts](libraries/liquid-glass/runtime/build.gradle.kts) |
| [LunabeeStudio/Lunabee_Compose_Android](https://github.com/LunabeeStudio/LBAndroid)，LunabeeStudio | Apache-2.0 | 提供 Kotlin 版 Material Color Utilities，坐标为 studio.lunabee.compose:material-color-utilities:1.10.0。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts)、[runtime/build.gradle.kts](libraries/liquid-glass/runtime/build.gradle.kts) |
| [material-foundation/material-color-utilities](https://github.com/material-foundation/material-color-utilities)，material-foundation | Apache-2.0 | HCT 色彩算法的原始实现。 | [LiquidGlassStyle.kt](libraries/liquid-glass/runtime/src/androidMain/kotlin/com/lingion/sleepy/ui/component/liquidglass/LiquidGlassStyle.kt) |
| [JetBrains/kotlin](https://github.com/JetBrains/kotlin)，JetBrains | Apache-2.0 | Kotlin 多平台、Compose 编译器插件、序列化插件及 kotlin.test。 | [build.gradle.kts](build.gradle.kts)、[libs.versions.toml](gradle/libs.versions.toml)、[kyant-backdrop/build.gradle.kts](third-party/kyant-backdrop/build.gradle.kts) |
| [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)，Kotlin | Apache-2.0 | 协程运行时和 Android 调度器。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [Kotlin/kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)，Kotlin | Apache-2.0 | JSON 序列化。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [androidx/androidx](https://github.com/androidx/androidx)，androidx | Apache-2.0 | Compose、Material 3、Activity、Lifecycle、Navigation 3、Room、DataStore、WorkManager、Core、SplashScreen、ProfileInstaller、Baseline Profile、Macrobenchmark 和 UI Automator。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts)、[baselineprofile/build.gradle.kts](baselineprofile/build.gradle.kts) |
| [google/ksp](https://github.com/google/ksp)，google | Apache-2.0 | 为 Room 执行 Kotlin 符号处理。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [jhy/jsoup](https://github.com/jhy/jsoup)，jhy | MIT | 解析教务课表 HTML。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [NanoHttpd/nanohttpd](https://github.com/NanoHttpd/nanohttpd)，NanoHttpd | BSD-3-Clause | 本机调试控制台使用 NanoHTTPD 2.3.1。 | [app/build.gradle.kts](app/build.gradle.kts) |
| [square/okhttp](https://github.com/lysine-dev/okhttp)，Square, Inc. | Apache-2.0 | WebDAV 备份使用 com.squareup.okhttp3:okhttp:5.5.1。设备测试也使用 OkHttp，JVM 测试使用 MockWebServer 和 okhttp-tls。 | [app/build.gradle.kts](app/build.gradle.kts)、[libs.versions.toml](gradle/libs.versions.toml)、[WebDavClient.kt](app/src/main/java/com/lingion/sleepy/data/backup/WebDavClient.kt)、[ConsoleAcceptanceAndroidTest.kt](app/src/androidTest/java/com/lingion/sleepy/console/ConsoleAcceptanceAndroidTest.kt) |
| [square/okio](https://github.com/lysine-dev/okio)，Square, Inc. | Apache-2.0 | OkHttp 的传递依赖。WebDAV 客户端测试直接使用 okio.Buffer。 | [WebDavClientTest.kt](app/src/test/java/com/lingion/sleepy/data/backup/WebDavClientTest.kt)、[libs.versions.toml](gradle/libs.versions.toml) |
| [junit-team/junit4](https://github.com/junit-team/junit4)，junit-team | EPL-1.0 | JVM 单元测试框架。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [stleary/JSON-java](https://github.com/stleary/JSON-java)，stleary | Public Domain | JVM 测试使用的 JSON 实现。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [xerial/sqlite-jdbc](https://github.com/xerial/sqlite-jdbc)，xerial | Apache-2.0 | 数据库测试使用的 SQLite JDBC 驱动。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [robolectric/robolectric](https://github.com/robolectric/robolectric)，robolectric | MIT | 在 JVM 上运行 Android 组件和渲染测试。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts) |
| [chromedp/chromedp](https://github.com/chromedp/chromedp)，chromedp | MIT | 桌面采集器的浏览器自动化。 | [go.mod](tools/sleepy-collector/go.mod) |
| [chromedp/cdproto](https://github.com/chromedp/cdproto)，chromedp | MIT | 采集器使用的 Chrome DevTools Protocol 绑定。 | [go.mod](tools/sleepy-collector/go.mod) |
| [go-json-experiment/json](https://github.com/go-json-experiment/json)，go-json-experiment | BSD-3-Clause | 桌面采集器间接依赖的 JSON 库。 | [go.mod](tools/sleepy-collector/go.mod) |
| [gradle/gradle](https://github.com/gradle/gradle)，Gradle | Apache-2.0 | Gradle Wrapper 下载并校验项目使用的构建工具。 | [gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties)、[build.gradle.kts](build.gradle.kts) |
| [Android Gradle Plugin](https://android.googlesource.com/platform/tools/base/)，Android Open Source Project | Apache-2.0 | 构建 Android 应用、多平台库和基准测试模块。 | [build.gradle.kts](build.gradle.kts)、[app/build.gradle.kts](app/build.gradle.kts)、[baselineprofile/build.gradle.kts](baselineprofile/build.gradle.kts)、[runtime/build.gradle.kts](libraries/liquid-glass/runtime/build.gradle.kts) |
| [android/android-test](https://github.com/android/android-test)，AndroidX Test | Apache-2.0 | AndroidX Test Core、JUnit 扩展与 Espresso 测试支持。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts)、[baselineprofile/build.gradle.kts](baselineprofile/build.gradle.kts) |
| [python-pillow/Pillow](https://github.com/python-pillow/Pillow)，Pillow contributors | MIT-CMU | 生成启动图标、拼接截图并验证 README 图片。 | [gen_launcher_icons.py](scripts/gen_launcher_icons.py)、[readme_shots.py](scripts/readme_shots.py)、[validate_readme_assets.py](scripts/validate_readme_assets.py) |
| [numpy/numpy](https://github.com/numpy/numpy)，NumPy Developers | BSD-3-Clause | 处理图标像素和滚动截图的图像数组。 | [gen_launcher_icons.py](scripts/gen_launcher_icons.py)、[scroll_stitch.py](scripts/scroll_stitch.py) |
| [yaml/pyyaml](https://github.com/yaml/pyyaml)，PyYAML contributors | MIT | 导入拾光适配脚本时读取 YAML 配置。 | [vendor_shiguang_assets.py](scripts/vendor_shiguang_assets.py) |

## 运行时依赖

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio)，NEORUAA | Apache-2.0 | 悬浮底栏、顶栏和玻璃控件通过 GlasmioChromeBridge 等组件使用 glasmio-ui 0.1.7。 | [libs.versions.toml](gradle/libs.versions.toml)、[app/build.gradle.kts](app/build.gradle.kts)、[glasmio.md](docs/attribution-audit/glasmio.md)、[GlasmioChromeBridge.kt](app/src/main/java/com/lingion/sleepy/ui/component/liquidglass/GlasmioChromeBridge.kt) |
| [Nevodev/SFCompose](https://github.com/Nevodev/SFCompose)，Bill Heitbrink | Apache-2.0 | Glasmio 图标使用的 SFCompose 渲染库。许可记录仅指渲染器代码。 | [glasmio.md](docs/attribution-audit/glasmio.md)、[AndroidManifest.xml](app/src/main/AndroidManifest.xml) |

## 日历与地理数据

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [zhChuXiao/ChinaGeoJson](https://github.com/zhChuXiao/ChinaGeoJson)，zhChuXiao | MIT | 城市边界预处理使用该仓库的快照。代码许可与上游 DataV 数据授权分别记录。 | [generate-school-city-boundaries.py](scripts/generate-school-city-boundaries.py)、[school_city_boundaries.source.json](app/src/main/assets/school_city_boundaries.source.json)、[ChinaGeoJson-LICENSE.txt](app/src/main/assets/third_party/ChinaGeoJson-LICENSE.txt) |
| [cg-zhou/holiday-calendar](https://github.com/cg-zhou/holiday-calendar)，cg-zhou / holiday-calendar | MIT | HolidayManager 按年份从 unpkg 的 holiday-calendar/data/CN/ 读取节假日和调休数据。 | [HolidayManager.kt](app/src/main/java/com/lingion/sleepy/util/HolidayManager.kt) |
| [DataV administrative boundaries](https://datav.aliyun.com/portal/school/atlas/area_selector)，Alibaba DataV | Data redistribution authorization not confirmed | ChinaGeoJson 边界快照的原始数据来源。再分发授权尚未确认。 | [school_city_boundaries.source.json](app/src/main/assets/school_city_boundaries.source.json) |
| [Taiwan county boundaries 1140318](https://data.gov.tw/dataset/7442)，內政部國土測繪中心 | Open Government Data License 1.0 | 2025 年县市边界。随包声明同时注明 Maderaojen 的 WGS84 镜像。 | [NLSC-NOTICE.txt](app/src/main/assets/third_party/NLSC-NOTICE.txt) |

## 设计规范与官方资料

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [Apple Liquid Glass design guidance](https://developer.apple.com/videos/play/wwdc2025/219/)，Apple | Official documentation; no code license claimed | 液态玻璃视觉调研参考了 WWDC25、界面设计指南和 SwiftUI 文档。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [Android window blur guidance](https://source.android.google.cn/docs/core/display/window-blurs)，Android Open Source Project | Official documentation; no code license claimed | 核对窗口模糊 API、跨窗口模糊和应用内绘制的适用范围。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [Material Design 3 and Compose animation](https://developer.android.com/develop/ui/compose/animation/introduction)，Google / AndroidX | Official documentation; no code license claimed | SleepyMotion 与导航转场的动画设计和 API 参考。 | [SleepyMotion.kt](app/src/main/java/com/lingion/sleepy/ui/component/SleepyMotion.kt) |

## 液态玻璃调研

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)，QWEA0 | MIT | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [QmDeve/AndroidLiquidGlassView](https://github.com/QmDeve/AndroidLiquidGlassView)，QmDeve | MIT | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [skydoves/Cloudy](https://github.com/skydoves/Cloudy)，skydoves | Apache-2.0 | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [FletchMcKee/liquid](https://github.com/FletchMcKee/liquid)，FletchMcKee | Apache-2.0 | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [Kashif-E/KMPLiquidGlass](https://github.com/Kashif-E/KMPLiquidGlass)，Kashif-E | Apache-2.0 | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [Mortd3kay/liquid-glass-android](https://github.com/Mortd3kay/liquid-glass-android)，Mortd3kay | Not verified | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [styropyr0/Prismal](https://github.com/styropyr0/Prismal)，styropyr0 | MIT | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [anixitea/GlassDock](https://github.com/theglassmaker/GlassDock)，anixitea | Not verified | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [lesnolie/Tigris](https://github.com/lesnolie/Tigris)，lesnolie | MIT | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [sjtt2/HeyBox-LiquidGlass](https://github.com/sjtt2/HeyBox-LiquidGlass)，sjtt2 | MIT | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [suqi8/OShin](https://github.com/suqi8/OShin)，suqi8 | AGPL-3.0 | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [tranquilitysmile/pixel_launcher_glass_dock](https://github.com/tranquilitysmile/pixel_launcher_glass_dock)，tranquilitysmile | Not verified | 液态玻璃实现调研。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [callstack/liquid-glass](https://github.com/callstack/liquid-glass)，callstack | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [himanshu-lal4/react-native-liquid-glassmorphism](https://github.com/himanshu-lal4/react-native-liquid-glassmorphism)，himanshu-lal4 | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [sssajjad007/react-native-liquid-glass-android](https://github.com/sssajjad007/react-native-liquid-glass-android)，sssajjad007 | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [ryohsuke1231/liquid-glass](https://github.com/ryohsuke1231/liquid-glass)，ryohsuke1231 | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [vladmdgolam/dock-ui](https://github.com/vladmdgolam/dock-ui)，vladmdgolam | Not verified | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [sdegenaar/liquid_glass_widgets](https://github.com/sdegenaar/liquid_glass_widgets)，sdegenaar | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [GuoMie-OvO/liquid-glass-tapper](https://github.com/GuoMie-OvO/liquid-glass-tapper)，GuoMie-OvO | Apache-2.0 | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [admin0330/liquid-music-android](https://github.com/admin0330/liquid-music-android)，admin0330 | MIT | 液态玻璃备选方案或跨平台对照，未随应用分发。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |
| [chrisbanes/haze](https://github.com/chrisbanes/haze)，chrisbanes | Apache-2.0 | 早期玻璃原型使用过，已从构建移除。 | [glass-research-sources.md](docs/attribution-audit/glass-research-sources.md) |

## 厂商通知与小组件调研

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [appsfolder/livebridge](https://github.com/appsfolder/livebridge)，appsfolder | GPL-3.0 | 普通通知与 Android 16 Live Updates 的桥接调研。 | [community-design-notes.md](docs/vendors/live-cards/_cross-vendor/community-design-notes.md)、[opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [1812z/HyperIsland](https://github.com/1812z/HyperIsland)，1812z | MIT | HyperOS 超级岛和焦点通知调研。 | [community-design-notes.md](docs/vendors/live-cards/_cross-vendor/community-design-notes.md)、[opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md)、[xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md)、[migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [HMS-Core/hms-push-clientdemo-android](https://github.com/HMS-Core/hms-push-clientdemo-android)，HMS-Core | Apache-2.0 | 华为推送官方示例调研。 | [official-sample-repos.md](docs/vendors/live-cards/_cross-vendor/official-sample-repos.md)、[migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [HMS-Core/hms-pushkit-ohos-demo](https://github.com/HMS-Core/hms-pushkit-ohos-demo)，HMS-Core | Apache-2.0 | 华为推送官方示例调研。 | [official-sample-repos.md](docs/vendors/live-cards/_cross-vendor/official-sample-repos.md) |
| [D4vidDf/HyperBridge](https://github.com/D4vidDf/HyperBridge)，D4vidDf | Apache-2.0 | 小米通知桥接调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md)、[xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md)、[migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [abh80/smart-edge](https://github.com/abh80/smart-edge)，abh80 | MIT | 早期悬浮通知边缘条调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [cengiztoru/JetIsland_Dynamic-Island-Jetpack-Compose](https://github.com/cengiztoru/JetIsland_Dynamic-Island-Jetpack-Compose)，cengiztoru | Not verified | 通知浮窗与交互动效调研。原调研记录误写为 cengiztoru/JetIsland。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [Angel-Studio/MaterialYou-Dynamic-Island](https://github.com/Angel-Studio/MaterialYou-Dynamic-Island)，Angel-Studio | Not verified | 通知浮窗与交互动效调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [agupta07505/SmartIsland](https://github.com/agupta07505/SmartIsland)，agupta07505 | GPL-3.0 | 通知浮窗与交互动效调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [EvanKoe/expressive-cutout](https://github.com/EvanKoe/expressive-cutout)，EvanKoe | GPL-3.0 | 通知浮窗与交互动效调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [TheSerphh/NothingLand](https://github.com/sginit/NothingLand)，TheSerphh | MIT | 通知浮窗与交互动效调研。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [clearw5/Dynamic-Island.js](https://github.com/clearw5/Dynamic-Island.js)，clearw5 | Apache-2.0 | 网页通知动效对照。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [NoobDigital/react-native-dynamic-island](https://github.com/NoobDigital/react-native-dynamic-island)，NoobDigital | MIT | React Native 通知组件对照。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [MarcoZorn/lost-island](https://github.com/MarcoZorn/lost-island)，MarcoZorn | MIT | 桌面通知界面对照。 | [opensource-replicas.md](docs/vendors/live-cards/_cross-vendor/opensource-replicas.md) |
| [HONORDevelopers/suggestionskit-demo](https://github.com/HONORDevelopers/suggestionskit-demo)，HONORDevelopers | Apache-2.0 | 荣耀建议服务调研。 | [honor/REUSE.md](docs/vendors/live-cards/honor/REUSE.md) |
| [liasica/harmonyos-skills](https://github.com/liasica/harmonyos-skills)，liasica | MIT | 华为实时服务与推送调研。 | [huawei/REUSE.md](docs/vendors/live-cards/huawei/REUSE.md) |
| [HMS-Core/hms-push-serverdemo-java](https://github.com/HMS-Core/hms-push-serverdemo-java)，HMS-Core | Apache-2.0 | 华为实时服务与推送调研。 | [huawei/REUSE.md](docs/vendors/live-cards/huawei/REUSE.md)、[migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [yonglunyao/harmonyos-docs-fetcher](https://github.com/yonglunyao/harmonyos-docs-fetcher)，yonglunyao | Not verified | 华为实时服务与推送调研。 | [huawei/REUSE.md](docs/vendors/live-cards/huawei/REUSE.md) |
| [Ruyue-Kinsenka/Flyme-Live-Notification-Demo](https://github.com/Ruyue-Kinsenka/Flyme-Live-Notification-Demo)，Ruyue-Kinsenka | Not verified | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md)、[community-notes.md](docs/vendors/live-cards/meizu/community-notes.md)、[live-notification-api.md](docs/vendors/live-cards/meizu/live-notification-api.md) |
| [BryceWG/Pinme](https://github.com/BryceWG/Pinme)，BryceWG | Apache-2.0 | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [SoilZhu/ChillEast](https://github.com/SoilZhu/ChillEast)，SoilZhu | Not verified | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [photometro/guanji-app](https://github.com/photometro/guanji-app)，photometro | Not verified | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [AIXINJUELUOAI/Will-do](https://github.com/AIXINJUELUOAI/Will-do)，AIXINJUELUOAI | GPL-3.0 | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [YXMAX/OrderAgents](https://github.com/YXMAX/OrderAgents)，YXMAX | Not verified | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [Relianttt/lightxin](https://github.com/Relianttt/lightxin)，Relianttt | MIT | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [lightStarrr/starSchedule](https://github.com/lightStarrr/starSchedule)，lightStarrr | Apache-2.0 | 魅族 Flyme 实时通知调研。 | [meizu/REUSE.md](docs/vendors/live-cards/meizu/REUSE.md) |
| [chuk-development/Besser-Bahn](https://github.com/chuk-development/Besser-Bahn)，chuk-development | WTFPL | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [MukulBolt9/NowBrief](https://github.com/MukulBolt9/NowBrief)，MukulBolt9 | Not verified | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [YetAnotherBusDeveloper/yetanotherbusapp](https://github.com/YetAnotherBusDeveloper/yetanotherbusapp)，YetAnotherBusDeveloper | AGPL-3.0 | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [JoshAtticus/CompressorEdge](https://github.com/JoshAtticus/CompressorEdge)，JoshAtticus | MIT | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [Myxoz/SamsungNowbarProxy](https://github.com/Myxoz/SamsungNowbarProxy)，Myxoz | Not verified | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [488315/samsung_framework](https://github.com/488315/samsung_framework)，488315 | Not verified | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [488315/android_samsung_frameworks_base](https://github.com/488315/android_samsung_frameworks_base)，488315 | Not verified | 三星 Now Bar调研。 | [samsung/REUSE.md](docs/vendors/live-cards/samsung/REUSE.md) |
| [cameleonnbss/originos-toolkit](https://github.com/cameleonnbss/originos-toolkit)，cameleonnbss | MIT | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [lladlam/MeloX-Android](https://github.com/lladlam/MeloX-Android)，lladlam | GPL-3.0 | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [imwangwang/vivo-service](https://github.com/imwangwang/vivo-service)，imwangwang | Not verified | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md)、[community-notes.md](docs/vendors/live-cards/vivo/community-notes.md)、[realtime-capsule-api.md](docs/vendors/live-cards/vivo/realtime-capsule-api.md) |
| [imwangwang/vivo-apps](https://github.com/imwangwang/vivo-apps)，imwangwang | Not verified | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [fvhde/origin-isle](https://github.com/fvhde/origin-isle)，fvhde | Not verified | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [death34018-hue/AionsHome](https://github.com/death34018-hue/AionsHome)，death34018-hue | MIT | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [STAR-10086/ShuiKeBang](https://github.com/STAR-10086/ShuiKeBang)，STAR-10086 | MIT | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [2756826865/android-sms-forwarder](https://github.com/2756826865/android-sms-forwarder)，2756826865 | GPL-3.0 | vivo 原子岛调研。 | [vivo/REUSE.md](docs/vendors/live-cards/vivo/REUSE.md) |
| [D4vidDf/HyperIsland-ToolKit](https://github.com/D4vidDf/HyperIsland-ToolKit)，D4vidDf | Apache-2.0 | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [Mercury000/xiaoaiisland](https://github.com/Mercury000/xiaoaiisland)，Mercury000 | Not verified | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [kmod-midori/WearFocus](https://github.com/kmod-midori/WearFocus)，kmod-midori | Not verified | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [wxxsfxyzm/IslandRecorder](https://github.com/wxxsfxyzm/IslandRecorder)，wxxsfxyzm | GPL-3.0 | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [FrancoGiudans/Capsulyric](https://github.com/FrancoGiudans/Capsulyric)，FrancoGiudans | GPL-3.0 | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [C4RL-DANIEL/HyperNotify-Lab](https://github.com/C4RL-DANIEL/HyperNotify-Lab)，C4RL-DANIEL | Not verified | 小米焦点通知与超级岛调研。 | [xiaomi/REUSE.md](docs/vendors/live-cards/xiaomi/REUSE.md) |
| [cxxsheng/TiktokSource](https://github.com/cxxsheng/TiktokSource)，cxxsheng | Not verified | OPPO 系统与泛在服务调研候选。 | [oppo.md](docs/vendors/oem-open-source/oppo.md) |
| [meltingscales/com.snapchat.android](https://github.com/meltingscales/com.snapchat.android)，meltingscales | Not verified | OPPO 系统与泛在服务调研候选。 | [oppo.md](docs/vendors/oem-open-source/oppo.md) |
| [DroidDumps/oplus_ossi_dump](https://github.com/DroidDumps/oplus_ossi_dump)，DroidDumps | Not verified | OPPO 系统与泛在服务调研候选。 | [oppo.md](docs/vendors/oem-open-source/oppo.md) |
| [OPPO-OpenPlatform/physray_mp_sdk](https://github.com/OPPO-OpenPlatform/physray_mp_sdk)，OPPO-OpenPlatform | Not verified | OPPO 主题组件技术路线调研。 | [coloros-theme-component-dev.md](docs/vendors/widget-vendor-specs/oppo/coloros-theme-component-dev.md) |
| [FlymeOS/flyme-release](https://github.com/FlymeOS/flyme-release)，FlymeOS | Not verified | 魅族系统与多窗口调研候选。 | [meizu.md](docs/vendors/oem-open-source/meizu.md) |
| [Live-Block/Flyme-FreeForm](https://github.com/Live-Block/Flyme-FreeForm)，Live-Block | GPL-3.0 | 魅族系统与多窗口调研候选。 | [meizu.md](docs/vendors/oem-open-source/meizu.md) |
| [Mangi-11/FlymeFreeform](https://github.com/Mangi-11/Flyna)，Mangi-11 | GPL-3.0 | 魅族系统与多窗口调研候选。 | [meizu.md](docs/vendors/oem-open-source/meizu.md) |
| [DtHnAme/Mi-FreeForm](https://github.com/DtHnAme/Mi-FreeForm)，DtHnAme | Not verified | 魅族系统与多窗口调研候选。 | [meizu.md](docs/vendors/oem-open-source/meizu.md) |
| [coderstory/FlymeHelper](https://github.com/coderstory/FlymeHelper)，coderstory | Not verified | 魅族系统与多窗口调研候选。 | [meizu.md](docs/vendors/oem-open-source/meizu.md) |
| [ReChronoRain/HyperCeiler](https://github.com/ReChronoRain/HyperCeiler)，ReChronoRain | AGPL-3.0 | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [qqlittleice/MiuiHome](https://github.com/qqlittleice/MiuiHome)，qqlittleice | GPL-3.0 | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [Mods-Center/Miui_Launcher_Mod](https://github.com/Mods-Center/Miui_Launcher_Mod)（历史记录，未确认可访问），Mods-Center | GPL-3.0 | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [xzakota/HyperOShape](https://github.com/xzakota/HyperOShape)，xzakota | Not verified | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [wuyou-123/FocusNotifLyric](https://github.com/wuyou-123/FocusNotifLyric)，wuyou-123 | Apache-2.0 | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [leowalk0613/LyricFocus](https://github.com/leowalk0613/LyricFocus)，leowalk0613 | MIT | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [ghhccghk/HyperFocusNotifDemo](https://github.com/ghhccghk/HyperFocusNotifDemo)，ghhccghk | Not verified | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [L-aros/HyperFocus](https://github.com/L-aros/HyperFocus)，L-aros | MIT | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [ImKani/HyperOS3FocusRestore](https://github.com/ImKani/FocusRestore)，ImKani | GPL-3.0 | 小米桌面及焦点通知调研候选。 | [xiaomi.md](docs/vendors/oem-open-source/xiaomi.md) |
| [AppGalleryConnect/agc-template-market-harmonyos-demos](https://github.com/AppGalleryConnect/agc-template-market-harmonyos-demos)，AppGalleryConnect | Apache-2.0 | 华为服务卡片与示例调研候选。 | [huawei.md](docs/vendors/oem-open-source/huawei.md) |
| [minkiapps/HarmonyOS-Widget-Demo](https://github.com/minkiapps/HarmonyOS-Widget-Demo)，minkiapps | Not verified | 华为服务卡片与示例调研候选。 | [huawei.md](docs/vendors/oem-open-source/huawei.md) |
| [openharmony/applications_app_samples](https://github.com/openharmony/applications_app_samples)，openharmony | Not verified | 华为服务卡片与示例调研候选。 | [huawei.md](docs/vendors/oem-open-source/huawei.md) |

## 后台提醒可靠性调研

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [xzakota/HyperNotification](https://github.com/xzakota/HyperNotification)，xzakota | Apache-2.0 | `FocusUtils.kt`，协议、系统属性与内容提供者。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [wxxsfxyzm/InstallerX-Revived](https://github.com/wxxsfxyzm/InstallerX-Revived)，wxxsfxyzm | GPL-3.0 | `MiIslandNotificationBuilder.kt`，V3 通知描述方式。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [Aliothmoon/MAA-Meow](https://github.com/Aliothmoon/MAA-Meow)，Aliothmoon | AGPL-3.0 | `HyperOsFocusPublisher.kt`，V3 进度与结果显示。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [yusufyorunc/IslandKit](https://github.com/yusufyorunc/islandkit)，yusufyorunc | Not verified | 不同运行环境下的焦点通知字段。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [1812z/HyperCopy](https://github.com/1812z/HyperCopy)，1812z | Not verified | `MiuiSuperIslandNotification.kt`，V3 通知附加字段与操作。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [FoedusProgramme/Gramophone](https://github.com/FoedusProgramme/Gramophone)，FoedusProgramme | GPL-3.0 | `IsLandHelp.kt`，媒体通知的岛形展示。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [cwuom/NeriPlayer](https://github.com/cwuom/NeriPlayer)，cwuom | GPL-3.0 | `IsLandHelp.kt`，媒体焦点通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [xfqwdsj/Knowmad](https://github.com/xfqwdsj/Knowmad)，xfqwdsj | GPL-3.0 | `ClassProgress.kt`，课程状态、地点与进度。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [ybhgl/Reminder](https://github.com/ybhgl/Reminder)，ybhgl | GPL-3.0 | 普通通知、实时通知与岛形展示的回退策略。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [XomaDev/MIUI-Autostart](https://github.com/XomaDev/MIUI-Autostart)，XomaDev | MIT | 旧 MIUI 属性检测。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [judemanutd/AutoStarter](https://github.com/judemanutd/AutoStarter)，judemanutd | MIT | 自启动设置页跳转失败时的回退策略。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [ankidroid/Anki-Android](https://github.com/ankidroid/Anki-Android)，ankidroid | GPL-3.0 | MIUI 设置页的多种跳转方式。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [ywwynm/EverythingDone](https://github.com/ywwynm/EverythingDone)，ywwynm | GPL-3.0 | 通知渠道、闹钟、电池和自启动诊断。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [cdz-hy/LiteTask](https://github.com/cdz-hy/LiteTask)，cdz-hy | MIT | 精确闹钟、通知与 MIUI AppOps。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [easychen/PushDeer](https://github.com/easychen/pushdeer)，easychen | Not verified | MiPush 注册与注册标识。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [GetStream/stream-android-push](https://github.com/GetStream/stream-android-push)，GetStream | Not verified | 小米推送令牌注册与委托。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [aliyun/alicloud-android-demo](https://github.com/aliyun/alicloud-android-demo)，aliyun | Not verified | MiPush 注册标识示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [michaelbel/LiveUpdateNotifications](https://github.com/michaelbel/LiveUpdateNotifications)，michaelbel | Not verified | Live Update API 示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [iVamsi/Live-Notifications-Demo](https://github.com/iVamsi/Live-Notifications-Demo)，iVamsi | MIT | 实时通知示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [NicosNicolaou16/Live_Update_Notifcation_Android](https://github.com/NicosNicolaou16/Live_Update_Notifcation_Android)，NicosNicolaou16 | Apache-2.0 | 实时更新示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [gkhnakbs/GALiveNotification](https://github.com/gkhnakbs/GALiveNotification)，gkhnakbs | MIT | 实时通知示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [KaushalVasava/LiveUpdateNotification](https://github.com/KaushalVasava/LiveUpdateNotification)，KaushalVasava | Not verified | 进度与实时通知示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [tiann/KernelSU](https://github.com/tiann/KernelSU)，tiann | GPL-3.0 | 系统权限与服务的边界。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [oasisfeng/island](https://github.com/oasisfeng/island)，oasisfeng | Apache-2.0 | 配置与后台管理。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [guolindev/giffun](https://github.com/guolindev/giffun)，guolindev | Apache-2.0 | Android 生命周期与通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [nekomangaorg/Neko](https://github.com/nekomangaorg/Neko)，nekomangaorg | Apache-2.0 | 后台通知路径。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [SuperMonster003/AutoJs6](https://github.com/SuperMonster003/AutoJs6)，SuperMonster003 | MPL-2.0 | 后台自动化流程。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [SagerNet/sing-box-for-android](https://github.com/SagerNet/sing-box-for-android)，SagerNet | Not verified | 前台服务与通知生命周期。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [princekin-f/EasyFloat](https://github.com/princekin-f/EasyFloat)，princekin-f | Apache-2.0 | 悬浮窗与服务的边界。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [Zackratos/UltimateBarX](https://github.com/Zackratos/UltimateBarX)，Zackratos | Apache-2.0 | System UI 集成参考。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [caiyonglong/MusicLake](https://github.com/caiyonglong/MusicLake)，caiyonglong | Apache-2.0 | 媒体进度通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [DSAppTeam/PanelSwitchHelper](https://github.com/DSAppTeam/PanelSwitchHelper)，DSAppTeam | Apache-2.0 | Android 界面与生命周期。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [jd1378/otphelper](https://github.com/jd1378/otphelper)，jd1378 | AGPL-3.0 | 低频提醒实践。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [AndroidCSOfficial/android-code-studio](https://github.com/AndroidCSOfficial/android-code-studio)，AndroidCSOfficial | GPL-3.0 | Android 服务与通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [IReaderorg/IReader](https://github.com/IReaderorg/IReader)，IReaderorg | Apache-2.0 | 后台通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [DimensionDev/Flare](https://github.com/flaresocialapp/Flare)，DimensionDev | AGPL-3.0 | 后台服务与通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [appdevforall/CodeOnTheGo](https://github.com/appdevforall/CodeOnTheGo)，appdevforall | GPL-3.0 | Android 后台执行流程。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [Pool-Of-Tears/Myne](https://github.com/Pool-Of-Tears/Myne)，Pool-Of-Tears | Apache-2.0 | 通知与后台执行。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [easybangumiorg/EasyBangumi](https://github.com/easybangumiorg/EasyBangumi)，easybangumiorg | GPL-3.0 | 通知调度。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [xiaowine/Lyric-Getter](https://github.com/xiaowine/Lyric-Getter)，xiaowine | Apache-2.0 | 小米实时通知字段。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [xfqwdsj/IAmNotADeveloper](https://github.com/xfqwdsj/IAmNotADeveloper)，xfqwdsj | MIT | 厂商通知字段。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [syncthing/syncthing-android](https://github.com/syncthing/syncthing-android)，syncthing | MPL-2.0 | 常驻服务行为。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [videolan/vlc-android](https://github.com/videolan/vlc-android)，videolan | GPL-2.0 | 媒体前台服务生命周期。原调研记录误写为 vodafone/vlc-android。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [bitfireAT/davx5-ose](https://github.com/bitfireAT/davx5-ose)，bitfireAT | GPL-3.0 | 后台同步。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [signalapp/Signal-Android](https://github.com/signalapp/Signal-Android)，signalapp | AGPL-3.0 | 通知渠道与日志隐私。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| signalapp/Signal-Chat-Backup（历史地址未确认），signalapp | Not verified | 后台服务与通知。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [openMF/mifos-mobile](https://github.com/openMF/mifos-mobile)，openMF | MPL-2.0 | 标准通知。原调研记录误写为 mifosio/mifos-mobile。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [HMS-Core/hms-push-serverdemo-go](https://github.com/HMS-Core/hms-push-serverdemo-go)，HMS-Core | Apache-2.0 | 服务端推送配置。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [HMS-Core/hms-push-serverdemo-php](https://github.com/HMS-Core/hms-push-serverdemo-php)，HMS-Core | Apache-2.0 | 服务端推送配置。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [HMS-Core/hms-push-serverdemo-python](https://github.com/HMS-Core/hms-push-serverdemo-python)，HMS-Core | Not verified | 服务端推送配置。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [MEIZUPUSH/PushDemo](https://github.com/MEIZUPUSH/PushDemo)，MEIZUPUSH | Not verified | Meizu Push SDK。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [Luomingbear/Push](https://github.com/Luomingbear/Push)，Luomingbear | Not verified | 厂商推送示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [Marafon228/Push](https://github.com/Marafon228/Push)，Marafon228 | Not verified | 厂商推送示例。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [ahmedelfateh/huawei_pushkit](https://github.com/ahmedelfateh/huawei_pushkit)，ahmedelfateh | Apache-2.0 | Huawei PushKit。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| miosegit/MiPushSDK（历史地址未确认），miosegit | Not verified | MiPush SDK。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |
| [nextcloud/talk-android](https://github.com/nextcloud/talk-android)，nextcloud | Not verified | 推送与后台任务。 | [migration-cource-reminder-reliability.md](docs/architecture/migration-cource-reminder-reliability.md) |

## 教务协议调研补充

| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |
| --- | --- | --- | --- |
| [sunjingquan/jianghaidai-release](https://github.com/sunjingquan/jianghaidai-release)，sunjingquan | Not verified | 江苏海洋大学教务协议调研候选，含间接或否定性证据。 | [jou-cross-verify-2026-09-09/attribution-candidates.json](docs/history/jou-cross-verify-2026-09-09/attribution-candidates.json) |
| [yv1ing/AHU-QQbot](https://github.com/yv1ing/AHU-QQbot)，yv1ing | Not verified | 安徽大学教务协议调研候选，含间接或否定性证据。 | [ahu-cross-verify-2026-09-06/attribution-candidates.json](docs/history/ahu-cross-verify-2026-09-06/attribution-candidates.json) |
| [Tonyseth/AHU-IC-Design-personal-Repository](https://github.com/Tonyseth/AHU-IC-Design-personal-Repository)，Tonyseth | Not verified | 安徽大学教务协议调研候选，含间接或否定性证据。 | [ahu-cross-verify-2026-09-06/attribution-candidates.json](docs/history/ahu-cross-verify-2026-09-06/attribution-candidates.json) |
| [yoki-Clark/AHU_card_records](https://github.com/yoki-Clark/AHU_card_records)，yoki-Clark | Not verified | 安徽大学教务协议调研候选，含间接或否定性证据。 | [ahu-cross-verify-2026-09-06/attribution-candidates.json](docs/history/ahu-cross-verify-2026-09-06/attribution-candidates.json) |
| [Fangnan700/AHU-QQbot](https://github.com/Fangnan700/AHU-QQbot)，Fangnan700 | Not verified | 安徽大学教务协议调研候选，含间接或否定性证据。 | [ahu-cross-verify-2026-09-06/attribution-candidates.json](docs/history/ahu-cross-verify-2026-09-06/attribution-candidates.json) |
| xiangwentao666/ECSA-Thu（历史地址未确认），xiangwentao666 | Not verified | 清华大学教务协议调研候选，含间接或否定性证据。 | [wakeup-parity-thu-2026-10-06/attribution-candidates.json](docs/history/wakeup-parity-thu-2026-10-06/attribution-candidates.json) |
| [q1123421666/jxutcm](https://github.com/q1123421666/jxutcm)，q1123421666 | Not verified | 江西中医药大学教务协议调研候选，含间接或否定性证据。 | [jxutcm-cross-verify-2026-09-19/attribution-candidates.json](docs/history/jxutcm-cross-verify-2026-09-19/attribution-candidates.json) |
| [Wenswell/jxutcm-net-auto-click](https://github.com/Wenswell/jxutcm-net-auto-click)，Wenswell | Not verified | 江西中医药大学教务协议调研候选，含间接或否定性证据。 | [jxutcm-cross-verify-2026-09-19/attribution-candidates.json](docs/history/jxutcm-cross-verify-2026-09-19/attribution-candidates.json) |
| [iihcy/JXUTCM_DAS](https://github.com/iihcy/JXUTCM_DAS)，iihcy | Not verified | 江西中医药大学教务协议调研候选，含间接或否定性证据。 | [jxutcm-cross-verify-2026-09-19/attribution-candidates.json](docs/history/jxutcm-cross-verify-2026-09-19/attribution-candidates.json) |
| [iihcy/JXUTCM_BestFeature](https://github.com/iihcy/JXUTCM_BestFeature)，iihcy | Not verified | 江西中医药大学教务协议调研候选，含间接或否定性证据。 | [jxutcm-cross-verify-2026-09-19/attribution-candidates.json](docs/history/jxutcm-cross-verify-2026-09-19/attribution-candidates.json) |
| [yinwoods/Fuck-BUAA-JiaoWu-Anyway](https://github.com/yinwoods/Fuck-BUAA-JiaoWu-Anyway)，yinwoods | GPL-3.0 | 北京航空航天大学教务协议调研候选，含间接或否定性证据。 | [buaa-cross-verify-2026-09-06/attribution-candidates.json](docs/history/buaa-cross-verify-2026-09-06/attribution-candidates.json) |
| [xunux/WeixinScoreGetter](https://github.com/xunux/WeixinScoreGetter)，xunux | Not verified | 北京航空航天大学教务协议调研候选，含间接或否定性证据。 | [buaa-cross-verify-2026-09-06/attribution-candidates.json](docs/history/buaa-cross-verify-2026-09-06/attribution-candidates.json) |
| [SE2020-TopUnderstanding/BUAA-Campus-Tools-Frontend](https://github.com/SE2020-TopUnderstanding/BUAA-Campus-Tools-Frontend)，SE2020-TopUnderstanding | Not verified | 北京航空航天大学教务协议调研候选，含间接或否定性证据。 | [buaa-cross-verify-2026-09-06/attribution-candidates.json](docs/history/buaa-cross-verify-2026-09-06/attribution-candidates.json) |
| [LabiKyo/buaa-jwgl-evaluator](https://github.com/LabiKyo/buaa-jwgl-evaluator)，LabiKyo | Not verified | 北京航空航天大学教务协议调研候选，含间接或否定性证据。 | [buaa-cross-verify-2026-09-06/attribution-candidates.json](docs/history/buaa-cross-verify-2026-09-06/attribution-candidates.json) |
| [wyx-1236/BUAA-Java-ACP](https://github.com/wyx-1236/BUAA-Java-ACP)，wyx-1236 | Not verified | 北京航空航天大学教务协议调研候选，含间接或否定性证据。 | [buaa-cross-verify-2026-09-06/attribution-candidates.json](docs/history/buaa-cross-verify-2026-09-06/attribution-candidates.json) |
| [GarytheNoob/hku-timetable-exporter](https://github.com/GarytheNoob/hku-timetable-exporter)，GarytheNoob | MIT | 香港高校个人课表导出流程调研。 | [twhkmo-adapt-survey.md](docs/twhkmo-adapt-survey.md) |
| [TOHgoto/cuhk-timetable-exporter](https://github.com/TOHgoto/cuhk-timetable-exporter)，TOHgoto | MIT | 香港高校个人课表导出流程调研。 | [twhkmo-adapt-survey.md](docs/twhkmo-adapt-survey.md) |
| [minervaclient/minervaclient](https://github.com/minervaclient/minervaclient)，minervaclient | BSD-2-Clause | Banner 个人课表与教务页面结构调研。 | [overseas-adapt-survey-part1.md](docs/overseas-adapt-survey-part1.md) |
| [Glavin001/Self-Service](https://github.com/Glavin001/Self-Service)，Glavin001 | MIT | Banner 个人课表与教务页面结构调研。 | [overseas-adapt-survey-part1.md](docs/overseas-adapt-survey-part1.md) |
| [ralacher/banner-notifications](https://github.com/ralacher/banner-notifications)，ralacher | MIT | Banner 个人课表与教务页面结构调研。 | [overseas-adapt-survey-part1.md](docs/overseas-adapt-survey-part1.md) |
| [tleilax/studip-trunk](https://github.com/tleilax/studip-trunk)，tleilax | GPL-2.0 | Stud.IP 课程表接口及客户端调研。 | [overseas-adapt-survey-part2.md](docs/overseas-adapt-survey-part2.md) |
| [nod3zer0/studip-docs-translated](https://github.com/nod3zer0/studip-docs-translated)，nod3zer0 | Not verified | Stud.IP 课程表接口及客户端调研。 | [overseas-adapt-survey-part2.md](docs/overseas-adapt-survey-part2.md) |
| [tareksander/Stud.IP-App](https://github.com/tareksander/Stud.IP-App)，tareksander | GPL-3.0 | Stud.IP 课程表接口及客户端调研。 | [overseas-adapt-survey-part2.md](docs/overseas-adapt-survey-part2.md) |
| [elan-ev/StudIPAndroidApp](https://github.com/elan-ev/StudIPAndroidApp)，elan-ev | GPL-3.0 | Stud.IP 课程表接口及客户端调研。 | [overseas-adapt-survey-part2.md](docs/overseas-adapt-survey-part2.md) |
| [RedstoneMedia/stud-ip-scraper](https://github.com/RedstoneMedia/stud-ip-scraper)，RedstoneMedia | GPL-3.0 | Stud.IP 课程表接口及客户端调研。 | [overseas-adapt-survey-part2.md](docs/overseas-adapt-survey-part2.md) |
| [Kelejun/XATUHelper](https://github.com/Kelejun/XATUHelper)，Kelejun | All rights reserved | 超星综合教务课表接口路径与参数核对，未复制代码。 | [jw-chaoxing-student-endpoints-2026-12-28.md](docs/jw-chaoxing-student-endpoints-2026-12-28.md) |
| [HaoZai000/edu-ai-dock](https://github.com/HaoZai000/edu-ai-dock)，HaoZai000 | No license declared | 超星综合教务课表接口路径与参数核对，未复制代码。 | [jw-chaoxing-student-endpoints-2026-12-28.md](docs/jw-chaoxing-student-endpoints-2026-12-28.md) |
| [tabew/hbut-jw-bot-plugin](https://github.com/tabew/hbut-jw-bot-plugin)，tabew | GPL-3.0 | 超星综合教务课表接口路径与参数核对，未复制代码。 | [jw-chaoxing-student-endpoints-2026-12-28.md](docs/jw-chaoxing-student-endpoints-2026-12-28.md) |
| [annoc/AISchedule](https://github.com/annoc/AISchedule)，annoc | Apache-2.0 | 超星综合教务课表接口路径与参数核对，未复制代码。 | [jw-chaoxing-student-endpoints-2026-12-28.md](docs/jw-chaoxing-student-endpoints-2026-12-28.md) |

## 厂商与平台资料

[完整平台资料引用索引](docs/attribution-audit/platform-sources.md)逐条链接到现有仓库中的研究记录，覆盖 Android、Apple、华为、荣耀、小米、OPPO、一加、realme、vivo、魅族、三星及相关社区资料。索引保留历史出处，不宣称所有页面目前可访问。

[液态玻璃原始研究来源](docs/attribution-audit/glass-research-sources.md)保留 Apple 设计指导、AOSP 模糊处理与 Kyant 文档。

[后台提醒调研](docs/architecture/migration-cource-reminder-reliability.md)还记录了下列简称，原始资料不足以确定唯一仓库或许可。感谢这些项目的维护者。

LinkSheet、Fankes、NewPipe、tusky、kdeconnect、osmand、organicmaps、libretorrent、droid-ify、MiPushFramework

## 随包保留的许可与声明

以下文件位于 Android assets 中，随应用分发。SleepDown 第三方声明保留上游原文，描述的是上游项目的依赖范围，不表示 Sleepy 引入了其中的全部依赖。

- [FLClash-GPL-3.0.txt](app/src/main/assets/third_party/notices/FLClash-GPL-3.0.txt)
- [Flutter-BSD-3-Clause.txt](app/src/main/assets/third_party/notices/Flutter-BSD-3-Clause.txt)
- [Kyant-Backdrop-Apache-2.0.txt](app/src/main/assets/third_party/notices/Kyant-Backdrop-Apache-2.0.txt)
- [NexioSchedule-AGPL-3.0.txt](app/src/main/assets/third_party/notices/NexioSchedule-AGPL-3.0.txt)
- [SleepDown-LICENSE.md](app/src/main/assets/third_party/notices/SleepDown-LICENSE.md)
- [SleepDown-THIRD_PARTY_NOTICES.md](app/src/main/assets/third_party/notices/SleepDown-THIRD_PARTY_NOTICES.md)
- [ChinaGeoJson-LICENSE.txt](app/src/main/assets/third_party/ChinaGeoJson-LICENSE.txt)
- [NLSC-NOTICE.txt](app/src/main/assets/third_party/NLSC-NOTICE.txt)
- [LICENSE-MIT.txt](app/src/main/assets/third_party/shiguang/LICENSE-MIT.txt)

更多出处见 [Kyant 模块](third-party/kyant-backdrop/README.md)、[FLClash 许可](third-party/notices/FLClash-GPL-3.0.txt)和[地理数据出处](app/src/main/assets/school_city_boundaries.source.json)。
