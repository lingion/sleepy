# Sleepy v1.1.0

Widgets can now be styled per instance, schedules can be shared as encrypted web previews, and this release fixes course editing, settings navigation, and week changes.

## What's New

### Per-widget appearance controls

Each of the 15 registered widget variants can now have its own background opacity and color. Widgets follow the app theme by default; you can also choose a preset or custom color and preview it while editing. Today and Two-Day widgets also let you choose between course bars and color markers and show or hide the remaining-course capsule. The per-instance background opacity control originated in contributor @PE884818's Today-widget implementation (PR #505); this release carries that original commit forward and extends the appearance controls to every widget variant (PR #510).

### Encrypted timetable web previews

Create a web-preview link from the schedule share sheet or export page. The timetable data is compressed and encrypted with AES-128-GCM before it goes into the link. The URL carries an encoded token, not readable timetable text. Open the link in a browser to preview the shared timetable.

### Restore automatic group colors

If you have assigned a custom group color to a course, you can now restore its default automatic color from the course editor. The change is applied when you save the course; leaving without saving discards the draft.

## Improvements and Fixes

- **Smoother week navigation.** Gesture-based week changes now synchronize the selected week after the page transition settles. Arrow navigation uses a 300 ms easing animation without the old edge stretch.
- **Cross-week dragging survives a cancelled page turn.** A course card stays with your finger while crossing a week boundary. If the edge gesture is cancelled, the floating card returns to its original position so you can keep dragging.
- **Course action menus no longer get clipped.** Long-press menus measure their full button width before expanding. In the rightmost visible course column, the edit and delete actions are stacked vertically to stay inside the column.
- **Widget editor preview stays in view.** The live widget preview now appears above its editing controls.
- **Settings are easier to scan.** The Mine page groups its entries under Appearance & Display, Reminders & Schedule, General & Data, and About, with a status summary for each group. The 29 Schedule Display controls now use expandable sections, with shared explanations kept in one place. Subpages also share consistent top-bar and scrolling behavior.
- Opening an existing period table now shows an "Edit period table" title. The About page no longer repeats its "Version information" heading.

## Known Limitations

- Widget appearance has not been verified across a physical-launcher matrix covering different wallpapers, launchers, and device sizes. Actual rendering can vary by launcher and Android version.
- Opening a web-preview link requires a browser and an internet connection.

## Verification

- Mainline baseline includes PR #518, #519, #520, #521, #522, #523, #524, #525, #526, #527, #528, #529, #530, #531, #510, and #533.
- The tag-triggered Release workflow reruns unit tests, builds production-signed APKs, verifies their signing certificates against the release keystore, and attaches `sha256sums.txt`.
- Release version: `versionName 1.1.0`, `versionCode 10100`, derived from tag `v1.1.0`.
- APK SHA-256 values are listed in `sha256sums.txt` attached to this release.
- Contributors this release: @PE884818 (first-time contributor; Today-widget background opacity PR #505, original commit carried forward in PR #510) and @jim139129 (About-page cleanup PR #523, settings-row alignment PR #524, period-table editor title PR #525, iOS README and license links PR #526, JDK update PR #527, repository documentation cleanup PR #528, course-menu clipping fix PR #529, week-navigation and cross-week drag fixes PR #530, and settings/test cleanup PR #531).

# Sleepy v1.1.0

小组件新增独立外观配置，课表分享新增加密网页预览链接，课程编辑、设置布局和翻周交互也有调整。

## 新增功能

### 小组件支持独立外观配置

15种已注册小组件变体现在都可以分别设置背景不透明度和底色。默认跟随应用主题，也可以选择预设色或自定义颜色，并在编辑时预览。今日和双日小组件还可以选择课程条或颜色标记样式，并控制是否显示剩余课程胶囊。按实例调节背景不透明度的能力源自贡献者 @PE884818 的今日小组件实现（PR #505）；本版本保留其原始提交，并把外观配置扩展到全部小组件变体（PR #510）。

### 加密课表网页预览

现在可以从课表分享弹窗或导出页面生成网页预览链接。课表内容会先压缩，再使用 AES-128-GCM 加密后编码进链接。URL 中是编码后的令牌，不会直接出现可读的课表文本。用浏览器打开链接即可预览分享的课表。

### 恢复课程组色的默认自动配色

如果曾为课程设置自定义组色，现在可以在课程编辑页恢复系统默认自动配色。修改会在保存课程时生效；不保存直接离开，草稿会被丢弃。

## 改进与修复

- **翻周更顺畅。** 手势翻周会等页面切换动画稳定后再同步选中周；箭头翻周使用300毫秒缓动，并取消原有的边界拉伸效果。
- **取消边缘翻页后仍可继续拖课。** 课程卡片跨越周边界时会继续跟随手势；如果边缘翻页手势被取消，浮动课程卡会回到原位置，拖动操作可以接着进行。
- **课程长按菜单不再被裁切。** 展开前会按按钮的实际总宽度测量操作菜单；当课程位于最右侧可见列时，「调整本次」和「删除本次」改为上下排列，避免超出课程列。
- **小组件编辑预览保持在上方。** 实时小组件预览现在始终显示在编辑控件之前。
- **设置页更容易查找。** 「我的」页按「外观与显示」「提醒与日程」「通用与数据」「关于」四组整理入口，每组旁边显示当前状态摘要。「课表显示」页的29项设置改为分组折叠，公共说明集中放在页脚。各级子页也统一了顶栏和滚动行为。

- 从「所有作息表」打开已有作息表时，页面标题现在显示「编辑作息表」；关于页移除了重复的「版本信息」标题。

## 已知限制

- 本版尚未完成覆盖不同壁纸、启动器和设备尺寸的真实桌面矩阵验收。小组件实际显示效果可能因启动器和 Android 版本而异。
- 打开网页预览链接需要浏览器和网络连接。

## 验证

- 本次主线基线包含 PR #518、#519、#520、#521、#522、#523、#524、#525、#526、#527、#528、#529、#530、#531、#510 和 #533。
- 标签触发的 Release 工作流会重新运行单元测试、构建正式签名 APK、核对 APK 签名证书与发布密钥，并附带 `sha256sums.txt`。
- 版本号：`versionName 1.1.0`，`versionCode 10100`，由标签 `v1.1.0` 派生。
- 各 APK 的 SHA-256 写在随本版本附带的 `sha256sums.txt` 中。
- 本版贡献者：@PE884818（初次贡献；今日小组件背景不透明度 PR #505，原始提交经 PR #510 保留延续）与 @jim139129（关于页整理 PR #523、设置行对齐 PR #524、作息表编辑标题 PR #525、iOS README 下载入口与许可链接 PR #526、JDK 更新 PR #527、仓库文档清理 PR #528、课程菜单裁切修复 PR #529、翻周与跨周拖课修复 PR #530、设置和测试清理 PR #531）。
