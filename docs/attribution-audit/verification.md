# 引用与致谢核对记录

2026-12-29 以 [f0c0a615](https://github.com/lingion/sleepy/commit/f0c0a615) 为基线核对[来源清单](../../app/src/main/assets/ATTRIBUTIONS.json)。应用的[关于页](../../app/src/main/java/com/lingion/sleepy/ui/screen/mine/AboutScreen.kt)打开[官网开源声明](https://sleepy.is-my.app/licenses/)。仓库内完整列表见[引用来源与致谢](../../ACKNOWLEDGEMENTS.md)。

## 核对范围

- 逐项检查清单中的来源、分组、本地证据路径和上游地址。研究候选保留引用时的项目名和作者。FlClash、GlassDock、Flare、FlymeFreeform、OkHttp 和 Okio 的链接已跟随上游迁移。三条未确认的旧地址保留在清单供追溯，正文仅展示原名。Mods-Center/Miui_Launcher_Mod 有历史页面记录，本轮未能直接打开。
- 对照 [Gradle 版本目录](../../gradle/libs.versions.toml)、各模块构建文件、[采集器 go.mod](../../tools/sleepy-collector/go.mod) 和 [Python 脚本](../../scripts/) 核对依赖。清单按项目归并，包含直接依赖、构建与测试工具和明确引用的间接依赖。完整传递依赖树随构建配置变化。
- [课表拖拽](../../app/src/main/java/com/lingion/sleepy/ui/component/FloatOccurrence.kt)使用 Lawnchair 的吸附逻辑。[节假日读取地址](../../app/src/main/java/com/lingion/sleepy/util/HolidayManager.kt)与 [holiday-calendar 上游说明](https://github.com/cg-zhou/holiday-calendar/blob/main/README.md)中的 CN 数据路径一致。
- 教务来源按[解析器声明](../../app/src/main/assets/PARSERS_NOTICE.json)、[拾光脚本清单](../../app/src/main/assets/third_party/shiguang/manifest.json)、[历史致谢](legacy-credits.json)和各批次研究记录核对。厂商研究另有[平台资料索引](platform-sources.md)，已清理重复链接、示例参数和误附在网址后的正文。
- 核对随包许可与声明的 SHA-256，并比较临时导出的官网文件。原文包括玻璃相关许可与第三方声明、拾光 MIT 许可、ChinaGeoJson 许可和 NLSC 声明。上游声明所列的全部依赖仅适用于对应上游。

## 拖拽与脚本来源

[课表网格](../../app/src/main/java/com/lingion/sleepy/ui/component/CourseTableView.kt)和[翻页判定](../../app/src/main/java/com/lingion/sleepy/ui/component/FloatDragGeometry.kt)记录了 Lawnchair 与 Launcher3 的行为来源。核对时 Lawnchair 的 [CellLayout.java](https://github.com/LawnchairLauncher/lawnchair/blob/16-dev/src/com/android/launcher3/CellLayout.java) 和 [Workspace.java](https://github.com/LawnchairLauncher/lawnchair/blob/16-dev/src/com/android/launcher3/Workspace.java) 均标注 Copyright (C) 2008 The Android Open Source Project 和 Apache-2.0。此处仅记录这两个文件的声明，原移植修订未固定。

拾光脚本清单共有 265 个学校条目，涉及 282 个不同的脚本路径，均与 Git 中保存的文件及其 SHA-256 对应。本次 Windows 工作区中有 13 个脚本使用 CRLF，直接按工作区字节校验时与清单不同。逐个核对 Git 原文和换行差异后确认，差异仅限换行符。[2026 年 10 月的批次台账](../shiguang-batch-gate-2026-10-27/ledger.md)统计的是当时的 264 校。

## 维护与检查

在仓库根目录执行以下命令。测试会在临时目录验证官网导出，无需本地网站仓库。

```sh
python scripts/generate_attributions.py
python scripts/generate_attributions.py --check
python scripts/test_attributions.py
```

如需更新网站仓库，将下列路径换成实际的 sleepy-site 工作目录。导出只写入该目录，不会发布网站。

```sh
python scripts/export_licenses.py --site /path/to/sleepy-site
python scripts/export_licenses.py --site /path/to/sleepy-site --check
```

## 核验边界

清单日期表示本地核对基线。外部页面可能迁移或失效，历史许可记录也可能对应旧修订。本轮未逐个重新审计上游全部版本或访问每条厂商资料。Signal-Chat-Backup、miosegit/MiPushSDK 和 ECSA-Thu 的原地址仍未确认，未用同名项目替换。

[玻璃模块记录](glass-research-sources.md)区分 Kyant、SleepDown、FLClash、Flutter 和 Glasmio。SleepDown 的等价源修订见 [UPSTREAM.json](../../third-party/kyant-backdrop/UPSTREAM.json)，历史获取修订未知，定制部分分发许可兼容性尚未确认。[地理数据来源](../../app/src/main/assets/school_city_boundaries.source.json)仍将 DataV 数据再分发授权列为未确认。
