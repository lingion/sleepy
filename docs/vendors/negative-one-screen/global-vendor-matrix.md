# 全球 Android 厂商负一屏能力矩阵（2026-09）

> 抓取时间：2026-09-19
> 抓取原则：优先厂商官方 developer.* / Android 官方；查无公开协议的显式记录，不编造私有字段。
> 目的：把 Android APK 一侧能直接做的负一屏/小组件兼容能力落到本地决策面，避免向任何无公开协议的品牌伪造私有 meta-data。

## 接入方式三档

| 等级 | 含义 | 谁属于这一档 |
|---|---|---|
| A — APK 自助 | 单方面修改 manifest / 资源 / 渲染管线即可生效 | Pixel、Samsung、Sony、Motorola、ASUS、Lenovo、HMD、Nokia、Nothing、TECNO、Infinix、itel、ZTE、TCL、Sharp、Fujitsu、Panasonic、Kyocera、CAT、Unihertz、Doogee、Ulefone、Blackview 等 AOSP 兼容阵营 |
| B — APK 自助 + 商务/审核加分 | 基础靠 APK 声明；扩展（原子组件、推荐位、SmartDock 等）需要厂商白名单或商店审核 | vivo、小米、OPPO（一部分 Pantanal UPK）、Honor（一部分 MagicOS 卡片）、Huawei EMUI/HarmonyOS NEXT 之前的 AppWidget |
| C — 平台层，不能由 APK 替代 | 需厂商独立生态或 HAP/Snapdragon Spaces / HarmonyOS 元服务 | Huawei HarmonyOS NEXT 服务卡、Snapdragon Spaces 3D 入口、各厂商快应用 / 米卡 / MagiCard 等品牌卡片生态 |

## Sleepy 的标准 AppWidget 实现

以下内容按 2026-12-27 的仓库源码核对。上表保留 2026 年 9 月的厂商调研口径。

- 标准 AppWidget 接收器共 15 个，分为今日、双日、周列表、周视图和周网格五个家族。
- 三档尺寸 2×2 / 4×2 / 4×4
- `targetCellWidth/Height` 与 `resizeMode="horizontal|vertical"`
- `initialLayout` / `previewLayout` / `previewImage`
- 完整本地化 description（values / values-en / values-es / values-ja / values-zh-rCN / values-zh-rTW）
- 无数据状态引导页（`widget_create_schedule`）
- 添加时不强制打开配置页（未声明 `android:configure`）
- `updatePeriodMillis=0` + `WidgetUpdateWorker` 15 min 兜底

小米与 vivo 也使用标准路径。[应用清单](../../../app/src/main/AndroidManifest.xml)未声明 `miuiWidget*`、`miui.appwidget.action.APPWIDGET_UPDATE` 或 vivo 原子组件元数据。应用内的小组件与实时通知使用不同的系统接口。

## 显式不做（B/C 级不能 APK 替代）

- vivo 原子组件平台审核
- 小米 widget.xiaomi.com 商店审核 / 推荐位 / 小爱建议商业化
- 小米 `:widgetProvider` 独立进程 ≤35M（需要架构级拆分，与 Room 直读冲突）
- OPPO Pantanal UPK / 泛在服务商务授权
- Huawei HarmonyOS NEXT 服务卡（独立生态，需新增独立 HAP 仓库）
- 荣耀 YOYO 商务白名单 / MagicOS 卡片
- 魅族 Aicy 接入（无任何公开协议）
- Snapdragon Spaces 3D 入口 / 各厂商快应用

## 如何核对实现

| 核对项 | 依据 |
|---|---|
| 注册的 15 个接收器、刷新范围、添加入口和图库分组 | [变体列表](../../../app/src/main/java/com/lingion/sleepy/widget/WidgetVariantInfo.kt)和 [WidgetRegistryTest](../../../app/src/test/java/com/lingion/sleepy/widget/WidgetRegistryTest.kt) |
| 不声明 `android:configure`，保留 `reconfigurable`，仅用于主屏幕 | [WidgetInfoXmlContractTest](../../../app/src/test/java/com/lingion/sleepy/widget/WidgetInfoXmlContractTest.kt) |
| 选择器预览布局和预览图显示相同内容 | [WidgetPreviewFacesContractTest](../../../app/src/test/java/com/lingion/sleepy/widget/WidgetPreviewFacesContractTest.kt) |
| 变体尺寸、初始加载提示、RemoteViews 布局及小米和 vivo 私有声明限制 | [WidgetInfoXmlContractTest](../../../app/src/test/java/com/lingion/sleepy/widget/WidgetInfoXmlContractTest.kt) |

平台通用规则见 Android 的 [AppWidget 概览](https://developer.android.com/develop/ui/views/appwidgets/overview)、[预览规范](https://developer.android.com/develop/ui/views/appwidgets/previews)和 [AppWidgetProvider API](https://developer.android.com/reference/android/appwidget/AppWidgetProvider)。启动器裁剪、后台刷新和厂商私有入口仍需[逐机验证](device-verification-matrix.md)。
