# 负一屏设备验证矩阵

> 下表记录 2026 年 9 月的设备与镜像核验结果。当时 APK 注册了 13 个小组件，当前源码注册 15 个。历史结论仅覆盖当时的版本。当前实现见[能力矩阵](global-vendor-matrix.md)。

## 状态定义

| 状态 | 含义 |
|---|---|
| `verified` | 在表中记录的设备或镜像上，所测试版本通过了当时的注册和广播检查。 |
| `static-verified` | 公共 Android AppWidget XML、Manifest、渲染和 JVM 契约通过，但没有对应厂商设备证据。|
| `platform-bound` | 私有负一屏卡片需要厂商平台、商店或独立生态，不能由 APK 单方面完成。|
| `pending-device` | 有标准 APK 路径，但当前没有对应设备/镜像证据。|

## 历史证据（2026-09）

| 厂商/生态 | APK 路径 | 状态 | 证据 |
|---|---|---|---|
| Google Pixel / AOSP | 标准 AppWidget | `verified` | Android Emulator 三档: API 33 (`TE1A.220922.034`) / API 34 (`UE1A.230829.036.A1`) / API 35 (`AE3A.240806.019`); 三台全部 `verify_widget_device.sh` PASS 且 13 个唯一 provider 注册; API 35 上 `setWidgetPreview()` 实调 13 次返回 0 + logcat `REGISTERED(count=13)`; API 34 上 registrar 按契约返回 `UNSUPPORTED_API` 走 XML 回退 |
| OPPO / ColorOS | 标准 AppWidget；Pantanal 另需授权 | `static-verified` | 标准契约 + 已有 OPPO 实机渲染证据；本轮未连接 OPPO 设备 |
| Samsung / One UI | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 Samsung 设备证据 |
| Xiaomi / HyperOS | 当时声明 AppVault 扩展，现使用标准 AppWidget | `pending-device` | 缺 Xiaomi 设备证据 |
| vivo / OriginOS | 当时声明原子组件扩展，现使用标准 AppWidget | `pending-device` | 缺 vivo 设备证据 |
| HONOR / MagicOS | 标准 AppWidget；MagicOS 卡片另需授权 | `pending-device` | 公共 Android 契约；缺 HONOR 设备证据 |
| Huawei EMUI | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 Huawei 设备证据 |
| Huawei HarmonyOS NEXT | 原生服务卡 HAP/ArkTS | `platform-bound` | Android APK 不替代该生态 |
| Sony Xperia | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 Sony 设备证据 |
| Motorola / Lenovo | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 Motorola/Lenovo 设备证据 |
| ASUS | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 ASUS 设备证据 |
| Nothing | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 Nothing 设备证据 |
| HMD / Nokia | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺 HMD/Nokia 设备证据 |
| TECNO / Infinix / itel | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺设备证据 |
| ZTE / TCL / Sharp / Fujitsu / Panasonic / Kyocera | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺设备证据 |
| CAT / Unihertz / DOOGEE / Ulefone / Blackview | 标准 AppWidget | `pending-device` | 公共 Android 契约；缺设备证据 |
| Meizu / Flyme | 标准 AppWidget；Aicy 私有协议未公开 | `pending-device` | 公共 Android 契约；缺 Meizu 设备证据 |
| Snapdragon Spaces | 独立 XR 平台 | `platform-bound` | Android APK 不替代该生态 |

## 本机测试资产盘点（2026-09-19）

- 已安装 AVD：`sleepy_test`（API 33）、`sleepy_test_14`（API 34）、`sleepy_test_15`（API 35），均为 Google Pixel 5 profile、`default/x86_64` 官方 AOSP 镜像（sdkmanager 官方源下载，非第三方）。
- 本机没有 Samsung、Xiaomi、vivo、HONOR、Huawei、Sony、Motorola 等 OEM system image，也没有对应真机连接。
- 新增验证记录时，请注明 APK 版本、系统、启动器和实际检查的变体，并保存输出。

## 复核新版本

[旧版设备检查脚本](../../../tools/verify_widget_device.sh)固定要求 13 个 provider 和小米曝光刷新广播。当前 APK 注册 15 个 provider，未声明该广播，直接运行旧脚本会误报。

可先用以下只读命令查看标准更新入口和系统登记的小组件。调试包的包名为 `com.lingion.sleepy.debug`。

```sh
adb shell dumpsys package com.lingion.sleepy
adb shell dumpsys appwidget
```

将实际注册情况与[应用清单](../../../app/src/main/AndroidManifest.xml)及[变体列表](../../../app/src/main/java/com/lingion/sleepy/widget/WidgetVariantInfo.kt)对照。预览、添加、缩放和刷新还需在目标启动器上逐项确认。
