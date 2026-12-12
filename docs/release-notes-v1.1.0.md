# Sleepy v1.1.0

Widgets gain per-instance appearance controls, timetable sharing gains encrypted web previews, and course editing and week navigation receive a round of interaction fixes.

## What's New

### Per-widget appearance controls

All 15 registered widget variants can now be customized independently. Adjust each widget's background opacity and color, follow the app theme by default, choose a preset or custom color, and preview changes while editing. Today and Two-Day widgets also let you choose between course bars and color markers and show or hide the remaining-course capsule.

### Encrypted timetable web previews

Create a temporary web-preview link from the schedule share sheet or export page. The timetable payload is compressed and authenticated-encrypted before it is placed in the link, so the URL does not contain the timetable as readable plain text. Open the link in a browser to preview the shared timetable.

### Restore automatic group colors

If you have assigned a custom group color to a course, you can now restore its default automatic color from the course editor. The change is applied when you save the course; leaving without saving discards the draft.

## Improvements and Fixes

- **Smoother week navigation.** Gesture-based week changes now synchronize the selected week after the page transition settles. Arrow navigation uses a 300 ms easing animation without the old edge stretch.
- **More reliable cross-week dragging.** A course card stays attached while crossing a week boundary. If the edge gesture is cancelled, the floating card can return to its original position and continue dragging.
- **Course action menus no longer get clipped.** Long-press menus measure their full button width before expanding. In the rightmost visible course column, "Edit this occurrence" and "Delete this occurrence" are stacked vertically to stay inside the column.
- **Widget editor preview stays in view.** The live widget preview now appears above its editing controls.
- **Settings layout cleanup.** Settings are organized into clearer groups with consistent row spacing and alignment. The existing period-table editor now has an explicit "Edit period table" title, and the About page no longer repeats a "Version information" heading.

## Known Limitations

- Widget appearance has not been verified across a physical-launcher matrix covering different wallpapers, launchers, and device sizes. Actual rendering can vary by launcher and Android version.
- Opening a web-preview link requires a browser and an internet connection.

## Verification

- Mainline baseline includes PR #518, #519, #520, #521, #522, #523, #524, #525, #526, #527, #528, #529, #530, #531, #510, and #533.
- The tag-triggered Release workflow reruns unit tests, builds production-signed APKs, verifies their signing certificates against the release keystore, and attaches `sha256sums.txt`.
- Release version: `versionName 1.1.0`, `versionCode 10100`, derived from tag `v1.1.0`.
- APK SHA-256 values are listed in `sha256sums.txt` attached to this release.
- Contributors this release: @jim139129 (About-page cleanup PR #523, settings-row alignment PR #524, period-table editor title PR #525, iOS README and license links PR #526, JDK update PR #527, repository documentation cleanup PR #528, course-menu clipping fix PR #529, week-navigation and cross-week drag fixes PR #530, and settings/test cleanup PR #531).

# Sleepy v1.1.0

小组件新增独立外观配置，课表分享新增加密网页预览链接，课程编辑和翻周交互也得到一轮修正。

## 新增功能

### 小组件支持独立外观配置

全部15种已注册小组件变体现在都可以分别设置外观。你可以调整每个实例的背景不透明度和底色，默认跟随应用主题，也可以选择预设色或自定义颜色，并在编辑时实时预览。今日和双日小组件还可以分别选择课程条或颜色标记样式，并控制是否显示剩余课程胶囊。

### 加密课表网页预览

现在可以从课表分享弹窗或导出页面生成临时网页预览链接。课表内容会先压缩，再经过带认证的加密处理后放入链接，因此 URL 中不会直接出现可读的课表明文。用浏览器打开链接即可预览分享的课表。

### 恢复课程组色的默认自动配色

如果曾为课程设置自定义组色，现在可以在课程编辑页恢复系统默认自动配色。修改会在保存课程时生效；不保存直接离开，草稿会被丢弃。

## 改进与修复

- **翻周更顺畅。** 手势翻周会等页面切换动画稳定后再同步选中周；箭头翻周使用300毫秒缓动，并取消原有的边界拉伸效果。
- **跨周拖课更可靠。** 课程卡片跨越周边界时会继续跟随手势；如果边缘翻页手势被取消，浮动课程卡可以回到原位置并继续拖动。
- **课程长按菜单不再被裁切。** 展开前会按按钮的实际总宽度测量操作菜单；当课程位于最右侧可见列时，「调整本次」和「删除本次」改为上下排列，避免超出课程列。
- **小组件编辑预览保持在上方。** 实时小组件预览现在始终显示在编辑控件之前。
- **设置布局整理。** 设置页按更清晰的类别分组，统一行间距和对齐方式。已有作息表的编辑页现在明确显示「编辑作息表」，关于页则移除了重复的「版本信息」标题。

## 已知限制

- 本版尚未完成覆盖不同壁纸、启动器和设备尺寸的真实桌面矩阵验收。小组件实际显示效果可能因启动器和 Android 版本而异。
- 打开网页预览链接需要浏览器和网络连接。

## 验证

- 本次主线基线包含 PR #518、#519、#520、#521、#522、#523、#524、#525、#526、#527、#528、#529、#530、#531、#510 和 #533。
- 标签触发的 Release 工作流会重新运行单元测试、构建正式签名 APK、核对 APK 签名证书与发布密钥，并附带 `sha256sums.txt`。
- 版本号：`versionName 1.1.0`，`versionCode 10100`，由标签 `v1.1.0` 派生。
- 各 APK 的 SHA-256 写在随本版本附带的 `sha256sums.txt` 中。
- 本版贡献者：@jim139129（关于页整理 PR #523、设置行对齐 PR #524、作息表编辑标题 PR #525、iOS README 下载入口与许可链接 PR #526、JDK 更新 PR #527、仓库文档清理 PR #528、课程菜单裁切修复 PR #529、翻周与跨周拖课修复 PR #530、设置和测试清理 PR #531）。
